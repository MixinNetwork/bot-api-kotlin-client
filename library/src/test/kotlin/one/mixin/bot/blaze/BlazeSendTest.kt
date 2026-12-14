package one.mixin.bot.blaze

import com.google.gson.JsonParser
import okhttp3.Request
import okhttp3.WebSocket
import okio.ByteString
import one.mixin.bot.util.decode
import one.mixin.bot.util.decodeAs
import one.mixin.bot.util.encode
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
