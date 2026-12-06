package com.koala.page

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CaptureTest {
    @Test fun resultatJavascriptVersMarkdown() {
        val inner = JSONObject()
            .put("title", "Autoradio 2 DIN Golf 5")
            .put("url", "https://fr.aliexpress.com/item/1.html")
            .put("meta", org.json.JSONArray().put(org.json.JSONArray().put("og:title").put("Autoradio")))
            .put("ld", org.json.JSONArray().put("""{"@type":"Product","offers":{"price":"89.99"}}"""))
            .put("text", "# Autoradio\n\nPrix : 89,99 €")
            .put("links", org.json.JSONArray().put(org.json.JSONArray().put("Avis [4,8]").put("https://fr.aliexpress.com/r")))
            .toString()
        // Le WebView renvoie la chaîne JSON elle-même encodée en JSON
        val wrapped = org.json.JSONArray().put(inner).toString().removePrefix("[").removeSuffix("]")
        val p = Capture.parse(wrapped)
        assertEquals("Autoradio 2 DIN Golf 5", p.title)
        assertEquals(1, p.ld.size)
        val md = Capture.markdown(p, 0L, "x.jpg")
        assertTrue(md.startsWith("# Autoradio 2 DIN Golf 5\n"))
        assertTrue(md.contains("- og:title : Autoradio"))
        assertTrue(md.contains("\"price\": \"89.99\""))
        assertTrue(md.contains("Prix : 89,99 €"))
        assertTrue(md.contains("- [Avis [4,8)](https://fr.aliexpress.com/r)"))
        assertTrue(md.contains("Capture d'écran : x.jpg"))
    }
}
