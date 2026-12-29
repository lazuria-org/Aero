# Working on Aero

Keep repository artifacts in English. Use Java 8 APIs in the library. Keep
product code in `src/main/java` and standalone JVM tests in `src/test/java`. The product must
build with only a JDK and run without verification tools.

Worldline is an installed development dependency. Use a native v1 kit with
`bytecode.jar` for check and playtest. Keep cached compilation separate
from actual test results and compare the packaged JAR with `./aero build`. Keep `playtest.toml` at the
project root. Put Playtest specs in `src/playtest/java`, the optional native
adapter in `src/playtest/probes` and its reviewed data in `src/playtest/resources`.
Keep generated reports in `build/playtest`. Use the versioned public interface.
No sibling checkout paths, copied verification engines or game archives.
New general verification capabilities belong in Worldline. The old library's
experiments are research leads and must be validated against this code.

Keep guides under `docs/` in the same commit as the behavior they describe.
Review each public page before setting `publish: true` in its front matter.
LazuriaDocs collects pinned commits. Never edit generated site pages by hand.
Builds and offline tests must work without a documentation checkout.
Read [animation](docs/animation.md) and [models](docs/models.md) before changing the public API.
Use the [Playtest layout](https://github.com/lazuria-org/Worldline/blob/main/docs/playtest/project-layout.md) for new specs.

Run `./aero test` and `./aero check`. Use `./aero playtest` for a focused
spec run. Review the packaged JAR when changing the
build. Maintain independent expected observations. Separate contract and
candidate changes in commits. An unstable or missing observation is unresolved.
