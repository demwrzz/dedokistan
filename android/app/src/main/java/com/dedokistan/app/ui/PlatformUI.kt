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
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dedokistan.app.*
import java.io.File
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer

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
                Text("Sohbet bildirimleri", fontWeight = FontWeight.Bold)
                Text("Uygulama kapalıyken de yeni mesajlardan haberin olsun", color = Soluk, fontSize = 12.sp)
            }
            Switch(acik, { yeni ->
                if (yeni && !Bildirim.izinVar(ctx) && Build.VERSION.SDK_INT >= 33) izinIste.launch(Manifest.permission.POST_NOTIFICATIONS)
                else { Bildirim.ayarla(ctx, yeni); acik = yeni }
            })
        }
        if (acik && pilKisitli) {
            Spacer(Modifier.height(10.dp))
            Text("Telefonun pil tasarrufu bildirimleri geciktirebilir.", color = Sari, fontSize = 12.sp)
            FilledTonalButton({ Bildirim.pilKisitiniKaldir(ctx) }, Modifier.fillMaxWidth().padding(top = 6.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Pil kısıtlamasını kaldır")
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
                Text("$baslik", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 2)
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
                if (hata) Text("Video oynatılamadı", color = Soluk)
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

/**
 * Roblox'un kendi sitesi uygulamanın içinde (gerçek 3D "Try On" ve avatar editörü).
 * Giriş doğrudan roblox.com'a yapılır; Dedokistan sayfaya kod eklemez, oturuma ya da şifreye dokunmaz.
 * Roblox dışındaki bağlantılar dış tarayıcıda açılır.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RobloxTarayici(url: String, kapat: () -> Unit) {
    val ctx = LocalContext.current
    var web by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var ilerleme by remember { mutableIntStateOf(0) }
    var baslik by remember { mutableStateOf("Roblox") }
    var geriVar by remember { mutableStateOf(false) }
    BackHandler { if (geriVar) web?.goBack() else kapat() }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }
    androidx.compose.ui.window.Dialog(kapat, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false)) {
    Column(Modifier.fillMaxSize().background(Arka).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(kapat) { Icon(Icons.Rounded.Close, "Kapat") }
            Column(Modifier.weight(1f)) {
                Text(baslik, fontWeight = FontWeight.SemiBold, maxLines = 1, fontSize = 15.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, null, Modifier.size(11.dp), tint = Yesil)
                    Spacer(Modifier.width(3.dp))
                    Text("roblox.com", color = Soluk, fontSize = 11.sp)
                }
            }
            IconButton({ web?.reload() }) { Icon(Icons.Rounded.Refresh, "Yenile") }
            IconButton({ runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(web?.url ?: url))) } }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, "Tarayıcıda aç")
            }
        }
        if (ilerleme in 1..99) LinearProgressIndicator({ ilerleme / 100f }, Modifier.fillMaxWidth().height(2.dp), color = Color(0xFF00B06F), trackColor = Color.Transparent)
        else Spacer(Modifier.height(2.dp))
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.WebView(c).apply {
                    android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)  // doğrulama (captcha) için
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.mediaPlaybackRequiresUserGesture = true
                    // Masaüstü sitesi: "Try On" ve 3D görünüm orada
                    settings.userAgentString = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                    setBackgroundColor(android.graphics.Color.parseColor("#232527"))
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onProgressChanged(v: android.webkit.WebView, p: Int) { ilerleme = p }
                        override fun onReceivedTitle(v: android.webkit.WebView, t: String?) { if (!t.isNullOrBlank()) baslik = t.removeSuffix(" - Roblox").take(60) }
                    }
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest): Boolean {
                            val h = r.url.host.orEmpty()
                            val izinli = h == "roblox.com" || h.endsWith(".roblox.com") || h.endsWith(".rbxcdn.com") ||
                                h.endsWith("arkoselabs.com") || h.endsWith("funcaptcha.com") || h.endsWith("hcaptcha.com")
                            if (izinli && r.url.scheme == "https") return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                            return true
                        }
                        override fun doUpdateVisitedHistory(v: android.webkit.WebView, u: String?, reload: Boolean) { geriVar = v.canGoBack() }
                    }
                    loadUrl(url)
                    web = this
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
    }
}

// ============================== sesli kanal ============================== //

/** Android'de sesli kanal uygulamanın içinde açılır (WebView, WebRTC). */
const val SES_UYGULAMADA = true

/** Telefon arayüzü: Enter yeni satır açar, gönderme düğmeyle. */
const val MASAUSTU = false

/**
 * Kanal ekranı açıkken o kanalın bildirimleri gelmesin, bekleyenler silinsin.
 * Uygulama öndeyse true döner (okundu işareti ancak o zaman konur).
 */
@Composable
fun KanalGorunurlukKancasi(kid: Int): Boolean {
    val ctx = LocalContext.current
    var acik by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { acik = true }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { acik = false }
    DisposableEffect(kid, acik) {
        if (acik) { Bildirim.gorunenKanal = kid; Bildirim.kanalTemizle(ctx, kid) }
        onDispose { if (Bildirim.gorunenKanal == kid) Bildirim.gorunenKanal = 0 }
    }
    return acik
}

/**
 * ses.html'i taşıyan kalıcı WebView. Küçültülünce görünmez olur ama çalışmaya devam eder,
 * böylece başka ekranlara geçerken ses kesilmez. Arka planda mikrofon için ön plan servisi açılır.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SesKatmani() {
    val o = Ses.oturum ?: return
    val ctx = LocalContext.current
    var bekleyen by remember { mutableStateOf<android.webkit.PermissionRequest?>(null) }
    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { sonuc ->
        val r = bekleyen ?: return@rememberLauncherForActivityResult
        bekleyen = null
        val verilen = r.resources.filter { kaynak ->
            when (kaynak) {
                android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE -> sonuc[Manifest.permission.RECORD_AUDIO] ?: izinVar(ctx, Manifest.permission.RECORD_AUDIO)
                android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE -> sonuc[Manifest.permission.CAMERA] ?: izinVar(ctx, Manifest.permission.CAMERA)
                else -> false
            }
        }
        if (verilen.isEmpty()) r.deny() else r.grant(verilen.toTypedArray())
        if (verilen.contains(android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE)) SesServisi.baslat(ctx)
    }
    BackHandler(!Ses.kucuk) { Ses.kucuk = true }
    DisposableEffect(o.anahtar) {
        onDispose { SesServisi.durdur(ctx) }
    }
    LaunchedEffect(Ses.oturum?.kanal, Ses.kisi) { SesServisi.guncelle(ctx) }
    val gorunum = if (Ses.kucuk) Modifier.size(1.dp).graphicsLayerAlpha() else Modifier.fillMaxSize()
    key(o.anahtar) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                android.webkit.WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.mediaPlaybackRequiresUserGesture = false
                    setBackgroundColor(android.graphics.Color.parseColor("#09090B"))
                    val ana = android.os.Handler(android.os.Looper.getMainLooper())
                    addJavascriptInterface(object {
                        @android.webkit.JavascriptInterface
                        fun olay(js: String) { ana.post { runCatching { Ses.olay(org.json.JSONObject(js)) } } }
                    }, "DedokHost")
                    val sunucuHost = Uri.parse(Api.sunucu).host
                    webChromeClient = object : android.webkit.WebChromeClient() {
                        override fun onPermissionRequest(r: android.webkit.PermissionRequest) {
                            ana.post {
                                if (r.origin.host != sunucuHost) { r.deny(); return@post }
                                val gerekli = r.resources.mapNotNull {
                                    when (it) {
                                        android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
                                        android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
                                        else -> null
                                    }
                                }
                                val eksik = gerekli.filter { !izinVar(ctx, it) }
                                if (eksik.isEmpty()) {
                                    val izinli = r.resources.filter { it == android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE || it == android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE }
                                    if (izinli.isEmpty()) r.deny() else r.grant(izinli.toTypedArray())
                                    if (gerekli.contains(Manifest.permission.RECORD_AUDIO)) SesServisi.baslat(ctx)
                                } else {
                                    bekleyen?.deny()
                                    bekleyen = r
                                    izinIste.launch(eksik.toTypedArray())
                                }
                            }
                        }
                    }
                    webViewClient = object : android.webkit.WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest): Boolean {
                            if (r.url.host == sunucuHost) return false
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, r.url)) }
                            return true
                        }
                    }
                    Ses.komutGonder = { k -> evaluateJavascript("window.dedokKomut&&window.dedokKomut(${org.json.JSONObject.quote(k)})", null) }
                    loadUrl(o.url)
                }
            },
            onRelease = { w -> w.loadUrl("about:blank"); w.destroy() },
            modifier = gorunum,
        )
    }
}

private fun Modifier.graphicsLayerAlpha(): Modifier = this.then(Modifier.graphicsLayer { alpha = 0f })
private fun izinVar(ctx: Context, izin: String) =
    androidx.core.content.ContextCompat.checkSelfPermission(ctx, izin) == android.content.pm.PackageManager.PERMISSION_GRANTED
