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

import org.gradle.api.GradleException
import org.gradle.api.InvalidUserDataException
import org.gradle.api.NamedDomainObjectFactory
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation
import org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget

/**
 * The Gradle plugin `io.github.manriif.koworker`. It builds Web Workers from the Kotlin code of
 * a module, and serves them with its application, with its tests, and with the applications that
 * depend on the module.
 *
 * A Web Worker is a script that a page runs on another thread. The plugin adds the `koworker`
 * block to a Kotlin Multiplatform module, where each worker gets a name:
 *
 * ```kotlin
 * // build.gradle.kts
 * plugins {
 *     kotlin("multiplatform")
 *     id("io.github.manriif.koworker")
 * }
 *
 * koworker {
 *     packageName = "com.example.shop"
 *
 *     workers {
 *         register("sqlite")
 *     }
 * }
 * ```
 *
 * ```kotlin
 * // src/webSqlite/kotlin/Worker.kt
 * fun main() {
 *     // Runs on the thread of the worker
 * }
 * ```
 *
 * The page starts it with the value that Koworker generates for it, `WorkerScripts.Sqlite`.
 *
 * @see KoworkerExtension
 */
public class KoworkerPlugin : Plugin<Project> {

    /**
     * Adds the `koworker` block to [target]. Once the Kotlin Multiplatform plugin is applied, each
     * JS and Wasm target builds the workers of the block, and serves them with the workers of the
     * modules that it depends on. A target for WASI is left alone, since it does not run in a
     * browser.
     */
    override fun apply(target: Project) {
        val factory = NamedDomainObjectFactory { name ->
            // The name becomes a compilation, a source set, a folder, a file and a Kotlin name
            if (!WorkerName.matches(name)) {
                throw InvalidUserDataException(
                    "A worker is named with letters and digits, from a lowercase letter: $name"
                )
            }

            if (name in KotlinCompilations) {
                throw InvalidUserDataException(
                    "A worker cannot be named $name: every target has a compilation of that name"
                )
            }

            val sourceSet = target.provider { target.sharedSourceSet(name) }
            target.objects.newInstance(WebWorker::class.java, name, sourceSet)
        }

        val extension = target.extensions.create(EXTENSION, KoworkerExtension::class.java, factory)
        val kinds = listOf(extension.workers, extension.testWorkers)

        kinds.forEach { workers ->
            workers.all { worker ->
                // One name gives one compilation, so it builds one worker
                if (kinds.all { worker.name in it.names }) {
                    throw InvalidUserDataException(
                        "A worker and a test worker cannot share a name: ${worker.name}"
                    )
                }
            }
        }

        // The package of a module is its own, so its workers get a folder that no other has
        extension.directory.convention(extension.packageName)

        target.pluginManager.withPlugin(KOTLIN_MULTIPLATFORM) {
            val kotlin = target.extensions.getByType(KotlinMultiplatformExtension::class.java)

            target.registerModes()
            target.generateValues(kotlin, extension)

            // The library that starts a worker goes where the generated scripts are. In webMain
            // it is declared with `api`, since a library gives the script of its worker to its
            // users. A module without a worker of its own declares nothing: it gets the library
            // from the ones whose workers it serves.
            val shipping = lazy { kotlin.declare(WEB_MAIN) { api(KoworkerBuildConfig.RUNTIME) } }

            val testing = lazy {
                kotlin.declare(WEB_TEST) { implementation(KoworkerBuildConfig.RUNTIME) }
            }

            extension.workers.all { shipping.value }
            extension.testWorkers.all { testing.value }

            // The default hierarchy only covers main and test, so the source sets of a worker are
            // linked by hand. Such a link switches the default hierarchy off, unless it is applied
            // by name (Kotlin 2.5.0). A project that turned it off keeps it off.
            val hierarchy = lazy {
                if (target.keepsDefaultHierarchy()) {
                    kotlin.applyDefaultHierarchyTemplate()
                }
            }

            kinds.forEach { workers ->
                workers.all { worker ->
                    hierarchy.value

                    // What a worker does from inside. It brings the Kotlin standard library,
                    // which Kotlin only adds to a source set that a compilation takes directly
                    // and that depends on no other one, like commonMain (Kotlin 2.5.0).
                    worker.dependencies { it.implementation(KoworkerBuildConfig.SELF) }
                }
            }

            // Not configureEach, where Gradle refuses the afterEvaluate action that a new
            // compilation registers (Kotlin 2.5.0)
            kotlin.targets.withType(KotlinJsIrTarget::class.java).all { webTarget ->
                if (webTarget.wasmTargetType != WASI) {
                    webTarget.serveWorkers(kotlin, extension)
                }
            }
        }
    }

    private fun KotlinMultiplatformExtension.declare(
        sourceSet: String,
        dependencies: KotlinDependencyHandler.() -> Unit
    ) {
        sourceSets.named { it == sourceSet }.configureEach { it.dependencies(dependencies) }
    }

    // Kotlin 2.5.0 reads its properties from the extra properties of the project first, which
    // hold the gradle.properties of the module, then from the Gradle properties
    private fun Project.keepsDefaultHierarchy(): Boolean {
        val extra = extensions.extraProperties

        val value = when {
            extra.has(DEFAULT_HIERARCHY_PROPERTY) -> extra.get(DEFAULT_HIERARCHY_PROPERTY)
            else -> providers.gradleProperty(DEFAULT_HIERARCHY_PROPERTY).orNull
        }

        return value?.toString()?.toBoolean() ?: true
    }

    private fun Project.sharedSourceSet(worker: String): KotlinSourceSet {
        val kotlin = extensions.findByType(KotlinMultiplatformExtension::class.java)
            ?: throw GradleException("Koworker needs the Kotlin Multiplatform plugin in $this")

        return kotlin.sourceSets.maybeCreate(sharedSourceSetName(worker))
    }

    ///////////////////////////////////////////////////////////////////////////
    // Companion
    ///////////////////////////////////////////////////////////////////////////

    private companion object {

        const val EXTENSION = "koworker"
        const val KOTLIN_MULTIPLATFORM = "org.jetbrains.kotlin.multiplatform"

        val WorkerName = Regex("[a-z][A-Za-z0-9]*")

        val KotlinCompilations = setOf(
            KotlinCompilation.MAIN_COMPILATION_NAME,
            KotlinCompilation.TEST_COMPILATION_NAME
        )
    }
}
