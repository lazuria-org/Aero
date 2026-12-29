---
publish: true
title: Draw and check Aero models
description: Share model assets, tick an animated machine and render from a mod callback.
status: stable
since: 2026-12-27
---

# Draw and check Aero models

Aero targets Java 8 mods for Beta 1.7.3. Put `aero.jar` on the mod classpath.
For the client also include `aero-lwjgl.jar` and use the game's LWJGL 2.
No game or loader runs inside the core. A mod supplies the resource source,
lifecycle, clock, camera and renderer registration. See [scalar animation](animation.md)
for a single repeating value.

## Load once

Copy the example's models directory into the root of your resources.
Use `aero.*` and `aero.lwjgl.*` on the client.

```java
Assets pack = Assets.of(MyMod.class);
Model press = pack.animated("/models/press.json");
Renderer renderer = new Renderer(16);
Material enamel = new Material(0, Material.Blend.OPAQUE, true, false, 0xff30b6a0);
```

Assets caches immutable models per pack. Call load(mesh) for a static asset
or load(mesh, animation) for a separate bundle or numeric Blockbench
`.bbmodel` tracks. Meshes can be OBJ, Java block JSON with explicit UVs or
static Three.js `.three.json` BufferGeometry with affine scene matrices.
An animation bundle can bind a named mesh for a morph. Preserve part names,
vertex counts and order in the target. Call press.morph(name) to obtain a
pose with that target.

Create the renderer at resource load with a current compatibility OpenGL
context. On Java 8, first construction primes the native calls using
zero-vertex draws. Share the renderer through the lifetime of the context.
The constructor argument bounds the number of resident poses. The renderer
owns the buffers. Your mod owns texture handles. Call clear() before replacing
a pack and close() before context destruction on the same thread. Clear
the Assets cache and replace old models and poses on reload.

## Tick once and render as often as needed

```java
Animator state = press.pose().animator().play("idle", 0);

// Simulation update
state.play(powered ? "work" : "idle", .15).tick(listener);

// Render callback
renderer.begin(enamel);
try {
    renderer.brightness(light);
    renderer.draw(state.partial(partialTick).apply(), x - eyeX, y - eyeY, z - eyeZ);
} finally {
    renderer.end();
}
```

Use one Animator per independent machine. Durations are seconds. Each tick
advances one twentieth of a second. Play changes state only on a new name.
Use restart() to replay an action, or seek(name, seconds) to restore a saved
clock without emitting earlier events. The mod selects the side that receives
sound, particle or custom events. Only advancing the clock emits them.
Direct Clip.events(previous, current, listener) excludes the previous time
and includes the current one.

Use pose.locate(bone, xyz) to find the transformed pivot in blocks. Position
tracks and authored pivots use pixels, sixteen to a block. Angles are degrees.
Use pose.mix() to start a fresh composition. Combine two clips with between(),
apply a layer or an additive offset under a subtree, turn a joint or aim a
chain with reach(), then apply(). Keep the mixer on the same thread as its
pose. A subsequent composition reuses it.

## Draw a row

Use an Instances cache for repeated placements with the same clip and exact
phase. Allocate it at load. Pass camera-relative origins. Distance bands
can select an authored low-detail mesh before sampling. Choose thresholds
in blocks that keep the model visible across its full animated bounds.

```java
Instances row = new Instances(press, 8).distance(32, 64, distantPress);

// Each frame
row.begin(visibility);
renderer.begin(enamel);
try {
    for (Machine unit : units) {
        row.draw(renderer, "work", unit.seconds, unit.x, unit.y, unit.z);
    }
} finally {
    renderer.end();
}
```

Renderer uploads changed poses and keeps instance order. It issues one
draw per visible instance. For an existing CPU path use Pose.draw with
a Sink or a Batch. A Batch.Target consumes direct GL_T2F_N3F_V3F triangles
synchronously. Never retain the borrowed buffer.

Reuse a Batch across frames. It packs groups of up to 256 triangles
in a reusable array (at most 24 KiB) before copying to direct storage.
The LWJGL renderer uploads a changed pose of up to 4,096 triangles
in one buffer call. Larger poses share one allocation across multiple
transfers. The same JARs handle both sizes.

## Verify

From an Aero checkout under Linux or WSL, set LWJGL to a local 2.9.3 JAR
for dist. The first two commands need only a JDK 21 installation.

    ./aero build
    ./aero test
    ./aero dist
    ./aero consumer /path/to/models
    ./aero chamber tower
    ./aero chamber sparse
    ./aero lab tower
    ./aero lab sparse
    ./aero pixels
    ./aero check

The [Worldline experiments](https://github.com/lazuria-org/Worldline/blob/main/docs/native.md) compare CPU streams
with independent expectations. The desktop consumer in Aero's
`src/playtest/desktop` uses private client archives and a disposable world.
Its Windows runs compared direct and resident output on the original
client, ModLoader, Forge with ModLoaderMP, StationAPI and Lazuria, with and
without Boron. This tests the named scenes. Add your own mod interactions,
assets and event handling to a consumer's Playtest checks.
