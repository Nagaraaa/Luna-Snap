package me.rhunk.snapenhance.ui.manager.pages.home

import android.content.pm.PackageManager
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.common.Constants
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.ui.util.OnLifecycleEvent

internal data class SnapchatVersion(
    val code: Long? = null,
    val name: String? = null,
    val failed: Boolean = false,
    val changed: Boolean = false
)

/** Ask Android about this one package. No app launch, account access or log collection. */
@Composable
internal fun RemoteSideContext.detectSnapchat(refresh: Int = 0): SnapchatVersion? {
    var result by remember { mutableStateOf<SnapchatVersion?>(null) }
    var resumed by remember { mutableIntStateOf(0) }
    OnLifecycleEvent { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumed++ }
    LaunchedEffect(resumed, refresh) {
        if (resumed == 0) return@LaunchedEffect
        result = null
        result = withContext(Dispatchers.IO) {
            val detected = try {
                @Suppress("DEPRECATION")
                val info = androidContext.packageManager.getPackageInfo(Constants.SNAPCHAT_PACKAGE_NAME, 0)
                val code = info.longVersionCode.takeIf { it > 0 }
                SnapchatVersion(code, info.versionName?.takeIf { it.isNotBlank() }, failed = code == null)
            } catch (_: PackageManager.NameNotFoundException) {
                SnapchatVersion()
            } catch (_: RuntimeException) {
                SnapchatVersion(failed = true)
            }
            detected.copy(changed = !detected.failed && detected.code != config.snapchatVersion)
        }
    }
    return result
}
