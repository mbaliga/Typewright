// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension

/**
 * A pure Candlepunch module (CLAUDE.md law 2): Kotlin Multiplatform with a JVM target and a
 * Kotlin/Wasm target whose tests run under Node. There is deliberately no Android target and
 * no Android SDK on the classpath, so an `android.*` import cannot compile here. Android
 * modules consume these through their JVM variant.
 */
class KmpPureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) =
        with(target) {
            group = CANDLEPUNCH_GROUP
            pluginManager.apply("org.jetbrains.kotlin.multiplatform")
            pluginManager.apply(LintConventionPlugin::class.java)

            val jvmTarget = JvmTarget.fromTarget(libs.versionOf("jvm-target"))
            extensions.configure<KotlinMultiplatformExtension> {
                jvm {
                    compilerOptions {
                        this.jvmTarget.set(jvmTarget)
                    }
                }
                @OptIn(ExperimentalWasmDsl::class)
                wasmJs {
                    nodejs()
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
