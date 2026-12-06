package dev.ps5thaisub.overlay

import org.json.JSONObject
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import java.nio.ByteBuffer

class MirrorTest {
    private fun layer(width: Int = 1, height: Int = 1): JSONObject {
        // Header fixture: renderer separately rejects invalid PNG pixel data.
        val bytes = ByteArray(33)
        byteArrayOf(-119,80,78,71,13,10,26,10).copyInto(bytes)
        ByteBuffer.wrap(bytes).putInt(8,13).putInt(12,0x49484452).putInt(16,width).putInt(20,height)
        return JSONObject().put("x",0.2).put("y",0.7).put("width",0.5).put("height",0.1)
            .put("png",Base64.getEncoder().encodeToString(bytes))
    }
    private fun frame(layers: JSONArray = JSONArray()) = JSONObject().put("aspect",16.0/9)
        .put("duration_ms",1500).put("layers",layers)
    @Test fun emptyFrameClearsAndPositionsArePreserved() {
        assertTrue(MirrorFrame.parse(frame().toString()).layers.isEmpty())
        val parsed = MirrorFrame.parse(frame(JSONArray().put(layer()).put(layer())).toString())
        assertEquals(2,parsed.layers.size); assertEquals(0.7f,parsed.layers[0].y,0.0001f)
    }
    @Test fun rejectsUnsafeGeometryAndImageDimensions() {
        val invalid = listOf(frame().put("duration_ms",60000), frame().put("aspect",10),
            frame(JSONArray().put(layer().put("x",0.9))),
            frame(JSONArray().put(layer().put("width",-1))),
            frame(JSONArray().put(layer(5120,2880))),
            frame(JSONArray().put(layer().put("png","invalid"))),
            frame(JSONArray((0..8).map { layer() })))
        for (body in invalid) {
            try { MirrorFrame.parse(body.toString()); fail("accepted unsafe frame") }
            catch (_: IllegalArgumentException) {}
        }
    }
    @Test fun endpointRequiresAuthAndReplacesWholeScene() {
        val token = "unit-test-token-24-characters"
        var received: MirrorFrame? = null
        CaptionServer(token,CaptionState { 0 },{},"127.0.0.1",0,onFrame={received=it}).use { server ->
            fun send(body: String, auth: String = token): Int {
                val c = URL("http://127.0.0.1:${server.localPort}/v1/frame").openConnection() as HttpURLConnection
                c.requestMethod="POST";c.doOutput=true;c.setRequestProperty("Authorization","Bearer $auth")
                c.setRequestProperty("Content-Type","application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
                val code=c.responseCode;c.disconnect();return code
            }
            assertEquals(401,send(frame().toString(),"wrong"));assertNull(received)
            assertEquals(202,send(frame(JSONArray().put(layer())).toString()))
            assertEquals(1,received!!.layers.size)
            assertEquals(202,send(frame().toString()));assertTrue(received!!.layers.isEmpty())
            assertEquals(400,send(frame().put("duration_ms",0).toString()))
        }
    }
}
