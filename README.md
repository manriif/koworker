[koworker_docs]: https://manriif.github.io/koworker/docs/

# Koworker

![Stability](https://img.shields.io/badge/stability-experimental-orange.svg)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![API](https://img.shields.io/badge/API-dokka-green)][koworker_docs]
[![Maven Central](https://img.shields.io/maven-central/v/io.github.manriif.koworker/koworker-gradle-plugin?label=Maven%20Central&logo=apache-maven&color=teal)](https://central.sonatype.com/artifact/io.github.manriif.koworker/koworker-gradle-plugin)
[![Gradle Plugin Portal](https://img.shields.io/gradle-plugin-portal/v/io.github.manriif.koworker?label=Gradle%20Plugin%20Portal&logo=gradle&color=teal)](https://plugins.gradle.org/plugin/io.github.manriif.koworker)

[![Kotlin](https://img.shields.io/badge/Kotlin-2.5.0-purple.svg?logo=kotlin&logoColor=white)](https://kotlinlang.org)

![platform-js](https://img.shields.io/badge/platform-js-F8DB5D.svg?style=flat)
![platform-wasmjs](https://img.shields.io/badge/platform-wasm--js-624FE8.svg?style=flat)

A Gradle plugin that builds Web Workers in Kotlin from the source sets of a module, and serves
them with its application, with its tests, and with the applications that depend on it. Two small
libraries start a worker and exchange messages with it, without a line of JavaScript.

```kotlin
// build.gradle.kts
plugins {
    kotlin("multiplatform")
    id("io.github.manriif.koworker")
}

koworker {
    packageName = "com.example.shop"

    workers {
        register("sqlite")
    }
}
```

```kotlin
// src/webSqlite/kotlin/Worker.kt, on the thread of the worker
fun main() {
    onMessage { message -> postMessage("pong: $message") }
}
```

```kotlin
// src/webMain/kotlin/Page.kt
val worker = Worker(WorkerScripts.Sqlite)

worker.onMessage { answer -> println(answer) }
worker.postMessage("ping")
```

## Table of contents

- [Why Koworker](#why-koworker)
- [What it offers](#what-it-offers)
- [Requirements](#requirements)
- [Getting started](#getting-started)
- [Usage](#usage)
- [Project state](#project-state)
- [Modules](#modules)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [License](#license)

## Why Koworker

A Web Worker is a script that a page runs on another thread. Written in Kotlin, it is a program
of its own, with its own `main`. The Kotlin Gradle plugin builds one program per target of a
module, so each worker asks for a module of its own, and for tasks that copy its script next to
the page: one set for the development server, one for the distribution, one for the tests. A
library that comes with a worker asks the same of its users.

Koworker was born from [Ksqlite](https://github.com/manriif/ksqlite). In a browser, SQLite runs
in a Web Worker, so an application that uses it there starts by writing one. With Koworker, a
worker is a source set of the application, like its tests, and a library ships its worker to the
applications that use it.

## What it offers

- **A worker is a source set of your module.** Declare it by name in the build script, and write
  its `main` in `src/webSqlite/kotlin`, for the JS and the Wasm target. It needs no module of its
  own, and no task that copies its script.
- **Kotlin on both sides.** The page starts a worker with a value that Koworker generates, and
  the two exchange texts and bytes, without a line of JavaScript. A message sent while the
  worker starts is not lost.
- **Served wherever the application runs.** The development server, the tests and the
  distribution each get the worker, with nothing to configure.
- **A worker holds only what it declares.** Its own code and its own dependencies, like the
  worker of a JavaScript project. Nothing of the page weighs on it.
- **Libraries ship their workers.** An application that depends on such a library serves its
  worker, and writes none.

### Supported platforms

The `js` and `wasmJs` targets of Kotlin Multiplatform, in a browser. A `wasmWasi` target gets no
worker.

A worker of Koworker is a dedicated worker: it belongs to the page, or to the worker, that
starts it. Shared workers and service workers are not built.

## Requirements

- Kotlin 2.5.0+
- Gradle 9.9+
- A browser that starts a worker from an ES module, and that waits at the top level of a module:
  Chrome 89, Safari 15, Firefox 114, or later.

## Getting started

Koworker is on Maven Central and on the Gradle Plugin Portal.

```kotlin
// build.gradle.kts of the application
plugins {
    kotlin("multiplatform") version "2.5.0"
    id("io.github.manriif.koworker") version "<version>"
}

kotlin {
    js {
        browser()
        binaries.executable()
    }

    wasmJs {
        browser()
        binaries.executable()
    }
}

koworker {
    // The package of the values that start the workers
    packageName = "com.example.shop"

    workers {
        register("sqlite")
    }
}
```

Then write the worker in `src/webSqlite/kotlin`, and start it from the page. The plugin adds the
`koworker` library to a module that declares workers, and the `koworker-self` library to each
worker, at its own version.

The application runs with the tasks of Kotlin, like `./gradlew jsBrowserDevelopmentRun` and
`./gradlew wasmJsBrowserDevelopmentRun`. The
[test application](koworker-integration-tests/application) is a complete example: a page,
workers of each kind, and their tests.

## Usage

**Read [Things to know](docs/things-to-know.md) first.** It lists the pitfalls of a worker, of
its build and of its tests.

### A worker

```kotlin
// src/webSqlite/kotlin/Worker.kt
import koworker.self.onMessage
import koworker.self.postMessage

fun main() {
    // Runs for each text of the page, the first ones included
    onMessage { message -> postMessage("pong: $message") }
}
```

A worker named `sqlite` is the `main` function of the source set `webSqlite`. The functions come
from the `koworker-self` library. `workerName` gives the name of the worker, and `close()` ends
it.

### The page

```kotlin
// src/webMain/kotlin/Page.kt
package com.example.shop

import koworker.Worker

// Starts the worker on its own thread
val worker = Worker(WorkerScripts.Sqlite)

// Runs for each text that the worker posts
worker.onMessage { answer -> println(answer) }

// Waits for the worker to start, then reaches its onMessage
worker.postMessage("ping")
```

`WorkerScripts.Sqlite` is the value that Koworker generates for the worker `sqlite`, and
`Worker` comes from the `koworker` library. `onError` tells when the worker fails, and
`terminate()` ends it. A second parameter names the worker, for the tools of a browser and for
the worker itself: `Worker(WorkerScripts.Sqlite, name = "sqlite-1")`.

### Texts and bytes

```kotlin
// The page sends a query, and reads the rows that the worker answers
worker.onBytes { rows -> show(rows) }
worker.postMessage(query.encodeToByteArray())
```

```kotlin
// The worker
onBytes { query -> postMessage(rowsOf(query)) }
```

A message is a `String` or a `ByteArray`, on both sides. `onMessage` receives the texts and
`onBytes` the bytes, so a side can listen to both.

### The workers as values

```kotlin
// build.gradle.kts
koworker {
    packageName = "com.example.shop"

    workers {
        register("sqlite")
    }
}
```

```kotlin
// The name of the worker, and the address of its script from the folder of the page
val name = WorkerScripts.Sqlite.name          // sqlite
val address = WorkerScripts.Sqlite.address    // com.example.shop/sqlite/sqlite.mjs
```

In the package that `packageName` names, Koworker generates the object `WorkerScripts` in
`webMain`, with one `WorkerScript` per worker of `workers`, and `TestWorkerScripts` in `webTest`
for `testWorkers`. Both are internal. A library gives the script of its worker to its users with
a value or a function of its own. The package is also the folder that serves the workers, unless
`directory` names another one. Two modules cannot name the same package.

### A worker that starts another one

```kotlin
// src/webSqlite/kotlin/Worker.kt
fun main() {
    // The worker "index" of the same build, started from the thread of this worker
    val index = Worker(WorkerScripts.Index)
}
```

A worker starts another one like a page does. Koworker generates `WorkerScripts` for each
worker too, and `TestWorkerScripts` for a worker of the tests. A worker that calls
`associateWithMain()` reads the object of `main`.

### Bindings of your own

```kotlin
// For code that starts the worker itself: an ES module, so with { type: 'module' }
val address = WorkerScripts.Sqlite.address

// For code that takes a started worker: the JavaScript Worker
val jsWorker = Worker(WorkerScripts.Sqlite).jsWorker
```

Nothing forces the two libraries on a project. Koworker only adds listeners to a worker and
sets none of its properties, so other code listens next to it.
[kotlinx-browser](https://github.com/Kotlin/kotlinx-browser) and
[kotlin-wrappers](https://github.com/JetBrains/kotlin-wrappers) declare the whole API of a
worker in Kotlin, and the worker transport of
[Remex](https://github.com/manriif/remex/blob/main/docs/transports/worker.md) turns the messages
into function calls.

### Its source sets

```kotlin
// src/webSqlite/kotlin/Engine.kt, for both targets
internal expect val Engine: String

// src/jsSqlite/kotlin/Engine.js.kt, for the JS worker
internal actual val Engine: String = "JavaScript"

// src/wasmJsSqlite/kotlin/Engine.wasmJs.kt, for the Wasm worker
internal actual val Engine: String = "WebAssembly"
```

A worker has the source sets of `main`, under its own name. `webSqlite` holds the code of both
targets, like `webMain`. `jsSqlite` and `wasmJsSqlite` hold the code of one target each, like
`jsMain` and `wasmJsMain`. So `expect` and `actual` work between them as they do there.

### Its dependencies

```kotlin
// build.gradle.kts
koworker {
    workers {
        register("sqlite") {
            dependencies {
                // Only this worker gets the library
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:<version>")
            }
        }
    }
}
```

The block takes what the `dependencies` block of a Kotlin source set takes. A worker has these
dependencies and the Kotlin standard library. It has nothing of its module: neither its code
nor its dependencies. What a worker shares with the page, or with another worker, goes in a
module that both depend on.

### The code of its module

```kotlin
// build.gradle.kts
koworker {
    workers {
        register("sqlite") {
            // The worker calls the functions of commonMain and webMain
            associateWithMain()
        }
    }
}
```

`associateWithMain()` gives a worker what a test has: the code of `main`, with its internal
declarations and its dependencies. `main` is the compilation that builds the code of the module
for a target, from `commonMain`, `webMain` and `jsMain` on JS. All that the module depends on
then weighs on the worker, as [Things to know](docs/things-to-know.md#the-build) tells.

### Its compiler options

```kotlin
// build.gradle.kts
koworker {
    workers {
        register("sqlite") {
            compilerOptions {
                // The code of this worker calls the API without an annotation, on both targets
                optIn.add("kotlin.js.ExperimentalWasmJsInterop")
            }

            jsCompilerOptions {
                // The JS worker computes on Long with the BigInt of JavaScript
                freeCompilerArgs.add("-Xes-long-as-bigint")
            }
        }
    }
}
```

Each block is the `compilerOptions` block of a Kotlin target, for this worker alone: the page
and the other workers keep their options. `compilerOptions` is for the worker on both targets.
`jsCompilerOptions` and `wasmJsCompilerOptions` are for one target, which an option that one
compiler alone knows needs.

### Its files

```kotlin
// src/webSqlite/kotlin/Worker.kt
// Reads src/webSqlite/resources/words.txt, which sits next to the script
private fun fetchWords(receive: (String) -> Unit): Unit =
    js("fetch('words.txt').then((response) => response.text()).then((text) => receive(text))")
```

A worker fetches from the folder of its script, and the resources of its source set are in it.
`sourceSet` gives that source set to a build script or to another plugin, which adds what a task
writes: files with `sourceSet.resources.srcDir(task)`, and Kotlin code with
`sourceSet.kotlin.srcDir(task)`.

### In the tests

```kotlin
// src/webTest/kotlin/WorkerTest.kt
// Starts the development worker, at the address that the application gives it
val worker = Worker(WorkerScripts.Sqlite)
```

The tests of the module start its workers with the values of its pages.

### A worker for the tests

```kotlin
// build.gradle.kts
koworker {
    testWorkers {
        // Built from src/webEcho, and served to the tests alone
        register("echo")
    }
}
```

A worker of `testWorkers` is in no application, and a published library leaves it out. The
tests start it with `TestWorkerScripts.Echo`.

### A library that ships a worker

```kotlin
// build.gradle.kts of the library
koworker {
    packageName = "com.acme.database"

    // The folder of the workers of the library, in the applications that serve them
    directory = "acme"

    workers {
        // Served at acme/sqlite/sqlite.mjs by the applications that depend on the library
        register("sqlite")
    }
}
```

```kotlin
// src/webMain/kotlin of the library: the worker, for the code of its users
public val SqliteWorker: WorkerScript = WorkerScripts.Sqlite
```

```kotlin
// build.gradle.kts of the application
plugins {
    kotlin("multiplatform")
    id("io.github.manriif.koworker")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // Brings the worker of the library with its code
            implementation("com.example:library:<version>")
        }
    }
}
```

The `workers` of a module go where the module goes. An application that applies Koworker serves
the workers of every module that it runs with, whether a module of its build or a library from a
repository. A published library carries its workers built for production. The folder of a module
keeps its workers apart from those of the application and of the other libraries: its package,
or its `directory` when it names a shorter one.

## Project state

Koworker is experimental. Its conventions may change before version 1.0.

The tests run with `./gradlew build`. They start the workers of a library and of an application
in Chromium, Firefox and WebKit, on JS and on Wasm, from their tests and from the production
distribution of the application. [Testing](docs/testing.md) tells what runs where, and what is
checked by hand.

## Modules

| Module | What it holds |
|---|---|
| [`koworker`](koworker/README.md) | The library that starts a worker and exchanges messages with it |
| [`koworker-self`](koworker-self/README.md) | The library of a worker: its messages, its name and its end |
| [`koworker-gradle-plugin`](koworker-gradle-plugin/README.md) | The Gradle plugin |

## Documentation

- [API reference][koworker_docs], generated by Dokka
- [Things to know](docs/things-to-know.md): the pitfalls of a worker, of its build and of its
  tests
- [Design](docs/design.md): how Koworker is built, and why
- [Testing](docs/testing.md): how Koworker is verified

## Contributing

Bug reports and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) tells how to build
the project, run its tests and release it.

## License

Koworker is licensed under the [MIT License](LICENSE).
