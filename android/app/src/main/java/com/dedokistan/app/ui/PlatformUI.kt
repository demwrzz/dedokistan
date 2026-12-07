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
import androidx.compose.foundation.background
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

/** Skin videosunu uygulamanın içinde oynatır. */
@Composable
fun VideoDiyalogu(baslik: String, url: String, kapat: () -> Unit) {
    var yukleniyor by remember(url) { mutableStateOf(true) }
    var hata by remember(url) { mutableStateOf(false) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = kapat,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp).background(Arka, RoundedCornerShape(20.dp)).padding(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🎬 $baslik", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2)
                TextButton(kapat) { Text("Kapat") }
            }
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(androidx.compose.ui.graphics.Color.Black, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                androidx.compose.ui.viewinterop.AndroidView(
                    factory = { c ->
                        android.widget.VideoView(c).apply {
                            val mc = android.widget.MediaController(c)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setOnPreparedListener { mp -> mp.isLooping = true; yukleniyor = false; start() }
                            setOnErrorListener { _, _, _ -> hata = true; yukleniyor = false; true }
                            setVideoURI(Uri.parse(url))
                        }
                    },
                    onRelease = { it.stopPlayback() },
                    modifier = Modifier.fillMaxSize(),
                )
                if (yukleniyor) CircularProgressIndicator(color = Pembe)
                if (hata) Text("Video oynatılamadı 😕", color = Soluk)
            }
        }
    }
}

/** Ekran görüntüsü/kaydı alınmasını engeller (kurtarma kelimeleri gösterilirken). */
@Composable
fun GizliEkran() {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val w = (ctx as? android.app.Activity)?.window
        w?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { w?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}
