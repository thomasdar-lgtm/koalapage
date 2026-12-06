package com.koala.page

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

sealed interface Screen {
    data object Home : Screen
    data object Settings : Screen
    data class Browse(val url: String, val fromShare: Boolean, val n: Long = System.nanoTime()) : Screen
}

class AppState(val ctx: Context, val close: () -> Unit) {
    val store = Store(ctx)
    val upd = UpdateState()
    var screen by mutableStateOf<Screen>(Screen.Home)
    var history by mutableStateOf(store.history())

    fun refresh() { history = store.history() }
    fun msg(s: String) = toast(ctx, s)

    fun open(url: String, fromShare: Boolean = false) { screen = Screen.Browse(url, fromShare) }

    fun handleIntent(i: Intent?) {
        if (i?.action != Intent.ACTION_SEND) return
        val url = Links.find(i.getStringExtra(Intent.EXTRA_TEXT)) ?: Links.find(i.getStringExtra(Intent.EXTRA_SUBJECT))
        if (url == null) msg("Aucune adresse internet dans ce partage") else open(url, fromShare = true)
    }
}

class MainActivity : ComponentActivity() {
    val app by lazy { AppState(applicationContext) { finishShare() } }

    /** Après un partage, on rend la main à l'appli d'origine. */
    private fun finishShare() {
        app.screen = Screen.Home
        moveTaskToBack(true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { KoalapageTheme { App(app) } }
        if (savedInstanceState == null) app.handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        app.handleIntent(intent)
    }
}

@Composable
fun App(app: AppState) {
    LaunchedEffect(Unit) { app.upd.info = runCatching { Updater.check() }.getOrNull() }
    Box(Modifier.fillMaxSize().background(BgBrush).safeDrawingPadding()) {
        when (val s = app.screen) {
            Screen.Home -> HomeScreen(app)
            Screen.Settings -> SettingsScreen(app)
            is Screen.Browse -> key(s.n) { BrowseScreen(app, s.url, s.fromShare) }
        }
    }
}

@Composable
fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Yellow, unfocusedBorderColor = Line, cursorColor = Yellow,
    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
    focusedLabelColor = Yellow, unfocusedLabelColor = Muted,
    focusedContainerColor = Card, unfocusedContainerColor = Card,
)

@Composable
fun HomeScreen(app: AppState) {
    var input by remember { mutableStateOf("") }
    fun go() { if (input.isNotBlank()) { app.open(Links.normalize(input)); input = "" } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Logo(38)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Koalapage", fontWeight = FontWeight.Black, fontSize = 24.sp)
                    Text("Les pages que Claude ne peut pas ouvrir", color = Muted, fontSize = 13.sp)
                }
                IconBtn(G.Gear) { app.screen = Screen.Settings }
            }
        }
        item { UpdateBanner(app.upd) }
        if (!app.store.ready) item {
            Column(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(Red.copy(alpha = 0.16f)).border(1.dp, Red.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
            ) {
                Text("Jeton GitHub manquant", fontWeight = FontWeight.Black, fontSize = 16.sp)
                Gap(4)
                Text("Sans lui, Koalapage ne peut pas déposer les pages pour Claude.", color = Soft, fontSize = 14.sp)
                Gap(12)
                Pill("Configurer", glyph = G.Key, primary = true) { app.screen = Screen.Settings }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input, onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Adresse ou recherche", color = Muted) },
                    leadingIcon = { Glyph(G.Globe, Muted, 20.dp) },
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { go() }),
                )
                Spacer(Modifier.width(10.dp))
                IconBtn(G.Go, tint = Navy, size = 54, bg = Yellow) { go() }
            }
        }
        item {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(G.Send, Yellow, 22.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    "Le plus simple : dans Chrome, Amazon ou AliExpress, appuie sur Partager puis Koalapage.",
                    color = Soft, fontSize = 13.sp,
                )
            }
        }
        item {
            Text(
                if (app.history.isEmpty()) "Aucune page envoyée pour l'instant" else "Envoyées à Claude",
                color = if (app.history.isEmpty()) Muted else Color.White,
                fontWeight = FontWeight.Black, fontSize = 17.sp,
                modifier = Modifier.padding(start = 18.dp, top = 22.dp, bottom = 8.dp),
            )
        }
        items(app.history, key = { it.path }) { s -> SentRow(app, s) }
    }
}

@Composable
fun SentRow(app: AppState, s: Sent) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card)
            .clickable { app.open(s.url) }.padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(CardHi), contentAlignment = Alignment.Center) {
            Glyph(G.Page, Yellow, 20.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${Links.host(s.url)} · ${ago(s.time)}${if (s.shot) " · avec capture" else ""}", color = Muted, fontSize = 12.sp, maxLines = 1)
        }
        IconBtn(G.Trash, tint = Muted, size = 40) { app.store.remove(s); app.refresh() }
    }
}

@Composable
fun SettingsScreen(app: AppState) {
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf(app.store.token) }
    var repo by remember { mutableStateOf(app.store.repo) }
    var shots by remember { mutableStateOf(app.store.shots) }
    var show by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var testing by remember { mutableStateOf(false) }

    fun save() { app.store.token = token; app.store.repo = repo; app.store.shots = shots }
    BackHandler { save(); app.screen = Screen.Home }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(G.Back) { save(); app.screen = Screen.Home }
            Text("Réglages", fontWeight = FontWeight.Black, fontSize = 22.sp)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Dépôt GitHub où Claude lit les pages", color = Muted, fontSize = 13.sp)
            Gap(8)
            OutlinedTextField(
                value = repo, onValueChange = { repo = it; status = null }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                label = { Text("Dépôt") },
            )
            Gap(12)
            OutlinedTextField(
                value = token, onValueChange = { token = it.trim(); status = null }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                label = { Text("Jeton GitHub") },
                placeholder = { Text("github_pat_…", color = Muted) },
                visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = { Text(if (show) "Masquer" else "Voir", color = Yellow, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { show = !show }.padding(10.dp)) },
            )
            Gap(6)
            Text("Jeton « Fine-grained », limité à ce dépôt, avec Contents : Read and write. Il reste sur ton téléphone.", color = Muted, fontSize = 12.sp)
            Gap(14)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(if (testing) "Test…" else "Tester la connexion", glyph = G.Check, enabled = !testing && token.isNotBlank()) {
                    save(); testing = true; status = null
                    scope.launch {
                        val err = runCatching { GitHub(token, app.store.repo).test() }.getOrElse { "Pas de connexion : ${it.message}" }
                        status = if (err == null) true to "Tout est prêt : Koalapage peut déposer les pages" else false to err
                        testing = false
                    }
                }
            }
            status?.let { (ok, text) ->
                Gap(10)
                Text(text, color = if (ok) Green else Red, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Gap(22)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card).padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Joindre une capture d'écran", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Le haut de la page, pour que Claude voie la mise en page", color = Muted, fontSize = 12.sp)
                }
                Switch(
                    checked = shots, onCheckedChange = { shots = it; app.store.shots = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = Navy, checkedTrackColor = Yellow, uncheckedTrackColor = CardHi),
                )
            }
            Gap(26)
            Text("Koalapage ${BuildConfig.VERSION_NAME}", color = Muted, fontSize = 12.sp)
        }
    }
}
