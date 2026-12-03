package com.dedokistan.app.ui

import androidx.compose.animation.core.*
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
import com.dedokistan.app.BuildConfig
import com.dedokistan.app.Bildirim
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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
        Baslik("Kimler burada?", if (sayi != null) "🟢 $sayi kişi şu an online" else "Yükleniyor…")
        DurumGoster(veri, { deneme++ }) { (_, liste) ->
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(liste, key = { it.id }) { k ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Yuzey.copy(alpha = .85f)).padding(12.dp).animateItem(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AvatarBalon(k.avatar, 48, online = k.online)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(k.ad + if (k.id == ben.id) " (sen)" else "", fontWeight = FontWeight.Bold)
                            Text(k.bio.ifBlank { if (k.online) "Şu an aktif" else "Son görülme: ${once(k.sonGorulme)}" }, color = Soluk, fontSize = 13.sp, maxLines = 1)
                        }
                        Text("💬 ${k.mesajSayisi}", color = Soluk, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilEkrani(ben: Kullanici, guncelle: (Kullanici) -> Unit, cikis: () -> Unit) {
    var avatar by remember(ben.id) { mutableStateOf(ben.avatar) }
    var bio by remember(ben.id) { mutableStateOf(ben.bio) }
    var mesaj by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()
    val nabiz = rememberInfiniteTransition(label = "p").animateFloat(1f, 1.06f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "s")

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.padding(top = 16.dp).size(120.dp).scale(nabiz.value).clip(CircleShape).background(AnaGradyan), contentAlignment = Alignment.Center) {
            Text(avatar, fontSize = 60.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text(ben.ad, fontSize = 28.sp, fontWeight = FontWeight.Black)
        Text("Katılım: ${SimpleDateFormat("d MMMM yyyy", Locale("tr")).format(Date(ben.olusturma * 1000))} • 💬 ${ben.mesajSayisi} mesaj", color = Soluk, fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))

        Kart(Modifier.fillMaxWidth()) {
            Text("Avatarını seç", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            AVATARLAR.chunked(5).forEach { satir ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    satir.forEach { a ->
                        val secili = a == avatar
                        val s by animateFloatAsState(if (secili) 1.2f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "a")
                        Box(
                            Modifier.padding(4.dp).size(48.dp).scale(s).clip(CircleShape)
                                .background(if (secili) Mor.copy(alpha = .4f) else Yuzey2)
                                .then(if (secili) Modifier.border(2.dp, Pembe, CircleShape) else Modifier)
                                .clickable { avatar = a },
                            contentAlignment = Alignment.Center,
                        ) { Text(a, fontSize = 24.sp) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(bio, { bio = it.take(150) }, Modifier.fillMaxWidth(), label = { Text("Hakkımda") }, shape = RoundedCornerShape(14.dp), maxLines = 3,
                supportingText = { Text("${bio.length}/150") })
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    kapsam.launch {
                        mesaj = try {
                            guncelle(Kullanici.json(Api.post("/api/ben", JSONObject().put("avatar", avatar).put("bio", bio)))); "✅ Kaydedildi!"
                        } catch (e: ApiHata) { "⚠️ ${e.message}" }
                    }
                },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            ) { Text("Kaydet", fontWeight = FontWeight.Bold) }
            mesaj?.let { Text(it, Modifier.padding(top = 8.dp), color = Soluk) }
        }
        Spacer(Modifier.height(16.dp))
        BildirimAyari()
        Spacer(Modifier.height(16.dp))
        Kart(Modifier.fillMaxWidth()) {
            Text("Sunucu", fontWeight = FontWeight.Bold)
            Text(Api.sunucu, color = Soluk, fontSize = 13.sp)
            Text("Sürüm ${BuildConfig.VERSION_NAME}", color = Soluk, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            var denetim by remember { mutableStateOf<String?>(null) }
            var bakiyor by remember { mutableStateOf(false) }
            FilledTonalButton(
                onClick = {
                    bakiyor = true
                    kapsam.launch {
                        denetim = when (GuncellemeDurumu.kontrolEt()) {
                            true -> { GuncellemeDurumu.gizlendi = false; "🎉 Yeni sürüm bulundu: ${GuncellemeDurumu.yeni?.ad}" }
                            false -> "✅ Zaten en son sürümü kullanıyorsun."
                            null -> "⚠️ Kontrol edilemedi, internetini kontrol et."
                        }
                        bakiyor = false
                    }
                },
                enabled = !bakiyor, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            ) { Text(if (bakiyor) "Kontrol ediliyor…" else "🔄 Güncellemeleri denetle") }
            denetim?.let { Text(it, Modifier.padding(top = 6.dp), color = Soluk, fontSize = 13.sp) }
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { kapsam.launch { try { Api.post("/api/cikis") } catch (_: ApiHata) {}; cikis() } },
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Kirmizi),
        ) { Icon(Icons.AutoMirrored.Rounded.Logout, null); Spacer(Modifier.width(8.dp)); Text("Çıkış yap") }
    }
}

@Composable
fun BildirimAyari() {
    val ctx = LocalContext.current
    var acik by remember { mutableStateOf(Bildirim.acikMi(ctx) && Bildirim.izinVar(ctx)) }
    var pilKisitli by remember { mutableStateOf(Bildirim.pilKisitli(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        pilKisitli = Bildirim.pilKisitli(ctx)
        acik = Bildirim.acikMi(ctx) && Bildirim.izinVar(ctx)
    }
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        Bildirim.ayarla(ctx, verildi); acik = verildi
    }
    Kart(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("🔔 Sohbet bildirimleri", fontWeight = FontWeight.Bold)
                Text("Uygulama kapalıyken de yeni mesajlardan haberin olsun", color = Soluk, fontSize = 12.sp)
            }
            Switch(acik, { yeni ->
                if (yeni && !Bildirim.izinVar(ctx) && Build.VERSION.SDK_INT >= 33) izinIste.launch(Manifest.permission.POST_NOTIFICATIONS)
                else { Bildirim.ayarla(ctx, yeni); acik = yeni }
            })
        }
        if (acik && pilKisitli) {
            Spacer(Modifier.height(10.dp))
            Text("⚠️ Telefonun pil tasarrufu bildirimleri geciktirebilir.", color = Sari, fontSize = 12.sp)
            FilledTonalButton({ Bildirim.pilKisitiniKaldir(ctx) }, Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(14.dp)) {
                Text("🔋 Pil kısıtlamasını kaldır")
            }
        }
    }
}
