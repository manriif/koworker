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
@file:Suppress("TaskMissingDescription")

plugins {
    alias(libs.plugins.koworker)
    alias(konventionsLibs.plugins.kmp)
}

kotlin {
    webTargets(node = false)
}

val echoDir = layout.buildDirectory.dir("koworkerEcho")

// What a task writes for a worker, as the plugin of a library does: a file, and some code
val echoText = tasks.register("echoText") {
    val folder = echoDir.map { it.dir("echoText") }

    outputs.dir(folder)
    doLast { folder.get().file("echo.txt").asFile.writeText("echo") }
}

val echoCode = tasks.register("echoCode") {
    val folder = echoDir.map { it.dir("echoCode") }
    val code = "package koworker.tests.library\n\ninternal const val ECHO_FILE = \"echo.txt\"\n"

    outputs.dir(folder)
    doLast { folder.get().file("EchoFile.kt").asFile.writeText(code) }
}

koworker {
    directory = "library"
    packageName = "koworker.tests.library"

    workers {
        register("echo") {
            // Calls an internal function of the library
            associateWithMain()

            sourceSet.resources.srcDir(echoText)
            sourceSet.kotlin.srcDir(echoCode)

            compilerOptions {
                optIn.add("koworker.tests.library.WorkerApi")
            }
        }
    }

    testWorkers {
        register("probe")
    }
}
