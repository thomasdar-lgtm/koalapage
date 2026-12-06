package com.koala.page

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Captures de contrôle des écrans (téléphone type S25). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xxhdpi")
class ScreenshotTest {
    private fun store(): Store {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ctx.getSharedPreferences("koalapage", 0).edit().clear().commit()
        return Store(ctx)
    }

    private fun shoot(name: String, setup: (MainActivity) -> Unit = {}) {
        val sc = ActivityScenario.launch(MainActivity::class.java)
        sc.onActivity { setup(it) }
        repeat(12) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(120) }
        sc.onActivity { a ->
            val v = a.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(bmp))
            val dir = File("build/shots").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        sc.close()
    }

    @Test fun vide() { store(); shoot("1-premier-lancement") }

    @Test fun historique() {
        val st = store()
        st.token = "github_pat_test"
        val now = System.currentTimeMillis()
        st.add(Sent("https://www.amazon.fr/dp/B0", "Écouteurs Bluetooth sans fil, réduction de bruit active, 40 h d'autonomie", "pages/a.md", now - 3 * 3600_000L, true))
        st.add(Sent("https://fr.aliexpress.com/item/1.html", "Autoradio Android 2 DIN pour VW Golf 5", "pages/b.md", now - 60_000L, true))
        shoot("2-accueil")
    }

    @Test fun reglages() {
        val st = store(); st.token = "github_pat_test"
        shoot("3-reglages") { it.app.screen = Screen.Settings }
    }
}
