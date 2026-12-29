/**
 * Copyright (C) 2026 Maanrifa Bacar Ali
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
@file:Suppress("LazyWithoutDelegation")

package koworker.gradle

import org.gradle.api.InvalidUserDataException
import org.gradle.api.file.Directory
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.TaskProvider
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation.Companion.MAIN_COMPILATION_NAME
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation.Companion.TEST_COMPILATION_NAME
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsBinaryMode
import org.jetbrains.kotlin.gradle.targets.js.ir.DefaultIncrementalSyncTask
import org.jetbrains.kotlin.gradle.targets.js.ir.JsIrBinary
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget

/**
 * The Gradle property that turns the default hierarchy of Kotlin off.
 */
internal const val DEFAULT_HIERARCHY_PROPERTY = "kotlin.mpp.applyDefaultHierarchyTemplate"

/**
 * The group of the tasks of Koworker.
 */
internal const val TASK_GROUP = "koworker"

/**
 * The source sets that the JS and Wasm targets share in the default hierarchy of Kotlin.
 */
internal const val WEB_MAIN = "webMain"
internal const val WEB_TEST = "webTest"

private const val WORKERS = "workers"
private const val TEST_WORKERS = "testWorkers"

/**
 * Declares the workers of [extension] on this target, and serves them with the workers of the
 * modules that it depends on: in its application and in its tests.
 */
internal fun KotlinJsIrTarget.serveWorkers(
    kotlin: KotlinMultiplatformExtension,
    extension: KoworkerExtension
) {
    val main = compilations.getByName(MAIN_COMPILATION_NAME)
    val test = compilations.getByName(TEST_COMPILATION_NAME)
    val shipped = KotlinJsBinaryMode.entries.associateWith { project.files() }
    val tested = project.files()
    val sharing = lazy { share(kotlin, extension, shipped) }

    // The package of the WorkerScripts of this module, which only exist with a worker to ship
    val ownPackage = project.provider {
        extension.packageName.orNull.takeUnless { extension.workers.isEmpty() }
    }

    val scripts = project.provider {
        val names = extension.workers.names + extension.testWorkers.names
        names.map { extension.address(it).get() }.toSet()
    }

    extension.workers.all { worker ->
        build(worker, extension, WORKERS).forEach { [mode, folder] ->
            shipped.getValue(mode).from(folder)
        }

        sharing.value
    }

    extension.testWorkers.all { worker ->
        tested.from(build(worker, extension, TEST_WORKERS).getValue(DEVELOPMENT))
    }

    serveInApplication(
        main = main,
        workers = shipped.mapValues { [mode, own] ->
            val libraries = dependencyWorkers(main, mode, "dependencies", scripts, ownPackage)
            project.files(own, libraries)
        }
    )

    serveInTests(
        test = test,
        workers = project.files(
            shipped.getValue(DEVELOPMENT),
            tested,
            dependencyWorkers(test, DEVELOPMENT, "testDependencies", scripts, ownPackage)
        )
    )
}

/**
 * The folder that serves the worker named [worker], from the folder of the page. It never starts
 * with a slash, which Gradle would read as a path from the root of the disk.
 */
internal fun KoworkerExtension.folder(worker: String): Provider<String> =
    directory.map { "${it.trim('/')}/$worker".trimStart('/') }.orElse(worker)

/**
 * The address of the worker named [worker], from the folder of the page: its folder, then its
 * script.
 */
internal fun KoworkerExtension.address(worker: String): Provider<String> =
    folder(worker).map { "$it/${scriptName(worker)}" }

/**
 * The folder of this target for the files of a [mode], under the build directory.
 */
internal fun KotlinJsIrTarget.directory(
    mode: KotlinJsBinaryMode,
    path: String
): Provider<Directory> =
    project.layout.buildDirectory.dir("koworker/$targetName/${mode.folder}/$path")

/**
 * The name of the source set that the JS and Wasm targets share for the worker named [worker].
 */
internal fun sharedSourceSetName(worker: String): String = "web${worker.capitalized()}"

/**
 * The name of a mode in folders, tasks and attributes.
 */
internal val KotlinJsBinaryMode.folder: String
    get() = name.lowercase()

internal fun String.capitalized(): String = replaceFirstChar(Char::uppercaseChar)

// The script takes the name of its worker, which the tools of a browser show
private fun scriptName(worker: String): String = "$worker.mjs"

// A worker is a compilation of its own. Each of its two executables is gathered in a folder of
// its mode, under [kind].
private fun KotlinJsIrTarget.build(
    worker: WebWorker,
    extension: KoworkerExtension,
    kind: String
): Map<KotlinJsBinaryMode, FileCollection> {
    if (compilations.findByName(worker.name) != null) {
        throw InvalidUserDataException(
            "A worker cannot be named ${worker.name}: $targetName has a compilation of that name"
        )
    }

    val compilation = compilations.create(worker.name) { compilation ->
        compilation.defaultSourceSet.dependsOn(worker.sourceSet)
    }

    worker.compilations.add(compilation)

    val binaries = binaries.executable(compilation)

    if (wasmTargetType == null) {
        compilation.useEsModules(binaries)
    }

    val folder = extension.folder(worker.name)
    val script = registerScriptTask(worker, binaries.first(), folder)

    return binaries.associate { binary ->
        val root = directory(binary.mode, "$kind/${worker.name}")
        binary.mode to registerFolderTask(worker, binary, script, root, folder)
    }
}

// A browser only loads a script made of several files when they are ES modules: the other kinds
// need a bundler. These are the options that useEsModules() sets for a whole target
// (Kotlin 2.5.0).
private fun KotlinJsIrCompilation.useEsModules(binaries: List<JsIrBinary>) {
    @Suppress("DEPRECATION")
    compilerOptions.options.moduleKind.set(MODULE_ES)

    binaries.forEach { binary ->
        binary.linkTask.configure { it.compilerOptions.moduleKind.set(MODULE_ES) }
    }
}

// The file of the program is named after the module, so the worker starts from a script of its
// own name that imports it
private fun KotlinJsIrTarget.registerScriptTask(
    worker: WebWorker,
    binary: JsIrBinary,
    folder: Provider<String>
): TaskProvider<WorkerScriptTask> {
    val name = "$targetName${worker.name.capitalized()}WorkerScript"
    val path = "koworker/$targetName/scripts/${worker.name}/${scriptName(worker.name)}"

    return project.tasks.register(name, WorkerScriptTask::class.java) { task ->
        task.group = TASK_GROUP
        task.description = "Writes the script that starts the worker ${worker.name} on $targetName."
        task.sources.from(binary.compilation.allKotlinSourceSets.map { it.kotlin })
        task.program.set(binary.mainFileName)
        task.levels.set(folder.map { path -> path.count { it == '/' } + 1 })
        task.script.set(project.layout.buildDirectory.file(path))
    }
}

// Gathers the files of a worker under [root], in the [folder] that serves them. The root holds
// this worker alone, so one that the build script drops is no longer served.
private fun KotlinJsIrTarget.registerFolderTask(
    worker: WebWorker,
    binary: JsIrBinary,
    script: TaskProvider<WorkerScriptTask>,
    root: Provider<Directory>,
    folder: Provider<String>
): FileCollection {
    val mode = binary.mode.folder
    val name = "$targetName${worker.name.capitalized()}${mode.capitalized()}Worker"

    val destination = root.zip(folder) { directory, path ->
        directory.dir(path).asFile
    }

    // The sync task of Kotlin, for the source maps that it rewrites
    val task = project.tasks.register(name, DefaultIncrementalSyncTask::class.java) { task ->
        task.group = TASK_GROUP
        task.description = "Gathers the files of the $mode worker ${worker.name} on $targetName."

        // What the sync task of the executable copies, not the folder that it fills: both modes
        // sync into the same one (Kotlin 2.5.0)
        task.from.from(binary.linkSyncTask.get().from, script)

        // The tasks that it waits for too. A plugin can make one of them write files that the
        // sync task copies, without telling Gradle which task writes them: Compose 1.13.0 brings
        // the files of Skia that way.
        task.dependsOn(project.provider { binary.linkSyncTask.get().dependsOn })

        // A module that the worker loads can have the name of the worker, so the one of its script
        task.duplicatesStrategy = FAIL
        task.destinationDirectory.set(destination)

        // Gradle empties what a task owns before it runs it again from scratch, like when the
        // folder changes. The files of the former folder go with it.
        task.outputs.dir(root)
    }

    return project.files(root).builtBy(task)
}
