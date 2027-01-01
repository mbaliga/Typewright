// SPDX-License-Identifier: FSL-1.1-ALv2

@file:OptIn(ExperimentalWasmDsl::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpack
import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenEnvSpec
import org.jetbrains.kotlin.gradle.targets.wasm.binaryen.BinaryenPlugin

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    id("candlepunch.lint")
}

group = "com.asoc"

kotlin {
    wasmJs {
        outputModuleName = "candlepunch"
        browser {
            commonWebpackConfig {
                outputFileName = "candlepunch.js"
            }
            // Compose's Wasm runtime (Skiko) loads only in a browser, so this module's tests run
            // in headless Chrome through Karma. Locally, point CHROME_BIN at a Chrome/Chromium.
            testTask {
                useKarma {
                    useChromeHeadlessNoSandbox()
                }
            }
        }
        binaries.executable()
    }
    sourceSets {
        wasmJsMain {
            dependencies {
                implementation(project(":ui"))
                implementation(project(":project:storage"))
            }
        }
        wasmJsTest {
            dependencies {
                implementation(libs.kotlin.test)
            }
        }
    }
}

// Binaryen's wasm-opt shrinks the production binary. KGP downloads Binaryen from its GitHub
// releases; where github.com is unreachable, pass -Pcandlepunch.wasmOpt=/path/to/wasm-opt
// (a native build, or bin/wasm-opt from the npm package `binaryen`, which runs on Node).
providers.gradleProperty("candlepunch.wasmOpt").orNull?.let { wasmOpt ->
    plugins.withType<BinaryenPlugin> {
        the<BinaryenEnvSpec>().apply {
            download.set(false)
            command.set(wasmOpt)
        }
    }
}

// Safari 27.2 loses whole numbers handed to a WebAssembly function that JavaScript calls as the last thing it does (a tail call), and
// Skiko's wrappers call every drawing function that way: 10 and 5 arrive as 0 and 0, and the first dashed line stops the page
// (docs/OPEN_QUESTIONS.md item 249). So each wrapper keeps the answer and then returns it. This is done to the finished file, because the
// minifier would fold it back. A Skiko whose wrappers look different fails the build here instead of leaving Safari with a blank page.
tasks.named<KotlinWebpack>("wasmJsBrowserProductionWebpack") {
    val script = outputDirectory.file("candlepunch.js")
    doLast {
        val file = script.get().asFile
        val wrapper = Regex("""\(\.\.\.([\w$]+)\)=>\([\w$]+=([\w$]+\.[\w$]+\.[\w$]+)\)\(\.\.\.\1\)""")
        var count = 0
        val text =
            wrapper.replace(file.readText()) { match ->
                count++
                val (args, function) = match.destructured
                "(...$args)=>{const __r=$function(...$args);return __r}"
            }
        check(count > 500) {
            "Only $count of Skiko's wrappers were found in ${file.name}: see the comment above this in app-web/build.gradle.kts."
        }
        file.writeText(text)
        logger.lifecycle("Kept $count Skiko calls out of tail position for Safari 27.2.")
    }
}

// The licences, the notices in full and the privacy policy are served beside the app as plain files
// (docs/release/WEB_DEPLOY.md), as well as inside About, so a static host's visitors can read them
// without running the app. The Skiko binary in this bundle carries no licence banner of its own.
tasks.named<ProcessResources>("wasmJsProcessResources") {
    val root = isolated.rootProject.projectDirectory
    from(listOf(root.file("LICENSE"), root.file("THIRD_PARTY.md"), root.file("TRADEMARKS.md"), root.file("docs/release/PRIVACY.md"))) {
        into("legal")
    }
    from(root.dir("LICENSES")) { into("legal/LICENSES") }
    // The compiler and the checker (native/web-engine/build.sh). Without them the app says that this copy has neither.
    from(root.dir("native/web-engine/out")) {
        include("*.wasm")
        into("engine")
    }
    // The data that lies in the apps as resources, for page-files.js to serve: the measured faces, the lessons and Learn's fonts.
    from(root.dir("data")) {
        include("node-economy-*.json", "style-atlas-*.json")
        into("files/candlepunch/corpus")
    }
    from(root.dir("data/learn-faces")) {
        include("manifest.json", "*/*.ttf", "*/OFL.txt", "*/LICENSE.txt")
        into("files/candlepunch/learn-faces")
        rename { it.replace(Regex("[\\[\\],]"), "_") }
    }
    from(listOf(root.dir("learn/scenes/src/commonMain/resources"), root.dir("campaign/src/commonMain/resources"))) { into("files") }
}
