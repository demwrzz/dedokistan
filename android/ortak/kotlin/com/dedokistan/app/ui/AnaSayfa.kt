package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.Kullanici
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Calendar

@Composable
fun AnaSayfa(ben: Kullanici, git: (KesfetOgesi) -> Unit, sohbet: () -> Unit, cuzdan: () -> Unit) {
    var durum by remember { mutableStateOf<JSONObject?>(null) }
    LaunchedEffect(Unit) {
        while (true) {
            try { durum = Api.get("/api/durum") } catch (_: Exception) {}
            delay(30_000)
        }
    }
    val selam = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Günaydın"; in 12..17 -> "İyi günler"; in 18..22 -> "İyi akşamlar"; else -> "İyi geceler"
    }

    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.padding(20.dp).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                AvatarBalon(ben.avatar, 52, online = true)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text("$selam,", color = Soluk)
                    Text(ben.ad, fontSize = 24.sp, fontWeight = FontWeight.Black)
                }
            }
        }
        item {
            // Canlı istatistikler
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IstatKart("🟢", "Online", durum?.optInt("online"), Modifier.weight(1f))
                IstatKart("👥", "Üye", durum?.optInt("uye"), Modifier.weight(1f))
                IstatKart("🤖", "Sunucu", durum?.optInt("sunucu"), Modifier.weight(1f))
            }
        }
        item { YilbasiSayac(durum?.optLong("yilbasi")) }
        item {
            Kart(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = sohbet), renk = Mor.copy(alpha = .25f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💬", fontSize = 34.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Global sohbete katıl", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Uygulamadakiler ve Discord sunucusu aynı odada!", color = Soluk, fontSize = 13.sp)
                    }
                    Text("➜", fontSize = 22.sp)
                }
            }
        }
        item { CuzdanKarti(cuzdan) }
        item { Text("Hızlı erişim", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 10.dp)) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(KesfetOgesi.entries) { o ->
                    Column(
                        Modifier.width(96.dp).clip(RoundedCornerShape(20.dp)).background(o.renk.copy(alpha = .22f)).clickable { git(o) }.padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        KesfetIkon(o, 36.dp)
                        Spacer(Modifier.height(6.dp))
                        Text(o.ad, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
        item { Text("Piyasa", fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 20.dp, top = 22.dp, bottom = 10.dp)) }
        item { MiniPiyasa { git(KesfetOgesi.Kripto) } }
    }
}

@Composable
fun IstatKart(emoji: String, ad: String, deger: Int?, modifier: Modifier) {
    val sayi by animateIntAsState(deger ?: 0, tween(900, easing = FastOutSlowInEasing), label = "sayi")
    Kart(modifier) {
        Text(emoji, fontSize = 20.sp)
        Text(if (deger == null) "…" else "$sayi", fontSize = 24.sp, fontWeight = FontWeight.Black)
        Text(ad, color = Soluk, fontSize = 12.sp)
    }
}

@Composable
fun YilbasiSayac(hedef: Long?) {
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(1000); simdi = System.currentTimeMillis() / 1000 } }
    val h = hedef ?: run {
        val c = Calendar.getInstance(); c.set(c.get(Calendar.YEAR) + 1, 0, 1, 0, 0, 0); c.timeInMillis / 1000
    }
    val kalan = (h - simdi).coerceAtLeast(0)
    val t = rememberInfiniteTransition(label = "kar")
    val k by t.animateFloat(0f, 1f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "k")
    Kart(Modifier.padding(16.dp).fillMaxWidth(), renk = Yuzey2.copy(alpha = .9f)) {
        Box(Modifier.fillMaxWidth()) {
            Text("❄️", Modifier.align(Alignment.TopEnd).offset(y = (k * 30).dp), fontSize = 18.sp)
            Text("❄", Modifier.align(Alignment.TopEnd).padding(end = 34.dp).offset(y = (((k + .5f) % 1f) * 30).dp), fontSize = 14.sp, color = Soluk)
            Column {
                Text("🎄 Yılbaşına kalan", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(kalan / 86400 to "gün", kalan % 86400 / 3600 to "saat", kalan % 3600 / 60 to "dk", kalan % 60 to "sn").forEach { (v, a) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Arka.copy(alpha = .6f)).padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            AnimatedContent(v, transitionSpec = { slideInVertically { -it } + fadeIn() togetherWith slideOutVertically { it } + fadeOut() }, label = "rakam") {
                                Text("%02d".format(it), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Sari)
                            }
                            Text(a, color = Soluk, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPiyasa(tikla: () -> Unit) {
    val (d, tekrar) = rememberYukleyici { Api.get("/api/kripto/top").getJSONArray("coinler") }
    DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 56) }) { arr ->
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in 0 until minOf(5, arr.length())) {
                val c = arr.getJSONObject(i)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey.copy(alpha = .85f)).clickable(onClick = tikla).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ResimVeyaEmoji(c.optString("image"), "🪙", Modifier.size(32.dp).clip(androidx.compose.foundation.shape.CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.optString("name"), fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(c.optString("symbol"), color = Soluk, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(para(c.optDouble("usd")), fontWeight = FontWeight.Bold)
                        Text(yuzde(c.optDouble("ch").takeIf { !it.isNaN() }), color = yuzdeRenk(c.optDouble("ch").takeIf { !it.isNaN() }), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Ana sayfadaki kripto cüzdan butonu. */
@Composable
fun CuzdanKarti(ac: () -> Unit) {
    val var_ = com.dedokistan.app.cuzdan.Cuzdan.hesap != null
    LaunchedEffect(var_) { if (var_) runCatching { com.dedokistan.app.cuzdan.Cuzdan.yenile() } }
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF1E9E6A), Color(0xFF2F6BFF))))
            .clickable(onClick = ac).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("👛", fontSize = 34.sp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Kripto Cüzdanım", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            if (var_) {
                val c = com.dedokistan.app.cuzdan.Cuzdan
                Text(if (c.gizli) "••••" else if (c.toplam == 0.0) (if (c.tl) "0,00 ₺" else "$0,00") else if (c.tl) para(c.toplam, "₺") else para(c.toplam), fontWeight = FontWeight.Black, fontSize = 20.sp)
                if (!c.yedeklendi) Text("⚠️ Yedeklenmedi, dokun ve yedekle", color = Sari, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else Text("BTC, ETH, USDT… gönder, al, sakla. Anahtar sende!", color = Color.White.copy(alpha = .85f), fontSize = 13.sp)
        }
        Text("➜", fontSize = 22.sp)
    }
}
