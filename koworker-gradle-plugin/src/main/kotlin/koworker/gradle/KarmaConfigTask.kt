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

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

/**
 * Writes the folder that Karma reads its configuration from: the [files] of the module, and one
 * more that serves the [workers].
 */
@DisableCachingByDefault(because = "Copies a few small files")
internal abstract class KarmaConfigTask : DefaultTask() {

    /**
     * The configuration files of the module, from its `karma.config.d` folder.
     */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val files: ConfigurableFileCollection

    /**
     * The folders that hold the folders of the workers, as the test executable syncs them.
     */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val workers: ConfigurableFileCollection

    /**
     * The folder to write.
     */
    @get:OutputDirectory
    abstract val directory: DirectoryProperty

    @get:Inject
    abstract val operations: FileSystemOperations

    @TaskAction
    fun write() {
        operations.sync { sync ->
            sync.from(files)
            sync.into(directory)
        }

        // The first level of an address: the folder of a worker, or the directory of its module
        val names = workers.files
            .flatMap { folder -> folder.listFiles { file -> file.isDirectory }.orEmpty().toList() }
            .mapTo(sortedSetOf()) { it.name }

        directory.file(FILE).get().asFile.writeText(names.joinToString("\n", transform = ::serve))
    }

    // Karma serves a file of its working folder under /base, once a pattern names it. The proxy
    // gives the workers the address that they have in an application.
    private fun serve(folder: String): String = """
        config.files.push({
            pattern: "kotlin/$folder/**",
            included: false,
            served: true,
            watched: false
        });

        config.proxies = Object.assign(config.proxies || {}, {
            "/$folder/": "/base/kotlin/$folder/"
        });

    """.trimIndent()

    ///////////////////////////////////////////////////////////////////////////
    // Companion
    ///////////////////////////////////////////////////////////////////////////

    private companion object {

        // Karma reads the files in the order of their names, and a later one could replace the
        // proxies
        const val FILE = "zz-koworker.js"
    }
}
