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
import org.jetbrains.kotlin.gradle.targets.js.ir.JsIrBinary
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget

plugins {
    alias(libs.plugins.koworker)
    alias(konventionsLibs.plugins.kmp)
}

kotlin {
    webTargets(node = false)

    js {
        binaries.executable()
    }

    wasmJs {
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(projects.koworkerIntegrationTests.koworkerIntegrationTestsLibrary)
        }
    }
}

koworker {
    packageName = "koworker.tests.application"

    workers {
        register("upper") {
            // Calls an internal function of the application, which brings the library
            associateWithMain()

            compilerOptions {
                optIn.add("koworker.tests.library.WorkerApi")
            }
        }

        // The other workers hold what they declare, and nothing of the application
        register("delayed") {
            dependencies {
                implementation(libs.kotlinx.coroutinesCore)
            }
        }
    }

    testWorkers {
        register("probe")
        register("mixed")
        register("outer")
        register("platform")

        register("bigint") {
            jsCompilerOptions {
                // Acts when the JS worker is linked, and the Wasm compiler refuses it
                freeCompilerArgs.add("-Xes-long-as-bigint")
            }
        }
    }
}

// What another plugin adds to the program of a worker: a file that the sync task of Kotlin copies,
// written by a task that only this sync task waits for. Compose brings the files of Skia that way.
@Suppress("TaskMissingDescription")
val pluginFile = tasks.register("pluginFile") {
    val folder = layout.buildDirectory.dir("pluginFile")

    outputs.dir(folder)
    doLast { folder.get().file("plugin.txt").asFile.writeText("plugin") }
}

kotlin.targets.withType<KotlinJsIrTarget>().configureEach {
    compilations.named { it == "delayed" }.configureEach {
        binaries.withType<JsIrBinary>().configureEach {
            linkSyncTask.configure {
                dependsOn(pluginFile)
                from.from(layout.buildDirectory.dir("pluginFile"))
            }
        }
    }
}

// The tests load the application the way a browser gets it, so its distribution is a resource of
// the tests. Not the development one too: Kotlin 2.5.0 cannot bundle both modes of a compilation
// in one build, since they share a folder.
listOf("js", "wasmJs").forEach { target ->
    tasks.named<Copy>("${target}TestProcessResources") {
        into("distribution") {
            from(tasks.named("${target}BrowserDistribution"))
        }
    }
}
