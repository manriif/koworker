# Koworker Gradle Plugin

The Gradle plugin of Koworker, `io.github.manriif.koworker`. It adds the `koworker` block to a
Kotlin Multiplatform module, builds the Web Workers that the block declares, and serves them
with the application of the module, with its tests, and with the applications that depend on it.
The [README](../README.md) tells how to use it, and [Design](../docs/design.md) how it works.

# Package koworker.gradle

`KoworkerPlugin`, its `KoworkerExtension`, and the `WebWorker` that the extension declares.
