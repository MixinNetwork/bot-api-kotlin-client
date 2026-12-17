package one.mixin.bot.util

import com.google.gson.Gson
import okio.ByteString
import okio.ByteString.Companion.toByteString
import one.mixin.bot.blaze.BlazeMsg
import one.mixin.bot.extension.base64UrlOrStdDecode

fun encode(blazeMsg: BlazeMsg): ByteString {
    val data = Gson().toJson(blazeMsg)
    return encode(data)
}

fun encode(src: String): ByteString {
    return src.gzip()
}

fun decode(src: ByteString): String {
    return src.ungzip()
}

fun decodeAs(
    src: ByteString,
    decodeData: Boolean,
): BlazeMsg {
    val data = decode(src)
    println(data)
    val blazeMsg = Gson().fromJson(data, BlazeMsg::class.java)
    if (decodeData) {
        blazeMsg?.data?.let { msgData ->
            val raw = msgData.dataBase64 ?: msgData.data
            if (raw != null) {
                msgData.data = raw.base64UrlOrStdDecode().toByteString().utf8()
            }
        }
    }

    return blazeMsg
}
