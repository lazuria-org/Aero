---
publish: true
title: Animate a piston with Aero
description: Use a scalar curve, verify its public contract and read the results.
status: stable
since: 2026-12-26
---

# Animate a piston with Aero

Curve is a CPU animation channel. The caller supplies a whole
tick and a fraction from zero through one. Two machines may share this curve
and use different clocks.

```java
import aero.animation.Curve;

Curve piston = new Curve(8, new int[] {0, 2, 5}, new float[] {0, 6, 6});
float height = piston.sample(1, 0.5f);
```

The eight-tick cycle begins at rest. It rises three units per tick, holds at
six units from tick two to five and falls two units per tick until it returns
to rest. At tick 1.5 the height is 4.5. At tick 7.5 it is 1.

## Verify a checkout

Run the following from Aero's root under WSL. The first two commands need
only a JDK 21 installation. The product targets Java 8.

```sh
./aero build
./aero test
./aero playtest
./aero playtest --name=phase
./aero check
```

The [development kit](https://github.com/lazuria-org/Worldline/blob/main/docs/overview.md) supplies the last three
commands with Playtest and the optional native judge. The local JVM tests
cover key ordering, finite values, tick extremes and 576 CPU samples.
Three curve tests are part of the seven Playtest checks in the built JAR. The filtered
run selects only the shared-phase check. Each run replaces its reports in
`build/playtest/`, so run the complete check last. Install the [native kit](https://github.com/lazuria-org/Worldline/blob/main/docs/native.md)
with `bytecode.jar` alongside `playtest`. Use `WL_CACHE_LOG=1 ./aero check`
to inspect the product, unit test, spec and driver cache entries. Both
projection recordings and the test suite run even on a hit.

The full command adds twelve named observations, including `last` at tick
7.5. Two independent JVMs must agree with the reviewed results. A missing
answer is unresolved. The native output is separate from the Playtest
report. The JAR itself depends only on `java.base`.

The scalar projection covers curve values. See [model rendering](models.md)
for the separate client and GPU checks and [the project layout](https://github.com/lazuria-org/Worldline/blob/main/docs/playtest/project-layout.md)
for the development files.
