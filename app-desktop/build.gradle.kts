// SPDX-License-Identifier: FSL-1.1-ALv2

import com.asoc.candlepunch.buildlogic.BuildFontcTask
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
    id("candlepunch.lint")
}

group = "com.asoc"

// version.properties is the one version file (see app-android/build.gradle.kts). jpackage wants MAJOR.MINOR.PATCH
// with no suffix, so 1.0.0-rc1 is packaged as 1.0.0.
val versionName =
    Properties().apply {
        load(providers.fileContents(isolated.rootProject.projectDirectory.file("version.properties")).asText.get().reader())
    }.getProperty("VERSION_NAME")

java {
    val java = JavaVersion.toVersion(libs.versions.jvm.target.get())
    sourceCompatibility = java
    targetCompatibility = java
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget(libs.versions.jvm.target.get())
    }
}

dependencies {
    implementation(project(":ui"))
    // The desktop app's real storage for imported fonts and adopted UFOs (DesktopStorageProvider).
    implementation(project(":project:storage"))
    implementation(compose.desktop.currentOs)
    testImplementation(libs.kotlin.test)
}

compose.desktop {
    application {
        mainClass = "com.asoc.candlepunch.app.desktop.MainKt"
        nativeDistributions {
            // Linux is the v1 desktop. The main released format is an AppImage (docs/release/LINUX_PACKAGING.md): one file,
            // no root, no sandbox between the app and the Python on the person's machine that runs fontmake. Gradle builds
            // the jpackage "app-image" directory with the JRE bundled (TargetFormat.AppImage is that directory, not the
            // AppImage file); tools/release/build_appimage.sh wraps it into the single file. packaging/linux/install.sh
            // installs the same directory from a tarball. Deb and Rpm are the same app for people who want a package. Dmg and Msi
            // are the Mac's and Windows' installers, unsigned (docs/release/MAC_AND_WINDOWS.md); each is made on its own system.
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage, TargetFormat.Dmg, TargetFormat.Msi)
            // A Linux package and its command are lower case; a Mac and Windows show this name to the person. Windows has no setting of its own.
            packageName = if (System.getProperty("os.name").startsWith("Linux")) "candlepunch" else "Candlepunch"
            packageVersion = versionName.substringBefore('-')
            description = "Hand-made letterforms to fonts of Google Fonts quality"
            vendor = "A System of Cells"
            // The notices ship beside the app as plain files, so they are readable without starting it.
            appResourcesRootDir.set(layout.buildDirectory.dir("legal-resources"))
            // Linux packages carry it; a Mac or Windows installer would stop to have it agreed to, and it ships beside the app anyway.
            if (System.getProperty("os.name").startsWith("Linux")) licenseFile.set(isolated.rootProject.projectDirectory.file("LICENSE"))
            linux {
                iconFile.set(isolated.rootProject.projectDirectory.file("docs/branding/app-icon-light.png"))
                appCategory = "Graphics"
                menuGroup = "Graphics"
            }
            macOS {
                bundleID = "com.asoc.candlepunch"
                dockName = "Candlepunch"
                appCategory = "public.app-category.graphics-design"
                minimumSystemVersion = "12.0"
                iconFile.set(isolated.rootProject.projectDirectory.file("docs/branding/candlepunch.icns"))
            }
            windows {
                menuGroup = "Candlepunch"
                menu = true
                shortcut = true
                perUserInstall = true
                // Fixed for the life of the app: it is how a new version finds and replaces the one before.
                upgradeUuid = "192e31e7-3d9a-44f5-9610-d1117b0a8fb0"
                iconFile.set(isolated.rootProject.projectDirectory.file("docs/branding/candlepunch.ico"))
            }
            // The bundled runtime holds the modules the app needs and no more; `./gradlew :app-desktop:suggestRuntimeModules` lists them.
            modules("java.instrument", "jdk.unsupported")
        }
    }
}

// The licences and notices ship beside the app (docs/release/LINUX_PACKAGING.md), copied from the repository's own files.
val prepareLegalResources =
    tasks.register<Copy>("prepareLegalResources") {
        val root = isolated.rootProject.projectDirectory
        from(root.file("LICENSE"), root.file("THIRD_PARTY.md"), root.file("TRADEMARKS.md"), root.file("docs/release/PRIVACY.md"))
        from(root.dir("LICENSES")) { into("LICENSES") }
        into(layout.buildDirectory.dir("legal-resources/common"))
    }

// The app's own font compiler, fontc behind JNI (native/fontc-jni), beside the notices, where DesktopCompileBackend looks for it: what makes a
// font on a computer that has no Python. A machine without Rust packages the app without it, and says so.
val buildFontc =
    tasks.register<BuildFontcTask>("buildFontc") {
        val crateDirectory = isolated.rootProject.projectDirectory.dir("native/fontc-jni")
        crate = crateDirectory
        sources.from(crateDirectory.asFileTree.matching { exclude("target/**", "out/**", "__pycache__/**") })
        kind = "desktop"
        required = false
        libraries = layout.buildDirectory.dir("fontc")
    }
val prepareFontcResources =
    tasks.register<Copy>("prepareFontcResources") {
        from(buildFontc)
        val system = System.getProperty("os.name")
        val folder =
            if (system.startsWith("Mac")) {
                "macos"
            } else if (system.startsWith("Windows")) {
                "windows"
            } else {
                "linux"
            }
        into(layout.buildDirectory.dir("legal-resources/$folder"))
    }
tasks.withType<AbstractJPackageTask>().configureEach { dependsOn(prepareLegalResources, prepareFontcResources) }
tasks.matching { it.name.startsWith("prepareAppResources") }.configureEach { dependsOn(prepareLegalResources, prepareFontcResources) }
