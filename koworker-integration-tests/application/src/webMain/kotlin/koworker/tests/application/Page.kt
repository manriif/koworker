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
@file:Suppress("UNUSED_PARAMETER")

package koworker.tests.application

import koworker.Worker
import koworker.tests.library.EchoWorker

// The workers that the application ships: two of its own, and the one of the library
private val Workers = listOf(WorkerScripts.Upper, WorkerScripts.Delayed, EchoWorker)

// Shows the answers of the workers on the page, where the tests read them
public fun main() {
    val answers = mutableListOf<String>()

    Workers.forEach { script ->
        val worker = Worker(script)

        worker.onMessage { answer ->
            worker.terminate()
            answers += answer

            if (answers.size == Workers.size) {
                show(answers.sorted().joinToString(" | "))
            }
        }

        worker.postMessage("ping")
    }
}

/**
 * What the worker `upper` answers to [message], with the text of its resource. Only a worker
 * that sees the code of `main` can call it.
 */
internal fun shout(resource: String, message: String): String = "$resource: ${message.uppercase()}"

private fun show(text: String): Unit = js("document.getElementById('answer').textContent = text")
