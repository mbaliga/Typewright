// SPDX-License-Identifier: Apache-2.0

package com.asoc.candlepunch.capturetestkit

import java.io.File

/**
 * Finds a file of the repository from a test, whatever module the test runs in: under the folder the `candlepunch.repoRoot` system
 * property names when a build sets it, and otherwise under the first folder above the working directory that holds it.
 */
object RepoFiles {
    fun file(relativePath: String): File {
        System.getProperty("candlepunch.repoRoot")?.let { root -> File(root, relativePath).takeIf { it.isFile }?.let { return it } }
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            File(dir, relativePath).takeIf { it.isFile }?.let { return it }
            dir = dir.parentFile
        }
        error("$relativePath was not found above ${System.getProperty("user.dir")}; set candlepunch.repoRoot to the repository folder")
    }
}
