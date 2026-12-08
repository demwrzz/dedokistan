package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.ui.text.TextStyle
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

    LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
        item {
            Row(Modifier.statusBarsPadding().padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 8.dp).belir(0), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(selam, color = Soluk, fontSize = 14.sp)
                    Text(ben.ad, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                AvatarBalon(ben.avatar, 44, online = true)
            }
        }
        item { CuzdanKarti(cuzdan, Modifier.belir(1)) }
        item {
            Kart(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().belir(2), ic = 0.dp) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    IstatKart("Online", durum?.optInt("online"), Modifier.weight(1f), nokta = Yesil)
                    Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Cizgi))
                    IstatKart("Üye", durum?.optInt("uye"), Modifier.weight(1f))
                    Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Cizgi))
                    IstatKart("Sunucu", durum?.optInt("sunucu"), Modifier.weight(1f))
                }
            }
        }
        item {
            Kart(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().belir(3), onClick = sohbet) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IkonKutusu({ Icon(Icons.Rounded.Forum, null, Modifier.size(20.dp), tint = Mavi) }, renk = Mavi.copy(alpha = .14f))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Global sohbet", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text("Uygulama ve Discord aynı odada", color = Soluk, fontSize = 13.sp)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Soluk2)
                }
            }
        }
        item { YilbasiSayac(durum?.optLong("yilbasi"), Modifier.belir(4)) }
        item { BolumBasligi("Hızlı erişim") }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(KesfetOgesi.entries) { i, o ->
                    Column(
                        Modifier.belir(i + 4, 30).width(84.dp).basilabilir { git(o) }.clip(RoundedCornerShape(18.dp)).background(Yuzey)
                            .border(1.dp, Cizgi, RoundedCornerShape(18.dp)).padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        KesfetIkon(o, 40.dp)
                        Spacer(Modifier.height(8.dp))
                        Text(o.ad, fontWeight = FontWeight.Medium, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        item {
            BolumBasligi("Piyasa") {
                TextButton({ git(KesfetOgesi.Kripto) }) { Text("Tümü", color = Soluk, fontSize = 13.sp) }
            }
        }
        item { MiniPiyasa { git(KesfetOgesi.Kripto) } }
    }
}

@Composable
fun IstatKart(ad: String, deger: Int?, modifier: Modifier, nokta: Color? = null) {
    Column(modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (deger == null) Parilti(Modifier.size(36.dp, 24.dp), RoundedCornerShape(6.dp))
        else KayanMetin("$deger", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold))
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (nokta != null) { Box(Modifier.size(6.dp).clip(CircleShape).background(nokta)); Spacer(Modifier.width(5.dp)) }
            Text(ad, color = Soluk, fontSize = 12.sp)
        }
    }
}

@Composable
fun YilbasiSayac(hedef: Long?, modifier: Modifier = Modifier) {
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) { while (true) { delay(1000 - System.currentTimeMillis() % 1000); simdi = System.currentTimeMillis() / 1000 } }
    val h = hedef ?: run {
        val c = Calendar.getInstance(); c.set(c.get(Calendar.YEAR) + 1, 0, 1, 0, 0, 0); c.timeInMillis / 1000
    }
    val kalan = (h - simdi).coerceAtLeast(0)
    Kart(modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Yılbaşına", color = Soluk, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Rozet("${Calendar.getInstance().get(Calendar.YEAR) + 1}", Sari)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            listOf(kalan / 86400 to "gün", kalan % 86400 / 3600 to "sa", kalan % 3600 / 60 to "dk", kalan % 60 to "sn").forEachIndexed { i, (v, a) ->
                if (i > 0) Spacer(Modifier.width(14.dp))
                KayanMetin("%02d".format(v), style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.5).sp))
                Text(a, color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
            }
        }
    }
}

@Composable
fun MiniPiyasa(tikla: () -> Unit) {
    val (d, tekrar) = rememberYukleyici { Api.get("/api/kripto/top").getJSONArray("coinler") }
    DurumGoster(d, tekrar, iskelet = { YukleniyorListe(3, 56) }) { arr ->
        Kart(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), ic = 0.dp) {
            for (i in 0 until minOf(5, arr.length())) {
                val c = arr.getJSONObject(i)
                val ch = c.optDouble("ch").takeIf { !it.isNaN() }
                if (i > 0) Box(Modifier.padding(start = 62.dp).fillMaxWidth().height(1.dp).background(Cizgi))
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = tikla).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ResimVeyaEmoji(c.optString("image"), "🪙", Modifier.size(32.dp).clip(CircleShape))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.optString("name"), fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(c.optString("symbol").uppercase(), color = Soluk, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(para(c.optDouble("usd")), fontWeight = FontWeight.Medium, style = Rakam)
                        Text(yuzde(ch), color = yuzdeRenk(ch), fontSize = 12.sp, style = Rakam)
                    }
                }
            }
        }
    }
}

/** Ana sayfadaki cüzdan kartı: toplam bakiye, kayan rakamlarla. */
@Composable
fun CuzdanKarti(ac: () -> Unit, modifier: Modifier = Modifier) {
    val c = com.dedokistan.app.cuzdan.Cuzdan
    val var_ = c.hesap != null
    LaunchedEffect(var_) { if (var_) runCatching { c.yenile() } }
    Kart(modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth(), renk = Yuzey, ic = 18.dp, onClick = ac) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.AccountBalanceWallet, null, Modifier.size(16.dp), tint = Soluk)
            Spacer(Modifier.width(6.dp))
            Text("Kripto cüzdan", color = Soluk, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Soluk2)
        }
        Spacer(Modifier.height(6.dp))
        if (var_) {
            val metin = when {
                c.gizli -> "••••••"
                c.tl -> para(c.toplam, "₺")
                else -> para(c.toplam)
            }
            KayanMetin(metin, style = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp))
            if (!c.yedeklendi) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Sari)); Spacer(Modifier.width(6.dp))
                Text("Yedeklenmedi · dokun ve yedekle", color = Sari, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            Text("Cüzdan oluştur", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text("BTC, ETH, SOL ve binlerce token. Anahtar sende.", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
