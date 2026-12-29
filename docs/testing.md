# Testing

How Koworker is verified. [CONTRIBUTING.md](../CONTRIBUTING.md#building) tells how to run the
tests.

## Table of contents

- [What a build runs](#what-a-build-runs)
- [The integration tests](#the-integration-tests)
- [Checks by hand](#checks-by-hand)

## What a build runs

`./gradlew build` compiles the plugin, checks its public API against its record, and runs the
integration tests in real browsers:

| Target | Task | Browsers |
|---|---|---|
| JS | `jsBrowserTest` | Chromium, Firefox, and WebKit on macOS |
| Wasm | `wasmJsBrowserTest` | Chromium, Firefox, and WebKit on macOS |

The plugin has no unit test. What it does only shows in a build that applies it, so its tests
are two modules that apply it.

## The integration tests

The modules of `koworker-integration-tests` are built with
[Konventions](https://github.com/manriif/konventions), with webpack on both targets and the
browser runners of Kotlin. A worker answers a message with a text, so one answer proves that it
runs. A test posts as soon as it has started a worker, so an answer also proves that the script
of the worker kept that message.

`library` is a library that ships a worker, under the `directory` `library`.

| Worker | Kind | What its answer proves |
|---|---|---|
| `echo` | `workers` | It calls an internal function of `main`, which `associateWithMain()` gives it. It reads a file that a task writes, under a name that the code of another task gives, so what a build adds through `sourceSet` reaches the worker. It calls a function that requires an opt-in, so the options of `compilerOptions` reach the compilation of both targets |
| `probe` | `testWorkers` | A worker for the tests alone runs, and it stands alone |

`application` is an application that depends on `library`.

| Worker | Kind | What its answer proves |
|---|---|---|
| `upper` | `workers` | It calls an internal function of `main`, and the library that `main` depends on. It reads a resource of its source set, in a module with several workers |
| `delayed` | `workers` | It stands alone, with coroutines as its own dependency, and answers from a coroutine |
| `probe` | `testWorkers` | Two modules can name a test worker alike, since none is shipped. This one stands alone |
| `mixed` | `testWorkers` | It answers a text with its name, and bytes with the same bytes in the other order. So both kinds of messages cross, and the name of a worker reaches it |
| `outer` | `testWorkers` | It starts `probe` with the value that Koworker generates for a worker, and passes its answer on. So a worker starts another one, whose address is from the folder of the page |
| `platform` | `testWorkers` | It answers with a value that `webPlatform` expects and that `jsPlatform` and `wasmJsPlatform` each declare. So the source sets of a worker take `expect` and `actual` |
| `bigint` | `testWorkers` | It answers `bigint`, the type that JavaScript sees for its `Long` values. On JS, that takes the option that `jsCompilerOptions` sets, and that acts at link time. On Wasm, the answer does not depend on the options |

| Test of `application` | What it checks |
|---|---|
| `workerAnswers`, `workerWithADependencyAnswers`, `testWorkerAnswers` | The tests start the development workers of the module with the generated values |
| `workerIsCompiledWithItsOptions` | The options of a worker reach the link of its JS program. Without the option, the test fails in the three browsers |
| `workerHasTheNameOfItsScript`, `workerHasTheNameOfItsStart` | A worker reads the name of its script, or the name that the code that starts it gives |
| `workerHasTheCodeOfItsTarget` | A worker runs the code that its own target declares |
| `bytesCrossBothWays` | Bytes reach a worker and come back |
| `workerStartsAnotherWorker` | A worker starts another one with its value |
| `missingScriptFails` | `onError` runs for a script that does not load |
| `otherListenersGetTheMessages` | A listener that other code adds to the JavaScript worker gets the messages, next to `onMessage` |
| `workerFolderHoldsTheFileOfAPlugin` | The folder of a worker holds a file that the build script adds to the sync task of Kotlin, written by a task that this sync task alone waits for. Without the dependency on that task, the build fails |
| `scriptsHoldTheAddresses` | The values of a worker, of a test worker and of the worker of the library hold the names and the addresses that the application serves |
| `workerOfTheLibraryAnswers` | The tests get the worker of a module that they depend on, under the directory of that module |
| `distributionStartsItsWorkers` | The production distribution, loaded in a frame, starts its three production workers, the one of the library included, and shows their answers |
| `distributionLeavesTheTestWorkerOut` | The distribution holds a shipped worker and not the test worker |

The tests of `library` start `echo` and `probe` with their values, in a module without an
application, and check that their addresses start with the directory.

The distribution tests load the application the way a browser gets it from a web server. The
build script of `application` adds the distribution to the resources of the tests, which the
test runner serves. This covers the production link, the script, the folders of the mode, the
variants of the library and the hook on the distribution task. A hook that misses its task makes
`distributionStartsItsWorkers` fail, which is how a new version of Kotlin that renames that task
shows.

## Checks by hand

These are not part of a build. Each one needs a task that does not end, or a project set up in
another way than the integration tests. They are made with Kotlin 2.5.0 and Gradle 9.9.4, in
plain Kotlin Multiplatform modules that take Koworker by its coordinates. Their tests run with
Karma in headless Chrome, then with the browser runners of Kotlin in Chromium, Firefox and
WebKit. Playwright opens their pages in the same three browsers. A new version of Kotlin calls
for them again.

| Check | What it proves | What it cannot |
|---|---|---|
| The development server of each target, with webpack | The server serves the shipped workers and their resources and not the test worker, and the page shows the answers of a worker of the module and of the worker of a library | |
| A continuous build with that server | After a change in the code of a worker, the page shows the new answer | Chrome only. Kotlin 2.5.0 starts one webpack server per continuous build, so each target ran in a build of its own |
| The development distribution of each target | It holds the development workers | Its page is not loaded. Kotlin 2.5.0 cannot bundle both modes of a compilation in one build, so the tests only load the production one |
| The production distribution of each target, from a web server | The page shows the same answers | |
| A Wasm target built without a bundler | Its distribution and its development server serve the worker, and the page shows the answer | The JS target has no such build |
| Karma on both targets, in a module without `karma.config.d` | The tests get the answer of the worker at the address of an application | Chrome only |
| The browser runners of Kotlin | The same, on both targets | |
| A library published to a folder, in both publication formats of Kotlin, and an application that depends on it by coordinates | The root publication carries the production workers of each target, the tests of the application start them, and its distributions hold them | No signing and no remote repository are involved |
| A library and an application with a worker at the same address, and two libraries with one | The build fails, and names the address in the first case | |
| A library and an application that name the same package, and two libraries that do | The build fails before it links the program, and names the package and the modules. A published library is named by its coordinates | |
| A worker named like a Kotlin module that it loads | The JS build fails on the two files of one name, and the Wasm build passes | |
| Names that a worker cannot have | A name with another character, a capital first letter or a first digit, `main`, `test`, and a name that a worker and a test worker share: each fails the configuration and names the worker | |
| A module with a worker and no `packageName` | The task that generates the values fails and tells which line to add. An application that depends on such a library fails on that task too | |
| A `directory` that changes | The folders of Koworker, the distribution with webpack, the development servers and the bundles of the tests serve the new address alone | Without a bundler, the distribution of Kotlin keeps the former files |
| An empty `directory` | The tests pass on both targets, and the distributions hold the worker at the root | |
| A worker in a module that depends on Compose Multiplatform 1.13.0 and applies its plugins | Alone, it compiles once it declares the Compose runtime. With `associateWithMain()`, its folder holds the files of Skia. Both answer on the two targets | The integration tests have no Compose |
| A module that applies the Gradle plugin of Remex | Its build and its browser tests pass | The module is one of Ksqlite |
| An opt-in set on the `sourceSet` of a worker alone, then in its `compilerOptions` | The compiler still asks for the opt-in after the first, on both targets, and not after the second | |
| The language settings of the source sets of the integration tests, printed once the build is configured, then a Gradle sync of the IDE | The shared source set of a worker holds the opt-in of its `compilerOptions`, and no other source set does. After the sync, the editor asks for no opt-in in the workers that take it that way | IntelliJ IDEA 2026.3 only |
| `-Xes-long-as-bigint` set through the tasks of Kotlin, for a JS worker | On its compile task alone, the worker is unchanged. On its link tasks, it is compiled with BigInt and the page is not. On the target, both are | |
| The same option in `compilerOptions`, the block of both targets | The Wasm compiler warns that it does not support the flag | |
| The tests and the distribution in one build | Each gets the workers of its own mode, from the module and from a library of the build | |
| A target without code for a worker | It gets no script, no folder, and nothing in its distribution | |
| A project with the default hierarchy turned off, on the command line or in the `gradle.properties` of the module | It keeps its source sets, and gets those of its workers | |
| The source maps of a JS worker of the module | In the folder of the development server, they point at the Kotlin sources of the worker | No debugger was attached. The maps of the worker of a library point at no file of the application |
| A dry run of `prepareKotlinIdeaImport`, the task of a Gradle sync of the IDE, then that sync | The dry run lists the tasks that generate the values, and the sync generates them | IntelliJ IDEA 2026.3 only |
| Isolated Projects turned on, in modules that declare workers and no web target | The plugin configures them without a problem | With a JS or a Wasm target, the Kotlin Gradle plugin 2.5.0 fails first: its `NpmResolverPlugin` reads the root project |
