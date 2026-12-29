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
 * One end of the messages of a worker: the JavaScript worker for the code that started it, and
 * the scope of the worker for the worker itself. [Worker] and the `koworker-self` library are
 * built on it.
 *
 * It listens once a function to receive is set, with a listener that it adds to [target]. It
 * reads texts and `ArrayBuffer`s, and leaves the other messages to the listeners of others.
 */
@InternalKoworkerApi
public class Endpoint(private val target: JsAny) {

    private var text: ((String) -> Unit)? = null
    private var bytes: ((ByteArray) -> Unit)? = null
    private var listening = false

    /**
     * Sends [message] to the other end.
     */
    public fun postMessage(message: String) {
        postText(target, message)
    }

    /**
     * Sends a copy of [message] to the other end, as an `ArrayBuffer` that changes hands.
     */
    public fun postMessage(message: ByteArray) {
        postBuffer(target, message.toBuffer())
    }

    /**
     * Calls [receive] with each text of the other end.
     */
    public fun onMessage(receive: (String) -> Unit) {
        text = receive
        listen()
    }

    /**
     * Calls [receive] with the bytes of each `ArrayBuffer` of the other end.
     */
    public fun onBytes(receive: (ByteArray) -> Unit) {
        bytes = receive
        listen()
    }

    private fun listen() {
        if (!listening) {
            listening = true

            addMessageListener(
                target = target,
                text = { message -> text?.invoke(message) },
                buffer = { buffer -> bytes?.invoke(buffer.toBytes()) }
            )
        }
    }
}
