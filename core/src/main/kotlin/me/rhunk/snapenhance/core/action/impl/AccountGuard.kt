package me.rhunk.snapenhance.core.action.impl

import me.rhunk.snapenhance.core.ModContext
import me.rhunk.snapenhance.core.ui.menu.luna.validId

// Session values can change while a dialog or a batch is open. Do not rely on a lazy ID.
internal fun ModContext.activeAccount(): String? = runCatching {
    validId(androidContext.getSharedPreferences("user_session_shared_pref", 0).getString("key_user_id", null))
}.getOrNull()

internal class AccountGuard(private val initial: String?) {
    fun allows(current: String?, locked: Boolean = false): Boolean =
        !locked && initial != null && initial == current
}

internal fun ModContext.authorize(guard: AccountGuard, friendship: Boolean = false): Boolean {
    val locked = friendship && config.global.protectFriends.get()
    if (guard.allows(activeAccount(), locked)) return true
    shortToast(translation[if (locked) "luna_menu.locked" else "luna_menu.changed"])
    return false
}
