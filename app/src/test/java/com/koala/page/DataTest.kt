package com.koala.page

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DataTest {
    @Test fun trouveAdressePartagee() {
        assertEquals("https://a.aliexpress.com/_mKx1abc", Links.find("Regarde ce produit sur AliExpress ! https://a.aliexpress.com/_mKx1abc"))
        assertEquals("https://amzn.eu/d/3xYz", Links.find("Écouteurs sans fil https://amzn.eu/d/3xYz."))
        assertNull(Links.find("aucune adresse ici"))
    }

    @Test fun normaliseSaisie() {
        assertEquals("https://amazon.fr", Links.normalize("amazon.fr"))
        assertEquals("https://www.leboncoin.fr/x", Links.normalize("https://www.leboncoin.fr/x"))
        assertTrue(Links.normalize("autoradio golf 5").startsWith("https://www.google.com/search?q=autoradio+golf+5"))
    }

    @Test fun nomDeFichier() {
        val t = java.util.Calendar.getInstance().apply { set(2026, 11, 6, 15, 3, 9) }.timeInMillis
        assertEquals(
            "pages/2026-12-06_150309_amazon-fr_ecouteurs-bluetooth-sans-fil-reduction-de-bruit",
            Links.basePath("https://www.amazon.fr/dp/B0", "Écouteurs Bluetooth sans fil – Réduction de bruit !", t),
        )
        assertEquals("page", Links.slug("!!!"))
    }

    @Test fun agentNettoye() {
        val ua = "Mozilla/5.0 (Linux; Android 15; SM-S931B Build/AP3A; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.6778.135 Mobile Safari/537.36"
        assertEquals("Mozilla/5.0 (Linux; Android 15; SM-S931B Build/AP3A) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.6778.135 Mobile Safari/537.36", Links.cleanAgent(ua))
    }
}
