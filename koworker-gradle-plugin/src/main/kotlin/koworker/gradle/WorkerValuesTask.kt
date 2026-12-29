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
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File

private const val SCRIPTS = "WorkerScripts"
private const val TEST_SCRIPTS = "TestWorkerScripts"

/**
 * Writes the Kotlin objects that hold the workers of a module as values, with one `WorkerScript`
 * per worker: `WorkerScripts` for its workers, and `TestWorkerScripts` for its test workers. Each
 * file goes in the folders of its package.
 */
@DisableCachingByDefault(because = "Writes two small files")
internal abstract class WorkerValuesTask : DefaultTask() {

    /**
     * The package of the objects. A module that has a worker to write names one.
     */
    @get:Input
    @get:Optional
    abstract val packageName: Property<String>

    /**
     * The address of each worker that `WorkerScripts` holds, by the name of the worker. The
     * object is not written without a worker.
     */
    @get:Input
    abstract val scripts: MapProperty<String, String>

    /**
     * The address of each worker that `TestWorkerScripts` holds, by the name of the worker. The
     * object is not written without a worker.
     */
    @get:Input
    abstract val testScripts: MapProperty<String, String>

    /**
     * The code of the source set that gets the objects, when they must not be the only code
     * there: see [besideCode].
     */
    @get:InputFiles
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val code: ConfigurableFileCollection

    /**
     * Whether the objects are only written next to [code]. Those of a worker are: alone, they
     * would give a program to a target that the worker has no code for.
     */
    @get:Input
    abstract val besideCode: Property<Boolean>

    /**
     * The root of the generated sources, which a source set compiles. The task owns it.
     */
    @get:OutputDirectory
    abstract val directory: DirectoryProperty

    @TaskAction
    fun write() {
        val root = directory.get().asFile
        val scripts = scripts.get()
        val testScripts = testScripts.get()

        // The root holds what this run writes and nothing else. The file of a former package,
        // or of workers that are gone, must not stay.
        root.deleteRecursively()
        root.mkdirs()

        if (scripts.isEmpty() && testScripts.isEmpty() || besideCode.get() && code.isEmpty) {
            return
        }

        val packageName = packageName.orNull ?: throw GradleException(
            "The koworker block declares a worker and names no package for the value that " +
                "starts it. Add a line like packageName = \"com.example\" to the block."
        )

        val folder = File(root, packageName.replace('.', '/'))

        write(folder, packageName, name = SCRIPTS, kind = "workers", addresses = scripts)

        write(
            folder = folder,
            packageName = packageName,
            name = TEST_SCRIPTS,
            kind = "test workers",
            addresses = testScripts
        )
    }

    private fun write(
        folder: File,
        packageName: String,
        name: String,
        kind: String,
        addresses: Map<String, String>
    ) {
        if (addresses.isNotEmpty()) {
            folder.mkdirs()
            File(folder, "$name.kt").writeText(source(packageName, name, kind, addresses))
        }
    }

    private fun source(
        packageName: String,
        name: String,
        kind: String,
        addresses: Map<String, String>
    ): String = buildString {
        appendLine("// Generated by Koworker from the koworker block of the build script")
        appendLine("package $packageName")
        appendLine()
        appendLine("import koworker.InternalKoworkerApi")
        appendLine("import koworker.WorkerScript")
        appendLine()
        appendLine("/**")
        appendLine(" * The $kind of this module, as the values that start them.")
        appendLine(" */")
        appendLine("@OptIn(InternalKoworkerApi::class)")
        appendLine("internal object $name {")

        addresses.forEach { [worker, location] ->
            // sqlite gives Sqlite: the name of a worker starts with a lowercase letter
            val value = worker.replaceFirstChar(Char::uppercaseChar)
            val script = literal(worker)
            val address = literal(location)

            appendLine()
            appendLine("    /**")
            appendLine("     * The worker `$worker`.")
            appendLine("     */")
            appendLine("    val $value: WorkerScript = WorkerScript(\"$script\", \"$address\")")
        }

        appendLine("}")
    }

    // The text of a Kotlin string that holds [text] as it is
    private fun literal(text: String): String =
        text.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
}
