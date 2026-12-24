// SPDX-License-Identifier: Apache-2.0

plugins {
    `kotlin-dsl`
}

group = "com.asoc.candlepunch.buildlogic"

dependencies {
    // compileOnly: the root build puts these plugins on the classpath with `apply false`.
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
    compileOnly(libs.compose.gradle.plugin)
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.spotless.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("lint") {
            id = "candlepunch.lint"
            implementationClass = "com.asoc.candlepunch.buildlogic.LintConventionPlugin"
        }
        register("kmpPure") {
            id = "candlepunch.kmp.pure"
            implementationClass = "com.asoc.candlepunch.buildlogic.KmpPureConventionPlugin"
        }
        register("kmpPlatform") {
            id = "candlepunch.kmp.platform"
            implementationClass = "com.asoc.candlepunch.buildlogic.KmpPlatformConventionPlugin"
        }
        register("jvm") {
            id = "candlepunch.jvm"
            implementationClass = "com.asoc.candlepunch.buildlogic.JvmConventionPlugin"
        }
    }
}
