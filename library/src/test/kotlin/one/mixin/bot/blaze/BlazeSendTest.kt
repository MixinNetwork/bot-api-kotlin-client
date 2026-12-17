package one.mixin.bot.blaze

import com.google.gson.Gson
import com.google.gson.JsonParser
import okhttp3.Request
import okhttp3.WebSocket
import okio.ByteString
import one.mixin.bot.util.decode
import one.mixin.bot.util.decodeAs
import one.mixin.bot.util.encode
import one.mixin.bot.vo.Account
import one.mixin.bot.vo.User
import one.mixin.bot.vo.generateTextMessageRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BlazeSendTest {
    @Test
    fun `text sends UTF-8 in unpadded URL-safe data_base64`() {
        val socket = RecordingWebSocket()

        assertTrue(sendTextMsg(socket, "conversation", "recipient", "💿"))

        val request = socket.requests.single()
        assertEquals("CREATE_MESSAGE", request["action"].asString)
        val params = request.getAsJsonObject("params")
        assertEquals("PLAIN_TEXT", params["category"].asString)
        assertEquals("conversation", params["conversation_id"].asString)
        assertEquals("recipient", params["recipient_id"].asString)
        assertEquals("8J-Svw", params["data_base64"]?.asString)
        assertFalse(params.has("data"))
    }

    @Test
    fun `sending the same params twice preserves the caller payload`() {
        val socket = RecordingWebSocket()
        val params = MsgParam("message", conversionId = "conversation", data = "YWJj")

        repeat(2) {
            assertTrue(sendMsg(socket, Action.CREATE_MESSAGE, params))
            assertEquals("YWJj", params.data)
        }

        val payloads = socket.requests.map { it.getAsJsonObject("params")["data_base64"].asString }
        assertEquals(listOf("WVdKag", "WVdKag"), payloads)
    }

    @Test
    fun `empty data is sent and null data is omitted`() {
        val socket = RecordingWebSocket()
        val params = MsgParam("message", conversionId = "conversation", data = "")

        assertTrue(sendMsg(socket, Action.CREATE_MESSAGE, params))
        assertTrue(sendMsg(socket, Action.CREATE_MESSAGE, params.copy(data = null)))
        assertFalse(sendMsg(socket, Action.CREATE_MESSAGE, null))
        assertFalse(sendMsg(socket, Action.CREATE_MESSAGE, params.copy(conversionId = "")))

        val (empty, absent) = socket.requests.map { it.getAsJsonObject("params") }
        assertEquals("", empty["data_base64"]?.asString)
        assertFalse(empty.has("data"))
        assertFalse(absent.has("data_base64"))
        assertFalse(absent.has("data"))
        assertEquals(2, socket.requests.size)
    }

    @Test
    fun `ack and list retain their request shapes`() {
        val socket = RecordingWebSocket()

        assertTrue(sendAckMsg(socket, "message"))
        assertTrue(sendListPendingMsg(socket))

        val (ack, list) = socket.requests
        assertEquals("ACKNOWLEDGE_MESSAGE_RECEIPT", ack["action"].asString)
        assertEquals(
            JsonParser.parseString("""{"message_id":"message","status":"READ"}"""),
            ack.getAsJsonObject("params")
        )
        assertEquals("LIST_PENDING_MESSAGES", list["action"].asString)
        assertFalse(list.has("params"))
    }

    @Test
    fun `inbound data and data_base64 remain distinct`() {
        val bytes = encode("""{"id":"event","action":"CREATE_MESSAGE","data":{"data":"YWJj","data_base64":"YWJj"}}""")

        val message = requireNotNull(decodeAs(bytes, decodeData = true).data)

        assertEquals("abc", message.data)
        assertEquals("YWJj", message.dataBase64)
    }

    @Test
    fun `inbound data_base64 only decodes url-safe payload when data is absent`() {
        val bytes = encode("""{"id":"event","action":"CREATE_MESSAGE","data":{"data_base64":"8J-Svw"}}""")

        val message = requireNotNull(decodeAs(bytes, decodeData = true).data)

        assertEquals("💿", message.data)
        assertEquals("8J-Svw", message.dataBase64)
    }

    @Test
    fun `http MessageRequest uses data_base64 and optional conversation_checksum`() {
        val req = generateTextMessageRequest("sender", "recipient", "msg", "💿", conversationChecksum = "chk")
        val json = JsonParser.parseString(Gson().toJson(req)).asJsonObject

        assertEquals("8J-Svw", json["data_base64"]?.asString)
        assertEquals("chk", json["conversation_checksum"]?.asString)
        assertFalse(json.has("data"))
    }

    @Test
    fun `Account and User read pin_token_base64 without pin_token`() {
        val account = Gson().fromJson("""{"user_id":"u","session_id":"s","type":"user","identity_number":"1","relationship":"ME","phone":"","pin_token_base64":"8J-Svw","code_id":"c","code_url":"u","created_at":"t","receive_message_source":"E","has_pin":true,"accept_conversation_source":"E","accept_search_source":"E","has_emergency_contact":false,"fiat_currency":"USD","tip_key_base64":"","tip_counter":1,"has_safe":true}""", Account::class.java)
        val user = Gson().fromJson("""{"user_id":"u","session_id":"s","pin_token_base64":"8J-Svw","identity_number":"1","full_name":"n","avatar_url":"","created_at":"t"}""", User::class.java)

        assertEquals("8J-Svw", account.pinToken)
        assertEquals("8J-Svw", user.pinToken)
    }

    private class RecordingWebSocket : WebSocket {
        private val frames = mutableListOf<ByteString>()
        val requests get() = frames.map { JsonParser.parseString(decode(it)).asJsonObject }

        override fun send(bytes: ByteString): Boolean = frames.add(bytes)
        override fun request(): Request = error("Unexpected request")
        override fun queueSize(): Long = 0
        override fun send(text: String): Boolean = error("Expected a binary frame")
        override fun close(code: Int, reason: String?): Boolean = error("Unexpected close")
        override fun cancel() = error("Unexpected cancel")
    }
}
