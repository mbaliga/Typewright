// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.buildlogic

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import java.io.File
import javax.inject.Inject

/**
 * Builds the app's own font compiler (`libcandlepunch_fontc.so`, or what a Mac and Windows call it) with `native/fontc-jni/build.sh`, and puts
 * what it made in [libraries]: a folder per ABI for `android`, the one file for `desktop`. Cargo keeps its own record of what is stale, so a
 * second run is quick.
 *
 * Where [required] is false and the machine has no Rust (or no Android NDK), nothing is made, a warning says so and the app says at run time
 * that it has no compiler. A release requires it.
 */
@DisableCachingByDefault(because = "Built by Cargo, which has its own cache")
abstract class BuildFontcTask
    @Inject
    constructor(
        private val processes: ExecOperations,
        private val files: FileSystemOperations,
    ) : DefaultTask() {
        /** `native/fontc-jni`. */
        @get:Internal
        abstract val crate: DirectoryProperty

        /** The files the library is made from. */
        @get:InputFiles
        @get:PathSensitive(PathSensitivity.RELATIVE)
        abstract val sources: ConfigurableFileCollection

        /** `android` or `desktop`. */
        @get:Input
        abstract val kind: Property<String>

        /** Only these phones, for a quick build for an emulator (`CANDLEPUNCH_FONTC_ABIS`); all of them when absent. */
        @get:Input
        @get:Optional
        abstract val abis: Property<String>

        @get:Input
        abstract val required: Property<Boolean>

        @get:OutputDirectory
        abstract val libraries: DirectoryProperty

        init {
            group = "build"
            description = "Builds fontc, the app's own font compiler, as a native library"
            // A run that made nothing, for want of Rust, is not a finished one.
            outputs.upToDateWhen { task ->
                (task as BuildFontcTask)
                    .libraries
                    .get()
                    .asFile
                    .walk()
                    .any { it.name in LIBRARIES }
            }
        }

        @TaskAction
        fun build() {
            val script = crate.file("build.sh").get().asFile
            processes.exec {
                commandLine(listOf(bash(), script.path, kind.get()) + if (required.get()) emptyList() else listOf("--optional"))
            }
            files.sync {
                from(crate.dir("out/${kind.get()}"))
                LIBRARIES.forEach { include("**/$it") }
                into(libraries)
            }
        }

        /** The shell for `build.sh`. On Windows a bare "bash" is found in System32 first, which is Linux's, so Git's is named by its path. */
        private fun bash(): String {
            if (!System.getProperty("os.name").startsWith("Windows")) return "bash"
            val git = File(System.getenv("ProgramFiles") ?: "C:\\Program Files", "Git\\bin\\bash.exe")
            return if (git.isFile) git.path else "bash"
        }

        private companion object {
            val LIBRARIES = listOf("libcandlepunch_fontc.so", "libcandlepunch_fontc.dylib", "candlepunch_fontc.dll")
        }
    }
