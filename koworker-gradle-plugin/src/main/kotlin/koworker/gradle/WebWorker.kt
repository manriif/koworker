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
import org.gradle.api.DomainObjectSet
import org.gradle.api.Named
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import org.gradle.api.provider.Provider
import org.jetbrains.kotlin.gradle.dsl.KotlinJsCompilerOptions
import org.jetbrains.kotlin.gradle.plugin.KotlinCompilation.Companion.MAIN_COMPILATION_NAME
import org.jetbrains.kotlin.gradle.plugin.KotlinDependencyHandler
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSet
import org.jetbrains.kotlin.gradle.targets.js.ir.JsIrBinary
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import javax.inject.Inject

/**
 * A Web Worker that a module builds from its Kotlin code, declared in the `koworker` block.
 *
 * A worker is one more program of each JS and Wasm target, with its own `main` function. One
 * named `sqlite` takes its code from the source set `webSqlite`, and from `jsSqlite` and
 * `wasmJsSqlite` for what differs between the targets. It holds that code and its own
 * [dependencies], not the code of the module, unless it calls [associateWithMain]. A page
 * starts it with the value that Koworker generates for it, `WorkerScripts.Sqlite`.
 *
 * ```kotlin
 * koworker {
 *     workers {
 *         register("sqlite") {
 *             dependencies {
 *                 // Only this worker gets the library
 *                 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:<version>")
 *             }
 *         }
 *     }
 * }
 * ```
 */
public abstract class WebWorker @Inject internal constructor(
    private val name: String,
    private val shared: Provider<KotlinSourceSet>,
    private val objects: ObjectFactory
) : Named {

    /**
     * The compilations of the worker, one per JS and Wasm target.
     */
    internal val compilations: DomainObjectSet<KotlinJsIrCompilation> =
        objects.domainObjectSet(KotlinJsIrCompilation::class.java)

    /**
     * Whether the worker sees the code of `main`, and with it the scripts that Koworker
     * generates there.
     */
    internal val associated: Property<Boolean> =
        objects.property(Boolean::class.java).convention(false)

    /**
     * The source set that the JS and Wasm targets share for the worker: `webSqlite` for the
     * worker `sqlite`. It gives what the block of a worker has no function for, like the files
     * and the code that a task writes:
     *
     * ```kotlin
     * register("sqlite") {
     *     // The files of the task are served next to the script of the worker
     *     sourceSet.resources.srcDir(extractSqlite)
     *
     *     // The worker compiles the Kotlin files of the task with its own
     *     sourceSet.kotlin.srcDir(generateQueries)
     * }
     * ```
     *
     * Reading it fails in a module without the Kotlin Multiplatform plugin.
     */
    public val sourceSet: KotlinSourceSet
        get() = shared.get()

    /**
     * The name of the worker. It is the name of its compilation, of the folder that serves it,
     * and of its script.
     */
    override fun getName(): String = name

    /**
     * Declares the dependencies of the worker, with the functions of the `dependencies` block of
     * a Kotlin source set. They go to the source set that the JS and Wasm targets share for this
     * worker. With the Kotlin standard library, they are all that the worker has: the
     * dependencies of the module are not its own, unless it calls [associateWithMain].
     */
    public fun dependencies(configure: Action<KotlinDependencyHandler>) {
        sourceSet.dependencies(configure)
    }

    /**
     * Gives the worker the code of its module, as a test has it. The worker then calls what the
     * module declares, its internal declarations too, and gets every dependency of the module.
     *
     * ```kotlin
     * register("sqlite") {
     *     // The worker calls the functions of commonMain and webMain
     *     associateWithMain()
     * }
     * ```
     *
     * `main` is the compilation that builds the code of the module for a target, like `test`
     * builds its tests. On the JS target, it compiles the source sets `commonMain`, `webMain`
     * and `jsMain`, with their dependencies.
     *
     * Without this call, a worker holds its own code and its own [dependencies], like the worker
     * of a JavaScript project. Call it for a worker that runs the code of its module, like one
     * that the tests of a library start. Everything that the module depends on is then linked
     * into the worker, which gets heavier with each library that only the page needs. What a
     * page and a worker share is lighter in a module that both depend on.
     */
    public fun associateWithMain() {
        associated.set(true)

        compilations.all { compilation ->
            val main = compilation.target.compilations.getByName(MAIN_COMPILATION_NAME)
            compilation.associateWith(main)
        }
    }

    /**
     * Sets the options of the Kotlin compiler for this worker alone, on its two targets. The
     * block is the `compilerOptions` block of a JS or Wasm target of Kotlin.
     *
     * ```kotlin
     * register("sqlite") {
     *     compilerOptions {
     *         // The code of the worker calls the API without an annotation, on both targets
     *         optIn.add("kotlin.js.ExperimentalWasmJsInterop")
     *     }
     *
     *     jsCompilerOptions {
     *         // The JS worker computes on Long with the BigInt of JavaScript
     *         freeCompilerArgs.add("-Xes-long-as-bigint")
     *     }
     * }
     * ```
     *
     * The options go to the task that compiles the worker and to the ones that link its
     * programs, which is where an option like the second one acts. The page and the other
     * workers keep their own. An option of `kotlin { js { compilerOptions { } } }` is for the
     * whole target: the page and every worker get it.
     *
     * An option of one compiler alone goes in [jsCompilerOptions] or [wasmJsCompilerOptions].
     * The Wasm compiler refuses the one of the sample, for instance.
     */
    public fun compilerOptions(configure: Action<KotlinJsCompilerOptions>) {
        jsCompilerOptions(configure)
        wasmJsCompilerOptions(configure)
        languageSettings(configure)
    }

    /**
     * Sets the options of the Kotlin compiler for this worker on the JS target alone, as
     * [compilerOptions] does on both targets. It takes the options that the Wasm compiler
     * refuses, like `-Xes-long-as-bigint`.
     */
    public fun jsCompilerOptions(configure: Action<KotlinJsCompilerOptions>) {
        compilerOptions(KotlinPlatformType.js, configure)
    }

    /**
     * Sets the options of the Kotlin compiler for this worker on the Wasm target alone, as
     * [compilerOptions] does on both targets. It takes the options of the Wasm compiler alone.
     */
    public fun wasmJsCompilerOptions(configure: Action<KotlinJsCompilerOptions>) {
        compilerOptions(KotlinPlatformType.wasm, configure)
    }

    private fun compilerOptions(
        platform: KotlinPlatformType,
        configure: Action<KotlinJsCompilerOptions>
    ) {
        compilations.all { compilation ->
            if (compilation.platformType == platform) {
                compilation.compileTaskProvider.configure { configure.execute(it.compilerOptions) }

                // A link task takes its options from the target, not from the compilation
                // (Kotlin 2.5.0)
                compilation.binaries.withType(JsIrBinary::class.java).all { binary ->
                    binary.linkTask.configure { configure.execute(it.compilerOptions) }
                }
            }
        }
    }

    // The IDE reads the options of a source set that two targets share from its language
    // settings, which Kotlin fills from no task (IntelliJ IDEA 2026.3, Kotlin 2.5.0). These
    // take values, so the block also runs on options that no task uses.
    private fun languageSettings(configure: Action<KotlinJsCompilerOptions>) {
        val options = objects.newInstance(KotlinJsCompilerOptions::class.java)
        val settings = sourceSet.languageSettings

        configure.execute(options)

        options.optIn.get().forEach(settings::optIn)
        options.languageVersion.orNull?.let { settings.languageVersion = it.version }
        options.apiVersion.orNull?.let { settings.apiVersion = it.version }
        options.progressiveMode.orNull?.let { settings.progressiveMode = it }
    }
}
