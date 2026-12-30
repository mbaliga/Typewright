// SPDX-License-Identifier: FSL-1.1-ALv2

@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)

package com.asoc.candlepunch.app.web

import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectZip
import com.asoc.candlepunch.project.storage.BrowserProjects
import com.asoc.candlepunch.project.storage.FsaCompression
import kotlinx.coroutines.await
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsString

/**
 * "Open project…" in the browser: a project's zip, as "Download project (.zip)" makes it on any device, or the zip of a project folder. It is
 * unpacked in this tab and kept as a new project of [projects], so opening the same zip twice makes two and never writes over the first.
 * Null when the person closes the file input. A file that is not a zip, a damaged one, or a zip of something else throws before anything is kept, and the page prints why.
 */
internal suspend fun pickProjectZip(projects: BrowserProjects): ProjectLocation? {
    val answer = browserFilePicker(".zip,application/zip").await<JsString?>()?.toString() ?: return null
    val name = answer.substringBefore('\u0000').substringBeforeLast('.')
    val files = ProjectZip.readProject(Base64.decode(answer.substringAfter('\u0000')), FsaCompression::inflateRaw)
    return projects.add(name, files)
}
