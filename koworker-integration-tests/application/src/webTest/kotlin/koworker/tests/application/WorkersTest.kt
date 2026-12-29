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

import koworker.InternalKoworkerApi
import koworker.Worker
import koworker.WorkerScript
import koworker.tests.library.EchoWorker
import koworker.tests.library.ask
import koworker.tests.library.promise
import koworker.tests.library.textOf
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals

// The distribution of the application is a resource of the tests, which the test runner serves
// at kotlin/, from the page of the tests
private const val DISTRIBUTION = "kotlin/distribution/"

// The folder of the workers of the application: its package, since it names no directory
private const val DIRECTORY = "koworker.tests.application"

// Each test posts as soon as it has started the worker. On Wasm, that message arrives while the
// program loads, so every answer proves that the script of the worker kept it.
class WorkersTest {

    @Test
    fun workerAnswers(): Promise<JsAny?> = answers(WorkerScripts.Upper, "upper: PING")

    @Test
    fun workerWithADependencyAnswers(): Promise<JsAny?> =
        answers(WorkerScripts.Delayed, "delayed: ping")

    @Test
    fun workerOfTheLibraryAnswers(): Promise<JsAny?> = answers(EchoWorker, "echo: ping")

    @Test
    fun testWorkerAnswers(): Promise<JsAny?> = answers(TestWorkerScripts.Probe, "probe: ping")

    // The option of the worker reaches the link of the JS program. On Wasm, a Long is a bigint
    // for JavaScript whatever the options.
    @Test
    fun workerIsCompiledWithItsOptions(): Promise<JsAny?> =
        answers(TestWorkerScripts.Bigint, "bigint")

    // A worker takes the name of its script, unless the code that starts it gives another one
    @Test
    fun workerHasTheNameOfItsScript(): Promise<JsAny?> = answers(TestWorkerScripts.Mixed, "mixed")

    @Test
    fun workerHasTheNameOfItsStart(): Promise<JsAny?> =
        ask(TestWorkerScripts.Mixed, "ping", name = "mixed-2").then { answer ->
            assertEquals("mixed-2", textOf(answer))
            null
        }

    @Test
    fun bytesCrossBothWays(): Promise<JsAny?> {
        val answer = promise { resolve ->
            val worker = Worker(TestWorkerScripts.Mixed)

            worker.onBytes { bytes ->
                worker.terminate()
                resolve(bytes.joinToString())
            }

            worker.postMessage(byteArrayOf(1, 2, 3, -4))
        }

        return answer.then { bytes ->
            assertEquals("-4, 3, 2, 1", textOf(bytes))
            null
        }
    }

    // The worker declares a value in the source set that its targets share, and each target
    // gives its own
    @Test
    fun workerHasTheCodeOfItsTarget(): Promise<JsAny?> =
        answers(TestWorkerScripts.Platform, TestPlatform)

    // The address of a script is from the folder of the page, and a worker is not there
    @Test
    fun workerStartsAnotherWorker(): Promise<JsAny?> =
        answers(TestWorkerScripts.Outer, "outer: probe: ping")

    @Test
    @OptIn(InternalKoworkerApi::class)
    fun missingScriptFails(): Promise<JsAny?> =
        answers(
            script = WorkerScript("missing", "missing/missing.mjs"),
            expected = "failed: The script of the worker missing did not load: missing/missing.mjs"
        )

    // Code with bindings of its own listens to the JavaScript worker, next to Koworker
    @Test
    fun otherListenersGetTheMessages(): Promise<JsAny?> {
        val answer = promise { resolve ->
            val worker = Worker(TestWorkerScripts.Probe)
            var own = ""

            listen(worker.jsWorker) { own = it }

            worker.onMessage { message ->
                worker.terminate()
                resolve("$own | $message")
            }

            worker.postMessage("ping")
        }

        return answer.then { messages ->
            assertEquals("probe: ping | probe: ping", textOf(messages))
            null
        }
    }

    // The folder of a worker holds the file that a task writes for the sync task of Kotlin
    @Test
    fun workerFolderHoldsTheFileOfAPlugin(): Promise<JsAny?> =
        isServed("$DIRECTORY/delayed/plugin.txt").then { served ->
            assertEquals("true", textOf(served))
            null
        }

    // The scripts hold the names and the addresses that the application serves
    @Test
    fun scriptsHoldTheAddresses() {
        assertEquals("upper", WorkerScripts.Upper.name)
        assertEquals("$DIRECTORY/upper/upper.mjs", WorkerScripts.Upper.address)
        assertEquals("library/echo/echo.mjs", EchoWorker.address)
        assertEquals("$DIRECTORY/probe/probe.mjs", TestWorkerScripts.Probe.address)
    }

    // The page of the distribution asks its three workers, the production ones
    @Test
    fun distributionStartsItsWorkers(): Promise<JsAny?> =
        answerOf("${DISTRIBUTION}index.html").then { answer ->
            assertEquals("delayed: ping | echo: ping | upper: PING", textOf(answer))
            null
        }

    @Test
    fun distributionLeavesTheTestWorkerOut(): Promise<JsAny?> =
        isServed("$DISTRIBUTION${WorkerScripts.Upper.address}").then { upper ->
            assertEquals("true", textOf(upper))

            isServed("$DISTRIBUTION${TestWorkerScripts.Probe.address}").then { probe ->
                assertEquals("false", textOf(probe))
                null
            }
        }

    private fun answers(script: WorkerScript, expected: String): Promise<JsAny?> =
        ask(script, "ping").then { answer ->
            assertEquals(expected, textOf(answer))
            null
        }
}

///////////////////////////////////////////////////////////////////////////
// Js
///////////////////////////////////////////////////////////////////////////

/**
 * Loads the page of the application at [url] in a frame, and gives the answer that it shows.
 */
private fun answerOf(url: String): Promise<JsAny?> = js(
    """
    new Promise((resolve, reject) => {
        const frame = document.createElement('iframe');
        const started = Date.now();

        const timer = setInterval(() => {
            const page = frame.contentDocument;
            const answer = page && page.getElementById('answer');
            const text = answer ? answer.textContent : '';

            if (text || Date.now() - started > 20000) {
                clearInterval(timer);
                frame.remove();

                if (text) {
                    resolve(text);
                } else {
                    reject(new Error('The page at ' + url + ' showed no answer'));
                }
            }
        }, 50);

        frame.src = url;
        document.body.appendChild(frame);
    })
    """
)

/**
 * Whether the server of the tests has a file at [url].
 */
private fun isServed(url: String): Promise<JsAny?> =
    js("fetch(url).then((response) => response.ok)")

/**
 * Calls [receive] with each text that [worker] posts, through a listener of its own.
 */
private fun listen(worker: JsAny, receive: (String) -> Unit): Unit =
    js("worker.addEventListener('message', (event) => receive(event.data))")
