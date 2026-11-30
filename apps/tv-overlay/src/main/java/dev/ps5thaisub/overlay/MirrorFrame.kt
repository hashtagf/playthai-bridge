package dev.ps5thaisub.overlay

import org.json.JSONObject
import java.util.Base64
import java.nio.ByteBuffer

data class MirrorLayer(val x: Float, val y: Float, val width: Float, val height: Float, val png: ByteArray)
data class MirrorFrame(val aspect: Float, val duration: Long, val layers: List<MirrorLayer>) {
    companion object {
        fun parse(body: String): MirrorFrame {
            val obj = JSONObject(body)
            require(obj.keys().asSequence().toSet() == setOf("aspect", "duration_ms", "layers"))
            fun number(o: JSONObject, key: String): Double {
                require(o.get(key) is Number)
                return o.getDouble(key).also { require(it.isFinite()) }
            }
            val aspect = number(obj, "aspect"); require(aspect in 0.5..4.0)
            val duration = obj.get("duration_ms"); require(duration is Int || duration is Long)
            val ms = (duration as Number).toLong(); require(ms in 250..3000)
            val array = obj.getJSONArray("layers"); require(array.length() <= 8)
            var pixels = 0L
            val layers = (0 until array.length()).map { i ->
                val layer = array.getJSONObject(i)
                require(layer.keys().asSequence().toSet() == setOf("x", "y", "width", "height", "png"))
                val x = number(layer, "x"); val y = number(layer, "y")
                val w = number(layer, "width"); val h = number(layer, "height")
                require(x >= 0 && y >= 0 && w > 0 && h > 0 && x + w <= 1.00001 && y + h <= 1.00001)
                require(layer.get("png") is String)
                val encoded = layer.getString("png"); require(encoded.length <= 349528)
                val png = Base64.getDecoder().decode(encoded)
                require(png.size in 33..262144)
                require(png.take(8).toByteArray().contentEquals(byteArrayOf(-119,80,78,71,13,10,26,10)))
                val b = ByteBuffer.wrap(png)
                require(b.getInt(8) == 13 && b.getInt(12) == 0x49484452)
                val pw = b.getInt(16); val ph = b.getInt(20)
                require(pw in 1..5120 && ph in 1..2880)
                pixels += pw.toLong() * ph; require(pixels <= 2073600)
                MirrorLayer(x.toFloat(), y.toFloat(), w.toFloat(), h.toFloat(), png)
            }
            return MirrorFrame(aspect.toFloat(), ms, layers)
        }
    }
}
