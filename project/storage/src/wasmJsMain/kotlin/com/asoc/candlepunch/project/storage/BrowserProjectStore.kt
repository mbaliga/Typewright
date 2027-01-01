// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalWasmJsInterop::class, ExperimentalEncodingApi::class)

package com.asoc.candlepunch.project.storage

import com.asoc.candlepunch.project.Durability
import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.ProjectPath
import com.asoc.candlepunch.project.ProjectStore
import com.asoc.candlepunch.project.RecoveryPlan
import com.asoc.candlepunch.project.RecoveryReport
import com.asoc.candlepunch.project.StorageProvider
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.project.WriteLease
import kotlinx.coroutines.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.toJsString

/** Where a project kept by the browser itself lives: a name under [BROWSER_PROJECTS]. Every browser has this, phones and Safari included. */
private const val BROWSER_KEY_PREFIX = "browser:"

/** The parent of every project the browser keeps, for "New project…" and imports. */
val BROWSER_PROJECTS: ProjectLocation.BrowserHandle = ProjectLocation.BrowserHandle(BROWSER_KEY_PREFIX)

private fun nameIn(location: ProjectLocation): String? =
    (location as? ProjectLocation.BrowserHandle)?.key?.takeIf { it.startsWith(BROWSER_KEY_PREFIX) }?.removePrefix(BROWSER_KEY_PREFIX)

/**
 * A [ProjectStore] in the browser's own storage (IndexedDB), so a project outlives the tab in every browser and on every device, with
 * no folder to pick and no permission to give. One record is one file, keyed by the project's name and the file's path; a write is one
 * transaction, so a file is wholly old or wholly new whatever happens to the tab.
 *
 * The files are read once, all together, when the project is opened: a project is hundreds of small files, and asking for them one by one
 * takes seconds on a phone. The write lease is a Web Lock, so a second tab opens the same project read-only and never writes over the first.
 *
 * The browser may still clear a site's storage: Safari does after seven days without a visit, any browser when the person clears site
 * data or closes a private window. [keepStorage] asks it not to, and the app offers the project as a download.
 */
class BrowserProjectStore internal constructor(
    private val name: String,
) : ProjectStore {
    override val location: ProjectLocation = ProjectLocation.BrowserHandle(BROWSER_KEY_PREFIX + name)
    override val displayName: String = name
    override val durability: Durability = Durability.PERSISTENT

    private val mutex = Mutex()
    private var files: MutableMap<String, ByteArray>? = null

    override suspend fun list(): List<String> = mutex.withLock { loaded().keys.filterNot(ProjectPath::isInGitDirectory).sorted() }

    override suspend fun read(path: String): ByteArray? {
        ProjectPath.validate(path)
        return mutex.withLock { loaded()[path]?.copyOf() }
    }

    override suspend fun writeAtomic(
        path: String,
        bytes: ByteArray,
    ) {
        ProjectPath.validateWritable(path)
        mutex.withLock {
            val known = loaded()
            bpPut(name.toJsString(), path.toJsString(), Base64.encode(bytes).toJsString()).await<JsAny?>()
            known[path] = bytes.copyOf()
        }
    }

    override suspend fun delete(path: String) {
        ProjectPath.validate(path)
        mutex.withLock {
            if (loaded().remove(path) != null) bpDelete(name.toJsString(), path.toJsString()).await<JsAny?>()
        }
    }

    /** Folders are only the slashes in the paths here, so there is nothing to make. */
    override suspend fun ensureDirectory(path: String) {
        ProjectPath.validate(path)
    }

    /** A transaction leaves nothing half-written; a temp file can only have come in with a zip, and is swept like anywhere else. */
    override suspend fun recover(): RecoveryReport {
        val plan = RecoveryPlan.of(list())
        plan.discard.forEach { delete(it) }
        for (finished in plan.rollForward) {
            read(finished)?.let { writeAtomic(RecoveryPlan.targetOf(finished), it) }
            delete(finished)
        }
        return RecoveryReport(rolledForward = plan.rollForward.map(RecoveryPlan::targetOf), discarded = plan.discard)
    }

    override suspend fun acquireWriteLease(): WriteLease? = webLockLease("candlepunch-project:$BROWSER_KEY_PREFIX$name".toJsString())

    private suspend fun loaded(): MutableMap<String, ByteArray> {
        files?.let { return it }
        val packed = bpReadAll(name.toJsString()).await<JsString>().toString()
        val parts = if (packed.isEmpty()) emptyList() else packed.split('\u0000')
        val read = LinkedHashMap<String, ByteArray>()
        for (i in 0 until parts.size - 1 step 2) read[parts[i]] = Base64.decode(parts[i + 1])
        return read.also { files = it }
    }
}

/**
 * The projects this browser keeps, and, for a location that is a picked folder, [folders]. [createChild] answers the same location for the
 * same name every time, so a name that is taken is found to be taken.
 */
class BrowserProjects(
    private val folders: StorageProvider = WebStorageProvider(),
) : StorageProvider {
    override suspend fun storeFor(location: ProjectLocation): StoreLookup {
        val name = nameIn(location) ?: return folders.storeFor(location)
        return StoreLookup.Available(BrowserProjectStore(name))
    }

    override suspend fun createChild(
        parent: ProjectLocation,
        name: String,
    ): ProjectLocation {
        nameIn(parent) ?: return folders.createChild(parent, name)
        keepStorage()
        return ProjectLocation.BrowserHandle(BROWSER_KEY_PREFIX + name)
    }

    /**
     * Keeps [files] as a new project called [name], or `name 2`, `name 3` … when that is taken, and answers where it is: how a project that
     * comes as a zip gets in.
     */
    suspend fun add(
        name: String,
        files: Map<String, ByteArray>,
    ): ProjectLocation {
        val plain = name.replace('/', ' ').trim().ifEmpty { "Project" }
        var attempt = plain
        var number = 1
        while (BrowserProjectStore(attempt).list().isNotEmpty()) attempt = "$plain ${++number}"
        val location = createChild(BROWSER_PROJECTS, attempt)
        val packed = files.entries.joinToString("\u0000") { (path, bytes) -> path + "\u0000" + Base64.encode(bytes) }
        bpPutAll(attempt.toJsString(), packed.toJsString()).await<JsAny?>()
        return location
    }

    override fun keepsItself(location: ProjectLocation): Boolean = !nameIn(location).isNullOrEmpty()

    /** Deletes the project at [location] from the browser for good; false when it is not one of the browser's own. */
    override suspend fun remove(location: ProjectLocation): Boolean {
        val name = nameIn(location)?.takeIf { it.isNotEmpty() } ?: return false
        bpDeleteAll(name.toJsString()).await<JsAny?>()
        return true
    }

    /** Asks the browser to keep this site's storage when it needs room. It may say no, and nothing depends on the answer. */
    private suspend fun keepStorage() {
        bpKeep().await<JsAny?>()
    }
}
