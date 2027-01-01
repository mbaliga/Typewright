// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.buildlogic

import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.plugins.ExtensionAware
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * A Candlepunch module with platform actuals: Kotlin Multiplatform with an Android target
 * (AGP 9's `com.android.kotlin.multiplatform.library`), a JVM target named `desktop`, and a
 * Kotlin/Wasm browser target. Common tests run on the desktop JVM and as Android host tests.
 * Wasm tests are opt-in per module with `kotlin { wasmJs { nodejs() } }`: modules without
 * Compose can run them under Node; Compose modules cannot, because Skiko's Wasm runtime only
 * loads in a browser (CMP-4906). Browser test runs are off here.
 */
class KmpPlatformConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            group = CANDLEPUNCH_GROUP
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            pluginManager.apply("com.android.kotlin.multiplatform.library")
            pluginManager.apply(LintConventionPlugin::class.java)

            val jvmTarget = JvmTarget.fromTarget(libs.versionOf("jvm-target"))
            extensions.configure<KotlinMultiplatformExtension> {
                (this as ExtensionAware).extensions.configure<KotlinMultiplatformAndroidLibraryTarget>("android") {
                    namespace = candlepunchNamespace
                    compileSdk = libs.intVersionOf("android-compileSdk")
                    minSdk = libs.intVersionOf("android-minSdk")
                    compilerOptions {
                        this.jvmTarget.set(jvmTarget)
                    }
                    withHostTest {}
                }
                jvm("desktop") {
                    compilerOptions {
                        this.jvmTarget.set(jvmTarget)
                    }
                }
                @OptIn(ExperimentalWasmDsl::class)
                wasmJs {
                    browser {
                        testTask {
                            enabled = false
                        }
                    }
                }
                if (iosEnabled) {
                    // Opt-in (-Pcandlepunch.ios=true): iPad and iPhone simulator slices only. The
                    // default hierarchy template then creates iosMain/iosTest for modules that
                    // carry platform actuals. See the porting plan, pull request 4, IOS-1 and docs/IOS_PORT.md.
                    iosArm64()
                    iosSimulatorArm64()
                }
                sourceSets.named("commonTest") {
                    dependencies {
                        implementation(libs.findLibrary("kotlin-test").get())
                    }
                }
            }
            configureTestLogging()
            if (iosEnabled) configureIosSimulatorTests()
        }
}
