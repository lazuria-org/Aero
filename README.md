# Aero

A model and animation library for Minecraft Beta 1.7.3 mods. The same Java 8
core handles local assets, clocks and poses on every loader. The LWJGL 2
adapter draws in the current game context. No game classes, agents, network
access, loader hooks, native binaries or verification tools ship with Aero.

See [animation](docs/animation.md) for a first curve and [models](docs/models.md)
for asset loading, playback and drawing from a mod.

## Use it in a mod

Add `aero.jar` to your compile and runtime classpaths. For OpenGL add
`aero-lwjgl.jar` and use the LWJGL already provided by the client. Keep
the adapter out of dedicated server code. Put the contents of
`examples/models` under `/models` in your mod. Compile [Press.java](examples/Press.java)
in your client module. Supply these libraries with your mod or through its
library dependencies. Dropping the two library JARs alone into a mods folder
does not install a mod.

```java
// Once while loading client assets with the GL context current
Assets assets = Assets.of(Press.class);
Press press = new Press(assets);

// Once per placed machine
Animator machine = press.createMachine();

// Once per client tick. Replace the listener with your sound or effect hook.
press.tick(machine, powered, (time, kind, name, locator) -> {});

// Inside a render callback with a model-view matrix, in camera-relative blocks
press.begin();
try {
    press.draw(machine, partialTick, brightness, x, y, z);
} finally {
    press.end();
}
```

Keep the press across frames. Share a renderer across a pass. Each machine
owns its own clock and pose. On resource reload or world teardown call
`press.close()` on the render thread, clear the pack and replace the dependent
machines. For a large mod own one Renderer per context and pass it to your
model renderers. Bind cached material and texture handles instead of looking
up resources per frame. The Java 8 adapter primes native calls during initial
construction, once per loaded renderer class. Create it before gameplay.

## From an asset to a pose

```java
Model model = assets.animated("/models/press.json");
Pose pose = model.pose();
pose.sample("work", seconds);
double[] socket = new double[3];
pose.locate("head", socket);
```

* `Assets.of` reads classpath resources. For packs supply an `Assets.Source`
  returning a stream for an absolute path. Aero closes each stream. The cache
  belongs to that pack. `load(path)` loads a static model. `animated(path)`
  pairs a mesh with its matching `.anim.json`. `load(meshPath, animationPath)`
  allows one mesh to serve several animations, including the numeric bone
  tracks of a Blockbench `.bbmodel`. Export the mesh separately.
* OBJ uses convex faces, named parts, UVs and relative indices. Blockbench
  Java block JSON uses explicit face UVs on a 16-unit grid. Three.js
  `.three.json` accepts triangle BufferGeometry and named static scene meshes
  with affine matrices. Use a single texture per mesh. Author flat normals
  through triangle winding. No material files or external resources are
  fetched automatically.
* The bundle accepts format 1.0 or 1.1, pivots, childMap, clips, morph targets
  and named keyframe events. Mesh coordinates are blocks. Pivots and translations
  use sixteenths of a block. Rotation uses degrees around X, Y and Z in that
  order. Scale and UV channels use three-component keys. See
  [the working bundle](examples/models/press.anim.json). Unsupported tracks,
  expressions, ambiguous names and malformed keys fail at load.
* Use `model.morph(name)` for a pack-bound target, or `model.pose(targetMesh)`
  for a caller-resolved mesh. Keep part names and vertex order identical.
  The loader checks parts and counts. The author owns vertex correspondence.
  Pass a weight from zero to one to `sample(name, seconds, weight)` or
  `Mixer.apply(weight)`.

## Playback

```java
Animator player = model.pose().animator().play("idle", 0);
player.play(powered ? "work" : "idle", .15).tick(listener);
Pose visible = player.partial(partialTick).apply();
```

Clips use seconds. The clock advances at 20 ticks per second or by explicit
deltas via `advance`. Play is idempotent. Use `restart()` to retrigger an action.
An interrupted fade starts at the blended local values. A loop wraps, a
play-once clip returns to rest and a hold keeps the last pose. Direct
`Pose.sample` clamps both non-looping modes for inspection. Save animation()
and time() in your own state. Restore with seek() to skip old events and
discard the fade. The mod chooses which side advances a listener. Time-zero
events fire on the first advance after play or restart. Later updates emit
events in (previous, current]. Rendering can repeat without firing events.

```java
Pose moving = pose.mix().between("slow", "fast", seconds, speed)
    .add("vibration", seconds, .25, "motor")
    .turn("nozzle", 0, yaw, 0)
    .reach("tip", "arm", x, y, z, 16, .001)
    .apply();
```

This example assumes the named clips and bones exist on your model. Mix starts
from rest. Between replaces the base. Layer blends authored channels and add
applies deltas from rest, optionally under one bone. Turn and move apply local
offsets. Reach uses bounded cyclic coordinate descent. The goal and tolerance
are in model-space blocks. Inspect the resulting pivot with locate() for
unreachable goals. A pose owns one reusable mixer. Apply before starting the
next composition. Keep mutable playback and drawing state thread-confined.

Interpolation includes step, linear, Catmull-Rom and 30 easing names. Short
rotation segments interpolate orientations with quaternion slerp. Explicit
half turns, long spins and authored Catmull-Rom curves keep their Euler path.
For one scalar channel use `aero.animation.Curve` with integer ticks.

## Rendering many machines

```java
Instances row = new Instances(model, 8).distance(32, 64, simplerMesh);
Renderer renderer = new Renderer(9);
Material material = new Material(textureId);

// Each frame
row.begin(visibility);
renderer.begin(material);
try {
    for (Machine m : visibleMachines) {
        renderer.brightness(m.light);
        row.draw(renderer, "work", m.seconds, m.x, m.y, m.z);
    }
} finally {
    renderer.end();
}
```

The mod supplies camera-relative positions and a conservative visibility
predicate. Call begin() without a predicate to skip frustum rejection.
Distance bands are explicit. The authored rest model draws from 32 through
64 blocks in this example. Without distance() all accepted instances animate.
The fixed-size cache keys on clip and exact local phase. More phases lead to
eviction and recomputation. No rounding, global queues or instance reordering
are involved. Observe sampled(), drawn(), culled(), uploads() and draws().
A resident upload serves many draws. Each visible instance still issues a
draw call.

The adapter targets compatibility OpenGL 1.5 or newer. Use clockwise assets
with culling disabled, or author counterclockwise faces. Materials select
opaque, cutout, translucent or additive blending, ARGB tint, culling and
lighting. Submit transparent geometry in the desired order. Change
material within a pass using renderer.material(). The adapter restores
server, matrix and client array state at end(). Use icon() for a centered
inventory model. Texture.load() accepts a stream and UV origin when the mod
owns a standalone texture. Close it on the same thread as the renderer.
The game owns any borrowed texture id.

For a custom backend use Pose.draw or drawPart. Sink arrays contain XYZUV
triangles. Batch accepts a number of triangles and a synchronous target,
packing a read-only direct FloatBuffer in GL_T2F_N3F_V3F order. Begin and end
one batch per texture and state, or cancel on a failed producer. Never retain
borrowed arrays or buffers.

## Build and verify

Use Linux or WSL with JDK 21. Set JAVA_HOME if needed. The first two commands
use only the JDK. LWJGL points to the private LWJGL 2.9.3 JAR.

    ./aero build
    ./aero test
    ./aero lwjgl
    ./aero dist

Dist creates `build/dist/aero-b1.7.3.zip` with both JARs, these instructions
and the example. It compiles the example before packaging. The core targets
Java 8 and depends only on java.base. The optional image reader in the LWJGL
adapter uses the desktop JDK libraries.

The repository contains the development fixtures. See
`src/playtest/README.md` there for setup, private inputs and measured results.
The native Worldline v1 kit and Playtest are development dependencies only.

    ./aero playtest --name=phase
    ./aero check
    ./aero consumer /path/to/local/models
    ./aero chamber tower
    ./aero lab tower
    ./aero pixels
