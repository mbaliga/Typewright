// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.typewright.app.ios

import com.asoc.typewright.project.ProjectLocation
import com.asoc.typewright.project.StoreLookup
import com.asoc.typewright.project.StoreTreeWriter
import com.asoc.typewright.project.storage.IosStorageProvider
import com.asoc.typewright.ui.capture.CaptureFilePicker
import com.asoc.typewright.ui.capture.CaptureSource
import com.asoc.typewright.ui.capture.ExportOutcome
import com.asoc.typewright.ui.capture.FileExporter
import com.asoc.typewright.ui.capture.FilePickOutcome
import com.asoc.typewright.ui.capture.PickedFile
import com.asoc.typewright.ui.imports.FontFilePicker
import com.asoc.typewright.ui.imports.ImportDestination
import com.asoc.typewright.ui.imports.PickResult
import com.asoc.typewright.ui.ship.ShipChoice
import com.asoc.typewright.ui.ship.ShipTarget
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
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
import platform.UniformTypeIdentifiers.UTTypeFont
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypeSVG
import platform.darwin.NSObject
import platform.posix.memcpy
import kotlin.coroutines.resume

// The iPhone's and iPad's pickers: the system document picker, the photo picker and the "save to Files" sheet. Each asks the person, and
// nothing is read that they did not choose (law 3). Compile-verified only: none of this has run on a device (CLAUDE.md law 4).

/** "iPhone" or "iPad", as the person and the Files app call it. */
private val thisDevice: String get() = UIDevice.currentDevice.model

private const val NO_UFO_HERE: String =
    "the file picker here hands Typewright a copy of one file, not a folder it can keep working in. " +
        "Open the font file itself, or open the UFO on a desktop."

private const val NO_SCREEN: String = "There is no window to show the picker in."

/** The largest font or picture read into memory, 128 MB; it only stops a wrong file from filling memory. */
private const val MAX_FILE_BYTES: ULong = 134_217_728uL
private const val JPEG_QUALITY: Double = 0.92

/** "Open a font": the document picker, limited to fonts, answering a copy of the file. */
internal class IosFontFilePicker : FontFilePicker {
    override val canPickUfoFolder: Boolean get() = false
    override val ufoFolderUnavailableReason: String get() = NO_UFO_HERE

    override suspend fun pickUfoFolder(): PickResult = PickResult.Failed("A UFO folder can't be opened here: $NO_UFO_HERE")

    override suspend fun pickFont(): PickResult {
        val urls =
            presentPicker {
                UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeFont), asCopy = true)
            } ?: return PickResult.Failed(NO_SCREEN)
        val url = urls.firstOrNull() ?: return PickResult.Cancelled
        val name = url.lastPathComponent ?: "font"
        val bytes = readUrl(url) ?: return PickResult.Failed("“$name” could not be read, or is too large to be a font.")
        return PickResult.Font(name, bytes)
    }
}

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
        "Typewright will make the folder $folderName in its own Typewright Projects folder, which the Files app shows under On My $thisDevice."
}

/** Ship's folder: `Typewright Ship/<name>` beside the projects, so it too is in the Files app. */
internal class IosShipFolder(
    private val storage: IosStorageProvider,
) {
    suspend fun folderFor(folderName: String): ShipChoice {
        val documents = storage.projectsRoot.path.substringBeforeLast('/')
        val location = storage.createChild(ProjectLocation.FileSystem("$documents/$SHIP_FOLDER"), folderName)
        return when (val found = storage.storeFor(location)) {
            is StoreLookup.Available -> {
                val label = "On My $thisDevice › Typewright › $SHIP_FOLDER › ${found.store.displayName}"
                ShipChoice.Chosen(ShipTarget(label, StoreTreeWriter(found.store, label), withoutFontOk = true))
            }

            StoreLookup.Missing, StoreLookup.PermissionNeeded -> {
                ShipChoice.Failed("Typewright could not make the folder $folderName on this $thisDevice.")
            }
        }
    }

    private companion object {
        const val SHIP_FOLDER = "Typewright Ship"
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
