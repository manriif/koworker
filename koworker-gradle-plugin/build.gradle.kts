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
plugins {
    `java-gradle-plugin`
    alias(libs.plugins.gmazzo.buildConfig)
    alias(libs.plugins.gradle.pluginPublish)
    alias(libs.plugins.kotlin.jvm)
    alias(konventionsLibs.plugins.common)
    alias(konventionsLibs.plugins.jvm)
}

local {
    name = "Koworker Gradle Plugin"
    description = "Builds Web Workers in Kotlin from the source sets of a module, and serves them."
    tags = setOf("kotlin", "multiplatform", "web-worker", "wasm", "javascript")
}

dependencies {
    compileOnly(libs.kotlin.gradlePlugin)
}

buildConfig {
    val runtime = libs.koworker.runtime.get()
    val self = libs.koworker.self.get()

    packageName("koworker.gradle")
    className("KoworkerBuildConfig")
    buildConfigField("RUNTIME", "${runtime.module}:${checkNotNull(runtime.version)}")
    buildConfigField("SELF", "${self.module}:${checkNotNull(self.version)}")
}

gradlePlugin {
    plugins.register("koworker") {
        id = libs.plugins.koworker.get().pluginId
        implementationClass = "koworker.gradle.KoworkerPlugin"
    }
}
