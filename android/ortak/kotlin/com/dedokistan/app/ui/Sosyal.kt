package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ================================ gezinti ================================ //

/** Sekmelerin üstünde açılan tam ekranlar (profil, özel mesaj, profil düzenleme). */
sealed class Ust {
    data class Profil(val ad: String) : Ust()
    data class Dm(val ad: String) : Ust()
    data object Duzenle : Ust()
    data class Kanal(val kid: Int, val ad: String, val sunucu: String, val global: Boolean, val sid: Int = 0) : Ust()
}

class Basari(val emoji: String, val ad: String, val aciklama: String)

object Sosyal {
    val yigin = mutableStateListOf<Ust>()
    var dmSayi by mutableIntStateOf(0)
    var istekSayi by mutableIntStateOf(0)
    /** Sunuculardaki okunmamış @bahsetmeler. */
    var bahsetmeSayi by mutableIntStateOf(0)
    val yeniRozetler = mutableStateListOf<Basari>()
    /** Profil değişince (düzenleme, arkadaşlık) ekranlar yeniden yüklensin diye artar. */
    var surum by mutableIntStateOf(0)

    fun ac(u: Ust) {
        if (yigin.lastOrNull() == u) return
        yigin.add(u)
    }
    fun geri() { if (yigin.isNotEmpty()) yigin.removeAt(yigin.lastIndex) }

    suspend fun sayaclariYenile() {
        try {
            val r = Api.get("/api/sayaclar", arkaPlan = true)
            dmSayi = r.optInt("dm"); istekSayi = r.optInt("istek")
            if (r.has("bahsetme")) bahsetmeSayi = r.optInt("bahsetme")
            r.optJSONArray("yeni_rozetler")?.harita { Basari(it.str("emoji"), it.str("ad"), it.str("aciklama")) }?.let { yeniRozetler.addAll(it) }
        } catch (_: Exception) {}
    }
}

/** Sekmelerin üstünde: açık profil/DM ekranları, sayaç yoklaması ve rozet bildirimi. */
@Composable
fun SosyalKatman(ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    LaunchedEffect(ben.id) {
        while (true) { Sosyal.sayaclariYenile(); delay(15_000) }
    }
    GeriTusu(Sosyal.yigin.isNotEmpty()) { Sosyal.geri() }
    val ust = Sosyal.yigin.lastOrNull()
    AnimatedContent(
        ust,
        transitionSpec = {
            val ileri = (targetState != null) && (initialState == null || Sosyal.yigin.size > 0)
            (slideInHorizontally(tween(320, easing = Vurgulu)) { if (ileri) it / 5 else -it / 5 } + fadeIn(tween(200))) togetherWith
                (slideOutHorizontally(tween(260, easing = Vurgulu)) { if (ileri) -it / 6 else it / 6 } + fadeOut(tween(140)))
        },
        label = "ust",
    ) { u ->
        if (u != null) Box(Modifier.fillMaxSize().background(Arka)) {
            when (u) {
                is Ust.Profil -> ProfilSayfasi(u.ad, ben, geri = Sosyal::geri)
                is Ust.Dm -> DmEkrani(u.ad, ben)
                Ust.Duzenle -> ProfilDuzenle(ben, benGuncelle)
                is Ust.Kanal -> KanalEkrani(u, ben)
            }
        }
    }
    RozetBildirimi()
}

/** Yeni rozet kazanınca üstten kayan kutlama kartı. */
@Composable
private fun RozetBildirimi() {
    val r = Sosyal.yeniRozetler.firstOrNull()
    LaunchedEffect(r) { if (r != null) { delay(4200); Sosyal.yeniRozetler.remove(r) } }
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 10.dp), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            r != null,
            enter = slideInVertically(spring(.6f, Spring.StiffnessMediumLow)) { -it * 2 } + fadeIn(),
            exit = slideOutVertically(tween(260)) { -it * 2 } + fadeOut(),
        ) {
            val g = r ?: Basari("", "", "")
            val salla = rememberInfiniteTransition(label = "s")
            val a by salla.animateFloat(-8f, 8f, infiniteRepeatable(tween(500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "a")
            Row(
                Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF3A2A06), Color(0xFF1B1B20))))
                    .border(1.dp, Sari.copy(alpha = .5f), RoundedCornerShape(22.dp))
                    .clickable { Sosyal.yeniRozetler.remove(r) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(g.emoji, fontSize = 30.sp, modifier = Modifier.graphicsLayer { rotationZ = a })
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Yeni rozet kazandın!", color = Sari, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(g.ad, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(g.aciklama, color = Soluk, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ================================ profil ================================ //

private val ayYil = SimpleDateFormat("MMMM yyyy", Locale("tr"))
private val gunAyYil = SimpleDateFormat("d MMMM yyyy", Locale("tr"))

/** Bir kullanıcının profili (kendi profilin de). Kapak, avatar, rozetler, arkadaşlık ve mesaj. */
@Composable
fun ProfilSayfasi(
    ad: String, ben: Kullanici, geri: (() -> Unit)? = null,
    altIcerik: @Composable ColumnScope.() -> Unit = {},
) {
    val (d, tekrar) = rememberYukleyici(ad, Sosyal.surum) { Api.get("/api/kullanici/${Api.q(ad)}") }
    val kapsam = rememberCoroutineScope()
    var islem by remember { mutableStateOf(false) }
    var secilenRozet by remember { mutableStateOf<JSONObject?>(null) }
    var arkadaslik by remember(d) { mutableStateOf((d as? Durum.Tamam)?.veri?.str("arkadaslik") ?: "") }

    fun arkadas(islemAdi: String) {
        if (islem) return
        islem = true
        kapsam.launch {
            try {
                arkadaslik = Api.post("/api/arkadas", JSONObject().put("ad", ad).put("islem", islemAdi)).str("arkadaslik")
                Sosyal.surum++; Sosyal.sayaclariYenile()
            } catch (_: ApiHata) {}
            islem = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        DurumGoster(d, tekrar, iskelet = { Column { Parilti(Modifier.fillMaxWidth().height(190.dp), RoundedCornerShape(0.dp)); YukleniyorListe(3, 70) } }) { p ->
            val kendi = p.optBoolean("ben")
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                // ---- kapak + avatar
                Box(Modifier.fillMaxWidth().height(250.dp)) {
                    KapakCizimi(p.str("kapak"), Modifier.fillMaxWidth().height(190.dp))
                    Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.verticalGradient(listOf(Color(0x33000000), Color.Transparent, Arka.copy(alpha = .6f)))))
                    Box(Modifier.align(Alignment.BottomStart).padding(start = 20.dp)) {
                        val nefes = rememberInfiniteTransition(label = "n")
                        val s by nefes.animateFloat(1f, 1.03f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
                        Box(
                            Modifier.graphicsLayer { scaleX = s; scaleY = s }.size(104.dp).clip(CircleShape).background(Arka).padding(4.dp)
                                .clip(CircleShape).background(Yuzey3),
                            contentAlignment = Alignment.Center,
                        ) { Text(p.str("avatar"), fontSize = 52.sp) }
                        val pv = p.str("varlik").ifBlank { if (p.optBoolean("online")) "cevrimici" else "cevrimdisi" }
                        if (pv != "cevrimdisi" && pv != "gorunmez") VarlikNoktasi(pv, 26.dp, Arka, Modifier.align(Alignment.BottomEnd).padding(4.dp))
                        if (KisTemasi.acik) Text("🎅", fontSize = 30.sp, modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-10).dp).graphicsLayer { rotationZ = 18f })
                    }
                    Row(Modifier.statusBarsPadding().padding(8.dp).fillMaxWidth()) {
                        if (geri != null) YuvarlakDugme(Icons.AutoMirrored.Rounded.ArrowBack, "Geri", geri)
                        Spacer(Modifier.weight(1f))
                        if (kendi) YuvarlakDugme(Icons.Rounded.Edit, "Düzenle") { Sosyal.ac(Ust.Duzenle) }
                    }
                }
                // ---- isim, durum, bio
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.str("ad"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (p.optInt("id") <= 10) { Spacer(Modifier.width(8.dp)); Rozet("Kurucu üye", Sari) }
                    }
                    if (p.str("durum").isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(p.str("durum"), Modifier.clip(CircleShape).background(Yuzey2).border(1.dp, Cizgi, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp), fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    val pv2 = p.str("varlik").ifBlank { if (p.optBoolean("online")) "cevrimici" else "cevrimdisi" }
                    Text(
                        when (pv2) {
                            "cevrimdisi", "gorunmez" -> "Son görülme: ${once(p.optLong("son_gorulme"))}"
                            "cevrimici" -> "Şu an çevrimiçi"
                            else -> Varlik.ad(pv2)
                        },
                        color = if (pv2 == "cevrimdisi" || pv2 == "gorunmez") Soluk else Varlik.renk(pv2), fontSize = 13.sp,
                    )
                    if (p.str("bio").isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(p.str("bio"), fontSize = 15.sp, lineHeight = 21.sp)
                    }
                    Spacer(Modifier.height(16.dp))
                    // ---- sayılar
                    val rozetler = p.optJSONArray("rozetler")?.harita { it }.orEmpty()
                    val kazanilan = rozetler.count { it.optBoolean("kazanildi") }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Yuzey).border(1.dp, Cizgi, RoundedCornerShape(18.dp)).height(IntrinsicSize.Min)) {
                        Sayi("${p.optInt("mesaj_sayisi")}", "Mesaj", Modifier.weight(1f))
                        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Cizgi))
                        Sayi("${p.optInt("arkadas_sayisi")}", "Arkadaş", Modifier.weight(1f))
                        Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = 14.dp).background(Cizgi))
                        Sayi("$kazanilan/${p.optInt("rozet_toplam")}", "Rozet", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${ayYil.format(Date(p.optLong("olusturma") * 1000))}'den beri üye", color = Soluk2, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp))
                    Spacer(Modifier.height(14.dp))
                    // ---- düğmeler
                    if (kendi) {
                        OutlinedButton({ Sosyal.ac(Ust.Duzenle) }, Modifier.fillMaxWidth().height(46.dp), shape = CircleShape) {
                            Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Profili düzenle")
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ArkadaslikDugmesi(arkadaslik, islem, Modifier.weight(1f), ::arkadas)
                            OutlinedButton({ Sosyal.ac(Ust.Dm(p.str("ad"))) }, Modifier.weight(1f).height(46.dp), shape = CircleShape) {
                                Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Mesaj")
                            }
                        }
                    }
                    // ---- rozetler
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Rozetler", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
                        Text("$kazanilan kazanıldı", color = Soluk, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    if (rozetler.isEmpty()) Text("Henüz rozet yok.", color = Soluk, fontSize = 14.sp)
                    rozetler.chunked(3).forEachIndexed { si, satir ->
                        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            satir.forEachIndexed { i, r -> RozetKutusu(r, Modifier.weight(1f).belir(si * 3 + i)) { secilenRozet = r } }
                            repeat(3 - satir.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                altIcerik()
            }
        }
    }
    secilenRozet?.let { r ->
        AlertDialog(
            onDismissRequest = { secilenRozet = null },
            confirmButton = { TextButton({ secilenRozet = null }) { Text("Tamam", color = Metin) } },
            icon = { Text(r.str("emoji"), fontSize = 44.sp, modifier = Modifier.graphicsLayer { alpha = if (r.optBoolean("kazanildi")) 1f else .4f }) },
            title = { Text(r.str("ad"), textAlign = TextAlign.Center) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(r.str("aciklama"), color = Soluk, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    if (r.optBoolean("kazanildi")) Text("🏆 ${gunAyYil.format(Date(r.optLong("zaman") * 1000))} tarihinde kazanıldı", fontSize = 13.sp, color = Sari)
                    else if (!r.isNull("hedef")) Text("İlerleme: ${r.optInt("ilerleme")} / ${r.optInt("hedef")}", fontSize = 13.sp)
                    else Text("Henüz kazanılmadı", fontSize = 13.sp, color = Soluk2)
                }
            },
            containerColor = Yuzey2,
        )
    }
}

@Composable
private fun YuvarlakDugme(ikon: androidx.compose.ui.graphics.vector.ImageVector, aciklama: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color(0x66000000)).basilabilir(.9f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(ikon, aciklama, tint = Color.White, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun Sayi(deger: String, ad: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        KayanMetin(deger, style = androidx.compose.ui.text.TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold))
        Text(ad, color = Soluk, fontSize = 12.sp)
    }
}

@Composable
private fun ArkadaslikDugmesi(durum: String, mesgul: Boolean, modifier: Modifier, islem: (String) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val (yazi, ikon, dolu) = when (durum) {
        "arkadas" -> Triple("Arkadaşsınız", Icons.Rounded.HowToReg, false)
        "gonderildi" -> Triple("İstek gönderildi", Icons.Rounded.Schedule, false)
        "geldi" -> Triple("İsteği kabul et", Icons.Rounded.PersonAdd, true)
        else -> Triple("Arkadaş ekle", Icons.Rounded.PersonAdd, true)
    }
    Box(modifier) {
        Button(
            {
                when (durum) {
                    "arkadas", "gonderildi" -> menu = true
                    "geldi" -> islem("kabul")
                    else -> islem("ekle")
                }
            },
            Modifier.fillMaxWidth().height(46.dp), shape = CircleShape, enabled = !mesgul,
            colors = if (dolu) ButtonDefaults.buttonColors() else ButtonDefaults.buttonColors(containerColor = Yuzey3, contentColor = Metin),
        ) {
            Icon(ikon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(yazi, maxLines = 1)
        }
        DropdownMenu(menu, { menu = false }, containerColor = Yuzey2) {
            DropdownMenuItem(
                { Text(if (durum == "arkadas") "Arkadaşlıktan çıkar" else "İsteği geri çek", color = Kirmizi) },
                { menu = false; islem("sil") },
                leadingIcon = { Icon(Icons.Rounded.PersonRemove, null, tint = Kirmizi) },
            )
        }
    }
}

@Composable
private fun RozetKutusu(r: JSONObject, modifier: Modifier, onClick: () -> Unit) {
    val kazandi = r.optBoolean("kazanildi")
    val hedef = if (r.isNull("hedef")) 0 else r.optInt("hedef")
    Column(
        modifier.height(128.dp).clip(RoundedCornerShape(18.dp))
            .background(if (kazandi) Brush.verticalGradient(listOf(Color(0x26FFC53D), Yuzey)) else Brush.verticalGradient(listOf(Yuzey, Yuzey)))
            .border(1.dp, if (kazandi) Sari.copy(alpha = .35f) else Cizgi, RoundedCornerShape(18.dp))
            .basilabilir(.94f, onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(r.str("emoji"), fontSize = 32.sp, modifier = Modifier.graphicsLayer { alpha = if (kazandi) 1f else .28f })
            if (!kazandi) Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp).align(Alignment.BottomEnd), tint = Soluk)
        }
        Spacer(Modifier.height(6.dp))
        Text(r.str("ad"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (kazandi) Metin else Soluk)
        if (!kazandi && hedef > 0) {
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                { (r.optInt("ilerleme").toFloat() / hedef).coerceIn(0f, 1f) },
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = Sari, trackColor = Yuzey3, drawStopIndicator = {},
            )
            Text("${r.optInt("ilerleme")}/$hedef", fontSize = 10.sp, color = Soluk2, style = Rakam)
        }
    }
}

// ============================= profil düzenle ============================= //

@Composable
fun ProfilDuzenle(ben: Kullanici, benGuncelle: (Kullanici) -> Unit) {
    var avatar by remember { mutableStateOf(ben.avatar) }
    var bio by remember { mutableStateOf(ben.bio) }
    var kapak by remember { mutableStateOf(ben.kapak) }
    var durum by remember { mutableStateOf(ben.durum) }
    var hata by remember { mutableStateOf<String?>(null) }
    var kaydediyor by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()
    val degisti = avatar != ben.avatar || bio != ben.bio || kapak != ben.kapak || durum != ben.durum

    fun kaydet() {
        kaydediyor = true; hata = null
        kapsam.launch {
            try {
                val k = Kullanici.json(Api.post("/api/ben", JSONObject().put("avatar", avatar).put("bio", bio).put("kapak", kapak).put("durum", durum)))
                benGuncelle(k); Sosyal.surum++; Sosyal.sayaclariYenile(); Sosyal.geri()
            } catch (e: ApiHata) { hata = e.message }
            kaydediyor = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(Sosyal::geri) { Icon(Icons.Rounded.Close, "Kapat") }
            Text("Profili düzenle", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Button(::kaydet, enabled = degisti && !kaydediyor, shape = CircleShape) { Text(if (kaydediyor) "Kaydediliyor…" else "Kaydet") }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            // canlı önizleme
            Box(Modifier.padding(16.dp).fillMaxWidth().height(170.dp).clip(RoundedCornerShape(22.dp))) {
                Crossfade(kapak, animationSpec = tween(350), label = "k") { KapakCizimi(it, Modifier.fillMaxSize()) }
                Row(Modifier.align(Alignment.BottomStart).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(64.dp).clip(CircleShape).background(Arka).padding(3.dp).clip(CircleShape).background(Yuzey3), contentAlignment = Alignment.Center) {
                        Text(avatar, fontSize = 32.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        val golge = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), androidx.compose.ui.geometry.Offset(0f, 2f), 8f))
                        Text(ben.ad, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White, style = golge)
                        if (durum.isNotBlank()) Text(durum, fontSize = 12.sp, color = Color.White, style = golge)
                    }
                }
            }
            DuzenBaslik("Kapak")
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(KAPAKLAR, key = { it.anahtar }) { k ->
                    val secili = k.anahtar == kapak
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.basilabilir(.94f) { kapak = k.anahtar }) {
                        Box(Modifier.size(118.dp, 70.dp).clip(RoundedCornerShape(14.dp)).border(if (secili) 2.5.dp else 1.dp, if (secili) Metin else Cizgi, RoundedCornerShape(14.dp))) {
                            KapakCizimi(k.anahtar, Modifier.fillMaxSize(), kar = false)
                            if (secili) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopEnd).padding(5.dp).size(18.dp), tint = Color.White)
                        }
                        Text(k.ad, fontSize = 12.sp, color = if (secili) Metin else Soluk, modifier = Modifier.padding(top = 5.dp))
                    }
                }
            }
            DuzenBaslik("Avatar")
            Column(Modifier.padding(horizontal = 12.dp)) {
                AVATARLAR.chunked(5).forEach { satir ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        satir.forEach { a ->
                            val secili = a == avatar
                            val s by animateFloatAsState(if (secili) 1.1f else 1f, spring(.5f, Spring.StiffnessMedium), label = "a")
                            Box(
                                Modifier.padding(4.dp).size(52.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape)
                                    .background(if (secili) Yuzey3 else Yuzey).border(2.dp, if (secili) Metin else Color.Transparent, CircleShape)
                                    .basilabilir(.88f) { avatar = a },
                                contentAlignment = Alignment.Center,
                            ) { Text(a, fontSize = 25.sp) }
                        }
                    }
                }
            }
            DuzenBaslik("Durum")
            OutlinedTextField(
                durum, { durum = it.replace("\n", "").take(40) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Ne yapıyorsun?") }, singleLine = true, shape = CircleShape, colors = alanRenkleri(),
                trailingIcon = { if (durum.isNotEmpty()) IconButton({ durum = "" }) { Icon(Icons.Rounded.Close, "Temizle", tint = Soluk) } },
            )
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(HAZIR_DURUMLAR) { h -> Hap(durum == h, h) { durum = h } }
            }
            DuzenBaslik("Hakkımda")
            OutlinedTextField(
                bio, { bio = it.take(150) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                placeholder = { Text("Kendinden bahset") }, shape = RoundedCornerShape(16.dp), minLines = 3, maxLines = 5, colors = alanRenkleri(),
                supportingText = { Text("${bio.length}/150", style = Rakam, fontSize = 12.sp) },
            )
            hata?.let { Text(it, color = Kirmizi, fontSize = 13.sp, modifier = Modifier.padding(16.dp)) }
        }
    }
}

@Composable
private fun DuzenBaslik(m: String) = Text(m, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 10.dp))

// ============================== arkadaşlar ============================== //

@Composable
fun ArkadaslarEkrani() {
    var deneme by remember { mutableIntStateOf(0) }
    var veri by remember { mutableStateOf<Durum<JSONObject>>(Durum.Yukleniyor) }
    val kapsam = rememberCoroutineScope()
    LaunchedEffect(deneme, Sosyal.surum) {
        while (true) {
            try { veri = Durum.Tamam(Api.get("/api/arkadaslar")) } catch (e: ApiHata) { if (veri !is Durum.Tamam) veri = Durum.Hata(e.message ?: "Hata") }
            delay(12_000)
        }
    }
    var ara by remember { mutableStateOf("") }
    var mesaj by remember { mutableStateOf<String?>(null) }
    fun islem(ad: String, i: String, bildir: Boolean = false) {
        kapsam.launch {
            mesaj = try {
                val d = Api.post("/api/arkadas", JSONObject().put("ad", ad).put("islem", i)).str("arkadaslik")
                Sosyal.surum++; Sosyal.sayaclariYenile()
                if (bildir) when (d) { "arkadas" -> "🎉 $ad ile artık arkadaşsınız"; "gonderildi" -> "✉️ $ad kişisine istek gönderildi"; else -> null } else null
            } catch (e: ApiHata) { e.message }
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
        item {
            OutlinedTextField(
                ara, { ara = it.trim().take(20); mesaj = null }, Modifier.fillMaxWidth(),
                placeholder = { Text("Kullanıcı adıyla arkadaş ekle") }, singleLine = true, shape = CircleShape, colors = alanRenkleri(),
                leadingIcon = { Icon(Icons.Rounded.PersonAdd, null) },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { if (ara.length >= 3) { islem(ara, "ekle", true); ara = "" } }),
                trailingIcon = { TextButton({ if (ara.length >= 3) { islem(ara, "ekle", true); ara = "" } }, enabled = ara.length >= 3) { Text("Ekle", color = Metin) } },
            )
            AnimatedVisibility(mesaj != null) { Text(mesaj ?: "", color = Soluk, fontSize = 13.sp, modifier = Modifier.padding(start = 12.dp, top = 8.dp)) }
        }
        val v = (veri as? Durum.Tamam)?.veri
        if (v == null) {
            item { if (veri is Durum.Hata) HataKutusu((veri as Durum.Hata).mesaj) { deneme++ } else YukleniyorListe(3, 64) }
            return@LazyColumn
        }
        val gelen = v.getJSONArray("gelen").harita(Kullanici::json)
        val arkadaslar = v.getJSONArray("arkadaslar").harita(Kullanici::json)
        val giden = v.getJSONArray("giden").harita(Kullanici::json)
        if (gelen.isNotEmpty()) {
            item { GrupBasligi("Gelen istekler · ${gelen.size}") }
            items(gelen, key = { "g" + it.id }) { k ->
                KisiSatiri(k, Modifier.animateItem()) {
                    IconButton({ islem(k.ad, "kabul") }, Modifier.size(38.dp).clip(CircleShape).background(Yesil.copy(alpha = .16f))) { Icon(Icons.Rounded.Check, "Kabul", tint = Yesil) }
                    Spacer(Modifier.width(6.dp))
                    IconButton({ islem(k.ad, "reddet") }, Modifier.size(38.dp).clip(CircleShape).background(Yuzey3)) { Icon(Icons.Rounded.Close, "Reddet", tint = Soluk) }
                }
            }
        }
        item { GrupBasligi("Arkadaşlar · ${arkadaslar.size}") }
        if (arkadaslar.isEmpty()) item {
            BosDurum(Icons.Rounded.Group, "Henüz arkadaşın yok", "Yukarıdan kullanıcı adıyla ekle ya da Online listesinden birinin profiline gir.")
        }
        items(arkadaslar, key = { "a" + it.id }) { k ->
            KisiSatiri(k, Modifier.animateItem()) {
                IconButton({ Sosyal.ac(Ust.Dm(k.ad)) }, Modifier.size(38.dp).clip(CircleShape).background(Yuzey3)) { Icon(Icons.AutoMirrored.Rounded.Chat, "Mesaj", Modifier.size(18.dp)) }
            }
        }
        if (giden.isNotEmpty()) {
            item { GrupBasligi("Gönderilen istekler") }
            items(giden, key = { "d" + it.id }) { k ->
                KisiSatiri(k, Modifier.animateItem()) { TextButton({ islem(k.ad, "sil") }) { Text("Geri çek", color = Soluk) } }
            }
        }
    }
}

@Composable
private fun GrupBasligi(m: String) = Text(m.uppercase(), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp,
    modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))

@Composable
private fun KisiSatiri(k: Kullanici, modifier: Modifier = Modifier, sag: @Composable RowScope.() -> Unit) {
    Row(
        modifier.padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey)
            .clickable { Sosyal.ac(Ust.Profil(k.ad)) }.padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarBalon(k.avatar, 44, varlik = k.gorunenVarlik, zemin = Yuzey)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(k.ad, fontWeight = FontWeight.Medium, maxLines = 1)
            Text(k.durum.ifBlank { if (k.online) Varlik.ad(k.gorunenVarlik) else once(k.sonGorulme) }, color = Soluk, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        sag()
    }
}

// =============================== mesajlar =============================== //

@Composable
fun MesajlarListesi() {
    var veri by remember { mutableStateOf<Durum<List<JSONObject>>>(Durum.Yukleniyor) }
    var deneme by remember { mutableIntStateOf(0) }
    LaunchedEffect(deneme) {
        while (true) {
            try { veri = Durum.Tamam(Api.get("/api/dm").getJSONArray("sohbetler").harita { it }) } catch (e: ApiHata) { if (veri !is Durum.Tamam) veri = Durum.Hata(e.message ?: "Hata") }
            delay(6_000)
        }
    }
    DurumGoster(veri, { deneme++ }, iskelet = { YukleniyorListe(4, 64) }) { liste ->
        if (liste.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            BosDurum(Icons.Rounded.MailOutline, "Henüz özel mesajın yok", "Bir arkadaşının ya da online birinin profiline girip \"Mesaj\"a bas.")
        } else LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
            itemsIndexed(liste, key = { _, s -> s.getJSONObject("kullanici").optInt("id") }) { i, s ->
                val k = Kullanici.json(s.getJSONObject("kullanici"))
                val okunmamis = s.optInt("okunmamis")
                Row(
                    Modifier.animateItem().belir(i).padding(bottom = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Yuzey)
                        .clickable { Sosyal.ac(Ust.Dm(k.ad)) }.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarBalon(k.avatar, 48, varlik = k.gorunenVarlik, zemin = Yuzey)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(k.ad, fontWeight = if (okunmamis > 0) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f))
                            Text(saatYaz(s.optLong("zaman")), color = if (okunmamis > 0) Metin else Soluk2, fontSize = 12.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (if (s.optBoolean("ben")) "Sen: " else "") + s.str("son"), color = if (okunmamis > 0) Metin else Soluk,
                                fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                            )
                            if (okunmamis > 0) Text("$okunmamis", Modifier.padding(start = 8.dp).clip(CircleShape).background(Pembe).padding(horizontal = 7.dp, vertical = 1.dp),
                                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private val saatFmt2 = SimpleDateFormat("HH:mm", Locale("tr"))
private val gunFmt = SimpleDateFormat("d MMM", Locale("tr"))
private fun saatYaz(z: Long): String {
    val simdi = System.currentTimeMillis() / 1000
    return if (simdi - z < 86_400 && gunFmt.format(Date(z * 1000)) == gunFmt.format(Date())) saatFmt2.format(Date(z * 1000)) else gunFmt.format(Date(z * 1000))
}

// ================================== DM ================================== //

@Composable
fun DmEkrani(ad: String, ben: Kullanici) {
    val mesajlar = remember(ad) { mutableStateListOf<Mesaj>() }
    var karsi by remember(ad) { mutableStateOf<Kullanici?>(null) }
    var goruldu by remember(ad) { mutableLongStateOf(0L) }
    var yazi by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var gonderiyor by remember { mutableStateOf(false) }
    var yuklendi by remember(ad) { mutableStateOf(false) }
    val liste = rememberLazyListState()
    val kapsam = rememberCoroutineScope()

    fun ekle(r: JSONObject) {
        r.optJSONObject("kullanici")?.let { karsi = Kullanici.json(it) }
        if (r.has("goruldu")) goruldu = r.optLong("goruldu")
        val k = karsi
        val yeni = r.getJSONArray("mesajlar").harita {
            val b = it.optBoolean("ben")
            Mesaj(it.optLong("id"), if (b) ben.ad else ad, if (b) ben.avatar else (k?.avatar ?: "🙂"), it.str("metin"), it.optLong("zaman"), "dm", b)
        }
        val var_ = mesajlar.map { it.id }.toHashSet()
        mesajlar.addAll(yeni.filter { it.id !in var_ })
    }

    LaunchedEffect(ad) {
        while (true) {
            val son = mesajlar.lastOrNull()?.id ?: 0
            try {
                ekle(Api.get("/api/dm/${Api.q(ad)}?sonra=$son&bekle=20"))
                hata = null; yuklendi = true
                if (son == 0L) Sosyal.sayaclariYenile()
                delay(250)
            } catch (e: ApiHata) { hata = e.message; yuklendi = true; delay(3000) }
        }
    }
    LaunchedEffect(mesajlar.size) { if (mesajlar.isNotEmpty()) liste.animateScrollToItem(mesajlar.size) }

    fun gonder() {
        val m = yazi.trim()
        if (m.isEmpty() || gonderiyor) return
        gonderiyor = true
        kapsam.launch {
            try {
                val r = Api.post("/api/dm/${Api.q(ad)}", JSONObject().put("metin", m))
                ekle(JSONObject().put("mesajlar", org.json.JSONArray().put(r)))
                yazi = ""
            } catch (e: ApiHata) { hata = e.message } finally { gonderiyor = false }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.statusBarsPadding().fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(Sosyal::geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { Sosyal.ac(Ust.Profil(ad)) }.padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AvatarBalon(karsi?.avatar ?: "🙂", 40, varlik = karsi?.gorunenVarlik)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(ad, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    val k = karsi
                    Text(
                        when { hata != null -> "Bağlantı yeniden kuruluyor…"; k == null -> " "; k.online -> Varlik.ad(k.gorunenVarlik); else -> "Son görülme ${once(k.sonGorulme)}" },
                        color = if (k?.online == true && hata == null) Varlik.renk(k.gorunenVarlik) else Soluk, fontSize = 12.sp,
                    )
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        Box(Modifier.weight(1f)) {
            if (!yuklendi) YukleniyorListe(4, 50)
            else if (mesajlar.isEmpty()) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarBalon(karsi?.avatar ?: "🙂", 72)
                Spacer(Modifier.height(12.dp))
                Text(ad, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Bu, $ad ile özel sohbetinin başlangıcı. Bir \"selam\" yaz 👋", color = Soluk, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            LazyColumn(state = liste, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)) {
                itemsIndexed(mesajlar, key = { _, m -> m.id }) { i, m ->
                    val onceki = mesajlar.getOrNull(i - 1)
                    val sonraki = mesajlar.getOrNull(i + 1)
                    val grupBasi = onceki == null || onceki.ben != m.ben || m.zaman - onceki.zaman > 120
                    val grupSonu = sonraki == null || sonraki.ben != m.ben || sonraki.zaman - m.zaman > 120
                    MesajBalonu(m, grupBasi, grupSonu, Modifier.animateItem(fadeInSpec = tween(220)).padding(top = if (grupBasi) 10.dp else 2.dp), isimGoster = false)
                }
                item(key = "goruldu") {
                    val sonBenim = mesajlar.lastOrNull()?.takeIf { it.ben }
                    androidx.compose.animation.AnimatedVisibility(sonBenim != null && goruldu >= sonBenim.id) {
                        Text("Görüldü", color = Soluk2, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 6.dp), textAlign = TextAlign.End)
                    }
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
                if (yazi.isEmpty()) Text("$ad kişisine mesaj", color = Soluk2, fontSize = 15.sp)
                androidx.compose.foundation.text.BasicTextField(
                    yazi, { yazi = it.take(1000) }, Modifier.fillMaxWidth(),
                    textStyle = LocalTextStyle.current.copy(color = Metin, fontSize = 15.sp), maxLines = 5,
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(Pembe),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { gonder() }),
                )
            }
            Spacer(Modifier.width(8.dp))
            val aktif = yazi.isNotBlank() && !gonderiyor
            val arka by animateColorAsState(if (aktif) Mor else Yuzey2, tween(180), label = "g")
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(arka).basilabilir(.88f, etkin = aktif, onClick = ::gonder),
                contentAlignment = Alignment.Center,
            ) {
                if (gonderiyor) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Arka)
                else Icon(Icons.Rounded.ArrowUpward, "Gönder", tint = if (aktif) Arka else Soluk2)
            }
        }
    }
}
