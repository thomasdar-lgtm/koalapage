package com.koala.page

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

enum class G { Back, Close, Gear, Reload, Send, Globe, Check, Trash, Key, Page, Go }

/** Icônes dessinées (grille 24×24). */
@Composable
fun Glyph(g: G, color: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 24f
        val st = Stroke(width = 2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * k, y * k)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = st.width, cap = StrokeCap.Round)
        fun path(fill: Boolean = false, block: Path.() -> Unit) =
            drawPath(Path().apply(block), color, style = if (fill) Fill else st)
        fun Path.m(x: Float, y: Float) = moveTo(x * k, y * k)
        fun Path.l(x: Float, y: Float) = lineTo(x * k, y * k)
        fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float) =
            drawArc(color, start, sweep, false, p(cx - r, cy - r), Size(2 * r * k, 2 * r * k), style = st)

        when (g) {
            G.Back -> path { m(15f, 5f); l(8f, 12f); l(15f, 19f) }
            G.Close -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            G.Go -> path { m(9f, 5f); l(16f, 12f); l(9f, 19f) }
            G.Gear -> {
                drawCircle(color, 3f * k, p(12f, 12f), style = st)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val c = Math.cos(a).toFloat(); val s = Math.sin(a).toFloat()
                    line(12f + 6f * c, 12f + 6f * s, 12f + 9f * c, 12f + 9f * s)
                }
                drawCircle(color, 6f * k, p(12f, 12f), style = st)
            }
            G.Reload -> { arc(12f, 12f, 7f, -60f, 300f); path { m(18.5f, 3.5f); l(18.5f, 8f); l(14f, 8f) } }
            G.Send -> { path { m(3f, 11f); l(21f, 3f); l(13f, 21f); l(11f, 13f); close() }; line(11f, 13f, 21f, 3f) }
            G.Globe -> {
                drawCircle(color, 9f * k, p(12f, 12f), style = st)
                line(3f, 12f, 21f, 12f)
                drawOval(color, p(8f, 3f), Size(8f * k, 18f * k), style = st)
            }
            G.Check -> path { m(5f, 12.5f); l(10f, 17.5f); l(19f, 7f) }
            G.Trash -> {
                line(4f, 7f, 20f, 7f)
                path { m(6f, 7f); l(7f, 20f); l(17f, 20f); l(18f, 7f) }
                path { m(9f, 7f); l(9f, 4f); l(15f, 4f); l(15f, 7f) }
            }
            G.Key -> { drawCircle(color, 4f * k, p(8f, 12f), style = st); line(12f, 12f, 21f, 12f); line(18f, 12f, 18f, 15f); line(15f, 12f, 15f, 14f) }
            G.Page -> {
                path { m(6f, 3f); l(14f, 3f); l(19f, 8f); l(19f, 21f); l(6f, 21f); close(); m(14f, 3f); l(14f, 8f); l(19f, 8f) }
                line(9f, 12f, 16f, 12f); line(9f, 16f, 14f, 16f)
            }
        }
    }
}

@Composable
fun IconBtn(g: G, tint: Color = Soft, size: Int = 44, bg: Color = Color.Transparent, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(size.dp).clip(CircleShape).background(bg).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Glyph(g, tint, (size * 0.5f).dp) }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, primary: Boolean = false, glyph: G? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val bg = if (primary) Yellow else CardHi
    val fg = if (primary) Navy else Color.White
    Row(
        modifier.clip(RoundedCornerShape(50)).background(if (enabled) bg else bg.copy(alpha = 0.4f))
            .then(if (primary) Modifier else Modifier.border(1.dp, Line, RoundedCornerShape(50)))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) { Glyph(glyph, fg, 18.dp); Spacer(Modifier.width(8.dp)) }
        Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
fun Logo(size: Int = 34) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 4).dp)).background(Yellow), contentAlignment = Alignment.Center) {
        Glyph(G.Page, Navy, (size * 0.62f).dp)
    }
}

@Composable
fun Gap(h: Int) = Spacer(Modifier.height(h.dp))
