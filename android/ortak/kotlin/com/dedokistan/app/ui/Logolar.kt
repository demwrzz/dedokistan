package com.dedokistan.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import kotlin.math.cos
import kotlin.math.sin

/** Valorant'ın "V" logosu (vektör, internet gerekmez). */
val ValorantLogo: ImageVector by lazy {
    val kirmizi = SolidColor(Color(0xFFFF4655))
    ImageVector.Builder("valorant", 24.dp, 24.dp, 100f, 100f).apply {
        path(fill = kirmizi) { moveTo(0f, 8f); lineTo(0f, 33f); lineTo(47f, 92f); lineTo(73f, 92f); close() }
        path(fill = kirmizi) { moveTo(100f, 8f); lineTo(56f, 63f); lineTo(82f, 63f); lineTo(100f, 40f); close() }
    }.build()
}

/** Roblox'un yatık kare logosu (vektör, internet gerekmez). */
val RobloxLogo: ImageVector by lazy {
    fun kare(yari: Float): List<Pair<Float, Float>> {
        val a = Math.toRadians(-16.0)
        return listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f).map { (x, y) ->
            val px = x * yari; val py = y * yari
            (50 + px * cos(a) - py * sin(a)).toFloat() to (50 + px * sin(a) + py * cos(a)).toFloat()
        }
    }
    ImageVector.Builder("roblox", 24.dp, 24.dp, 100f, 100f).apply {
        path(fill = SolidColor(Color.White), pathFillType = PathFillType.EvenOdd) {
            for (k in listOf(kare(40f), kare(11f))) {
                moveTo(k[0].first, k[0].second); k.drop(1).forEach { lineTo(it.first, it.second) }; close()
            }
        }
    }.build()
}

/** İnternetten resim; yüklenemezse emoji gösterir. */
@Composable
fun ResimVeyaEmoji(url: String?, emoji: String, modifier: Modifier, emojiBoyut: Int = 22, kirp: ContentScale = ContentScale.Fit) {
    if (url.isNullOrBlank()) {
        Box(modifier, contentAlignment = Alignment.Center) { Text(emoji, fontSize = emojiBoyut.sp) }
        return
    }
    SubcomposeAsyncImage(
        model = url, contentDescription = null, modifier = modifier, contentScale = kirp,
        error = { Box(Modifier, contentAlignment = Alignment.Center) { Text(emoji, fontSize = emojiBoyut.sp) } },
    )
}

@Composable
fun KesfetIkon(o: KesfetOgesi, boyut: Dp) {
    // Hepsi aynı dilde: renkli, yumuşak bir daire içinde tek renkli ikon
    Box(
        Modifier.size(boyut).clip(androidx.compose.foundation.shape.RoundedCornerShape(boyut * .3f)).background(o.renk.copy(alpha = .14f)),
        contentAlignment = Alignment.Center,
    ) { androidx.compose.material3.Icon(o.logo ?: o.ikon, o.ad, Modifier.size(boyut * .52f), tint = o.renk) }
}
