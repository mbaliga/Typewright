// SPDX-License-Identifier: FSL-1.1-ALv2

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    id("candlepunch.kmp.platform")
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    // P6 (Learn UI half, Scrapbook tab): ScrapbookManifest's own JSON codec needs
    // kotlinx.serialization's @Serializable classes, the same plugin qa/corpus's and
    // learn/scenes's own build.gradle.kts files already apply for their own data packs.
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    // P4a's sheet camera, room layout and puck gesture machine (com.asoc.candlepunch.ui.sheet /
    // .puck / .tokens) are plain Kotlin with zero Compose dependency, and expose core-geometry's
    // Vec2 in their own public API, so unlike every other project dependency below, core-geometry
    // is `api`, not `implementation` (matching how engine-construct and core-font already depend
    // on it, for the same reason: their own public API surfaces expose its types too).
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            testTask {
                enabled = true
                useKarma {
                    useChromeHeadlessNoSandbox()
                }
            }
        }
    }
    sourceSets {
        commonMain {
            dependencies {
                api(libs.compose.runtime)
                api(libs.compose.foundation)
                api(libs.compose.ui)
                api(project(":core-geometry"))
                implementation(project(":core-font"))
                implementation(project(":engine-trace"))
                implementation(project(":engine-construct"))
                implementation(project(":qa"))
                implementation(project(":learn:scenes"))
                implementation(project(":campaign"))
                implementation(project(":brief"))
                implementation(project(":scripts"))
                implementation(project(":compile"))
                // P11 WP5: the scrapbook model and ProjectSession/ProjectWorkspace (docs/PROJECT_MODEL.md
                // §10, §13). `api`, not `implementation`: app-desktop's and app-web's own `main()`
                // (docs/PROJECT_MODEL.md §13's lifecycle-flush wiring) construct and hold a
                // com.asoc.candlepunch.project.ProjectWorkspace themselves, outside Compose, so it must be
                // on their own compile classpath too, not just `ui`'s.
                api(project(":project"))
                implementation(libs.kotlinx.serialization.json)
                implementation(project(":shape-preview"))
            }
        }
        named("desktopMain") {
            dependencies {
                // Ship's folder is chosen with the same picker (zenity, kdialog, Swing) as the project folder.
                implementation(project(":project:storage"))
            }
        }
        named("desktopTest") {
            dependencies {
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

// The screenshot harness (PlaceholderScreenshotTest and the ones P4+ add) writes PNGs here.
val screenshotDir = layout.buildDirectory.dir("screenshots")
val repoRoot = isolated.rootProject.projectDirectory.asFile.absolutePath
tasks.named<Test>("desktopTest") {
    systemProperty("candlepunch.screenshotDir", screenshotDir.get().asFile.absolutePath)
    systemProperty("candlepunch.repoRoot", repoRoot)
    outputs.dir(screenshotDir)
    // The tests that run the real fontmake and Fontbakery are their own task (below), so a machine without them, such as the Android
    // CI job that runs this one, keeps a green desktopTest.
    filter { excludeTestsMatching("*PythonIntegrationTest") }
}

// The same compiled tests as desktopTest, taken from the compilation so that running this task does not first run all of desktopTest.
val desktopTestCompilation = kotlin.targets.getByName("desktop").compilations.getByName("test")

tasks.register<Test>("pythonIntegrationTest") {
    description =
        "Runs the Check page against the real fontmake and Fontbakery from the Python CANDLEPUNCH_PYTHON names; fails, never skips, without one."
    group = "verification"
    testClassesDirs = desktopTestCompilation.output.classesDirs
    classpath = files(desktopTestCompilation.output.allOutputs, desktopTestCompilation.runtimeDependencyFiles)
    systemProperty("candlepunch.screenshotDir", screenshotDir.get().asFile.absolutePath)
    systemProperty("candlepunch.repoRoot", repoRoot)
    // Its own temporary folder: other modules' integration tests build fonts at the same time, and the cancelled-build test
    // looks for build folders left in the temp folder, so it must see only its own.
    val ownTmp = layout.buildDirectory.dir("python-integration-tmp").get().asFile
    doFirst {
        ownTmp.deleteRecursively()
        ownTmp.mkdirs()
    }
    jvmArgs("-Djava.io.tmpdir=${ownTmp.absolutePath}")
    // Real processes on the machine: the result depends on what is installed, so it is never cached or up to date.
    doNotTrackState("runs fontmake and Fontbakery from the Python on this machine")
    filter {
        includeTestsMatching("*PythonIntegrationTest")
        isFailOnNoMatchingTests = true
    }
}

// P4a tried `wasmJs { nodejs() }` first, the same way :compile and :shape-preview run their own
// Compose-free tests under Node -- it does not work here, even for a commonTest file (e.g.
// PuckGestureMachineTest) that itself never touches Compose. ui's commonMain already depends on
// Compose (compose-runtime/foundation/ui above), so the wasmJs *test* binary links that in too
// regardless of which test file is actually running, and Skiko boots eagerly at module load:
// under Node this failed with "failed to asynchronously prepare wasm: both async and sync
// fetching of the wasm failed" (reproduced by running `:ui:wasmJsNodeTest`, task P4a) -- exactly
// CMP-4906 (KmpPlatformConventionPlugin's own doc comment), and a module-wide constraint, not one
// P4a's own Compose-free files could route around by writing themselves any differently. Skiko's
// Wasm runtime does load in a real browser, so this module's wasmJs test instead runs the same
// way app-web's already does -- headless Chrome through Karma (`useChromeHeadlessNoSandbox()`,
// reading `CHROME_BIN`) -- confirmed working here: `:ui:wasmJsBrowserTest` runs all 74 commonTest
// cases (P4a's new ones plus the pre-existing PaperTokensTest) for real in Chrome, 0 failures.
tasks.matching { it.name == "checkComposeUiTestConfigurationForWasmJs" }.configureEach {
    enabled = false
}
