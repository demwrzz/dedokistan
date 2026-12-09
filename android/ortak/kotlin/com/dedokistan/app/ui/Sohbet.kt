package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import com.dedokistan.app.Mesaj
import com.dedokistan.app.harita
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SohbetEkrani(ben: Kullanici) {
    var sekme by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 10.dp)) {
            Text("Sohbet", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SekmeHap("Global", sekme == 0, 0) { sekme = 0 }
                SekmeHap("Mesajlar", sekme == 1, Sosyal.dmSayi) { sekme = 1 }
                SekmeHap("Arkadaşlar", sekme == 2, Sosyal.istekSayi) { sekme = 2 }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        Crossfade(sekme, animationSpec = tween(200), label = "sohbetSekme") { s ->
            when (s) {
                0 -> GlobalSohbet(ben)
                1 -> MesajlarListesi()
                else -> ArkadaslarEkrani()
            }
        }
    }
}

@Composable
private fun SekmeHap(metin: String, secili: Boolean, sayi: Int, onClick: () -> Unit) {
    Box(Modifier.padding(top = 4.dp, end = 6.dp)) {
        Hap(secili, metin, onClick = onClick)
        if (sayi > 0) Text(
            "$sayi", Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp).border(2.dp, Arka, CircleShape).clip(CircleShape).background(Pembe).padding(horizontal = 6.dp),
            color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun GlobalSohbet(ben: Kullanici) {
    val mesajlar = remember { mutableStateListOf<Mesaj>() }
    var yazi by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var gonderiyor by remember { mutableStateOf(false) }
    var ilkYukleme by remember { mutableStateOf(true) }
    val liste = rememberLazyListState()
    val kapsam = rememberCoroutineScope()

    fun ekle(yeni: List<Mesaj>) {
        val varOlan = mesajlar.map { it.id }.toHashSet()
        yeni.filter { it.id !in varOlan }.let { if (it.isNotEmpty()) mesajlar.addAll(it) }
    }

    // Sohbet ekrandayken bildirim gösterme, birikenleri temizle
    SohbetGorunurlukKancasi()

    // Yeni mesajları uzun yoklamayla çek: sunucu mesaj gelince anında cevap verir
    LaunchedEffect(Unit) {
        while (true) {
            val son = mesajlar.lastOrNull()?.id ?: 0
            try {
                val r = Api.get("/api/sohbet?sonra=$son&bekle=20").getJSONArray("mesajlar").harita(Mesaj::json)
                ekle(r)
                hata = null
                delay(if (son == 0L) 3000 else 250)
            } catch (e: ApiHata) { hata = e.message; delay(3000) }
            ilkYukleme = false
        }
    }
    LaunchedEffect(mesajlar.size) {
        if (mesajlar.isNotEmpty()) liste.animateScrollToItem(mesajlar.size - 1)
    }

    fun gonder() {
        val m = yazi.trim()
        if (m.isEmpty() || gonderiyor) return
        gonderiyor = true
        kapsam.launch {
            try {
                ekle(listOf(Mesaj.json(Api.post("/api/sohbet", JSONObject().put("metin", m)))))
                yazi = ""
            } catch (e: ApiHata) { hata = e.message } finally { gonderiyor = false }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.fillMaxWidth().background(Yuzey).padding(horizontal = 20.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (hata == null) Yesil else Kirmizi))
            Spacer(Modifier.width(6.dp))
            Text(if (hata == null) "Uygulama ve Discord aynı odada" else "Bağlantı yeniden kuruluyor…", color = Soluk, fontSize = 12.sp)
        }
        Box(Modifier.weight(1f)) {
            if (ilkYukleme && mesajlar.isEmpty()) YukleniyorListe(5, 54)
            else if (mesajlar.isEmpty()) BosDurum(Icons.Rounded.ChatBubbleOutline, "Henüz mesaj yok", "İlk mesajı sen yaz.", Modifier.align(Alignment.Center))
            LazyColumn(state = liste, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
                itemsIndexed(mesajlar, key = { _, m -> m.id }) { i, m ->
                    val onceki = mesajlar.getOrNull(i - 1)
                    val sonraki = mesajlar.getOrNull(i + 1)
                    // Aynı kişinin art arda (2 dk içinde) mesajları gruplanır
                    val grupBasi = onceki == null || onceki.yazar != m.yazar || onceki.ben != m.ben || m.zaman - onceki.zaman > 120
                    val grupSonu = sonraki == null || sonraki.yazar != m.yazar || sonraki.ben != m.ben || sonraki.zaman - m.zaman > 120
                    MesajBalonu(m, grupBasi, grupSonu, Modifier.animateItem(fadeInSpec = tween(220), placementSpec = spring(stiffness = Spring.StiffnessMediumLow)).padding(top = if (grupBasi) 10.dp else 2.dp))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Arka).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                Modifier.weight(1f).heightIn(min = 46.dp).clip(RoundedCornerShape(23.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(23.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (yazi.isEmpty()) Text("Mesaj yaz", color = Soluk2, fontSize = 15.sp)
                androidx.compose.foundation.text.BasicTextField(
                    yazi, { yazi = it.take(500) }, Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(color = Metin, fontSize = 15.sp), maxLines = 5,
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Pembe),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { gonder() }),
                )
            }
            Spacer(Modifier.width(8.dp))
            val aktif = yazi.isNotBlank() && !gonderiyor
            val arka by animateColorAsState(if (aktif) Mor else Yuzey2, tween(180), label = "g")
            val s by animateFloatAsState(if (aktif) 1f else .9f, spring(.5f, Spring.StiffnessMedium), label = "gs")
            Box(
                Modifier.size(46.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(arka)
                    .basilabilir(.88f, etkin = aktif, onClick = ::gonder),
                contentAlignment = Alignment.Center,
            ) {
                if (gonderiyor) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Arka)
                else Icon(Icons.Rounded.ArrowUpward, "Gönder", tint = if (aktif) Arka else Soluk2)
            }
        }
    }
}

private val saatFmt = SimpleDateFormat("HH:mm", Locale("tr"))

@Composable
fun MesajBalonu(m: Mesaj, grupBasi: Boolean = true, grupSonu: Boolean = true, modifier: Modifier = Modifier, isimGoster: Boolean = true) {
    val profil = Modifier.then(if (!m.ben && m.kaynak == "app") Modifier.clickableSade { Sosyal.ac(Ust.Profil(m.yazar)) } else Modifier)
    val buyuk = 20.dp; val kucuk = 6.dp
    val sekil = if (m.ben) RoundedCornerShape(buyuk, if (grupBasi) buyuk else kucuk, if (grupSonu) buyuk else kucuk, buyuk)
        else RoundedCornerShape(if (grupBasi) buyuk else kucuk, buyuk, buyuk, if (grupSonu) buyuk else kucuk)
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (m.ben) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!m.ben) {
            if (grupSonu) Box(profil) { AvatarBalon(m.avatar, 30) } else Spacer(Modifier.width(30.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.widthIn(max = 300.dp)) {
            if (!m.ben && grupBasi && isimGoster) Row(profil.padding(start = 12.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(m.yazar, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Soluk)
                if (m.kaynak == "discord") { Spacer(Modifier.width(6.dp)); Rozet("Discord", Color(0xFF8B93FF)) }
            }
            Row(
                Modifier.clip(sekil).background(if (m.ben) Mor else Yuzey2).padding(start = 13.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(m.metin, fontSize = 15.sp, color = if (m.ben) Arka else Metin, lineHeight = 20.sp, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(saatFmt.format(Date(m.zaman * 1000)), fontSize = 10.sp, color = if (m.ben) Arka.copy(alpha = .5f) else Soluk2, style = Rakam)
            }
        }
    }
}
