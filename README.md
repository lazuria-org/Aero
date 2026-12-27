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

The height is 4.5 model units. Import [aero.animation.Curve](src/aero/animation/Curve.java).
The caller owns the clock. Different instances can share the same channel and
render in any order. Fraction 1 reaches the next whole tick, including at the
end of the loop.

## Verify the projection

Install the Worldline v1 development kit in WSL. The default directory is
`$HOME/.local/share/worldline/v1`. Set WORLDLINE_SDK to use another installation.

    ./aero check

This builds the driver separately from the product and runs the installed kit.
The [probe](worldline/WorldlineProbe.java) reports the sampled height for each
[Moment](worldline/moments.tsv). The [reference](worldline/expected.tsv) uses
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
