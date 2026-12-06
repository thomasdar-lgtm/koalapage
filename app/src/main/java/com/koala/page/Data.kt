package com.koala.page

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Une page envoyée à Claude. */
data class Sent(val url: String, val title: String, val path: String, val time: Long, val shot: Boolean = false) {
    fun json(): JSONObject = JSONObject().put("url", url).put("title", title).put("path", path).put("time", time).put("shot", shot)

    companion object {
        fun of(o: JSONObject) = Sent(o.optString("url"), o.optString("title"), o.optString("path"), o.optLong("time"), o.optBoolean("shot"))
    }
}

/** Réglages et historique, rangés dans les préférences de l'appli (non sauvegardées dans le cloud). */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("koalapage", Context.MODE_PRIVATE)

    var token: String
        get() = p.getString("token", "") ?: ""
        set(v) = p.edit().putString("token", v.trim()).apply()

    var repo: String
        get() = p.getString("repo", null)?.takeIf { it.isNotBlank() } ?: DEFAULT_REPO
        set(v) = p.edit().putString("repo", v.trim().removePrefix("https://github.com/").trim('/')).apply()

    var shots: Boolean
        get() = p.getBoolean("shots", true)
        set(v) = p.edit().putBoolean("shots", v).apply()

    val ready get() = token.isNotBlank() && repo.contains('/')

    fun history(): List<Sent> {
        val a = runCatching { JSONArray(p.getString("history", "[]")) }.getOrElse { JSONArray() }
        return (0 until a.length()).map { Sent.of(a.getJSONObject(it)) }
    }

    fun add(s: Sent) = save(listOf(s) + history().filter { it.path != s.path })

    fun remove(s: Sent) = save(history().filter { it.path != s.path })

    private fun save(l: List<Sent>) {
        val a = JSONArray()
        l.take(200).forEach { a.put(it.json()) }
        p.edit().putString("history", a.toString()).commit()
    }

    companion object {
        const val DEFAULT_REPO = "thomasdar-lgtm/koalapage-data"
    }
}

object Links {
    private val URL_RE = Regex("""https?://[^\s"'<>]+""")

    /** Trouve l'adresse dans un texte partagé (« Regarde ça sur AliExpress : https://… »). */
    fun find(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val m = URL_RE.find(text) ?: return null
        return m.value.trimEnd('.', ',', ')', ']', '!', '?', ';')
    }

    /** Ce que l'utilisateur tape dans la barre : adresse complète, domaine seul, ou recherche. */
    fun normalize(input: String): String {
        val s = input.trim()
        find(s)?.let { return it }
        if (!s.contains(' ') && Regex("""^[\w-]+(\.[\w-]+)+(/.*)?$""").matches(s)) return "https://$s"
        return "https://www.google.com/search?q=" + java.net.URLEncoder.encode(s, "UTF-8")
    }

    fun host(url: String): String = runCatching { java.net.URI(url).host?.removePrefix("www.") }.getOrNull() ?: url

    /** Texte → morceau de nom de fichier : minuscules, sans accents, tirets. */
    fun slug(s: String, max: Int = 50): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return n.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(max).trim('-').ifEmpty { "page" }
    }

    /** Chemin dans le dépôt, sans extension : pages/2026-12-06_1503_amazon-fr_titre */
    fun basePath(url: String, title: String, time: Long): String {
        val d = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT).format(Date(time))
        return "pages/${d}_${slug(host(url), 30)}_${slug(title, 50)}"
    }

    /** Agent du WebView sans les marques « wv » / « Version/4.0 » que certains sites bloquent. */
    fun cleanAgent(ua: String): String = ua.replace("; wv)", ")").replace(Regex(""" Version/\d+(\.\d+)*"""), "")
}

fun fmtStamp(t: Long): String = SimpleDateFormat("dd/MM/yyyy 'à' HH'h'mm", Locale.FRENCH).format(Date(t))

fun ago(t: Long, now: Long = System.currentTimeMillis()): String {
    val m = (now - t) / 60000
    return when {
        m < 1 -> "à l'instant"
        m < 60 -> "il y a $m min"
        m < 24 * 60 -> "il y a ${m / 60} h"
        m < 7 * 24 * 60 -> "il y a ${m / 1440} j"
        else -> SimpleDateFormat("d MMM", Locale.FRENCH).format(Date(t))
    }
}
