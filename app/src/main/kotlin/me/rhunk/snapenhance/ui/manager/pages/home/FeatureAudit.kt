package me.rhunk.snapenhance.ui.manager.pages.home

import me.rhunk.snapenhance.common.config.impl.RootConfig
import me.rhunk.snapenhance.common.data.MessagingRuleType

internal enum class GalleryMode {
    OFF, ASK, SNAP, SAVEABLE, AUDIO, UNKNOWN;

    companion object {
        fun from(value: String?) = when (value) {
            null -> OFF
            "always_ask" -> ASK
            "SNAP" -> SNAP
            "SAVEABLE_SNAP" -> SAVEABLE
            "NOTE" -> AUDIO
            else -> UNKNOWN
        }
    }
}

// These are code review findings, independent of the selected Snapchat version.
internal enum class LegacyCheck(val path: String) {
    GALLERY("messaging.gallery_media_send_override"),
    PREVENT_SEND("messaging.prevent_message_sending"),
    VIDEO_LENGTH("global.bypass_video_length_restriction"),
    UNSAVEABLE("rules.unsaveable_messages"),
    STEALTH("rules.stealth");

    companion object {
        fun forPath(path: String) = entries.firstOrNull { it.path == path }
    }
}

internal enum class ModuleVisibility { DETECTED, NOT_VISIBLE, UNKNOWN }

internal enum class Finding {
    LOADING_DISABLED, UNKNOWN_MODE, AUTOMATIC_DURATION, SAVE_UNAVAILABLE, VIDEO_MENU_OFF,
    CAMERAS_OFF, OVERRIDDEN_RESOLUTION, SKIP_WITHOUT_BUTTON, DOWNLOAD_WITHOUT_PREVIEW,
    CAPTION_WITHOUT_PREVIEW, SAVE_WITHOUT_READ, UNSAVEABLE_UNAVAILABLE
}

internal data class FeatureAudit(
    val gallery: GalleryMode,
    val findings: List<Finding>
) {
    companion object {
        // Only the settings involved in these checks. Never export their values or apply a fix.
        fun inspect(root: RootConfig, loadingDisabled: Boolean): FeatureAudit {
            val messages = root.messaging
            val mode = GalleryMode.from(messages.galleryMediaSendOverride.getNullable())
            val camera = root.camera
            val notifications = messages.betterNotifications
            val issues = buildList {
                if (loadingDisabled) add(Finding.LOADING_DISABLED)
                if (mode == GalleryMode.UNKNOWN) add(Finding.UNKNOWN_MODE)
                if (mode == GalleryMode.SNAP) add(Finding.AUTOMATIC_DURATION)
                if (mode == GalleryMode.SAVEABLE) add(Finding.SAVE_UNAVAILABLE)
                if (mode == GalleryMode.OFF && root.experimental.mediaFilePicker.get()) add(Finding.VIDEO_MENU_OFF)
                if (camera.disableCameras.get().containsAll(listOf("front", "back"))) add(Finding.CAMERAS_OFF)
                // Lens-specific properties only exist after Camera.lateInit on Android.
                if (!camera.customResolution.getNullable().isNullOrBlank() && camera.properties.any { (key, value) ->
                    (key.name == "override_front_resolution" || key.name == "override_back_resolution") &&
                        !(value.getNullable() as? String).isNullOrBlank()
                }) add(Finding.OVERRIDDEN_RESOLUTION)
                if (messages.skipWhenMarkingAsSeen.get() && !messages.markSnapAsSeenButton.get()) {
                    add(Finding.SKIP_WITHOUT_BUTTON)
                }
                if (notifications.mediaPreview.get().isEmpty()) {
                    if (notifications.downloadButton.get()) add(Finding.DOWNLOAD_WITHOUT_PREVIEW)
                    if (notifications.mediaCaption.get()) add(Finding.CAPTION_WITHOUT_PREVIEW)
                }
                if (notifications.markAsReadAndSaveInChat.get() && !notifications.markAsReadButton.get()) {
                    add(Finding.SAVE_WITHOUT_READ)
                }
                if (root.rules.getRuleState(MessagingRuleType.UNSAVEABLE_MESSAGES) != null) {
                    add(Finding.UNSAVEABLE_UNAVAILABLE)
                }
            }
            return FeatureAudit(mode, issues)
        }
    }
}
