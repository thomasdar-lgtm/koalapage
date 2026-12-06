package com.koala.page

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Dépôt des pages dans le dépôt GitHub privé, via l'API « contents ». */
class GitHub(private val token: String, private val repo: String) {

    private fun open(path: String, method: String): HttpURLConnection {
        val c = URL("https://api.github.com/repos/$repo$path").openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 15000; c.readTimeout = 60000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        return c
    }

    private fun body(c: HttpURLConnection): String =
        runCatching { (if (c.responseCode < 400) c.inputStream else c.errorStream)?.bufferedReader()?.readText() }.getOrNull() ?: ""

    private fun explain(code: Int, b: String): String = when (code) {
        401 -> "Jeton refusé (expiré ou mal copié)"
        403 -> "Jeton sans droit d'écriture sur $repo"
        404 -> "Dépôt $repo introuvable pour ce jeton"
        409, 422 -> "GitHub a refusé le fichier ($code)"
        else -> "GitHub : erreur $code " + runCatching { JSONObject(b).optString("message") }.getOrDefault("")
    }

    /** Vérifie que le jeton peut écrire dans le dépôt. Renvoie un message d'erreur, ou null si tout va bien. */
    suspend fun test(): String? = withContext(Dispatchers.IO) {
        val c = open("", "GET")
        try {
            val code = c.responseCode
            val b = body(c)
            if (code != 200) return@withContext explain(code, b)
            val perms = JSONObject(b).optJSONObject("permissions")
            if (perms != null && !perms.optBoolean("push")) "Jeton en lecture seule : il faut « Contents : Read and write »" else null
        } finally { c.disconnect() }
    }

    /** Crée le fichier `path` (il n'existe jamais : les noms sont horodatés). */
    suspend fun put(path: String, bytes: ByteArray, message: String) = withContext(Dispatchers.IO) {
        val c = open("/contents/$path", "PUT")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        val json = JSONObject().put("message", message).put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
        try {
            c.outputStream.use { it.write(json.toString().toByteArray()) }
            val code = c.responseCode
            val b = body(c)
            if (code !in 200..201) throw IllegalStateException(explain(code, b))
        } finally { c.disconnect() }
    }
}
