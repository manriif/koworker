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

import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.NamedDomainObjectFactory
import org.gradle.api.model.ObjectFactory
import org.gradle.api.provider.Property
import javax.inject.Inject

/**
 * The `koworker` block of a build script, which declares the Web Workers of a module.
 *
 * ```kotlin
 * koworker {
 *     packageName = "com.example.shop"
 *
 *     workers {
 *         // Built from src/webSqlite, and started with WorkerScripts.Sqlite
 *         register("sqlite")
 *     }
 *
 *     testWorkers {
 *         // Built from src/webEcho, for the tests of the module
 *         register("echo")
 *     }
 * }
 * ```
 *
 * A worker is named with letters and digits, from a lowercase letter. It cannot take the name
 * of another worker of either kind, nor `main` or `test`.
 */
public abstract class KoworkerExtension @Inject internal constructor(
    objects: ObjectFactory,
    factory: NamedDomainObjectFactory<WebWorker>
) {

    /**
     * The folder that serves the workers of the module, from the folder of the page. It is the
     * [packageName] by default, so the workers of two modules do not take the same address. It
     * can hold several levels, like `acme/database`.
     *
     * ```kotlin
     * koworker {
     *     packageName = "com.example.shop"
     *     directory = "shop"
     *
     *     workers {
     *         // Served at shop/sqlite/sqlite.mjs
     *         register("sqlite")
     *     }
     * }
     * ```
     *
     * An empty directory serves the workers at the root, like `sqlite/sqlite.mjs`. The worker of
     * a library can then have the address of a worker of the application, which fails its build.
     */
    public abstract val directory: Property<String>

    /**
     * The package of the values that Koworker generates for the workers. The code of the module
     * starts a worker with its value: it writes no address, and the code that starts a renamed
     * worker does not compile.
     *
     * ```kotlin
     * // build.gradle.kts
     * koworker {
     *     packageName = "com.example.shop"
     *
     *     workers {
     *         register("sqlite")
     *     }
     * }
     * ```
     *
     * ```kotlin
     * // src/webMain/kotlin/Page.kt
     * package com.example.shop
     *
     * // Starts the worker that the build script registers as "sqlite"
     * val worker = Worker(WorkerScripts.Sqlite)
     * ```
     *
     * The object `WorkerScripts` holds one value per worker of [workers], in the source set
     * `webMain`. `TestWorkerScripts` does the same for [testWorkers], in `webTest`. Each worker
     * gets them too, to start another worker. They are internal to the module. A module that
     * declares a worker names its package: its build fails without one. Give each module a
     * package of its own, like its root package: a build fails when two modules with workers
     * name the same one.
     */
    public abstract val packageName: Property<String>

    /**
     * The workers that the module ships. Its application serves them, its tests start them, and
     * every application that depends on the module serves them too. A published library carries
     * them, built for production.
     */
    public val workers: NamedDomainObjectContainer<WebWorker> =
        objects.domainObjectContainer(WebWorker::class.java, factory)

    /**
     * The workers that only the tests of the module start. No application serves them, and a
     * published library leaves them out.
     */
    public val testWorkers: NamedDomainObjectContainer<WebWorker> =
        objects.domainObjectContainer(WebWorker::class.java, factory)
}
