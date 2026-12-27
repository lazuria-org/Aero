# Aero

A model and animation library in development for Beta 1.7.3. This first module
samples a looping scalar channel. It can drive a piston from rest to full
extension, hold the position and return. Rendering and loader integration are
still open.

## Build

Use Linux or WSL with JDK 21. Set JAVA_HOME if the JDK lives outside
`~/.local/share/jdk/21`. The production JAR targets Java 8.

    ./aero build
    ./aero test

The build writes `build/aero.jar`. The tests check timeline boundaries, large
and negative ticks, invalid input, copied key data and 576 CPU samples across
eight phases. The tests require only java.base in the product. Neither command
requires a Worldline checkout, SDK, launcher or game.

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
