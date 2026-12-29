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

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Project
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

private const val IDEA_IMPORT_TASK = "prepareKotlinIdeaImport"

/**
 * Generates the workers of [extension] as values, in the package that it names: the object
 * `WorkerScripts` for its workers, in the source set `webMain`, and `TestWorkerScripts` for its
 * test workers, in `webTest`. Each worker gets them too, since a worker can start another one.
 */
internal fun Project.generateValues(
    kotlin: KotlinMultiplatformExtension,
    extension: KoworkerExtension
) {
    val shipped = addresses(extension, extension.workers)
    val tested = addresses(extension, extension.testWorkers)
    val none = provider { emptyMap<String, String>() }

    generate(
        kotlin = kotlin,
        extension = extension,
        task = "generateWorkerScripts",
        sourceSet = WEB_MAIN,
        scripts = shipped,
        testScripts = none
    )

    generate(
        kotlin = kotlin,
        extension = extension,
        task = "generateTestWorkerScripts",
        sourceSet = WEB_TEST,
        scripts = none,
        testScripts = tested
    )

    extension.workers.all { generate(kotlin, extension, it, shipped, none) }
    extension.testWorkers.all { generate(kotlin, extension, it, shipped, tested) }
}

// The address of each worker of [workers], by the name of the worker
private fun Project.addresses(
    extension: KoworkerExtension,
    workers: NamedDomainObjectContainer<WebWorker>
): Provider<Map<String, String>> =
    provider { workers.names.associateWith { extension.address(it).get() } }

// The objects of a worker. One that sees main has the WorkerScripts of main, and a second one
// of that name would not compile.
private fun Project.generate(
    kotlin: KotlinMultiplatformExtension,
    extension: KoworkerExtension,
    worker: WebWorker,
    scripts: Provider<Map<String, String>>,
    testScripts: Provider<Map<String, String>>
) {
    val own = worker.associated.zip(scripts) { associated, all ->
        if (associated) emptyMap() else all
    }

    generate(
        kotlin = kotlin,
        extension = extension,
        task = "generate${worker.name.capitalized()}WorkerScripts",
        sourceSet = sharedSourceSetName(worker.name),
        scripts = own,
        testScripts = testScripts,
        code = worker.sourceSet.kotlin
    )
}

private fun Project.generate(
    kotlin: KotlinMultiplatformExtension,
    extension: KoworkerExtension,
    task: String,
    sourceSet: String,
    scripts: Provider<Map<String, String>>,
    testScripts: Provider<Map<String, String>>,
    code: FileCollection? = null
) {
    val generation = tasks.register(task, WorkerValuesTask::class.java) {
        it.group = TASK_GROUP
        it.description = "Generates the workers of the build as values, in $sourceSet."
        it.packageName.set(extension.packageName)
        it.scripts.set(scripts)
        it.testScripts.set(testScripts)
        it.besideCode.set(code != null)
        it.code.from(listOfNotNull(code))
        it.directory.set(layout.buildDirectory.dir("generated/koworker/$sourceSet"))
    }

    // webMain and webTest are the source sets that the JS and Wasm targets share in the default
    // hierarchy. A project without them gets no object there. The files go with the generated
    // sources and not with the others, which a plugin can read without the tasks that write
    // them: Remex 0.0.1 does, and Gradle then fails the build.
    kotlin.sourceSets.named { it == sourceSet }.configureEach {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        it.generatedKotlin.srcDir(generation)
    }

    // The IDE runs this task of Kotlin at a Gradle sync, and knows the objects once they are
    // written. The task has no accessor, so it is found by its name (Kotlin 2.5.0).
    tasks.named { it == IDEA_IMPORT_TASK }.configureEach { it.dependsOn(generation) }
}
