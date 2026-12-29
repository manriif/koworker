# Things to know

What can surprise a user of Koworker: the pitfalls of a worker, of its build and of its tests.
The [README](../README.md#usage) tells how to use it, and [Design](design.md) how it is built.

## Table of contents

- [The worker](#the-worker)
- [The build](#the-build)
- [Libraries](#libraries)
- [The tests](#the-tests)

## The worker

- **A listener set after `main` misses the first messages.** The script of a worker keeps the
  messages that arrive while the program loads, and gives them to the listeners that exist when
  `main` returns. A listener that the worker sets later, like after a suspension, gets none of
  them, and a browser drops a message that finds no listener. Set the listeners in `main`.
- **`onMessage` and `onBytes` each hold one function.** A second call replaces the first, on a
  `Worker` and in a worker. Code that needs several listeners shares one function, or adds its
  own to the JavaScript worker.
- **Bytes are copied.** `postMessage` copies a `ByteArray` into the buffer that it sends, and
  `onBytes` gets its bytes copied on Wasm, one by one. For large data that crosses often, measure
  it, and compare with bindings of your own on the JavaScript worker.
- **Koworker reads texts and `ArrayBuffer`s alone.** A message of another kind, posted by other
  code, reaches neither `onMessage` nor `onBytes`.
- **The script is an ES module.** `Worker` starts it as one. Code that starts it with bindings
  of its own, as a classic script, gets an `error` event, since a classic script cannot import.
  Start it with `{ type: 'module' }`.
- **The address is relative to the page.** The script of a worker is looked up from the address
  of the page, not from the script that starts the worker. A page that the server also answers
  at a deeper address, like `/settings/profile`, then looks for its workers under `/settings/`.
  Give such a page a `<base href="/">`.
- **A page sets its functions right after it starts a worker.** A browser gives a message to
  the listeners that exist when it arrives. A page that starts a worker, waits for something
  else, then calls `onMessage`, can miss an answer that came in between. Call `onMessage`,
  `onBytes` and `onError` in the lines that follow the start.
- **`onError` tells that a script did not load, not why.** A browser gives no reason for it. The
  message names the worker and the address of its script. The usual causes are an application
  that does not apply the Koworker plugin, so nothing serves the worker, and a page at a deeper
  address than the one that the workers are served from.
- **In a worker, an address is looked up from the script of that worker.** `Worker` resolves
  the address of a `WorkerScript` from the folder of the page, so a worker starts another one as
  a page does. Code that starts it with bindings of its own has to resolve the `address` itself:
  from `outer/outer.mjs`, the worker `inner/inner.mjs` is at `../inner/inner.mjs`.
- **A worker cannot import an npm package by its name.** A browser resolves such a name through
  a bundler or an import map, and a worker has neither: Koworker serves it as it is linked, and
  an import map only applies to a page. A dependency that imports one fails when the worker
  starts. An import of a file, like `./tool.mjs` in the resources of the worker, works.
- **A JS worker is one file per Kotlin module.** The browser fetches them one after the other
  when the worker starts. The production worker holds less code, in as many files. A Wasm worker
  is a single module, whatever its dependencies.
- **A target without code for a worker does not get it.** When `webSqlite` is empty and the
  worker is written in `wasmJsSqlite` only, the JS application ships no `sqlite` folder. The
  value of the worker exists in `webMain` for both targets all the same.

## The build

- **An address serves one worker in an application.** The address is the folder of the module,
  then the name of the worker as a folder and as a script. The folder is the `packageName` of
  the module, unless its `directory` names another one. The workers of a module, of its tests
  and of the libraries that it uses share one space. The build fails when a library ships a
  worker at an address of the module, and when two libraries ship workers at the same address.
  That takes two modules with the same `directory`, and workers of the same name.
- **Two modules with workers cannot name the same package.** The build of a module that runs
  with both fails, and names the package and the modules. Each one generates its `WorkerScripts`
  there, and Kotlin 2.5.0 links a JS or a Wasm program by the qualified names of its
  declarations, internal ones included. With two objects of one name, the values of one module
  would fail when the code reads them. Give each module a package of its own, like its root
  package.
- **An empty `directory` serves the workers at the root**, like `sqlite/sqlite.mjs`. The worker
  of a library can then have that address too, and the author of an application cannot rename
  the worker of a library. Keep the root for an application whose libraries are known.
- **A worker is named with letters and digits, from a lowercase letter.** The build refuses
  another name, like `image-resizer` or `Sqlite`. The name is a compilation, a source set, a
  folder, a file and a Kotlin name at once. It cannot be `main` or `test` either: Kotlin has
  these two compilations. A worker of `workers` and one of `testWorkers` cannot share a name.
- **A JS worker cannot have the name of a Kotlin module that it loads.** The build fails with
  `Cannot copy file`, on a file that `has already been copied there`. A JS worker is one file
  per Kotlin module, named after the module, and they sit with the script, named after the
  worker. So a worker named `shop` clashes with the module `shop` of its own project. Give the
  worker another name. A Wasm worker has no such file.
- **Two workers cannot share a source set.** When the source sets of two workers depend on a
  common one, Kotlin warns of an `Invalid Source Set Dependency Across Trees`. Each worker is a
  compilation with a tree of source sets of its own. Put the shared code in a module that these
  workers depend on.
- **The values are internal to their module.** An application does not see the `WorkerScripts`
  of a library, so it cannot start the worker of that library with it. A library that lets its
  users start its worker declares a public value of its own, like
  `public val SqliteWorker: WorkerScript = WorkerScripts.Sqlite`, or a function.
- **A module that declares a worker names its package.** Without a `packageName`, the build
  fails and tells which line to add. `Worker` only takes a `WorkerScript`, which Koworker
  generates in that package.
- **An opt-in on `sourceSet` alone does nothing.** After
  `sourceSet.languageSettings.optIn(...)`, the compiler still asks for the opt-in. Kotlin applies
  the settings of a source set that two targets share to no compilation. Opt in with the
  `compilerOptions` block of the worker.
- **An option that one compiler alone knows needs the block of its target.** With
  `compilerOptions { freeCompilerArgs.add("-Xes-long-as-bigint") }`, the Wasm compiler warns
  that the `Flag is not supported by this version of the compiler`, and a build that takes
  warnings as errors fails. That block is for the worker on both targets, and the flag is one
  of the JS compiler. Put the option in `jsCompilerOptions { ... }`, or in
  `wasmJsCompilerOptions { ... }` for one of Wasm.
- **A worker does not see the code of its module.** A call from a worker to a function of
  `commonMain` or `webMain` does not compile, and neither does the use of a library that only
  the module declares. A worker is a program of its own, with its own code, the dependencies of
  its `dependencies` block, the `koworker-self` library and the Kotlin standard library. Put
  what a page and its worker share in a module that both depend on, or call
  `associateWithMain()`.
- **A worker that calls `associateWithMain()` gets all that its module depends on.** A library
  that only the page uses is linked into the worker too. The production link drops most of the
  code that the worker does not call, and the development one drops none. A plugin can also add
  the files of that library to the folder of the worker, as the Compose plugin does with those
  of Skia. [Design](design.md#the-compilation) has the sizes. Keep the call for a worker that
  runs the code of its module, and move the code that a page and a worker share to a module of
  its own. The page and such a worker can both declare a `main` function.
- **The compiler plugins of a module compile its workers too.** In a module that applies the
  Compose compiler plugin, the compilation of a worker fails with `The Compose Compiler
  requires the Compose Runtime to be on the class path`. A compiler plugin is set for a whole
  module, and this one refuses a compilation without its runtime. Add the runtime to the
  `dependencies` of the worker, or declare the worker in a module without the plugin. With
  Compose Multiplatform 1.13.0, the runtime makes a production worker 70 KB heavier on JS, and
  3 KB on Wasm.
- **A JS worker is linked as ES modules, whatever the target uses.** The application keeps the
  module kind of its target, and the folder of a worker holds `.mjs` files.
- **A module with a worker gets the default hierarchy of Kotlin.** A project gets it anyway,
  unless it declares a hierarchy of its own. Such a project gets the default one added to its
  own, which can link two source sets twice. [Design](design.md#the-source-sets) tells why. A
  project that sets `kotlin.mpp.applyDefaultHierarchyTemplate=false` keeps it off, and still gets
  the source sets of its workers. The values and the `koworker` library go to its source sets
  named `webMain` and `webTest`, when it has them.
- **A module without an application serves its workers to its tests only.** Without
  `binaries.executable()`, there is no development server and no distribution.
- **Without a bundler, a distribution keeps the workers that the build dropped.** After a worker
  is renamed or removed, its former folder stays in `build/dist`. The distribution task of
  Kotlin 2.5.0 for a target without a bundler copies and never deletes, for every file of the
  application. Build a release from a clean build folder. A distribution with webpack holds what
  the build has, and nothing else.

## Libraries

- **An application serves the workers of every module that it runs with.** That is each module
  on the runtime classpath of its `main`, used by the page or not. A module that the page does
  not need adds its workers to the distribution all the same.
- **The application applies Koworker too.** Without the plugin, the workers of a library are
  not looked for, and nothing serves them.
- **A worker does not bring the workers of the libraries that it alone depends on.** Koworker
  looks for the workers of libraries on the classpath of the page and of the tests. A worker
  that starts the worker of a library only finds it when the module of the page depends on that
  library too.
- **A library from a repository gives its production workers, in every mode.** A published
  library carries nothing else, so the development server and the tests of an application start
  these. A module of the same build gives the development ones there.
- **A shipped worker runs the code that its library was built with.** It is a program of its
  own, linked when the library was published, with the versions of its dependencies at that
  time. A page that talks to it over a protocol must speak the version of the worker, so take
  both sides from one release of the library.
- **A shipped worker comes without its sources.** Its source maps name the files of the build
  of its library, which the application does not have.
- **Only `workers` are shipped.** A worker of `testWorkers` stays in its module.

## The tests

- **The tests find a worker at the address that the application gives it.** Koworker brings the
  development workers to what runs the tests: the `workers` of the module, its `testWorkers`,
  and the workers of the modules that its tests run with.
- **With Karma, Koworker replaces the configuration folder.** Karma serves nothing but the
  bundle of the tests, so Koworker gives it a folder that holds the files of `karma.config.d`
  and one more, which serves the workers. A build that calls `useConfigDirectory` itself puts
  its own folder back, and the tests do not find the workers.
- **With the browser runners of Kotlin, the workers are copied into the bundle of the tests.**
  These runners, set with `browser { test { chromium() } }`, are experimental in Kotlin 2.5.0.
  Koworker finds their bundle tasks by name, which a later version of Kotlin can change.
- **Another test runner gets nothing.** A task of your own that opens a browser must serve the
  folders of `build/koworker` itself.
