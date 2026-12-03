package com.dedokistan.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dedokistan.app.*
import java.io.File

@Composable
fun GeriTusu(aktif: Boolean, f: () -> Unit) = BackHandler(aktif, f)

/** Giriş yapılınca bildirim izni iste ve bildirim servisini başlat. */
@Composable
fun OturumKancasi(benId: Int?) {
    val ctx = LocalContext.current
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { verildi ->
        if (verildi) Bildirim.baslat(ctx)
    }
    LaunchedEffect(benId) {
        if (benId == null) return@LaunchedEffect
        if (Bildirim.acikMi(ctx)) {
            if (Bildirim.izinVar(ctx)) Bildirim.baslat(ctx)
            else if (Build.VERSION.SDK_INT >= 33) izinIste.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun SohbetGorunurlukKancasi() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        Bildirim.sohbetGorunuyor = true; Bildirim.temizle(ctx)
        onDispose { Bildirim.sohbetGorunuyor = false }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Bildirim.sohbetGorunuyor = true; Bildirim.temizle(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { Bildirim.sohbetGorunuyor = false }
}

/** "Bilinmeyen kaynaklar" ayarından dönünce kuruluma devam et. */
@Composable
fun GuncellemeKancasi() {
    val d = GuncellemeDurumu
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val f = d.inen
        if (d.izinBekleniyor && f != null && Platform.kurulumIzniVar()) {
            d.izinBekleniyor = false
            Platform.kur(f)
        }
    }
}

/** APK'yı indirip Android'in kurulum ekranını açar. */
@Composable
fun rememberGuncellemeUygulayici(): suspend (YeniSurum) -> Unit {
    val ctx = LocalContext.current
    return remember<suspend (YeniSurum) -> Unit> {
        { s ->
            val d = GuncellemeDurumu
            val f = d.inen?.takeIf { it.exists() && it.name.contains("${s.kod}") }
                ?: Guncelleme.indir(File(ctx.cacheDir, "guncelleme"), "Dedokistan-${s.kod}.apk", s) { d.ilerleme = it }
            d.inen = f
            if (Platform.kurulumIzniVar()) Platform.kur(f)
            else { d.izinBekleniyor = true; Platform.izinAyarlariniAc() }
        }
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
