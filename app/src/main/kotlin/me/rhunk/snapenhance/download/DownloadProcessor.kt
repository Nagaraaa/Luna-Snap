package me.rhunk.snapenhance.download

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import com.google.gson.GsonBuilder
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.maintenance.Incident
import me.rhunk.snapenhance.bridge.DownloadCallback
import me.rhunk.snapenhance.common.Constants
import me.rhunk.snapenhance.common.ReceiversConfig
import me.rhunk.snapenhance.common.data.FileType
import me.rhunk.snapenhance.common.data.download.DownloadMediaType
import me.rhunk.snapenhance.common.data.download.DownloadMetadata
import me.rhunk.snapenhance.common.data.download.DownloadRequest
import me.rhunk.snapenhance.common.data.download.InputMedia
import me.rhunk.snapenhance.common.data.download.SplitMediaAssetType
import me.rhunk.snapenhance.common.util.snap.MediaDownloaderHelper
import me.rhunk.snapenhance.common.util.snap.RemoteMediaResolver
import me.rhunk.snapenhance.core.features.impl.downloader.decoder.AttachmentType
import me.rhunk.snapenhance.task.PendingTask
import me.rhunk.snapenhance.task.PendingTaskListener
import me.rhunk.snapenhance.task.Task
import me.rhunk.snapenhance.task.TaskStatus
import me.rhunk.snapenhance.task.TaskType
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult
import kotlin.coroutines.coroutineContext
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class DownloadedFile(
    val file: File,
    val fileType: FileType
)

/**
 * DownloadProcessor handles the download requests of the user
 */
@OptIn(ExperimentalEncodingApi::class)
class DownloadProcessor (
    private val remoteSideContext: RemoteSideContext,
    private val callback: DownloadCallback
) {

    private companion object {
        val publishLock = Any()
        val reservations = DownloadReservations()
    }

    private val translation by lazy {
        remoteSideContext.translation.getCategory("download_processor")
    }

    private val gson by lazy { GsonBuilder().setPrettyPrinting().create() }

    private fun fallbackToast(message: Any) {
        android.os.Handler(remoteSideContext.androidContext.mainLooper).post {
            Toast.makeText(remoteSideContext.androidContext, message.toString(), Toast.LENGTH_SHORT).show()
        }
    }

    private fun callbackOnSuccess(path: String) = runCatching {
        callback.onSuccess(path)
    }.onFailure {
        fallbackToast(it)
    }

    private fun callbackOnFailure(message: String, throwable: String? = null) = runCatching {
        callback.onFailure(message, throwable)
    }.onFailure {
        fallbackToast("$message\n$throwable")
    }

    private fun callbackOnProgress(message: String) = runCatching {
        callback.onProgress(message)
    }.onFailure {
        fallbackToast(it)
    }

    private fun newFFMpegProcessor(pendingTask: PendingTask) = FFMpegProcessor.newFFMpegProcessor(remoteSideContext, pendingTask)

    suspend fun saveMediaToGallery(pendingTask: PendingTask, inputFile: File, metadata: DownloadMetadata) {
        coroutineContext.ensureActive()

        runCatching {
            var fileType = FileType.fromFile(inputFile)

            if (fileType.isImage) {
                remoteSideContext.config.root.downloader.forceImageFormat.getNullable()?.let { format ->
                    val bitmap = BitmapFactory.decodeFile(inputFile.absolutePath) ?: throw Exception("Failed to decode bitmap")
                    @Suppress("DEPRECATION") val compressFormat = when (format) {
                        "png" -> Bitmap.CompressFormat.PNG
                        "jpg" -> Bitmap.CompressFormat.JPEG
                        "webp" -> Bitmap.CompressFormat.WEBP
                        else -> throw Exception("Invalid image format")
                    }

                    pendingTask.updateProgress("Converting image to $format")
                    inputFile.outputStream().use {
                        check(bitmap.compress(compressFormat, 100, it))
                    }
                    fileType = FileType.fromFile(inputFile)
                }
            }

            val fileName = metadata.outputPath.substringAfterLast("/") + "." + fileType.fileExtension

            val outputFolder = DocumentFile.fromTreeUri(remoteSideContext.androidContext, Uri.parse(remoteSideContext.config.root.downloader.saveFolder.get()))
                ?: throw Exception("Failed to open output folder")

            val outputFileFolder = metadata.outputPath.let {
                if (it.contains("/")) {
                    it.substringBeforeLast("/").split("/").fold(outputFolder) { folder, name ->
                        folder.findFile(name) ?: folder.createDirectory(name)!!
                    }
                } else {
                    outputFolder
                }
            }

            val resolver = remoteSideContext.androidContext.contentResolver
            val job = coroutineContext.job
            val active = { job.ensureActive() }
            val existing = outputFileFolder.findFile(fileName)
            if (existing != null && existing.length() == inputFile.length()) {
                pendingTask.updateProgress("Comparing existing media")
                val original = inputFile.inputStream().use { MediaCopy.digest(it, active) }
                val same = resolver.openInputStream(existing.uri)?.use {
                    original.contentEquals(MediaCopy.digest(it, active))
                } == true
                if (same) {
                    pendingTask.task.extra = existing.uri.toString()
                    pendingTask.success()
                    callbackOnFailure(translation["already_downloaded_toast"])
                    return
                }
            }

            // Only our newly created temporary document may be discarded on failure.
            active()
            val outputFile = checkNotNull(outputFileFolder.createFile(fileType.mimeType,
                ".luna-${java.util.UUID.randomUUID()}.part"))
            check(outputFile.uri != existing?.uri)
            try {
                pendingTask.updateProgress("Saving media to gallery")
                val expected = checkNotNull(resolver.openOutputStream(outputFile.uri)).use { output ->
                    inputFile.inputStream().use { MediaCopy.digest(it, active, output) }
                }
                checkNotNull(resolver.openInputStream(outputFile.uri)).use { MediaCopy.verify(expected, it, active) }
                synchronized(publishLock) {
                    active()
                    val name = MediaCopy.availableName(fileName) { outputFileFolder.findFile(it) != null }
                    check(outputFile.renameTo(name)) { "Provider cannot rename media" }
                }
            } catch (failure: Exception) {
                runCatching { outputFile.delete() }
                throw failure
            }

            pendingTask.task.extra = outputFile.uri.toString()
            pendingTask.success()

            runCatching {
                remoteSideContext.androidContext.sendBroadcast(Intent("android.intent.action.MEDIA_SCANNER_SCAN_FILE").apply {
                    data = outputFile.uri
                })
            }.onFailure {
                remoteSideContext.log.error("Failed to scan media file", it)
                callbackOnFailure(translation.format("failed_gallery_toast", "error" to it.toString()), it.message)
            }

            remoteSideContext.log.verbose("download complete")
            callbackOnSuccess(outputFile.name ?: fileName)
        }.onFailure { exception ->
            if (exception is CancellationException) {
                pendingTask.cancel()
                throw exception
            }
            remoteSideContext.maintenance.report(Incident.MEDIA)
            remoteSideContext.log.error("Failed to save media to gallery", exception)
            callbackOnFailure(translation.format("failed_gallery_toast", "error" to exception.toString()), exception.message)
            pendingTask.fail("Failed to save media to gallery")
        }
    }

    private fun createMediaTempFile(): File {
        return File.createTempFile("media", ".tmp")
    }

    private suspend fun downloadInputMedias(pendingTask: PendingTask, downloadRequest: DownloadRequest): Map<InputMedia, File> {
        val job = coroutineContext.job
        val downloadedMedias = mutableMapOf<InputMedia, File>()
        var totalSize = 1L
        val inputMediaDownloadedBytes = mutableMapOf<InputMedia, Long>()
        val inputMediaProgress = ConcurrentHashMap<InputMedia, String>()

        fun updateDownloadProgress() {
            pendingTask.updateProgress(
                inputMediaProgress.values.joinToString("\n"),
                progress = (inputMediaDownloadedBytes.values.sum() * 100 / totalSize.coerceAtLeast(1)).toInt().coerceIn(0, 100)
            )
        }

        try {
            downloadRequest.inputMedias.forEach { inputMedia ->
                fun setProgress(progress: String) {
                    inputMediaProgress[inputMedia] = progress
                    updateDownloadProgress()
                }

                fun handleInputStream(inputStream: InputStream, estimatedSize: Long = 0L) {
                    val temp = createMediaTempFile()
                    downloadedMedias[inputMedia] = temp
                    temp.apply {
                        val decryptedInputStream = (inputMedia.encryption?.decryptInputStream(inputStream) ?: inputStream).buffered()
                        val buffer = ByteArray(64 * 1024)
                        var read: Int
                        var totalRead = 0L
                        var nextUpdate = 0L

                        outputStream().use { outputStream ->
                            while (decryptedInputStream.read(buffer).also { read = it } != -1) {
                                job.ensureActive()
                                outputStream.write(buffer, 0, read)
                                totalRead += read
                                inputMediaDownloadedBytes[inputMedia] = totalRead
                                if (totalRead >= nextUpdate) {
                                    setProgress("${totalRead / 1024}KB/${estimatedSize / 1024}KB")
                                    nextUpdate = totalRead + 512 * 1024
                                }
                            }
                        }
                    }
                }

                job.ensureActive()
                when (inputMedia.type) {
                    DownloadMediaType.PROTO_MEDIA -> {
                        RemoteMediaResolver.downloadBoltMedia(Base64.UrlSafe.decode(inputMedia.content), decryptionCallback = { it }, resultCallback = { inputStream, length ->
                            totalSize += length
                            inputStream.use {
                                handleInputStream(it, estimatedSize = length)
                            }
                        })
                    }
                    DownloadMediaType.REMOTE_MEDIA -> {
                        with(URL(inputMedia.content).openConnection() as HttpURLConnection) {
                            requestMethod = "GET"
                            setRequestProperty("User-Agent", Constants.USER_AGENT)
                            connectTimeout = 15_000
                            readTimeout = 30_000
                            try {
                                connect()
                                totalSize += contentLengthLong.coerceAtLeast(0)
                                inputStream.use { handleInputStream(it, contentLengthLong.coerceAtLeast(0)) }
                            } finally {
                                disconnect()
                            }
                        }
                    }
                    DownloadMediaType.DIRECT_MEDIA -> {
                        val decoded = Base64.UrlSafe.decode(inputMedia.content)
                        totalSize += decoded.size.toLong()
                        handleInputStream(decoded.inputStream(), estimatedSize = decoded.size.toLong())
                    }
                    else -> {
                        File(inputMedia.content).inputStream().use {
                            totalSize += it.available().toLong()
                            handleInputStream(it, estimatedSize = it.available().toLong())
                        }
                    }
                }
            }
        } catch (failure: Exception) {
            downloadedMedias.values.forEach { it.delete() }
            throw failure
        }
        return downloadedMedias
    }

    private suspend fun downloadRemoteMedia(pendingTask: PendingTask, metadata: DownloadMetadata, downloadedMedias: Map<InputMedia, DownloadedFile>, downloadRequest: DownloadRequest) {
        downloadRequest.inputMedias.first().let { inputMedia ->
            val mediaType = inputMedia.type
            val media = downloadedMedias[inputMedia]!!

            if (!downloadRequest.isDashPlaylist) {
                if (inputMedia.attachmentType == AttachmentType.NOTE.key) {
                    remoteSideContext.config.root.downloader.forceVoiceNoteFormat.getNullable()?.let { format ->
                        val outputFile = File.createTempFile("voice_note", ".$format")
                        newFFMpegProcessor(pendingTask).execute(FFMpegProcessor.Request(
                            action = FFMpegProcessor.Action.CONVERSION,
                            inputs = listOf(media.file.absolutePath),
                            output = outputFile
                        ))
                        media.file.delete()
                        saveMediaToGallery(pendingTask, outputFile, metadata)
                        outputFile.delete()
                        return
                    }
                }

                saveMediaToGallery(pendingTask, media.file, metadata)
                media.file.delete()
                return
            }

            assert(mediaType == DownloadMediaType.REMOTE_MEDIA)

            val playlistXml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(media.file)
            val baseUrlNodeList = playlistXml.getElementsByTagName("BaseURL")
            for (i in 0 until baseUrlNodeList.length) {
                val baseUrlNode = baseUrlNodeList.item(i)
                val baseUrl = baseUrlNode.textContent
                baseUrlNode.textContent = "${RemoteMediaResolver.CF_ST_CDN_D}$baseUrl"
            }

            val dashOptions = downloadRequest.dashOptions!!

            val dashPlaylistFile = renameFromFileType(media.file, FileType.MPD)
            dashPlaylistFile.outputStream().use {
                TransformerFactory.newInstance().newTransformer().transform(DOMSource(playlistXml), StreamResult(it))
            }

            callbackOnProgress(translation.format("download_toast", "path" to dashPlaylistFile.nameWithoutExtension))
            val outputFile = File.createTempFile("dash", ".mp4")
            runCatching {
                newFFMpegProcessor(pendingTask).execute(FFMpegProcessor.Request(
                    action = FFMpegProcessor.Action.DOWNLOAD_DASH,
                    inputs = listOf(dashPlaylistFile.absolutePath),
                    output = outputFile,
                    startTime = dashOptions.offsetTime,
                    duration = dashOptions.duration
                ))
                saveMediaToGallery(pendingTask, outputFile, metadata)
            }.onFailure { exception ->
                if (coroutineContext.job.isCancelled) return@onFailure
                remoteSideContext.log.error("Failed to download dash media", exception)
                callbackOnFailure(translation.format("failed_processing_toast", "error" to exception.toString()), exception.message)
                pendingTask.fail("Failed to download dash media")
            }

            dashPlaylistFile.delete()
            outputFile.delete()
            media.file.delete()
        }
    }

    private fun renameFromFileType(file: File, fileType: FileType): File {
        val newFile = File(file.parentFile, file.nameWithoutExtension + "." + fileType.fileExtension)
        file.renameTo(newFile)
        return newFile
    }

    fun enqueue(downloadRequest: DownloadRequest, downloadMetadata: DownloadMetadata) {
        remoteSideContext.coroutineScope.launch {
            val key = downloadMetadata.mediaIdentifier
            if (!reservations.reserve(key)) {
                callbackOnFailure(translation["already_queued_toast"])
                return@launch
            }
            try {
                process(downloadRequest, downloadMetadata)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                remoteSideContext.maintenance.report(Incident.DOWNLOAD)
                callbackOnFailure(translation["failed_generic_toast"])
            } finally {
                reservations.release(key)
            }
        }
    }

    private suspend fun process(downloadRequest: DownloadRequest, downloadMetadata: DownloadMetadata) {
        val job = coroutineContext.job
        remoteSideContext.taskManager.getTaskByHash(downloadMetadata.mediaIdentifier)?.let { task ->
            remoteSideContext.log.debug("already queued or downloaded")

            if (task.status.isFinalStage()) {
                if (task.status != TaskStatus.SUCCESS) return@let
                // check if the media file has been deleted
                if (task.type == TaskType.DOWNLOAD) {
                    val outputFile = runCatching {
                        DocumentFile.fromSingleUri(remoteSideContext.androidContext, Uri.parse(task.extra))
                    }.getOrNull()

                    if (outputFile != null && !outputFile.exists()) {
                        return@let
                    }
                }
                callbackOnFailure(translation["already_downloaded_toast"], null)
            } else {
                callbackOnFailure(translation["already_queued_toast"], null)
            }
            return
        }

        remoteSideContext.log.debug("downloading media")
        val pendingTask = remoteSideContext.taskManager.createPendingTask(
            Task(
                type = TaskType.DOWNLOAD,
                title = downloadMetadata.downloadSource,
                author = downloadMetadata.mediaAuthor,
                hash = downloadMetadata.mediaIdentifier
            )
        ).apply {
            status = TaskStatus.RUNNING
            addListener(PendingTaskListener(onCancel = {
                job.cancel()
            }))
            updateProgress("Downloading...")
        }

        runCatching {
            if (downloadRequest.isAudioStream) {
                val streamUrl = downloadRequest.inputMedias.first().content
                val outputFile = File.createTempFile("audio_stream", ".mp3")
                try {
                    callbackOnProgress("Downloading audio stream")
                    pendingTask.updateProgress("Downloading audio stream")
                    newFFMpegProcessor(pendingTask).execute(FFMpegProcessor.Request(
                        action = FFMpegProcessor.Action.DOWNLOAD_AUDIO_STREAM,
                        inputs = listOf(streamUrl),
                        output = outputFile,
                        audioStreamFormat = downloadRequest.audioStreamFormat
                    ))
                    saveMediaToGallery(pendingTask, outputFile, downloadMetadata)
                } finally {
                    outputFile.delete()
                }
                return
            }

            //first download all input medias into cache
            val downloadedMedias = downloadInputMedias(pendingTask, downloadRequest).map {
                it.key to DownloadedFile(it.value, FileType.fromFile(it.value))
            }.toMap().toMutableMap()
            remoteSideContext.log.verbose("downloaded ${downloadedMedias.size} medias")

            var shouldMergeOverlay = downloadRequest.shouldMergeOverlay

            //if there is a zip file, extract it and replace the downloaded media with the extracted ones
            downloadedMedias.values.find { it.fileType == FileType.ZIP }?.let { zipFile ->
                val oldDownloadedMedias = downloadedMedias.toMap()
                downloadedMedias.clear()

                zipFile.file.inputStream().use { zipFileInputStream ->
                    MediaDownloaderHelper.getSplitElements(zipFileInputStream) { type, inputStream ->
                        createMediaTempFile().apply {
                            outputStream().use {
                                inputStream.copyTo(it)
                            }
                        }.also {
                            downloadedMedias[InputMedia(
                                type = DownloadMediaType.LOCAL_MEDIA,
                                content = it.absolutePath,
                                isOverlay = type == SplitMediaAssetType.OVERLAY
                            )] = DownloadedFile(it, FileType.fromFile(it))
                        }
                    }
                }

                oldDownloadedMedias.forEach { (_, value) ->
                    value.file.delete()
                }

                shouldMergeOverlay = true
            }

            if (shouldMergeOverlay) {
                assert(downloadedMedias.size == 2)
                val media = downloadedMedias.entries.first { !it.key.isOverlay }.value
                val overlayMedia = downloadedMedias.entries.first { it.key.isOverlay }.value

                val renamedMedia = renameFromFileType(media.file, media.fileType)
                val renamedOverlayMedia = renameFromFileType(overlayMedia.file, overlayMedia.fileType)
                val mergedOverlay: File = File.createTempFile("merged", ".mp4")
                runCatching {
                    callbackOnProgress(translation.format("processing_toast", "path" to media.file.nameWithoutExtension))

                    newFFMpegProcessor(pendingTask).execute(FFMpegProcessor.Request(
                        action = FFMpegProcessor.Action.MERGE_OVERLAY,
                        inputs = listOf(renamedMedia.absolutePath),
                        output = mergedOverlay,
                        overlay = renamedOverlayMedia
                    ))

                    saveMediaToGallery(pendingTask, mergedOverlay, downloadMetadata)
                }.onFailure { exception ->
                    if (coroutineContext.job.isCancelled) return@onFailure
                    remoteSideContext.log.error("Failed to merge overlay", exception)
                    callbackOnFailure(translation.format("failed_processing_toast", "error" to exception.toString()), exception.message)
                    pendingTask.fail("Failed to merge overlay")
                }

                mergedOverlay.delete()
                renamedOverlayMedia.delete()
                renamedMedia.delete()
                return
            }

            downloadRemoteMedia(pendingTask, downloadMetadata, downloadedMedias, downloadRequest)
        }.onFailure { exception ->
            if (exception is CancellationException || job.isCancelled) {
                pendingTask.cancel()
                return
            }
            remoteSideContext.maintenance.report(Incident.DOWNLOAD)
            pendingTask.fail("Failed to download media")
            remoteSideContext.log.error("Failed to download media", exception)
            callbackOnFailure(translation["failed_generic_toast"], exception.message)
        }
    }

    fun onReceive(intent: Intent) {
        val downloadMetadata = gson.fromJson(intent.getStringExtra(ReceiversConfig.DOWNLOAD_METADATA_EXTRA)!!, DownloadMetadata::class.java)
        val downloadRequest = gson.fromJson(intent.getStringExtra(ReceiversConfig.DOWNLOAD_REQUEST_EXTRA)!!, DownloadRequest::class.java)

        enqueue(downloadRequest, downloadMetadata)
    }
}
