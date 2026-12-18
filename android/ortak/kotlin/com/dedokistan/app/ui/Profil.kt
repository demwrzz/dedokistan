package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Platform
import com.dedokistan.app.Kullanici
import com.dedokistan.app.harita
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val AVATARLAR = listOf("😎", "🦊", "🐱", "🐼", "🐸", "🦁", "🐺", "👾", "🤖", "🎮", "🔥", "⚡", "🍕", "👑", "💎", "🚀", "🐉", "🦄", "💀", "🌙")

@Composable
fun OnlineEkrani(ben: Kullanici) {
    var veri by remember { mutableStateOf<Durum<Pair<Int, List<Kullanici>>>>(Durum.Yukleniyor) }
    var deneme by remember { mutableIntStateOf(0) }
    LaunchedEffect(deneme) {
        while (true) {
            try {
                val r = Api.get("/api/online")
                veri = Durum.Tamam(r.optInt("online") to r.getJSONArray("kullanicilar").harita(Kullanici::json))
            } catch (e: ApiHata) { if (veri !is Durum.Tamam) veri = Durum.Hata(e.message ?: "Hata") }
            delay(10_000)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        val sayi = (veri as? Durum.Tamam)?.veri?.first
        Baslik("Online", if (sayi != null) "$sayi kişi şu an aktif" else " ")
        DurumGoster(veri, { deneme++ }) { (_, liste) ->
            val (aktif, diger) = liste.partition { it.online }
            LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp)) {
                for ((baslik, grup) in listOf("Aktif" to aktif, "Son görülenler" to diger)) {
                    if (grup.isEmpty()) continue
                    item(key = "b$baslik") {
                        Text(baslik.uppercase(), color = Soluk2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .6.sp,
                            modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp).animateItem())
                    }
                    itemsIndexed(grup, key = { _, k -> k.id }) { i, k ->
                        val sekil = RoundedCornerShape(
                            if (i == 0) 18.dp else 4.dp, if (i == 0) 18.dp else 4.dp,
                            if (i == grup.lastIndex) 18.dp else 4.dp, if (i == grup.lastIndex) 18.dp else 4.dp,
                        )
                        Row(
                            Modifier.animateItem().belir(i).padding(bottom = 2.dp).fillMaxWidth().clip(sekil).background(Yuzey)
                                .clickable { Sosyal.ac(Ust.Profil(k.ad)) }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AvatarBalon(k.avatar, 42, varlik = k.gorunenVarlik, zemin = Yuzey)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(k.ad, fontWeight = FontWeight.Medium, maxLines = 1)
                                    if (k.id == ben.id) { Spacer(Modifier.width(6.dp)); Rozet("Sen") }
                                }
                                Text(k.durum.ifBlank { k.bio.ifBlank { if (k.online) Varlik.ad(k.gorunenVarlik) else once(k.sonGorulme) } }, color = Soluk, fontSize = 13.sp, maxLines = 1)
                            }
                            Text("${k.mesajSayisi}", color = Soluk2, fontSize = 12.sp, style = Rakam)
                            Icon(Icons.Rounded.ChatBubbleOutline, null, Modifier.padding(start = 4.dp).size(14.dp), tint = Soluk2)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilEkrani(ben: Kullanici, guncelle: (Kullanici) -> Unit, cikis: () -> Unit) {
    val kapsam = rememberCoroutineScope()
    ProfilSayfasi(ben.ad, ben) {
      Column(Modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Kart(Modifier.fillMaxWidth(), ic = 0.dp) {
            AyarSatiri(Icons.Rounded.Circle, "Durum", ben.durum.ifBlank { Varlik.ad(ben.gorunenVarlik) }, ikonRenk = Varlik.renk(ben.gorunenVarlik)) {
                CordUI.ac(CordPanel.VarlikSec)
            }
        }
        Spacer(Modifier.height(12.dp))
        Kart(Modifier.fillMaxWidth(), ic = 0.dp) {
            AyarSatiri(Icons.Rounded.AcUnit, "Yılbaşı teması", if (KisTemasi.acik) "Kar yağıyor, Noel Baba geçiyor 🎅" else "Kapalı", ok = false) { KisTemasi.ayarla(!KisTemasi.acik) }
        }
        Spacer(Modifier.height(12.dp))
        BildirimAyari()
        Spacer(Modifier.height(12.dp))
        var denetim by remember { mutableStateOf<String?>(null) }
        var bakiyor by remember { mutableStateOf(false) }
        var yenilikler by remember { mutableStateOf(false) }
        if (yenilikler) YeniliklerDiyalogu { yenilikler = false }
        Kart(Modifier.fillMaxWidth(), ic = 0.dp) {
            AyarSatiri(Icons.Rounded.SystemUpdate, "Güncellemeleri denetle", denetim ?: "Sürüm ${Platform.SURUM_ADI}", yukleniyor = bakiyor) {
                if (!bakiyor) {
                    bakiyor = true
                    kapsam.launch {
                        denetim = when (GuncellemeDurumu.kontrolEt()) {
                            true -> { GuncellemeDurumu.gizlendi = false; "Yeni sürüm bulundu: ${GuncellemeDurumu.yeni?.ad}" }
                            false -> "En son sürümü kullanıyorsun"
                            null -> "Kontrol edilemedi, internetini kontrol et"
                        }
                        bakiyor = false
                    }
                }
            }
            Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(Cizgi))
            AyarSatiri(Icons.Rounded.History, "Yenilikler", "Sürüm notları") { yenilikler = true }
            Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(Cizgi))
            AyarSatiri(Icons.Rounded.Dns, "Sunucu", Api.sunucu.removePrefix("https://"), ok = false) {}
        }
        Spacer(Modifier.height(12.dp))
        Kart(Modifier.fillMaxWidth(), ic = 0.dp) {
            AyarSatiri(Icons.AutoMirrored.Rounded.Logout, "Çıkış yap", null, renk = Kirmizi, ok = false) {
                kapsam.launch { try { Api.post("/api/cikis") } catch (_: ApiHata) {}; cikis() }
            }
        }
        Spacer(Modifier.height(16.dp))
      }
    }
}

/** Ayarlar listesindeki tek satır: ikon, başlık, alt yazı, sağda ok. */
@Composable
fun AyarSatiri(
    ikon: androidx.compose.ui.graphics.vector.ImageVector, baslik: String, alt: String?,
    renk: Color = Metin, ok: Boolean = true, yukleniyor: Boolean = false, ikonRenk: Color? = null, onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(ikon, null, Modifier.size(22.dp), tint = ikonRenk ?: if (renk == Metin) Soluk else renk)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(baslik, color = renk, fontWeight = FontWeight.Medium)
            if (alt != null) AnimatedContent(alt, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "alt") {
                Text(it, color = Soluk, fontSize = 13.sp, maxLines = 1)
            }
        }
        if (yukleniyor) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk)
        else if (ok) Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Soluk2)
    }
}
