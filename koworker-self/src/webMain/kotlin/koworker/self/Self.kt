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
package koworker.self

/**
 * The name of this worker: the one that the code that started it gave, and the name of the
 * worker in the `koworker` block by default. A worker of a pool tells itself apart with it.
 */
public val workerName: String
    get() = scopeName()

/**
 * Calls [receive] with each text that the code that started this worker posts. A second call
 * replaces the first.
 *
 * ```kotlin
 * fun main() {
 *     // Runs for each text of the page, the first ones included
 *     onMessage { message -> postMessage("pong: $message") }
 * }
 * ```
 *
 * A message that arrives while the worker starts is kept, and reaches the function that `main`
 * has set.
 */
public fun onMessage(receive: (String) -> Unit) {
    Scope.onMessage(receive)
}

/**
 * Calls [receive] with each array of bytes that the code that started this worker posts. A
 * second call replaces the first.
 */
public fun onBytes(receive: (ByteArray) -> Unit) {
    Scope.onBytes(receive)
}

/**
 * Sends [message] to the code that started this worker, which gets it in its `onMessage`.
 */
public fun postMessage(message: String) {
    Scope.postMessage(message)
}

/**
 * Sends a copy of [message] to the code that started this worker, which gets it in its
 * `onBytes`.
 */
public fun postMessage(message: ByteArray) {
    Scope.postMessage(message)
}

/**
 * Ends this worker from inside. The function that runs goes on to its end, and nothing runs
 * after it.
 */
public fun close() {
    closeScope()
}
