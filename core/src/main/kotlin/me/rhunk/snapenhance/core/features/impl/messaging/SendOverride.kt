package me.rhunk.snapenhance.core.features.impl.messaging

import me.rhunk.snapenhance.core.ui.menu.luna.GalleryMenuState
import me.rhunk.snapenhance.core.action.impl.activeAccount
import me.rhunk.snapenhance.core.ui.menu.luna.Audience
import me.rhunk.snapenhance.core.ui.menu.luna.MenuStorage
import me.rhunk.snapenhance.core.ui.menu.luna.SendDecision
import me.rhunk.snapenhance.core.ui.menu.luna.SendPreview
import me.rhunk.snapenhance.core.ui.menu.luna.SendReview
import me.rhunk.snapenhance.core.ui.menu.luna.menusLocked
import androidx.compose.runtime.SideEffect
import me.rhunk.snapenhance.core.ui.menu.luna.previewUri
import me.rhunk.snapenhance.core.ui.menu.luna.selectedDuration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WarningAmber
import me.rhunk.snapenhance.common.data.ContentType
import me.rhunk.snapenhance.common.ui.createChoiceDialog
import me.rhunk.snapenhance.common.util.protobuf.ProtoEditor
import me.rhunk.snapenhance.common.util.protobuf.ProtoReader
import me.rhunk.snapenhance.common.util.protobuf.ProtoWriter
import me.rhunk.snapenhance.core.event.events.impl.MediaUploadEvent
import me.rhunk.snapenhance.core.event.events.impl.NativeUnaryCallEvent
import me.rhunk.snapenhance.core.event.events.impl.SendMessageWithContentEvent
import me.rhunk.snapenhance.core.features.Feature
import me.rhunk.snapenhance.core.features.impl.experiments.MediaFilePicker
import me.rhunk.snapenhance.core.messaging.MessageSender
import me.rhunk.snapenhance.core.util.ktx.getObjectFieldOrNull
import java.util.Locale


class SendOverride : Feature("Send Override") {
    override fun init() {
        val stripMediaMetadata = context.config.messaging.stripMediaMetadata.get()
        var postSavePolicy: Int? = null

        // Register once. Settings reloads replace the root without rebuilding the features.
        val menu = GalleryMenuState { context.config }

        context.event.subscribe(MediaUploadEvent::class) { event ->
            if (!menu.needsUploadListener(stripMediaMetadata.isNotEmpty())) return@subscribe
            ProtoReader(event.localMessageContent.content!!).followPath(11, 5)?.let { snapDocPlayback ->
                event.onMediaUploaded { result ->
                    result.messageContent.content = ProtoEditor(result.messageContent.content!!).apply {
                        edit(11, 5) {
                            edit(1) {
                                edit(1) {
                                    snapDocPlayback.getVarInt(2, 99)?.let { customDuration ->
                                        remove(15)
                                        addVarInt(15, customDuration)
                                    }
                                    remove(27)
                                    remove(26)
                                    addBuffer(26, byteArrayOf())
                                }
                            }

                            // set back the original snap duration
                            snapDocPlayback.getByteArray(2)?.let {
                                val originalHasSound = firstOrNull(2)?.toReader()?.getVarInt(5)
                                remove(2)
                                addBuffer(2, it)

                                originalHasSound?.let { hasSound ->
                                    edit(2) {
                                        remove(5)
                                        addVarInt(5, hasSound)
                                    }
                                }
                            }
                        }

                        if (stripMediaMetadata.isNotEmpty()) {
                            when (result.messageContent.contentType) {
                                ContentType.SNAP, ContentType.EXTERNAL_MEDIA -> {
                                    edit(*(if (result.messageContent.contentType == ContentType.SNAP) intArrayOf(11) else intArrayOf(3, 3))) {
                                        if (stripMediaMetadata.contains("hide_caption_text")) {
                                            edit(5) {
                                                editEach(1) {
                                                    remove(2)
                                                }
                                            }
                                        }
                                        if (stripMediaMetadata.contains("hide_snap_filters")) {
                                            remove(9)
                                            remove(11)
                                        }
                                        if (stripMediaMetadata.contains("hide_extras")) {
                                            remove(13)
                                            edit(5, 1) {
                                                remove(2)
                                            }
                                        }
                                    }
                                }
                                ContentType.NOTE -> {
                                    if (stripMediaMetadata.contains("remove_audio_note_duration")) {
                                        edit(6, 1, 1) {
                                            remove(13)
                                        }
                                    }
                                    if (stripMediaMetadata.contains("remove_audio_note_transcript_capability")) {
                                        edit(6, 1) {
                                            remove(3)
                                        }
                                    }
                                }
                                else -> {}
                            }
                        }

                        edit(11, 5, 2) {
                            remove(99)
                        }
                    }.toByteArray()
                }
            }
        }

        context.event.subscribe(NativeUnaryCallEvent::class) { event ->
            if (postSavePolicy == null || menu.mode() == null) return@subscribe
            if (event.uri != "/messagingcoreservice.MessagingCoreService/CreateContentMessage") return@subscribe
            postSavePolicy?.let { savePolicy ->
                context.log.verbose("postSavePolicy=$savePolicy")
                event.buffer = ProtoEditor(event.buffer).apply {
                    edit(4) {
                        remove(7)
                        addVarInt(7, savePolicy)
                    }

                    // remove Keep Snaps in Chat ability
                    if (savePolicy == 1/* PROHIBITED */) {
                        edit(6, 9) {
                            remove(1)
                        }
                    }
                }.toByteArray()
            }
        }

        context.event.subscribe(SendMessageWithContentEvent::class) { event ->
            postSavePolicy = null
            val configOverrideType = menu.mode() ?: return@subscribe
            if (event.destinations.stories?.isNotEmpty() == true && event.destinations.conversations?.isEmpty() == true) return@subscribe
            val localMessageContent = event.messageContent
            //prevent story replies
            if (localMessageContent.contentType != ContentType.EXTERNAL_MEDIA && localMessageContent.instanceNonNull().getObjectFieldOrNull("mExternalContentMetadata")?.getObjectFieldOrNull("mContainsExternalContent") != true) return@subscribe

            val messageProtoReader = ProtoReader(localMessageContent.content ?: return@subscribe)
            if (messageProtoReader.contains(7)) return@subscribe

            event.canceled = true

            fun sendMedia(overrideType: String, snapDurationMs: Int?): Boolean {
                if (overrideType != "ORIGINAL" && (messageProtoReader.followPath(3)?.getCount(3) ?: 0) > 1) {
                    context.inAppOverlay.showStatusToast(
                        icon = Icons.Rounded.WarningAmber,
                        context.translation["gallery_media_send_override.multiple_media_toast"]
                    )
                    return false
                }

                when (overrideType) {
                    "SNAP", "SAVEABLE_SNAP" -> {
                        postSavePolicy = if (overrideType == "SAVEABLE_SNAP") 3 /* VIEW_SESSION */ else 1 /* PROHIBITED */

                        val extras = messageProtoReader.followPath(3, 3, 13)?.getBuffer()

                        if (localMessageContent.contentType != ContentType.SNAP) {
                            localMessageContent.content = ProtoWriter().apply {
                                from(11) {
                                    from(5) {
                                        from(1) {
                                            from(1) {
                                                addVarInt(2, 0)
                                                addVarInt(12, 0)
                                                addVarInt(15, 0)
                                            }
                                            addVarInt(6, 1)
                                        }
                                        from(2) {}
                                    }
                                    extras?.let {
                                        addBuffer(13, it)
                                    }
                                    from(22) {}
                                }
                            }.toByteArray()
                        }

                        localMessageContent.contentType = ContentType.SNAP
                        localMessageContent.content = ProtoEditor(localMessageContent.content!!).apply {
                            edit(11, 5, 2) {
                                arrayOf(6, 7, 8).forEach { remove(it) }
                                addVarInt(5, messageProtoReader.getVarInt(3, 3, 5, 2, 5) ?: messageProtoReader.getVarInt(11, 5, 2, 5) ?: 1)
                                // set snap duration
                                if (snapDurationMs != null) {
                                    addVarInt(8, snapDurationMs / 1000)
                                    if (snapDurationMs / 1000 <= 0) {
                                        addVarInt(99, snapDurationMs)
                                    }
                                } else {
                                    addBuffer(6, byteArrayOf())
                                }
                            }

                            // set app source
                            edit(11, 22) {
                                remove(4)
                                addVarInt(4, 5) // APP_SOURCE_CAMERA
                            }
                        }.toByteArray()
                    }
                    "NOTE" -> {
                        localMessageContent.contentType = ContentType.NOTE
                        localMessageContent.content =
                            MessageSender.audioNoteProto(
                                messageProtoReader.getVarInt(3, 3, 5, 1, 1, 15) ?: context.feature(MediaFilePicker::class).lastMediaDuration ?: 0,
                                Locale.getDefault().toLanguageTag()
                            )
                    }
                }

                return true
            }

            if (configOverrideType != GalleryMenuState.ASK) {
                if (sendMedia(configOverrideType, 10)) {
                    event.invokeOriginal()
                }
                return@subscribe
            }

            fun audience() = runCatching {
                val targets = event.destinations
                Audience(context.activeAccount(), targets.conversations.orEmpty().map { it.toString() },
                    targets.stories.orEmpty().size, targets.mPhoneNumbers.orEmpty().size)
            }.getOrNull()
            val recipients = audience()
            val decision = SendDecision(recipients)
            context.runOnUiThread {
                val activity = context.mainActivity
                if (activity == null || activity.isFinishing || activity.isDestroyed) {
                    context.log.warn("Gallery dialog unavailable: no active window")
                    context.shortToast(if (context.getConfigLocale().startsWith("fr"))
                        "Envoi annulé · Menu indisponible" else "Send cancelled · Menu unavailable")
                    return@runOnUiThread
                }
                val storage = runCatching { MenuStorage(activity) }.getOrNull()
                val key = recipients?.key
                val initial = storage?.read(key)
                val thumbnail = runCatching { previewUri(localMessageContent.localMediaReferences) }.getOrNull()
                createChoiceDialog(activity) { alertDialog ->
                    if (context.menusLocked()) {
                        SideEffect { decision.cancel(); alertDialog.dismiss() }
                        return@createChoiceDialog
                    }
                    SendReview(
                        text = context.translation::get, initial = initial,
                        canRemember = storage != null && key != null,
                        preview = {
                            SendPreview(context.translation::get, recipients?.count ?: 0, thumbnail) {
                                recipients?.chat?.let { chat ->
                                    context.database.getFeedEntryByConversationId(chat)?.let { entry ->
                                        entry.feedDisplayName ?: entry.friendDisplayName ?: entry.friendDisplayUsername
                                    }
                                }
                            }
                        },
                        onCancel = { decision.cancel(); alertDialog.dismiss() },
                        confirm = { choice, keep ->
                            if (context.menusLocked() || !decision.confirm(audience()) || context.mainActivity !== activity ||
                                activity.isFinishing || activity.isDestroyed || menu.mode() != GalleryMenuState.ASK) {
                                alertDialog.dismiss()
                                context.shortToast(context.translation["luna_menu.changed"])
                            } else {
                                alertDialog.dismiss()
                                if (sendMedia(choice.mode, selectedDuration(choice.mode, choice.duration))) {
                                    event.invokeOriginal()
                                    if (keep || initial != null) {
                                        runCatching { storage?.save(key, choice.takeIf { keep }) }
                                            .onFailure { context.shortToast(context.translation["luna_menu.preset_error"]) }
                                    }
                                }
                            }
                        }
                    )
                }.apply {
                    setOnCancelListener { decision.cancel() }
                    show()
                }
            }
        }
    }
}
