package me.rhunk.snapenhance.core.ui.menu.luna

import me.rhunk.snapenhance.common.config.impl.RootConfig

/** Resolve the current property once per decision. Never retain a property across reloads. */
internal class GalleryMenuState(private val current: () -> RootConfig) {
    companion object {
        const val ASK = "always_ask"
    }

    fun mode(): String? {
        val property = current().messaging.galleryMediaSendOverride
        return property.getNullable()?.takeIf { it in property.defaultValues.orEmpty() }
    }

    fun needsUploadListener(otherSettingActive: Boolean) = otherSettingActive || mode() != null
}
