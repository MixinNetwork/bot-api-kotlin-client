package one.mixin.bot.vo

import com.google.gson.annotations.SerializedName
import one.mixin.bot.extension.base64UrlEncode
import one.mixin.bot.util.ConversationUtil.Companion.generateConversationId

data class MessageRequest @JvmOverloads constructor(
    @SerializedName("conversation_id")
    val conversationId: String,
    @SerializedName("recipient_id")
    val recipientId: String,
    @SerializedName("message_id")
    val messageId: String,
    @SerializedName("category")
    val category: String,
    @SerializedName("data_base64")
    val data: String,
    @SerializedName("representative_id")
    val representativeId: String? = null,
    @SerializedName("quote_message_id")
    val quoteMessageId: String? = null,
    @SerializedName("conversation_checksum")
    val conversationChecksum: String? = null,
)

fun generateTextMessageRequest(
    senderId: String,
    recipientId: String,
    messageId: String,
    text: String,
    representativeId: String? = null,
    quoteMessageId: String? = null,
    conversationChecksum: String? = null,
) = MessageRequest(
    generateConversationId(senderId, recipientId),
    recipientId,
    messageId,
    "PLAIN_TEXT",
    text.toByteArray().base64UrlEncode(),
    representativeId,
    quoteMessageId,
    conversationChecksum,
)
