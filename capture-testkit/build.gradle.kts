// SPDX-License-Identifier: Apache-2.0

plugins {
    id("candlepunch.kmp.pure")
}

kotlin {
    sourceSets {
        commonMain {
            dependencies {
                api(project(":engine-trace"))
                api(project(":scripts"))
            }
        }
    }
}
