# Design

How Koworker is built, and why. The [README](../README.md) tells how to use it, and
[Things to know](things-to-know.md) what can surprise.

Koworker is a set of conventions on top of the Kotlin Gradle plugin. Each part below tells what
the Kotlin Gradle plugin does, what Koworker adds, and the constraint behind it. The names are
those of Kotlin 2.5.0.

## Table of contents

- [Overview](#overview)
- [The compilation](#the-compilation)
- [The source sets](#the-source-sets)
- [The executables](#the-executables)
- [The compiler options](#the-compiler-options)
- [The script](#the-script)
- [The folders](#the-folders)
- [The values](#the-values)
- [The libraries](#the-libraries)
- [Sharing workers](#sharing-workers)
- [Serving the application](#serving-the-application)
- [Serving the tests](#serving-the-tests)

## Overview

| Part | What Koworker does | Why |
|---|---|---|
| Compilation | Adds one compilation per worker to each JS and Wasm target, which stands alone unless the worker asks for `main` | A worker is a program of its own, and a module builds one program per compilation |
| Source sets | Links the source sets of a worker to a shared one, and applies the default hierarchy | The default hierarchy covers `main` and `test` only |
| Executables | Declares the two executables of the compilation, as ES modules on JS | A browser loads a program of several files only as ES modules |
| Compiler options | Applies the options of a worker to its compile task and to its link tasks | A link task takes its options from the target, not from the compilation |
| Script | Writes a script named after the worker, which imports the program, keeps the first messages and records the folder of the page | The file of a program is named after its module, and a program listens after it has loaded |
| Folders | Gathers the files of each mode in a folder of the worker alone, at the address that serves them | Both modes of an executable are synced into one folder |
| Values | Generates an object that holds each worker as a value, in a package that the module names | The build script makes the address, and the code would write it again |
| Libraries | Adds a library that starts a worker to the module, and one for the worker itself to each worker | Only Koworker knows how its workers start, and a page must not get the functions of a worker |
| Sharing | Offers the workers of a module as variants, and takes those of the modules on the classpath | A dependency on a Kotlin library brings its code, not its files |
| Serving | Adds the folders of a mode to what the application of that mode serves, and the development ones to what runs the tests | Only `main` gets a development server and a distribution, and a test runner serves its bundle alone |

Each part works on the project that applies the plugin. Koworker reads no other project, and
takes the workers of the other modules through the dependencies of Gradle. So it is ready for
the Isolated Projects of Gradle, which the Kotlin Gradle plugin 2.5.0 does not support for a JS
or a Wasm target. [Testing](testing.md#checks-by-hand) tells what was run.

## The compilation

A worker is a compilation of its target, like `main` and `test`. `KotlinJsIrTarget` takes any
number of them, and each one compiles and links on its own. For a worker named `sqlite`,
Koworker creates the compilation `sqlite` on every `KotlinJsIrTarget` whose `wasmTargetType` is
not `WASI`. The name must be free, so it cannot be `main` or `test`.

The compilation stands alone. The Kotlin Gradle plugin associates `test` with `main`, with
`associateWith`: the tests compile against the output of `main`, with its dependencies, and
reach its internal declarations. A worker is not associated, since everything that `main`
depends on would then be linked into it. A production Wasm worker that answers a message weighs
14 KB. Associated with a `main` that depends on Compose Multiplatform, the same worker weighs
281 KB, and 8.4 MB of files of Skia come into its folder. So a worker holds its own code and
the dependencies of its `dependencies` block, like the worker of a JavaScript project. The cost
is a module for what a page and its worker share, like the messages that they exchange.

These sizes are those of the worker without its source maps, built with Kotlin 2.5.0 and
Compose Multiplatform 1.13.0, whose runtime, foundation and ui are dependencies of `commonMain`.
The worker calls none of them.

`associateWithMain()` associates the compilations of a worker with the `main` of their targets.
It is for a worker that runs the code of its module, like the one that the tests of a library
start.

A compilation that stands alone gets no standard library. The Kotlin Gradle plugin adds it to a
source set that a compilation takes directly and that depends on no other one, like
`commonMain`. The default source set of a worker depends on the shared one, which no
compilation takes directly. The `koworker-self` library, which Koworker declares on the shared
source set of each worker, brings it.

A worker of `testWorkers` is built the same way. Only what serves it differs.

A module of its own, the usual way to build a worker, needs none of this. It costs a module per
worker, a dependency on the code that both sides share, and the tasks that bring its output to
the application.

## The source sets

`jsSqlite` and `wasmJsSqlite` are the default source sets of the two compilations. Koworker
makes both depend on `webSqlite`, named like `webMain` and `webTest`. That source set is the
`sourceSet` of a `WebWorker`, and its `dependencies` block is the one of that source set.

A source set belongs to one worker. Each compilation is a tree of source sets of its own, and
the Kotlin Gradle plugin warns about a source set that two trees depend on.

The default hierarchy of Kotlin does not do it. Its template is limited to the `main` and `test`
trees, so `webMain` and `webTest` exist and `webSqlite` does not.

A link made by hand has a side effect. When a source set has one, and no template is applied by
name, the Kotlin Gradle plugin gives up its default hierarchy for the whole project: `webMain`,
`nativeMain` and the others disappear, with a warning. So Koworker calls
`applyDefaultHierarchyTemplate()` when the first worker is declared, which gives the project
what it would have had. The call does nothing more when the project also makes it.

The cost falls on a project with a hierarchy of its own: it gets the default one too. Koworker
cannot tell such a project from another, since the Kotlin Gradle plugin keeps the applied
templates internal. A project that sets `kotlin.mpp.applyDefaultHierarchyTemplate=false` asked
for no template, so Koworker applies none there. It reads the property where the Kotlin Gradle
plugin 2.5.0 does: in the extra properties of the project, which hold the `gradle.properties` of
the module, then in the Gradle properties. A module that declares no worker is left alone.

## The executables

`binaries.executable(compilation)` gives a worker a development and a production executable.
The Kotlin Gradle plugin links them like those of `main`: the production one drops unused code,
and Binaryen optimizes it on Wasm.

It does not bundle them. Its webpack tasks, its development server and its distribution exist
for `main` alone. So a worker is served as it is linked: one file per Kotlin module on JS, one
module on Wasm.

A browser loads such a program only when its files are ES modules, which import each other by
their address. The other module kinds of Kotlin/JS need a bundler. Kotlin/Wasm always links ES
modules. On JS, Koworker sets `moduleKind` to `MODULE_ES` on the compilation and on its two link
tasks, which is what `useEsModules()` does for a whole target. The application keeps the module
kind of its target.

The cost is the one of a program without a bundler: a request per file, and no import of an npm
package by its name.

## The compiler options

The `compilerOptions` block of a `WebWorker` sets the options of the Kotlin compiler for one
worker, on both targets. `jsCompilerOptions` and `wasmJsCompilerOptions` do it for one target.
The Kotlin Gradle plugin has a block for a module and one for a target, which the page and every
worker of the target share. For a single program, it leaves the tasks: the one that compiles it,
and the ones that link its executables.

A link task takes its options from the target, not from the compilation. So an option that acts
when the program is linked does nothing on the compile task alone. With `-Xes-long-as-bigint`
there, a JS worker still computes on `Long` with the objects of Kotlin. Koworker applies the
block to the compile task of the worker and to the link tasks of its two executables.

The IDE does not read these tasks for the source set that both targets share, like `webSqlite`.
It reads the language settings of that source set, which Kotlin applies to no compilation. So
`compilerOptions` also copies there what its block sets for the language: the opt-ins, the
language and API versions, and the progressive mode. The settings take values, not a block, so
the block runs once more, on options that no task uses. They have no entry for a free compiler
argument, so none is copied.

The JS and the Wasm compiler take the same kind of options, but not the same flags: the Wasm
compiler warns about `-Xes-long-as-bigint`, a flag of the JS one. Hence a block per target, named
after its kind. A block that took the target itself would be given `kotlin.js()`, a call that
creates the target when the module has none of that name. A kind is enough to name a target,
since Kotlin does not support two targets of one kind in a module.

## The script

A page starts a worker from the address of a script. The Kotlin Gradle plugin names the file of
a program after its module, like `shop-app-sqlite.mjs`, which changes with the name of the
project.

So Koworker writes a script named after the worker, like `sqlite.mjs`, which imports the
program. `WorkerScriptTask` writes it once per worker and target, since the program has the same
name in both modes. It is skipped when the source sets of the worker hold no code, and the
target then does not get that worker.

The script keeps the first messages of the worker. A browser gives a message to the listeners
that exist when it arrives, and a program sets its own once it has loaded. A Wasm program loads
after the script has started. In Chrome, a Wasm worker never gets a message that the page posts
right after it started the worker, and a JS worker gets it. So the script first adds a listener
that stops each message before any other listener, and keeps it. Once the import of the program
has ended, and the `main` of the worker with it, the script removes that listener and dispatches
the kept messages again: in their order, before any newer one, with their data and their ports.
Every listener gets them, those of Koworker and those of other code. A listener that a worker
sets later than its `main` misses them, as it would miss any message.

The import is dynamic and awaited at the top level, since a static import runs before the script
that holds it. A program that fails to load still fails the script, so the worker reports its
error.

The script also records the folder of the page, in `self.koworkerPage`. It derives it from its
own address and from the number of folders in the address of the worker. A browser resolves the
address of a worker from the script that starts it. From `outer/outer.mjs`, the address
`inner/inner.mjs` is looked up at `outer/inner/inner.mjs`, so a worker that starts another one
with the address of a page fails. `Worker` resolves the address from the recorded folder.

The script has the name of its worker, and not one name for all, like `worker.mjs`. Chrome
presents a worker under the address of its script, unless the page gives it a name. With one
name for all, a view that shows the file alone shows every worker alike.

Naming the program after the worker instead does not work. The link tasks take a module name,
but the development link of Kotlin/JS keeps the name that the compilation recorded, and the
production one takes the new name: the two modes end up with different files.

The cost is a name that a JS worker shares with the files of its program, which are named
after their Kotlin modules. The task that gathers the folder fails on two files of one name, so
a worker named like one of these modules does not build.

## The folders

Each mode of a worker gets a folder of its own, like
`build/koworker/js/development/workers/sqlite`, filled by a task named like
`jsSqliteDevelopmentWorker`. In it, the program, the resources of the worker and the script sit
at the address that serves them: `com.example.shop/sqlite/sqlite.mjs` for a module whose package
is `com.example.shop`, or `ksqlite/sqlite/sqlite.mjs` when the extension has the `directory`
`ksqlite`.

The module that declares a worker fixes its address. An application cannot move the worker of a
library, since the page code of that library starts it there. So a module keeps its workers
apart from the others by itself: its folder is its `packageName` by default, which no other
module has. A `directory` gives a shorter folder, and its author answers for its uniqueness.

What serves the workers takes the folder of each one whole. With one folder for all the workers
of a module, the files of a worker that the build script dropped would stay served. The task
also declares the whole folder as its output, so Gradle empties it before the task runs from
scratch, as it does when the `directory` changes.

The task copies what the sync task of the executable copies, read from its `from` property: the
output of the link task, or of Binaryen for a production Wasm worker, and the processed
resources of the compilation. It does not copy the folder that this sync task fills. The Kotlin
Gradle plugin syncs both modes of a compilation into one folder, so that folder holds the mode
that was built last.

The task also depends on the tasks that this sync task depends on, read from its `dependsOn`
property. A plugin can add a folder to what the sync task copies, and make the sync task alone
wait for the task that fills it. Gradle then knows of no task to run for another reader of that
folder. The Compose plugin of Compose Multiplatform 1.13.0 brings the files of Skia to a Wasm
executable that way.

The task is a `DefaultIncrementalSyncTask`, the class of the Kotlin Gradle plugin for these
copies. It rewrites the paths of the source maps for the new place, so that they still point at
the Kotlin sources of the worker.

## The values

The address of a worker is made of what the build script declares: the `directory` and the name.
Code that starts the worker writes it again, and a worker that is renamed only fails when a page
asks for its former address.

With a `packageName`, Koworker generates each worker as a `WorkerScript`: its name and its
address. The task `generateWorkerScripts` writes the object `WorkerScripts`, for `workers`, into
the source set named `webMain`, which the JS and Wasm targets share in the default hierarchy.
`generateTestWorkerScripts` writes `TestWorkerScripts`, for `testWorkers`, into `webTest`. Each
file is under `build/generated/koworker`, in a folder of its source set, then in the folders of
its package.

A worker gets the objects too, since it can start another worker and does not see `webMain`.
Tasks named like `generateSqliteWorkerScripts` write them into the shared source set of each
worker, when that source set holds code: alone, an object would give a program to a target that
the worker has no code for. A worker of `testWorkers` gets both objects. A worker that calls
`associateWithMain()` sees the `WorkerScripts` of `main`, so its own is left out: two objects of
one name would not compile.

Only generated code creates a `WorkerScript`. Its constructor requires the opt-in
`InternalKoworkerApi`, which the generated objects carry. So `Worker` starts a worker that the
build serves, and no address that a hand wrote.

The files go to `generatedKotlin`, the generated sources of a Kotlin source set, and not to its
`kotlin` sources. A plugin can read the folders of `kotlin` without the tasks that write them,
and Gradle fails a build where a task reads what another one writes without depending on it.

Each choice answers a way for two declarations to clash:

| Choice | Why |
|---|---|
| One object for all the workers, and not one top-level value per worker | A package gets two names from Koworker, whatever the number of its workers |
| `TestWorkerScripts`, a name of its own | The tests see the object of `main` too. Two names leave no doubt on which one a test reads |
| `internal` | An application that uses two libraries sees the object of neither |
| A package that the module names | Koworker cannot know the packages of a module, and a name of its own choice could be taken |

A value is the name of its worker with a capital first letter: `sqlite` gives `Sqlite`. A worker
is named with letters and digits, from a lowercase letter, so two workers never give one value.
The name is also a compilation, a source set, a folder and a file.

A module that declares a worker names its package. Without one, the task fails and tells which
line to add: the value is what starts the worker.

Two modules of a program cannot name the same package. Kotlin 2.5.0 links a JS or a Wasm program
by the qualified names of its declarations, internal ones included. With two `WorkerScripts` in
one package, the values of one module fail when the code reads them, and a production link can
fail in the compiler. So each variant of workers carries the package of its module, in the
attribute `io.github.manriif.koworker.package`. The task that unpacks the workers of the
dependencies reads it, and fails when two modules name one package. The module itself counts
when it declares `workers`. A published library carries the attribute in its Gradle metadata.
The link tasks of the compilation run after that task, so its message comes before a failure of
the compiler.

The tasks also run at a Gradle sync of the IDE. They are added to `prepareKotlinIdeaImport`, the
task of the Kotlin Gradle plugin that the IDE calls, found by its name. So the editor knows the
objects before a first build.

## The libraries

Koworker comes with two libraries, which the plugin declares at its own version. `koworker`
starts a worker and exchanges messages with it: `Worker` and `WorkerScript`. The plugin adds it
where the generated values are. A module that declares `workers` gets it in `webMain`, with
`api`, since a library gives the script of its worker to its users. A module that declares
`testWorkers` gets it in `webTest`. A module without a worker of its own gets it from the
libraries whose workers it serves, so a library with workers for its tests alone publishes no
dependency on it. `koworker-self` holds what a worker does from inside, like `onMessage`. The
plugin adds it to the shared source set of each worker.

They are two, and not one. With a single library, a page would see the functions of a worker:
`postMessage("ping")`, written in a page without the worker in front, would compile and post to
the window. A library that the page does not get makes it an error of the compiler.
`koworker-self` depends on `koworker`, so a worker starts another one without a dependency more.

`Worker` starts the script as a module, under a name that the tools of a browser show and that
the worker reads. The name is the one of the worker by default, and the code that starts a pool
gives each worker its own.

A message is a `String` or a `ByteArray`. A JavaScript type in a signature would make every
caller opt in to `ExperimentalWasmJsInterop`, which Kotlin 2.5.0 asks of the code of a source
set that JS and Wasm share. Bytes are copied into an `ArrayBuffer` that changes hands, so the
other thread gets it without a second copy. On Wasm, JavaScript cannot read the memory of a
Kotlin array, and each byte crosses on its own.

The libraries only add listeners, and set no property of a worker, like `onmessage`. They read
the texts and the `ArrayBuffer`s, and leave every other message alone. So code with bindings of
its own shares a worker with them: `Worker` gives its JavaScript worker as `jsWorker`, and a
`WorkerScript` its `address`.

Both sides are built on `Endpoint`, one end of the messages of a worker. It is public for
`koworker-self` and requires the opt-in `InternalKoworkerApi`, like the constructor of
`WorkerScript`.

The modules of this repository get the two libraries from the build itself. The settings script
replaces the coordinates that the plugin declares with the two modules.

## Sharing workers

A dependency on a Kotlin library brings a klib. The files of a worker must come another way, so
Koworker uses the variants of Gradle.

A module that declares `workers` offers them as two consumable configurations per target, one
per mode, like `jsProductionWorkersElements`. Each one holds a zip of the folders of that mode.
Its attributes are those of the runtime variant of the target, with the category `web-worker`,
the mode and the package of [the values](#the-values). The production configuration is added to
`kotlin.publishing.adhocSoftwareComponent`, so a published library carries its production
workers in its root publication, in both publication formats of Kotlin.

An application reads the runtime classpath of a compilation through an artifact view with
`withVariantReselection()`. For each module of the classpath, Gradle then picks the variant of
that module that matches the attributes of the view, in place of its library variant. The view
repeats the attributes of the classpath, which tell the target, and asks for the category
`web-worker` and for a mode. It is lenient, so a module without workers gives nothing. A task
named like `jsProductionDependenciesWorkers` unpacks the zips next to the folders of the module.

Two rules on the mode attribute cover a published library, which only carries production
workers. A production variant is compatible with a request for the development one. When a
module of the build offers both, the mode asked for wins.

The cost is a zip and an unpack for a module of the same build, where a folder would do. A
variant that is published must be a file, and one mechanism for both keeps the code small.

The unpack task fails on a file that two zips hold, and on the script of a worker of the
module. Two workers at one address would otherwise mix their files without a word.

## Serving the application

| Where | How the folders get there |
|---|---|
| Development server with webpack | Added to the `from` of the sync task of the development executable of `main`. The server serves the folder that this task fills. |
| Development server without a bundler | The same. That server serves nothing else. |
| Distribution with webpack | Added to the `Sync` task of the distribution, found by its name, like `jsBrowserDistribution`. That task copies the resources of `main` and the output of webpack, not what the executable syncs. |
| Distribution without a bundler | Through the sync task again. That distribution is a copy of what it fills. |

An executable of `main` gets the folders of its own mode: the `workers` of the module and those
of the modules on its runtime classpath. So a production distribution holds production workers.
The distribution task has no accessor in the Kotlin Gradle plugin. Koworker builds its name as
that plugin does, which ties it to the version of Kotlin.

## Serving the tests

The tests get the development folders: the `workers` of the module, its `testWorkers`, and the
workers of the modules on the runtime classpath of the tests. They are added to the sync task
of the test executable, and then brought to what serves the page of the tests, so that a worker
has the address that an application gives it.

| Runner | What it serves | What Koworker does |
|---|---|---|
| Karma | The bundle of the tests | `KarmaConfigTask` writes a folder with the files of `karma.config.d` and one more, which serves the workers from the folder that the test executable syncs and gives them their addresses through proxies. `useConfigDirectory` hands that folder to Karma. |
| The browser runners of Kotlin, on JS | A webpack bundle of the tests | An action after the task `prepareWebpackBundleForKotlinJsTests` copies the folders into the bundle. |
| The browser runners of Kotlin, on Wasm | A copy of what the test executable syncs, under `kotlin/` | An action after the task named like `wasmJsTestBundleAsEsm` copies the folders next to the page. |

Both bundle tasks are internal to the Kotlin Gradle plugin, and its browser runners are
experimental. Koworker finds the tasks by name and writes into their only output folder. The
generated Karma file is named so that Karma reads it last, since a later file could replace the
proxies.

The Wasm bundle task keeps the folders that it did not write. So the action that copies the
folders records them in a file of the temporary folder of the task, and an action before the
task deletes the folders of the last run. A worker that the build dropped then leaves the
bundle.
