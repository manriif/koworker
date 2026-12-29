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

package koworker.tests.library

import koworker.Worker
import koworker.WorkerScript
import kotlin.js.Promise

///////////////////////////////////////////////////////////////////////////
// The page
///////////////////////////////////////////////////////////////////////////

/**
 * The worker `echo`, for the applications that serve it. The object that Koworker generates is
 * internal to the library.
 */
public val EchoWorker: WorkerScript = WorkerScripts.Echo

/**
 * Starts [script] under [name], sends it [message] at once, and gives its first answer, or what
 * failed. The worker is ended then.
 */
public fun ask(
    script: WorkerScript,
    message: String,
    name: String = script.name
): Promise<JsAny?> = promise { resolve ->
    val worker = Worker(script, name)

    worker.onMessage { answer ->
        worker.terminate()
        resolve(answer)
    }

    worker.onError { error ->
        worker.terminate()
        resolve("failed: $error")
    }

    worker.postMessage(message)
}

/**
 * Gives a promise of the text that [start] hands to its `resolve`.
 */
public fun promise(start: (resolve: (String) -> Unit) -> Unit): Promise<JsAny?> =
    newPromise { resolver -> start { text -> resolve(resolver, text) } }

/**
 * The answer of a promise as text.
 */
public fun textOf(answer: JsAny?): String = js("String(answer)")

private fun newPromise(start: (JsAny) -> Unit): Promise<JsAny?> =
    js("new Promise((resolve) => start(resolve))")

private fun resolve(resolver: JsAny, text: String): Unit = js("resolver(text)")

///////////////////////////////////////////////////////////////////////////
// The worker
///////////////////////////////////////////////////////////////////////////

/**
 * Marks what only a worker calls. The build of the worker opts in.
 */
@RequiresOptIn
public annotation class WorkerApi

/**
 * Gives the text of the file at [url], which a worker fetches from the folder of its script.
 */
@WorkerApi
public fun fetchText(url: String, receive: (String) -> Unit) {
    fetch(url, receive)
}

// Kotlin/Wasm refuses js() in a function that an opt-in marker annotates (Kotlin 2.5.0)
private fun fetch(url: String, receive: (String) -> Unit): Unit =
    js("fetch(url).then((response) => response.text()).then((text) => receive(text.trim()))")
