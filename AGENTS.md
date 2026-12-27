# Working on Aero

Keep repository artifacts in English. Use Java 8 APIs in the library. Keep
product code in src and standalone JVM tests in test. The product must
build with only a JDK and run without verification tools.

Worldline is an installed development dependency. Keep its adapter, scenarios
and reviewed answers here in worldline. Use the versioned public interface.
No sibling checkout paths, copied verification engines or game archives.
New general verification capabilities belong in Worldline. The old library's
experiments are research leads and must be validated against this code.

Run ./aero test and ./aero check. Review the packaged JAR when changing the
build. Maintain independent expected observations. Separate contract and
candidate changes in commits. An unstable or missing observation is unresolved.
