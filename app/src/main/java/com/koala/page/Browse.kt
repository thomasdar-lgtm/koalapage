package com.koala.page

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/** Exécute du JavaScript dans la page et attend le résultat (encodé en JSON par le WebView). */
suspend fun WebView.js(code: String): String = suspendCancellableCoroutine { c ->
    evaluateJavascript(code) { if (c.isActive) c.resume(it ?: "null") }
}

@SuppressLint("SetJavaScriptEnabled")
fun setupWebView(w: WebView, onProgress: (Int) -> Unit, onTitle: (String) -> Unit, onUrl: (String) -> Unit) {
    w.settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        loadWithOverviewMode = true
        useWideViewPort = true
        builtInZoomControls = true
        displayZoomControls = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = Links.cleanAgent(userAgentString ?: "")
    }
    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
        runCatching { WebSettingsCompat.setRequestedWithHeaderOriginAllowList(w.settings, emptySet()) }
    }
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(w, true)
    w.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val u = request.url.toString()
            if (u.startsWith("http://") || u.startsWith("https://")) return false
            // Les sites essaient d'ouvrir leur appli (intent://, market://) : on reste dans la page
            if (u.startsWith("intent:")) {
                runCatching { Intent.parseUri(u, Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url") }
                    .getOrNull()?.takeIf { it.startsWith("http") }?.let { view.loadUrl(it) }
            }
            return true
        }

        override fun onPageFinished(view: WebView, url: String?) {
            url?.let(onUrl)
            view.title?.let(onTitle)
            CookieManager.getInstance().flush()
        }
    }
    w.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) = onProgress(newProgress)
        override fun onReceivedTitle(view: WebView, title: String?) { title?.let(onTitle) }
    }
}

/** Capture de l'écran visible du WebView, en JPEG (largeur 1080 max). */
fun snapshot(w: WebView): ByteArray? = runCatching {
    if (w.width <= 0 || w.height <= 0) return null
    val bmp = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.translate(-w.scrollX.toFloat(), -w.scrollY.toFloat())
    w.draw(c)
    val out = if (bmp.width > 1080) Bitmap.createScaledBitmap(bmp, 1080, bmp.height * 1080 / bmp.width, true) else bmp
    ByteArrayOutputStream().also { out.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}.getOrNull()

@Composable
fun BrowseScreen(app: AppState, url: String, fromShare: Boolean) {
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("") }
    var current by remember { mutableStateOf(url) }
    var phase by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf<Sent?>(null) }

    fun leave() { if (fromShare) app.close() else app.screen = Screen.Home }

    BackHandler {
        val w = web
        if (phase != null) return@BackHandler
        if (done == null && w != null && w.canGoBack()) w.goBack() else leave()
    }

    fun send() {
        val w = web ?: return
        if (!app.store.ready) { app.msg("Ajoute d'abord ton jeton GitHub dans les réglages"); app.screen = Screen.Settings; return }
        scope.launch {
            try {
                phase = "Chargement de toute la page…"
                // On fait défiler pour déclencher les contenus chargés au fil du défilement (avis, détails…)
                for (i in 0 until 14) {
                    val moved = w.js("(function(){var y=window.scrollY;window.scrollBy(0,window.innerHeight);return window.scrollY>y})()")
                    delay(350)
                    if (moved != "true") break
                }
                w.js("window.scrollTo(0,0)")
                delay(600)
                phase = "Lecture de la page…"
                val page = Capture.parse(w.js(Capture.JS))
                val time = System.currentTimeMillis()
                val base = Links.basePath(page.url.ifBlank { current }, page.title, time)
                val shot = if (app.store.shots) snapshot(w) else null
                val shotName = shot?.let { base.substringAfterLast('/') + ".jpg" }
                val md = withContext(Dispatchers.Default) { Capture.markdown(page, time, shotName) }
                phase = "Envoi à Claude…"
                val gh = GitHub(app.store.token, app.store.repo)
                val msg = "Koalapage : ${page.title.ifBlank { Links.host(page.url) }}".take(120)
                if (shot != null) gh.put("$base.jpg", shot, msg)
                gh.put("$base.md", md.toByteArray(), msg)
                val s = Sent(page.url.ifBlank { current }, page.title.ifBlank { Links.host(current) }, "$base.md", time, shot != null)
                app.store.add(s)
                app.refresh()
                done = s
            } catch (e: Throwable) {
                app.msg("Échec : ${e.message ?: e.javaClass.simpleName}")
            } finally {
                phase = null
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Navy)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(G.Close) { leave() }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(title.ifBlank { "Chargement…" }, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(Links.host(current), color = Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconBtn(G.Reload) { web?.reload() }
            }
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                if (progress in 1..99) LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth(), color = Yellow, trackColor = Color.Transparent)
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).also { w ->
                        setupWebView(w, { progress = it }, { title = it }, { current = it })
                        w.loadUrl(url)
                        web = w
                    }
                },
                onRelease = { it.stopLoading(); it.destroy() },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
            Box(Modifier.fillMaxWidth().background(Navy2).padding(horizontal = 16.dp, vertical = 12.dp)) {
                val d = done
                if (d == null) {
                    Pill("Envoyer à Claude", Modifier.fillMaxWidth(), primary = true, glyph = G.Send, enabled = phase == null && progress >= 30) { send() }
                } else {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(Green), contentAlignment = Alignment.Center) { Glyph(G.Check, Navy, 20.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Envoyée à Claude", fontWeight = FontWeight.Black, fontSize = 16.sp)
                                Text("Dis-lui : « regarde ma dernière page Koalapage »", color = Soft, fontSize = 13.sp)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Pill("Renvoyer", Modifier.weight(1f)) { done = null }
                            Pill("Terminé", Modifier.weight(1f), primary = true) { leave() }
                        }
                    }
                }
            }
        }
        phase?.let { label ->
            Box(Modifier.fillMaxSize().background(Navy.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Card).padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CircularProgressIndicator(color = Yellow, strokeWidth = 3.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(label, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
