# Koworker Self

The library of a Web Worker built by Koworker: the messages that it exchanges with the code that
started it, its name and its end. The Gradle plugin adds it to each worker. The
[README](../README.md#a-worker) tells how to use it, and
[Design](../docs/design.md#the-libraries) how it works.

# Package koworker.self

The functions of a worker: `onMessage`, `onBytes`, `postMessage`, `workerName` and `close`.
