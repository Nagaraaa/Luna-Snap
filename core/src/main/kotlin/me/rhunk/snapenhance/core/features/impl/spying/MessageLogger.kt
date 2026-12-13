package me.rhunk.snapenhance.core.features.impl.spying

import com.google.gson.JsonObject
import me.rhunk.snapenhance.bridge.logger.LoggedChatEdit
import me.rhunk.snapenhance.common.util.protobuf.ProtoReader
import me.rhunk.snapenhance.core.features.Feature

/** Compatibility surface for old menus. No event registration, database or stored messages. */
@Suppress("UNUSED_PARAMETER")
class MessageLogger : Feature("MessageLogger") {
    override fun init() = Unit
    val isEnabled get() = false
    fun isMessageDeleted(conversationId: String, clientMessageId: Long) = false
    fun deleteMessage(conversationId: String, clientMessageId: Long) = Unit
    fun getMessageObject(conversationId: String, clientMessageId: Long): JsonObject? = null
    fun getMessageProto(conversationId: String, clientMessageId: Long): ProtoReader? = null
    fun getChatEdits(conversationId: String, clientMessageId: Long): List<LoggedChatEdit> = emptyList()
}
