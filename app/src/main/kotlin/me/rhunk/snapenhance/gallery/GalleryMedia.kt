package me.rhunk.snapenhance.gallery

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.FileProvider
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume

internal object GalleryMedia {
    private const val DAY_MS = 86_400_000L

    fun inspect(context: Context, uri: Uri): GalleryItem {
        require(uri.scheme == "content" && uri.authority != null)
        val resolver = context.contentResolver
        val type = resolver.getType(uri) ?: throw IOException()
        if (type == "video/mp4") {
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, uri)
                fun meta(key: Int) = reader.extractMetadata(key)?.toIntOrNull() ?: 0
                val width = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val height = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                val rotated = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) % 180 != 0
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0
                return GalleryItem(uri.toString(), type, if (rotated) height else width, if (rotated) width else height, duration)
            } finally {
                reader.release()
            }
        }
        require(type.startsWith("image/"))
        var result: GalleryItem? = null
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            result = GalleryItem(uri.toString(), info.mimeType, info.size.width, info.size.height, animated = info.isAnimated)
            decoder.setTargetSize(1, 1)
        }.recycle()
        return checkNotNull(result)
    }

    private fun photo(context: Context, item: GalleryItem, file: File) {
        val window = item.window
        val source = ImageDecoder.createSource(context.contentResolver, Uri.parse(item.uri))
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            require(info.size.width == item.width && info.size.height == item.height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            // Bound the cropped result, preserving the selected region for high-resolution sources.
            val k = minOf(window.width / 9, 160)
            val scale = k * 9.0 / window.width
            val left = (window.left * scale).toInt()
            val top = (window.top * scale).toInt()
            decoder.setTargetSize(maxOf(left + k * 9, (item.width * scale).toInt()),
                maxOf(top + k * 16, (item.height * scale).toInt()))
            decoder.crop = Rect(left, top, left + k * 9, top + k * 16)
        }
        try {
            val format = if (file.extension == "png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            file.outputStream().use { check(bitmap.compress(format, 95, it)) }
        } finally {
            bitmap.recycle()
        }
    }

    private suspend fun video(context: Context, item: GalleryItem, file: File) {
        val source = File.createTempFile("luna-video-", ".mp4", context.cacheDir)
        try {
            val coroutine = currentCoroutineContext()
            checkNotNull(context.contentResolver.openInputStream(Uri.parse(item.uri))).use { input ->
                source.outputStream().use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        coroutine.ensureActive()
                        val size = input.read(buffer)
                        if (size < 0) break
                        output.write(buffer, 0, size)
                    }
                }
            }
            val w = item.window
            val k = minOf(120, w.width / 9)
            val filters = "crop=${w.width}:${w.height}:${w.left}:${w.top},scale=${k*9}:${k*16},setsar=1"
            // The encoder guesses the duration of the last frame from the average frame rate.
            // Use the source end time for it, in the same 90 kHz time base as the encoder.
            val end = item.durationMs * 90
            val timing = "setts=duration='if(gt(NEXT_PTS,PTS),NEXT_PTS-PTS,if(gt($end,PTS),$end-PTS,DURATION))'"
            val args = arrayOf("-nostdin", "-loglevel", "error", "-y",
                "-protocol_whitelist", "file", "-f", "mov", "-i", source.absolutePath,
                "-map", "0:v:0", "-map", "0:a:0?", "-vf", filters, "-map_metadata", "-1",
                // Keep frame timestamps, including long still frames from Android screen recordings.
                "-fps_mode:v", "passthrough", "-enc_time_base:v", "1:90000", "-bf:v", "0", "-bsf:v", timing,
                "-c:v", "libx264", "-threads", "3", "-preset", "veryfast", "-crf", "19",
                "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart", file.absolutePath)
            val ok = suspendCancellableCoroutine<Boolean> { result ->
                val session = FFmpegKit.executeWithArgumentsAsync(args) { done ->
                    result.resume(ReturnCode.isSuccess(done.returnCode))
                }
                result.invokeOnCancellation { FFmpegKit.cancel(session.sessionId) }
            }
            check(ok && file.length() > 0)
        } finally {
            source.delete()
        }
    }

    private data class Stream(val uri: Uri, val mime: String)

    suspend fun share(context: Context, selection: List<GalleryItem>, progress: (Int) -> Unit): Intent {
        require(selection.isNotEmpty())
        val folder = context.cacheDir.resolve("shared-previews/gallery")
        val created = mutableListOf<File>()
        try {
            val cutoff = System.currentTimeMillis() - DAY_MS
            fun expire(dir: File, prefix: String) {
                dir.listFiles()?.filter { it.isFile && it.name.startsWith(prefix) && it.lastModified() < cutoff }
                    ?.forEach { it.delete() }
            }
            expire(folder, "luna-")
            expire(context.cacheDir, "luna-video-")
            val streams = selection.mapIndexed { index, item ->
                currentCoroutineContext().ensureActive()
                progress(index + 1)
                if (!item.cropped) {
                    val original = Uri.parse(item.uri)
                    checkNotNull(context.contentResolver.openFileDescriptor(original, "r")).close()
                    Stream(original, item.mime)
                } else {
                    val suffix = when {
                        item.video -> ".mp4"
                        item.mime == "image/jpeg" -> ".jpg"
                        else -> ".png"
                    }
                    check(folder.isDirectory || folder.mkdirs() || folder.isDirectory)
                    val output = File.createTempFile("luna-", suffix, folder)
                    created.add(output)
                    if (item.video) video(context, item, output) else photo(context, item, output)
                    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", output)
                    Stream(uri, checkNotNull(context.contentResolver.getType(uri)))
                }
            }
            currentCoroutineContext().ensureActive()
            val uris = ArrayList(streams.map { it.uri })
            val many = streams.size > 1
            return Intent(if (many) Intent.ACTION_SEND_MULTIPLE else Intent.ACTION_SEND).apply {
                type = shareType(streams.map { it.mime })
                if (many) putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                else putExtra(Intent.EXTRA_STREAM, uris.first())
                clipData = ClipData("Luna Snap", streams.map { it.mime }.distinct().toTypedArray(),
                    ClipData.Item(uris.first())).also { clip ->
                    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (failure: Throwable) {
            created.forEach { it.delete() }
            throw failure
        }
    }
}
