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
package koworker.gradle

import org.gradle.api.Action
import org.gradle.api.Task
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Sync
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsBinaryMode
import org.jetbrains.kotlin.gradle.targets.js.ir.Executable
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget
import org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest
import org.jetbrains.kotlin.gradle.targets.js.testing.karma.KotlinKarma
import java.io.File

private const val KARMA_DIRECTORY = "karma.config.d"
private const val JS_BUNDLE_TASK = "prepareWebpackBundleForKotlinJsTests"
private const val COPIED_FOLDERS = "koworker-folders.txt"

/**
 * Serves the [workers] of each mode with the application of this target of that mode: from its
 * development server and in its distribution.
 */
internal fun KotlinJsIrTarget.serveInApplication(
    main: KotlinJsIrCompilation,
    workers: Map<KotlinJsBinaryMode, FileCollection>
) {
    // The dev server serves what an executable of main syncs, like its distribution without a
    // bundler does
    main.binaries.withType(Executable::class.java).configureEach { program ->
        val folders = workers.getValue(program.mode)

        program.linkSyncTask.configure { it.from.from(folders) }
        serveInDistribution(program, folders)
    }
}

/**
 * Serves the [workers] to the tests of this target, at the address that an application gives
 * them, whatever runs the tests.
 */
internal fun KotlinJsIrTarget.serveInTests(test: KotlinJsIrCompilation, workers: FileCollection) {
    // The tests only run in development
    test.binaries.withType(Executable::class.java).configureEach { program ->
        if (program.mode == DEVELOPMENT) {
            program.linkSyncTask.configure { it.from.from(workers) }
        }
    }

    serveWithKarma(test, workers)
    serveInBundle(workers)
}

// webpack builds a distribution from the resources of main and from its own output, without what
// the executable syncs. Its task has no accessor, so it is found by its name (Kotlin 2.5.0).
private fun KotlinJsIrTarget.serveInDistribution(program: Executable, workers: FileCollection) {
    val binaryName = program.name.takeIf { program.mode != PRODUCTION }
    val name = "${targetName}Browser${binaryName.orEmpty().capitalized()}Distribution"

    project.tasks.withType(Sync::class.java).named { it == name }.configureEach { it.from(workers) }
}

// Karma only serves the bundle of the tests. A configuration file serves the folders that the
// test executable syncs, and Karma takes it from a folder that also holds the files of the
// module.
private fun KotlinJsIrTarget.serveWithKarma(test: KotlinJsIrCompilation, workers: FileCollection) {
    val name = "${targetName}WorkersKarmaConfig"
    val directory = directory(DEVELOPMENT, "karma")

    val configuration = project.tasks.register(name, KarmaConfigTask::class.java) { task ->
        task.group = TASK_GROUP
        task.description = "Writes the Karma configuration that serves the workers of $targetName."
        task.files.from(project.layout.projectDirectory.dir(KARMA_DIRECTORY))
        task.workers.from(workers)
        task.directory.set(directory)
    }

    project.tasks.withType(KotlinJsTest::class.java).configureEach { tests ->
        if (tests.compilation == test) {
            tests.dependsOn(configuration)

            tests.onTestFrameworkSet { framework ->
                if (framework is KotlinKarma) {
                    framework.useConfigDirectory(directory.get().asFile)
                }
            }
        }
    }
}

// The browser runners of Kotlin serve a bundle of the tests and nothing else. Their bundle tasks
// have no accessor, so they are found by their names (Kotlin 2.5.0).
private fun KotlinJsIrTarget.serveInBundle(workers: FileCollection) {
    val name = if (wasmTargetType == null) JS_BUNDLE_TASK else "${targetName}TestBundleAsEsm"
    val services = project.objects.newInstance(Services::class.java)

    project.tasks.named { it == name }.configureEach { bundle ->
        bundle.inputs.files(workers)
            .withPropertyName("koworker.workers")
            .withPathSensitivity(PathSensitivity.RELATIVE)

        bundle.doFirst(DropWorkers(services.files))
        bundle.doLast(CopyWorkers(workers, services.files))
    }
}

// The bundle task of the Wasm tests keeps the folders that it did not write (Kotlin 2.5.0), so
// the one of a worker that the build dropped would stay served. Before the task runs, this
// deletes the folders that the last run copied.
private class DropWorkers(private val files: FileSystemOperations) : Action<Task> {

    override fun execute(task: Task) {
        val copied = File(task.temporaryDir, COPIED_FOLDERS)
        val bundle = task.outputs.files.singleOrNull { it.isDirectory }

        if (bundle != null && copied.exists()) {
            files.delete { it.delete(copied.readLines().map(bundle::resolve)) }
        }
    }
}

// Copies the workers into the bundle that a task wrote, which is its only output folder, and
// records their folders for the next run
private class CopyWorkers(
    private val workers: FileCollection,
    private val files: FileSystemOperations
) : Action<Task> {

    override fun execute(task: Task) {
        val bundle = task.outputs.files.single { it.isDirectory }
        val folders = workers.files.flatMap { it.list().orEmpty().asList() }.toSet()

        files.copy { copy ->
            copy.from(workers)
            copy.into(bundle)
        }

        File(task.temporaryDir, COPIED_FOLDERS).writeText(folders.joinToString("\n"))
    }
}
