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

// JavaScript cannot read the memory of a Kotlin array on Wasm, so each byte crosses on its own
internal actual fun ByteArray.toBuffer(): JsAny {
    val array = newInt8Array(size)

    for (index in indices) {
        setByte(array, index, this[index])
    }

    return bufferOf(array)
}

internal actual fun JsAny.toBytes(): ByteArray {
    val array = int8ArrayOf(this)
    return ByteArray(lengthOf(array)) { getByte(array, it) }
}

private fun newInt8Array(size: Int): JsAny = js("new Int8Array(size)")

private fun int8ArrayOf(buffer: JsAny): JsAny = js("new Int8Array(buffer)")

private fun bufferOf(array: JsAny): JsAny = js("array.buffer")

private fun lengthOf(array: JsAny): Int = js("array.length")

private fun getByte(array: JsAny, index: Int): Byte = js("array[index]")

private fun setByte(array: JsAny, index: Int, value: Byte): Unit = js("array[index] = value")
