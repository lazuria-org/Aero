# Aero

Aero is a Java 8 model and animation library for Beta 1.7.3 mods. It has no
runtime dependency on Boron, a particular loader or a verification framework.
Use it from a mod's render callback. The caller owns the texture, world,
camera, clocks and OpenGL state. The JAR is a library and does not install a
mod or replace the game renderer.

## Build

Use Linux or WSL with JDK 21. Set JAVA_HOME if the JDK lives outside
`~/.local/share/jdk/21`. The production JAR targets Java 8.

    ./aero build
    ./aero test

The build writes `build/aero.jar`. The tests check timeline boundaries, large
and negative ticks, invalid input, copied key data and 576 CPU samples across
eight phases. The tests require only java.base in the product. Neither command
requires a Worldline checkout, SDK, launcher or game.

## Draw a model

Import `aero.Mesh`, `aero.Model`, `aero.Pose` and `aero.Batch`.
Load the mesh from a Reader and the animation text from the same pack.
The caller closes the Reader. Retain the model, pose and batch across frames.

    Model press = new Model(Mesh.obj(reader), animationJson);
    Pose pressPose = press.pose();
    Batch triangles = new Batch(4096, target);

    pressPose.sample("working", seconds);
    triangles.begin();
    pressPose.draw(triangles, cameraX, cameraY, cameraZ);
    triangles.end();

Use camera-relative coordinates. A target receives an immediate, read-only
direct FloatBuffer in GL_T2F_N3F_V3F order and a vertex count. One batch is one
texture and render state. Flush it before changing that state. A failed
producer may call cancel(). Do not retain the buffer or mutate a pose's
borrowed arrays. Concurrent clocks require separate poses. Equal animation
phase and morph weight can share a pose on the same render thread.

- Mesh.obj reads convex OBJ faces with named groups, UVs and relative indices.
  Materials remain the caller's responsibility. Normals are flat.
- Geometry.block reads explicit faces and UVs from Blockbench's Java block
  model export. Geometry.three reads triangle BufferGeometry and named static
  scene meshes with local affine matrices. Both take JSON text.
- The animation bundle supports pivots and childMap, length in seconds,
  position in pixels, XYZ angles in degrees, scale, UV offsets, UV scale,
  step, linear, Catmull-Rom and easing curves. The first and last keys hold
  outside their range. Clips loop only when declared. Deliver events once per
  update with clip.events(previous, now, listener). Reset the interval on seek.
- Resolve a named morph target from model.morphTargets() inside the mod's
  resource system. Bind a mesh with matching part names and vertex order to
  model.pose(target) and sample with a weight from zero to one.

This API is a fresh implementation. Existing Java callers must update
imports and rendering hooks. No shader, file lookup, network access or
global render queue is added by the library.

## Sample an animation

    Curve piston = new Curve(8, new int[] {0, 2, 5}, new float[] {0, 6, 6});
    float height = piston.sample(1, 0.5f);

The height is 4.5 model units. Import [aero.animation.Curve](src/main/java/aero/animation/Curve.java).
The caller owns the clock. Different instances can share the same channel and
render in any order. Fraction 1 reaches the next whole tick, including at the
end of the loop.

## Verify the public API

Install the Playtest-enabled Worldline v1 development kit in WSL. Its default
directory is `$HOME/.local/share/worldline/v1`. Override it with WORLDLINE_SDK.
Set PLAYTEST_HOME to the reviewed 0.3.1 distribution or install its runner
under `$HOME/.local/share/playtest/0.3.1`. Setup and examples are in
`lazuria-docs/docs/playtest/getting-started.md`.

    ./aero playtest
    ./aero playtest --name=phase
    ./aero check

The [Playtest spec](src/playtest/java/aero/PistonSpec.java) consumes the built
JAR. [playtest.toml](playtest.toml) disables the game runtime explicitly.
Run `playtest test` directly after `./aero build` with the kit on PATH.
Reports land in `build/playtest/` as HTML, JSON and JUnit XML.

## Check repeated observations

`./aero check` runs the JVM tests, Playtest and an independent native comparison.
The [probe](src/playtest/probes/WorldlineProbe.java) reports the sampled height for each
[Moment](src/playtest/resources/moments.tsv). The [reference](src/playtest/resources/expected.tsv) uses
the independent piecewise definition below. Let t be the tick plus fraction
reduced to the interval [0,8).

| Local time | Expected height |
| --- | --- |
| 0 through 2 | 3 times t |
| 2 through 5 | 6 |
| 5 through 8 | 2 times (8 minus t) |

The reference is reviewed data. The first line binds it to the SHA-256 of the
Moments file. Keep changes to answers separate from candidate optimizations.
A pass covers these scalar values only. It says nothing about game compatibility,
draw calls, GPU time or frame spikes.

## Development cache

Use a Worldline v1 kit that includes `bytecode.jar` and the native
`playtest` command. Set WORLDLINE_SDK to that installation or use the
default `~/.local/share/worldline/v1`. The development workflow shares
compiled product, unit test, spec and probe bytecode across matching
worktrees. Tests and both projection recordings still execute every time.

    WL_CACHE_LOG=1 ./aero check
    ./aero playtest --name=phase

The default cache lives under /dev/shm. Set WORLDLINE_CACHE to a private
directory for a separate namespace. Build and test remain JDK-only.

## Exercise the renderer

    ./aero consumer /absolute/path/to/models
    ./aero chamber tower
    ./aero chamber sparse
    ./aero lab tower
    ./aero lab sparse
    WL_PROFILER=/absolute/path/to/meter.so ./aero profile tower
    ./aero pixels

Use a current Worldline kit with experiment and experiment.sh for Chamber,
Lab and Profile. GAME_JDK selects the test JVM. Pixels uses the installed
Worldline 3 runtime's rendering bridge, Clang and the EGL and desktop OpenGL
development libraries on Linux. Set WL_RUNTIME for an alternate installation.

Consumer opens local, same-stem OBJ and animation pairs. It samples every
clip at 120 phases and checks vertex count. Chamber tests independent position,
normal and UV expectations in 128 cohorts of 16 frames against an intentional
one-floor error. Lab compares per-instance poses with eight retained phases in
a fixed synthetic scene. Both paths submit the same triangles to a CPU sink.
The pixel check covers a moving rectangle, two batch capacities and two loops.
None of these tests measure game saves, live mod callbacks or presentation.

### Local evidence from December 27, 2026

The 12 matching OBJ and animation pairs in the private test assets from
AeroModelLib 49719a1 loaded on Java 8. With MegaCrusher present, consumer
also draws a 576-instance tower using per-instance sampling and then eight
retained phases. All 3,151,872 submitted vertices matched in order, including
position, texture coordinates and normal. This verifies the two submission
paths against each other. It does not establish visual parity with the old mod.

In the separate synthetic Lab case, the final build measured 140.1 to 51.2
microseconds median per dense CPU frame. Its sparse case measured 21.4 to
18.2 microseconds, with p99 rising from 57.7 to 61.0 microseconds. The
direction of the sparse tail varied across runs. These are three ABBA rounds
of 101 samples per JVM on a shared Ryzen 7 7700 WSL host. The synthetic
model is one triangle. Do not apply its timing to the MegaCrusher tower.
The separate Mesa test matched all RGB pixels in 16 frames on llvmpipe.
