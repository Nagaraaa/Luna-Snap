package me.rhunk.snapenhance.updates

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import me.rhunk.snapenhance.common.BuildConfig
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

internal enum class Transfer { IDLE, CHECKING, DOWNLOADING, SAVING }
internal enum class UpdateError { CHECK, DOWNLOAD, INTEGRITY, PACKAGE, SAVE }

internal class UpdateModel : ViewModel() {
    val installed = BuildConfig.VERSION_NAME
    private val currentVersion = Version.parse(installed)
    var releases by mutableStateOf<List<Release>?>(null)
        private set
    val newer get() = releases?.firstOrNull()?.takeIf { currentVersion != null && it.version > currentVersion }
    var transfer by mutableStateOf(Transfer.IDLE)
        private set
    var error by mutableStateOf<UpdateError?>(null)
        private set
    var progress by mutableIntStateOf(0)
        private set
    var saved by mutableStateOf(false)
        private set
    private var verified by mutableStateOf<File?>(null)
    val ready get() = verified != null
    private var job: Job? = null

    private fun runTask(operation: Transfer, failure: UpdateError, work: suspend () -> Unit) {
        if (transfer != Transfer.IDLE) return
        transfer = operation
        error = null
        job = viewModelScope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (_: UpdateRejected) {
                error = if (operation == Transfer.CHECKING) UpdateError.CHECK else UpdateError.INTEGRITY
            } catch (_: Exception) {
                error = failure
            } finally {
                transfer = Transfer.IDLE
            }
        }
    }

    fun checkNow() = runTask(Transfer.CHECKING, UpdateError.CHECK) {
        val feed = withContext(Dispatchers.IO) { GitHubReleases.list() }
        if (feed.firstOrNull() != newer) {
            discard()
            saved = false
        }
        releases = feed
    }

    fun cancel() {
        if (transfer == Transfer.DOWNLOADING) job?.cancel()
    }

    fun download(context: Context) {
        val release = newer ?: return
        val asset = release.asset ?: return
        val app = context.applicationContext
        runTask(Transfer.DOWNLOADING, UpdateError.DOWNLOAD) {
            progress = 0
            saved = false
            var temp: File? = null
            try {
                val valid = withContext(Dispatchers.IO) {
                    val file = File.createTempFile("luna-update-", ".apk", app.cacheDir)
                    temp = file
                    GitHubReleases.download(asset, file) { received ->
                        ensureActive()
                        val percent = (received * 100 / asset.size).toInt()
                        if (progress != percent) progress = percent
                    }
                    ensureActive()
                    matchesInstallation(app, file, release.version)
                }
                if (!valid) error = UpdateError.PACKAGE
                else {
                    verified = temp
                    temp = null
                }
            } finally {
                temp?.delete()
            }
        }
    }

    fun save(context: Context, target: Uri) {
        val apk = verified ?: return
        val resolver = context.applicationContext.contentResolver
        runTask(Transfer.SAVING, UpdateError.SAVE) {
            withContext(Dispatchers.IO) {
                require(target.scheme == "content")
                apk.inputStream().use { input ->
                    val output = resolver.openOutputStream(target, "wt") ?: throw IOException()
                    output.use { input.copyTo(it) }
                }
            }
            saved = true
            discard()
        }
    }

    fun noPicker() { error = UpdateError.SAVE }

    private fun discard() {
        verified?.delete()
        verified = null
    }

    override fun onCleared() = discard()
}

// Compare the installed identity in addition to the digest. Android still owns installation.
@Suppress("DEPRECATION")
private fun matchesInstallation(context: Context, file: File, version: Version): Boolean {
    val manager = context.packageManager
    val flags = PackageManager.GET_SIGNING_CERTIFICATES
    val local = manager.getPackageInfo(context.packageName, flags)
    val apk = manager.getPackageArchiveInfo(file.absolutePath, flags) ?: return false
    val signers = local.signingInfo?.apkContentsSigners?.toSet().orEmpty()
    if (signers.isEmpty() || signers != apk.signingInfo?.apkContentsSigners?.toSet()) return false
    if (apk.packageName != local.packageName || apk.versionName != version.toString() ||
        apk.longVersionCode <= local.longVersionCode) return false
    return ZipFile(file).use { zip ->
        zip.entries().asSequence().any { it.name.startsWith("lib/arm64-v8a/") && it.name.endsWith(".so") }
    }
}
