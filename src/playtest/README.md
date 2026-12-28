# Aero verification

## Offline checks

Use WSL or Linux with JDK 21. The product has a Java 8 API ceiling. Build and test
use only the JDK. Set WORLDLINE_SDK to a native Worldline v1 kit with
bytecode.jar, playtest, probe.jar, wl, experiment and experiment.sh. The
default is ~/.local/share/worldline/v1. Set PLAYTEST_HOME to Playtest 0.3.1
or use the default ~/.local/share/playtest/0.3.1. The installed Worldline
runtime is separate. Set WL_RUNTIME if it lives outside
~/.local/share/worldline/independent-3. See the Lazuria guides in
docs/aero and docs/playtest in the documentation repository.

    ./aero test
    ./aero build
    cp build/aero.jar /tmp/aero-baseline-$$.jar
    ./aero playtest --name=phase
    WL_CACHE_LOG=1 ./aero check
    cmp /tmp/aero-baseline-$$.jar build/aero.jar

Check bakes the product, tests and driver using the v1 cache. It reruns
all tests, the seven Playtest cases and two observations of each of twelve
scalar Moments. Reports go to build/playtest. The native probe reads a
whole tick plus a fraction. The reviewed answer for t modulo 8 is 3t
through 2, then 6 through 5, then 2(8−t). The first line of expected.tsv
binds these values to moments.tsv. Update observations independently from
candidates. A passing scalar test establishes only that scalar contract.

Set GAME_JDK to the test JDK. Use local resource packs only.

    ./aero consumer /absolute/path/to/models
    ./aero chamber tower
    ./aero chamber sparse
    ./aero lab tower
    ./aero lab sparse
    WL_PROFILER=/path/to/meter.so ./aero profile tower
    WL_PROFILER=/path/to/meter.so ./aero profile sparse
    ./aero pixels

Pixels requires Clang and desktop OpenGL and EGL development libraries.
The runtime supplies its rendering bridge. On Mesa llvmpipe all 16 moving
rectangle frames matched exact RGB coverage at 128×128. The CPU Lab uses one
triangle per machine and a hashing sink. Each Chamber run compares 128 groups
of 16 frames with independent positions, UVs and normals. An intentional
one-floor offset in the draw path must produce a difference. Both scenes
matched 128/128 groups and detected the offset in 128/128 groups with seed 768.
Profile records VM observations separately.

The local consumer pack from AeroModelLib 49719a1 supplied 12 matching OBJ
and animation pairs. The runner also checked the Motor and Conveyor meshes
with separate GraphPowered and SpellCircle bundles, the static showcase,
Turret's full extension and MorphCrystal. All 3,151,872 submitted MegaCrusher
vertices matched between individual and shared poses. The fixture compares
submission paths in the new implementation. It cannot establish complete
visual parity with older mods.

## Desktop reproduction

Use private, compatible archives. Nothing in this test installs a profile
or opens a player's working save. A fresh directory under build/playtest
holds a copy of the starter world, the loader logs, SHA256SUMS, stdout,
stderr and .minecraft/frames.tsv. Loading without a valid starter fails.
The native game looks for old online resources at startup. This fixture
routes HTTP and HTTPS through a closed loopback port and suppresses audio.

Build the driver in WSL with JDK 21 on PATH. Set LWJGL to the private 2.9.3 JAR,
LAZURIA to a built loader toolchain providing the named client and mapping
tool, CLASSIC_LIBS to a directory containing ml.jar, mp.jar and forge.jar,
BABRIC_LIBS to the Babric libraries including the upstream intermediary
mapping, and WL_REFERENCE_JAR to the original client. Pass an unused private
output directory visible to both systems.

    ./aero dist
    bash src/playtest/desktop/build.sh "$AERO_DRIVER"

Run the following with JDK 21 on a Windows desktop. Use host paths for the
same AERO_DRIVER, WL_REFERENCE_JAR, BABRIC_LIBS and CLASSIC_LIBS. Set GAME_JDK
to Java 8, AERO_NATIVES to the matching LWJGL, OpenAL and JInput natives,
AERO_STARTER to a copyable save directory containing level.dat for seed
777777 and AERO_MODELS to the local MegaCrusher pack. Check that the
LWJGL JAR matches the native library in each launcher. The classic client
uses lwjgl.jar, lwjgl_util-2.9.3.jar and jinput.jar from BABRIC_LIBS.
STATION_API selects the StationAPI mod. LAZURIA_LIBS contains the separate
Lazuria launch libraries and LAZURIA_MOD selects its client JAR.
BORON_DIST contains the current classic, stationapi and lazuria artifacts.

    java -Ddirect=true src/playtest/desktop/Desktop.java classic
    java src/playtest/desktop/Desktop.java modloader forge station lazuria
    java src/playtest/desktop/Desktop.java classic+boron modloader+boron forge+boron station+boron lazuria+boron

The test fixture uses the game's entity dispatcher for a unique local test
actor. Only the fixture registers this actor. An anchor renders either one
machine or 576 placements of MegaCrusher in eight phases. The 16 floors of
6×6 machines occupy one callback. The test checks that no more than eight
poses are sampled or uploaded in the dense frame. It compares a direct
client-array upload for each placement with the resident VBO path, sharing
model, animation, texture, camera and material. The renderer also exercises
a thumbnail, all blend modes, restored client state after a bad transform
and the original empty scene after drawing. The example check loads Press.java
and its two JSON resources, checks movement and one impact after eight ticks
and repeats a render without advancing time.

## Local observations on December 27, 2026

Windows, RTX 4060, 960×540, fixed camera, hidden canvas, VSync disabled.
Java 8 ran the original client, ModLoader, Forge 1.0.6 with ModLoaderMP
and Lazuria. The Babric run used Java 21 and StationAPI 2.0.0-alpha.6.5.
All ten configurations passed four direct/resident image pairs for each
machine count. All 80 pairs matched pixel for pixel.

A second pass with the same two library JARs added the press from the
distribution. Across all ten configurations it covered 6,911 pixels, moved
1,185 pixels at impact, emitted one event and restored the original scene.
The extracted kit compiled and ran the six standalone test entry points on
JDK 8. A clean checkout produced the same ZIP bytes.

Each row below covers 240 measured frames after 32 warmup frames per scene.
The callback column measures only Aero and the fixture's placement loop.
The full frame includes the game render, glFinish and Display.update.
Times are milliseconds. This was a shared, busy workstation. Use the table to
reproduce the experiment, not to rank loaders.

| Client | Boron | Single callback p99 | Tower callback p99 | Tower frame median | Tower frame p99 |
| --- | --- | ---: | ---: | ---: | ---: |
| Original | Off | 1.25 | 4.18 | 4.45 | 10.54 |
| Original | On | 2.65 | 5.04 | 4.84 | 11.91 |
| ModLoader | Off | 2.48 | 5.88 | 5.10 | 10.39 |
| ModLoader | On | 2.59 | 5.49 | 4.59 | 12.95 |
| Forge | Off | 1.05 | 4.76 | 4.97 | 13.33 |
| Forge | On | 0.91 | 2.66 | 4.38 | 8.22 |
| StationAPI | Off | 0.72 | 4.12 | 4.42 | 9.69 |
| StationAPI | On | 0.60 | 4.32 | 4.33 | 9.90 |
| Lazuria | Off | 3.81 | 11.14 | 5.23 | 17.97 |
| Lazuria | On | 1.61 | 3.79 | 4.49 | 12.70 |

The additional direct path on the original client measured 48.30 ms median
and 92.22 ms p99 per tower frame. The resident pass ran first. These values
apply only to the fixed scene. Each path still draws 576 times. No global
FPS multiplier or improvement over AeroModelLib follows from this test.

Java 8 trials showed a repeatable cluster of stalls around native wrapper
compilation. The same 240-frame original client trial without priming recorded
23.99 ms single callback p99 and a 94.18 ms callback maximum. Initializing
the wrapper calls during loading brought the p99 to 1.25 ms on this run.
The first Java 8 renderer took 350–564 ms to create across these runs. The
next took under 0.5 ms. The initialization issues zero-vertex draws once
per loaded renderer class. JVM scheduling, driver stalls, terrain rebuilds,
saving and mod interactions can still cause long frames. This fixture
does not simulate multiplayer, old pack saves, arbitrary mod combinations,
server ticks or visible monitor presentation.
