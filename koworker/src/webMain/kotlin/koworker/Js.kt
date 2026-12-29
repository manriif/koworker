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

package koworker

/**
 * Starts the module script at [url] as a worker named [name].
 */
internal fun startWorker(url: String, name: String): JsAny =
    js("new Worker(url, { type: 'module', name: name })")

/**
 * Gives the address to start a worker from, for an [address] from the folder of the page. A
 * browser resolves an address from the script that starts the worker. In a worker, that is not
 * the page: the script that Koworker wrote for the worker recorded the folder of the page.
 */
internal fun pageAddress(address: String): String =
    js("typeof self.koworkerPage === 'string' ? new URL(address, self.koworkerPage).href : address")

internal fun terminateWorker(worker: JsAny): Unit = js("worker.terminate()")

internal fun addErrorListener(worker: JsAny, receive: (String) -> Unit): Unit =
    js("worker.addEventListener('error', (event) => receive(event.message || ''))")

internal fun postText(target: JsAny, message: String): Unit = js("target.postMessage(message)")

// The buffer changes hands: the other thread gets it without a copy
internal fun postBuffer(target: JsAny, buffer: JsAny): Unit =
    js("target.postMessage(buffer, [buffer])")

internal fun addMessageListener(
    target: JsAny,
    text: (String) -> Unit,
    buffer: (JsAny) -> Unit
): Unit = js(
    """
    target.addEventListener('message', (event) => {
        if (typeof event.data === 'string') {
            text(event.data);
        } else if (event.data instanceof ArrayBuffer) {
            buffer(event.data);
        }
    })
    """
)
