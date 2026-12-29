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
 * A Web Worker of the build: its [name], and the [address] of its script.
 *
 * The Gradle plugin of Koworker generates one value per worker that a module declares, in the
 * objects `WorkerScripts` and `TestWorkerScripts`. A [Worker] only starts such a value, so a
 * page cannot start a worker that the build does not serve.
 *
 * ```kotlin
 * // The worker that the build script registers as "sqlite"
 * val worker = Worker(WorkerScripts.Sqlite)
 * ```
 *
 * Code that starts a worker with bindings of its own reads the [address].
 *
 * @property name the name of the worker in the `koworker` block, like `sqlite`
 * @property address the address of the script from the folder of the page, like
 * `com.example.shop/sqlite/sqlite.mjs`
 */
public class WorkerScript @InternalKoworkerApi constructor(
    public val name: String,
    public val address: String
)
