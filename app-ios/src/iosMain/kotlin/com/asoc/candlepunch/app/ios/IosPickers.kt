// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.ios

import com.asoc.candlepunch.project.ProjectLocation
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.project.StoreTreeWriter
import com.asoc.candlepunch.project.storage.IosStorageProvider
import com.asoc.candlepunch.ui.capture.CaptureFilePicker
import com.asoc.candlepunch.ui.capture.CaptureSource
import com.asoc.candlepunch.ui.capture.ExportOutcome
import com.asoc.candlepunch.ui.capture.FileExporter
import com.asoc.candlepunch.ui.capture.FilePickOutcome
import com.asoc.candlepunch.ui.capture.PickedFile
import com.asoc.candlepunch.ui.imports.FontFilePicker
import com.asoc.candlepunch.ui.imports.ImportDestination
import com.asoc.candlepunch.ui.imports.PickResult
import com.asoc.candlepunch.ui.imports.pickResultFromUfoZip
import com.asoc.candlepunch.ui.ship.ShipChoice
import com.asoc.candlepunch.ui.ship.ShipTarget
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTType
import platform.UniformTypeIdentifiers.UTTypeFont
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeSVG
import platform.UniformTypeIdentifiers.UTTypeZIP
import platform.darwin.NSObject
import platform.posix.memcpy
import platform.zlib.MAX_WBITS
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit2
import platform.zlib.z_stream

// The iPhone's and iPad's pickers: the system document picker, the photo picker and the "save to Files" sheet. Each asks the person, and
// nothing is read that they did not choose (law 3). Compile-verified only: none of this has run on a device (CLAUDE.md law 4).

/** "iPhone" or "iPad", as the person and the Files app call it. */
private val thisDevice: String get() = UIDevice.currentDevice.model

private const val NO_SCREEN: String = "There is no window to show the picker in."

/** The largest font or picture read into memory, 128 MB; it only stops a wrong file from filling memory. */
private const val MAX_FILE_BYTES: ULong = 134_217_728uL
private const val JPEG_QUALITY: Double = 0.92

/** "Open a font": the document picker, limited to fonts, answering a copy of the file. */
internal class IosFontFilePicker : FontFilePicker {
    override val canPickUfoFolder: Boolean get() = true
    override val ufoIsZipped: Boolean get() = true
    override val ufoFolderUnavailableReason: String? get() = null

    /** A UFO as a `.zip` of its folder: the document picker hands over a copy of one file. */
    override suspend fun pickUfoFolder(): PickResult =
        when (val picked = pick(UTTypeZIP)) {
            is PickResult.Font -> pickResultFromUfoZip(picked.name, picked.bytes, ::inflateRaw)
            else -> picked
        }

    override suspend fun pickFont(): PickResult = pick(UTTypeFont)

    private suspend fun pick(type: UTType): PickResult {
        val urls =
            presentPicker {
                UIDocumentPickerViewController(forOpeningContentTypes = listOf(type), asCopy = true)
            } ?: return PickResult.Failed(NO_SCREEN)
        val url = urls.firstOrNull() ?: return PickResult.Cancelled
        val name = url.lastPathComponent ?: "font"
        val bytes = readUrl(url) ?: return PickResult.Failed("“$name” could not be read, or is too large to be a font.")
        return PickResult.Font(name, bytes)
    }
}

/** Undoes raw deflate, as a zip's entries are packed, with the system's own zlib. Throws [IllegalArgumentException] for damaged data. */
@OptIn(ExperimentalForeignApi::class)
internal fun inflateRaw(bytes: ByteArray): ByteArray {
    if (bytes.isEmpty()) return bytes
    val out = ArrayList<ByteArray>()
    memScoped {
        val stream = alloc<z_stream>()
        // A negative window says the data has no zlib header.
        require(inflateInit2(stream.ptr, -MAX_WBITS) == Z_OK) { "zlib could not start" }
        try {
            bytes.usePinned { source ->
                stream.next_in = source.addressOf(0).reinterpret()
                stream.avail_in = bytes.size.toUInt()
                var state = Z_OK
                while (state != Z_STREAM_END) {
                    val piece = ByteArray(INFLATE_PIECE)
                    piece.usePinned { target ->
                        stream.next_out = target.addressOf(0).reinterpret()
                        stream.avail_out = piece.size.toUInt()
                        state = inflate(stream.ptr, Z_NO_FLUSH)
                    }
                    val made = piece.size - stream.avail_out.toInt()
                    require(state == Z_STREAM_END || state == Z_OK && made > 0) { "damaged compressed data" }
                    out += piece.copyOf(made)
                }
            }
        } finally {
            inflateEnd(stream.ptr)
        }
    }
    val whole = ByteArray(out.sumOf { it.size })
    var at = 0
    for (piece in out) {
        piece.copyInto(whole, at)
        at += piece.size
    }
    return whole
}

private const val INFLATE_PIECE = 65_536

/** Capture's pictures: the photo picker for Gallery, the document picker for File. A photo library's HEIC is handed on as JPEG. */
internal class IosCaptureFilePicker : CaptureFilePicker {
    override val sources: List<CaptureSource> get() = listOf(CaptureSource.GALLERY, CaptureSource.FILE)

    override suspend fun pick(source: CaptureSource): FilePickOutcome = if (source == CaptureSource.GALLERY) pickPhotos() else pickFiles()

    private suspend fun pickFiles(): FilePickOutcome {
        val urls =
            presentPicker {
                UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeImage, UTTypeSVG), asCopy = true)
                    .also { it.allowsMultipleSelection = true }
            } ?: return FilePickOutcome.Failed(NO_SCREEN)
        if (urls.isEmpty()) return FilePickOutcome.Cancelled
        val files =
            urls.map { url ->
                val name = url.lastPathComponent ?: "picture"
                val bytes = readUrl(url) ?: return FilePickOutcome.Failed("“$name” could not be read.")
                asPickedPicture(name, bytes)
            }
        return FilePickOutcome.Picked(files)
    }

    private suspend fun pickPhotos(): FilePickOutcome {
        val results = presentPhotoPicker() ?: return FilePickOutcome.Failed(NO_SCREEN)
        if (results.isEmpty()) return FilePickOutcome.Cancelled
        val files =
            results.mapIndexed { index, result ->
                val name = result.itemProvider.suggestedName ?: "photo ${index + 1}"
                val bytes = loadPhoto(result) ?: return FilePickOutcome.Failed("“$name” could not be read from the photo library.")
                asPickedPicture(name, bytes)
            }
        return FilePickOutcome.Picked(files)
    }
}

/** Saves a file through the system's "save to Files" sheet: the file is written to the app's temporary folder first, then handed over. */
@OptIn(ExperimentalForeignApi::class)
internal class IosFileExporter : FileExporter {
    override val describe: String get() = "save to Files"

    override suspend fun export(
        suggestedName: String,
        mimeType: String,
        bytes: ByteArray,
    ): ExportOutcome {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + suggestedName)
        if (!bytes.toNSData().writeToURL(url, atomically = true)) {
            return ExportOutcome.Failed("$suggestedName could not be prepared.")
        }
        val saved =
            presentPicker {
                UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
            } ?: return ExportOutcome.Failed(NO_SCREEN)
        return if (saved.isEmpty()) ExportOutcome.Cancelled else ExportOutcome.Saved("$suggestedName in Files")
    }
}

/** Projects live in the app's own folder, which the Files app shows, so no folder has to be asked for. */
internal class IosImportDestination(
    private val storage: IosStorageProvider,
) : ImportDestination {
    override val persists: Boolean get() = true

    override suspend fun parentFolder(): ProjectLocation = storage.projectsRoot

    override fun describe(
        parent: ProjectLocation?,
        folderName: String,
    ): String =
        "Candlepunch will make the folder $folderName in its own Candlepunch Projects folder, which the Files app shows under On My $thisDevice."
}

/** Ship's folder: `Candlepunch Ship/<name>` beside the projects, so it too is in the Files app. */
internal class IosShipFolder(
    private val storage: IosStorageProvider,
) {
    suspend fun folderFor(folderName: String): ShipChoice {
        val documents = storage.projectsRoot.path.substringBeforeLast('/')
        val location = storage.createChild(ProjectLocation.FileSystem("$documents/$SHIP_FOLDER"), folderName)
        return when (val found = storage.storeFor(location)) {
            is StoreLookup.Available -> {
                val label = "On My $thisDevice › Candlepunch › $SHIP_FOLDER › ${found.store.displayName}"
                ShipChoice.Chosen(ShipTarget(label, StoreTreeWriter(found.store, label), withoutFontOk = true))
            }

            StoreLookup.Missing, StoreLookup.PermissionNeeded -> {
                ShipChoice.Failed("Candlepunch could not make the folder $folderName on this $thisDevice.")
            }
        }
    }

    private companion object {
        const val SHIP_FOLDER = "Candlepunch Ship"
    }
}

// ---- UIKit ---------------------------------------------------------------------------------------

/** UIKit keeps its delegates weakly, so the one in use is held here until it has answered. */
private var activeDelegate: NSObject? = null

/** Shows the document picker [make] builds and answers the chosen URLs, empty when the person cancelled, or null when there is no window. */
private suspend fun presentPicker(make: () -> UIDocumentPickerViewController): List<NSURL>? =
    withContext(Dispatchers.Main) {
        val host = topViewController() ?: return@withContext null
        suspendCancellableCoroutine { continuation ->
            val picker = make()
            val delegate = DocumentDelegate(continuation)
            activeDelegate = delegate
            picker.delegate = delegate
            host.presentViewController(picker, animated = true, completion = null)
        }
    }

private suspend fun presentPhotoPicker(): List<PHPickerResult>? =
    withContext(Dispatchers.Main) {
        val host = topViewController() ?: return@withContext null
        suspendCancellableCoroutine { continuation ->
            val configuration = PHPickerConfiguration()
            configuration.selectionLimit = 0
            configuration.filter = PHPickerFilter.imagesFilter
            val picker = PHPickerViewController(configuration = configuration)
            val delegate = PhotoDelegate(continuation)
            activeDelegate = delegate
            picker.delegate = delegate
            host.presentViewController(picker, animated = true, completion = null)
        }
    }

private class DocumentDelegate(
    private val continuation: CancellableContinuation<List<NSURL>>,
) : NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>,
    ) = answer(didPickDocumentsAtURLs.filterIsInstance<NSURL>())

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) = answer(emptyList())

    private fun answer(urls: List<NSURL>) {
        activeDelegate = null
        if (continuation.isActive) continuation.resume(urls)
    }
}

private class PhotoDelegate(
    private val continuation: CancellableContinuation<List<PHPickerResult>>,
) : NSObject(),
    PHPickerViewControllerDelegateProtocol {
    override fun picker(
        picker: PHPickerViewController,
        didFinishPicking: List<*>,
    ) {
        activeDelegate = null
        picker.dismissViewControllerAnimated(true, completion = null)
        if (continuation.isActive) continuation.resume(didFinishPicking.filterIsInstance<PHPickerResult>())
    }
}

/** The controller on top of the front window, which is the one that can present. */
private fun topViewController(): UIViewController? {
    val windows =
        UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .flatMap { it.windows }
            .filterIsInstance<UIWindow>()
    var top = (windows.firstOrNull { it.isKeyWindow() } ?: windows.firstOrNull())?.rootViewController ?: return null
    while (true) top = top.presentedViewController ?: return top
}

private suspend fun loadPhoto(result: PHPickerResult): ByteArray? =
    suspendCancellableCoroutine { continuation ->
        result.itemProvider.loadDataRepresentationForTypeIdentifier(UTTypeImage.identifier) { data, _ ->
            if (continuation.isActive) continuation.resume(data?.toByteArray())
        }
    }

/** [bytes] as Capture takes them: a JPEG, PNG, GIF, BMP or SVG as it is, and anything else the device can read (HEIC) as a JPEG. */
private fun asPickedPicture(
    name: String,
    bytes: ByteArray,
): PickedFile {
    if (isPlainPicture(name, bytes)) return PickedFile(name, bytes)
    val jpeg = UIImage.imageWithData(bytes.toNSData())?.let { UIImageJPEGRepresentation(it, JPEG_QUALITY) }?.toByteArray()
    return if (jpeg == null) PickedFile(name, bytes) else PickedFile(name.substringBeforeLast('.') + ".jpg", jpeg)
}

private fun isPlainPicture(
    name: String,
    bytes: ByteArray,
): Boolean {
    if (name.lowercase().endsWith(".svg")) return true

    fun startsWith(vararg head: Int): Boolean = bytes.size >= head.size && head.indices.all { (bytes[it].toInt() and 0xFF) == head[it] }
    return startsWith(0xFF, 0xD8) || startsWith(0x89, 0x50, 0x4E, 0x47) || startsWith(0x47, 0x49, 0x46) || startsWith(0x42, 0x4D)
}

private suspend fun readUrl(url: NSURL): ByteArray? =
    withContext(Dispatchers.Default) {
        NSData.dataWithContentsOfURL(url)?.takeIf { it.length <= MAX_FILE_BYTES }?.toByteArray()
    }

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class)
private fun ByteArray.toNSData(): NSData = if (isEmpty()) NSData() else usePinned { NSData.dataWithBytes(it.addressOf(0), size.toULong()) }
