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
package koworker

/**
 * A Web Worker that this code started: the program of a [WorkerScript], which runs on another
 * thread. The two sides share no memory, and exchange messages: texts and bytes.
 *
 * ```kotlin
 * val worker = Worker(WorkerScripts.Sqlite)
 *
 * // Runs for each text that the worker posts
 * worker.onMessage { answer -> println(answer) }
 *
 * // Waits for the worker to start, then reaches its onMessage
 * worker.postMessage("ping")
 * ```
 *
 * Set the functions that receive right after the start. A browser gives a message to the
 * listeners that exist when it arrives, so code that waits first can miss an answer.
 *
 * A page starts a worker, and so does a worker. The worker does its part with the functions of
 * the `koworker-self` library.
 *
 * @param script the worker to start, one of the values that Koworker generates
 * @property name the name that the tools of a browser show for the worker, and that the worker
 * reads. It is the name of the [script] by default. Several workers of one script can each take
 * their own, like `sqlite-1` and `sqlite-2`.
 */
public class Worker(script: WorkerScript, public val name: String = script.name) {

    /**
     * The JavaScript `Worker` behind this one, for code that has bindings of its own. Koworker
     * only adds listeners to it, and sets none of its properties, like `onmessage`.
     */
    public val jsWorker: JsAny = startWorker(pageAddress(script.address), name)

    private val endpoint = Endpoint(jsWorker)
    private var error: ((String) -> Unit)? = null

    init {
        // A browser gives no message for a script that it could not load
        val unloaded = "The script of the worker ${script.name} did not load: ${script.address}"

        addErrorListener(jsWorker) { message -> error?.invoke(message.ifEmpty { unloaded }) }
    }

    /**
     * Sends [message] to the worker, which gets it in its `onMessage`. A message sent while the
     * worker starts waits for it.
     */
    public fun postMessage(message: String) {
        endpoint.postMessage(message)
    }

    /**
     * Sends a copy of [message] to the worker, which gets it in its `onBytes`.
     */
    public fun postMessage(message: ByteArray) {
        endpoint.postMessage(message)
    }

    /**
     * Calls [receive] with each text that the worker posts. A second call replaces the first.
     */
    public fun onMessage(receive: (String) -> Unit) {
        endpoint.onMessage(receive)
    }

    /**
     * Calls [receive] with each array of bytes that the worker posts. A second call replaces
     * the first.
     */
    public fun onBytes(receive: (ByteArray) -> Unit) {
        endpoint.onBytes(receive)
    }

    /**
     * Calls [receive] when the worker fails: its script does not load, or it throws an error
     * that nothing catches. [receive] gets the message of the error. For a script that did not
     * load, the message names the worker and the address of its script: an application that
     * does not apply the Koworker plugin serves no worker, for instance. A second call replaces
     * the first.
     */
    public fun onError(receive: (String) -> Unit) {
        error = receive
    }

    /**
     * Ends the worker at once, whatever it is doing.
     */
    public fun terminate() {
        terminateWorker(jsWorker)
    }
}
