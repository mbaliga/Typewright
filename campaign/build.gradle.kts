// SPDX-License-Identifier: FSL-1.1-ALv2

plugins {
    id("candlepunch.kmp.pure")
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                api(project(":qa"))
                api(project(":learn:scenes"))
            }
        }
    }
}
