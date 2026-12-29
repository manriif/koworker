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
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.IgnoreEmptyDirectories
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SkipWhenEmpty
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Writes the script that starts a worker: a module that imports the [program] next to it. The
 * script keeps the messages that arrive while the program loads, and records the folder of the
 * page.
 */
@DisableCachingByDefault(because = "Writes a few lines")
internal abstract class WorkerScriptTask : DefaultTask() {

    /**
     * The sources of the worker. A target without any has no worker, so it gets no script.
     */
    @get:InputFiles
    @get:SkipWhenEmpty
    @get:IgnoreEmptyDirectories
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    /**
     * The name of the file of the program, as Kotlin links it.
     */
    @get:Input
    abstract val program: Property<String>

    /**
     * The number of folders between the folder of the page and the script.
     */
    @get:Input
    abstract val levels: Property<Int>

    /**
     * The script to write.
     */
    @get:OutputFile
    abstract val script: RegularFileProperty

    @TaskAction
    fun write() {
        script.get().asFile.writeText(source("../".repeat(levels.get()), program.get()))
    }

    // A browser gives a message to the listeners that exist when it arrives, and a program sets
    // its own once it has loaded, which takes a moment on Wasm. So the script holds the first
    // messages back, away from every other listener, and sends them again in their order once
    // the program has started. An import that fails still fails the script, and so the worker.
    private fun source(page: String, program: String): String = """
        const early = [];

        const keep = (event) => {
            event.stopImmediatePropagation();
            early.push(event);
        };

        self.addEventListener('message', keep);

        // The folder of the page, from which this worker starts the workers of the build
        self.koworkerPage = new URL('$page', import.meta.url).href;

        await import('./$program');
        self.removeEventListener('message', keep);

        for (const event of early) {
            const init = { data: event.data, ports: event.ports };
            self.dispatchEvent(new MessageEvent('message', init));
        }
    """.trimIndent() + "\n"
}
