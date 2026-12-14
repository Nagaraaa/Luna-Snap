package me.rhunk.snapenhance.core.ui.menu.luna

import android.app.Activity
import android.content.Intent
import androidx.compose.runtime.*
import me.rhunk.snapenhance.common.Constants
import me.rhunk.snapenhance.common.ui.createChoiceDialog
import me.rhunk.snapenhance.core.ModContext
import me.rhunk.snapenhance.core.action.impl.activeAccount
import me.rhunk.snapenhance.core.features.impl.messaging.Messaging
import me.rhunk.snapenhance.core.features.impl.experiments.AppLock
import me.rhunk.snapenhance.core.features.impl.ui.ConversationToolbox

internal fun ModContext.menusLocked() = features.get(AppLock::class)?.menusLocked == true

internal class DockHost(private val context: ModContext) {
    private var visible by mutableStateOf(false)
    private var hidden = false
    private var panelOpen by mutableStateOf(false)

    fun refresh() {
        visible = !hidden && !context.isMainActivityPaused && context.config.userInterface.lunaDock.get() &&
            context.activeAccount() != null
    }

    private fun chat() = runCatching {
        validId(context.features.get(Messaging::class)?.openedConversationUUID?.toString())
    }.getOrNull()

    private fun ready(activity: Activity) =
        context.mainActivity === activity && !context.menusLocked() && !activity.isFinishing && !activity.isDestroyed &&
            !context.isMainActivityPaused && context.config.userInterface.lunaDock.get()

    @Composable
    fun Render(activity: Activity) {
        if (!visible || panelOpen || !ready(activity)) return
        val storage = remember(activity) { runCatching { MenuStorage(activity) }.getOrNull() } ?: return
        DockOrb(context.translation["luna_menu.dock"], storage.x, storage.y,
            onMove = { x, y -> runCatching { storage.place(x, y) } },
            onOpen = {
                if (ready(activity)) runCatching { show(activity, storage) }
                    .onFailure { context.shortToast(context.translation["luna_menu.unavailable"]) }
            })
    }

    private fun show(activity: Activity, storage: MenuStorage) {
        val owner = context.activeAccount() ?: return refresh()
        val atOpen = chat()
        val menu = GalleryMenuState { context.config }
        val key = atOpen?.takeIf { menu.mode() == GalleryMenuState.ASK }
            ?.let { Audience(owner, listOf(it)).key }
        val toolbox = context.features.get(ConversationToolbox::class)
        val hasTools = atOpen != null && toolbox?.hasTools(atOpen) == true
        val initial = storage.read(key)
        fun unchanged() = ready(activity) && owner == context.activeAccount() && atOpen == chat()

        createChoiceDialog(activity) { dialog ->
            if (!visible || !ready(activity)) {
                SideEffect { dialog.dismiss() }
                return@createChoiceDialog
            }
            var pinned by remember { mutableStateOf(storage.pin) }
            var editing by remember { mutableStateOf(false) }
            if (editing) {
                SendReview(context.translation::get, initial, canRemember = true,
                    onCancel = { editing = false }, editing = true,
                    confirm = { preset, keep ->
                        dialog.dismiss()
                        if (unchanged() && menu.mode() == GalleryMenuState.ASK) {
                            runCatching { storage.save(key, preset.takeIf { keep }) }
                                .onFailure { context.shortToast(context.translation["luna_menu.preset_error"]) }
                        } else context.shortToast(context.translation["luna_menu.changed"])
                    })
            } else {
                DockPanel(context.translation::get, pinned, initial,
                    onPin = {
                        pinned = it
                        runCatching { storage.pin = it }
                            .onFailure { context.shortToast(context.translation["luna_menu.preset_error"]) }
                    },
                    onOpen = { link ->
                        dialog.dismiss()
                        if (ready(activity) && owner == context.activeAccount()) {
                            runCatching {
                                activity.startActivity(Intent()
                                    .setClassName(Constants.SE_PACKAGE_NAME, "me.rhunk.snapenhance.ui.manager.MainActivity")
                                    .putExtra("route", link.route))
                            }.onFailure { context.shortToast(context.translation["luna_menu.unavailable"]) }
                        } else context.shortToast(context.translation["luna_menu.changed"])
                    },
                    onClose = { dialog.dismiss() },
                    onHide = { dialog.dismiss(); hidden = true; visible = false },
                    onPreset = if (key == null) null else ({ editing = true }),
                    onTools = if (!hasTools) null else ({
                        dialog.dismiss()
                        if (unchanged()) toolbox?.openToolbox()
                        else context.shortToast(context.translation["luna_menu.changed"])
                    }))
            }
        }.apply {
            setOnDismissListener { panelOpen = false }
            show()
            panelOpen = true
        }
    }
}
