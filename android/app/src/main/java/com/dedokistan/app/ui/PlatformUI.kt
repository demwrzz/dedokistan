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

/** Kukla yüzü için galeriden fotoğraf seçer (yazılım bitmap'i olarak, en fazla ~1600 px). */
@Composable
fun rememberResimSecici(sonuc: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val guncel = rememberUpdatedState(sonuc)
    val l = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        guncel.value(uri?.let { u -> runCatching { resimOku(ctx, u) }.getOrNull() })
    }
    return remember(l) { { l.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }
}

private fun resimOku(ctx: Context, uri: Uri): androidx.compose.ui.graphics.ImageBitmap {
    val bmp = if (Build.VERSION.SDK_INT >= 28) {
        android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > 1600) d.setTargetSize(info.size.width * 1600 / m, info.size.height * 1600 / m)
        }
    } else {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
        var ornek = 1
        while (maxOf(o.outWidth, o.outHeight) / ornek > 1600) ornek *= 2
        ctx.contentResolver.openInputStream(uri)!!.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = ornek }) }!!
    }
    return bmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false).asImageBitmap()
}

/** Küçük resimleri uygulamanın kendi klasörüne PNG olarak kaydeder (null: siler). */
fun resimKaydet(ad: String, img: androidx.compose.ui.graphics.ImageBitmap?) {
    val f = File(Platform.ctx.filesDir, "$ad.png")
    if (img == null) { f.delete(); return }
    f.outputStream().use { img.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
}

fun resimYukle(ad: String): androidx.compose.ui.graphics.ImageBitmap? {
    val f = File(Platform.ctx.filesDir, "$ad.png")
    if (!f.exists()) return null
    return android.graphics.BitmapFactory.decodeFile(f.path)?.asImageBitmap()
}

/** 3D kukla telefonda uygulamanın içinde açılır. */
const val UC_TARAYICIDA = false

/**
 * Gerçekçi 3D kukla: APK'daki assets/k3d sayfası tam ekran WebView'da (WebGL) çalışır.
 * Sayfa yalnızca uygulamanın kendi dosyalarından yüklenir; dışarıya gezinme engellenir.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Kukla3D(kansiz: Boolean, kapat: () -> Unit) {
    var web by remember { mutableStateOf<android.webkit.WebView?>(null) }
    var dosyaGeri by remember { mutableStateOf<android.webkit.ValueCallback<Array<Uri>>?>(null) }
    val guncelKapat = rememberUpdatedState(kapat)
    val secici = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        dosyaGeri?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        dosyaGeri = null
    }
    BackHandler { kapat() }
    DisposableEffect(Unit) {
        onDispose {
            dosyaGeri?.onReceiveValue(null)
            web?.apply { stopLoading(); removeJavascriptInterface("DedoHost"); destroy() }
        }
    }
    androidx.compose.ui.window.Dialog(kapat, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color(0xFF0B0C10))) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { c ->
                    val yukleyici = androidx.webkit.WebViewAssetLoader.Builder()
                        .addPathHandler("/assets/", androidx.webkit.WebViewAssetLoader.AssetsPathHandler(c))
                        .build()
                    android.webkit.WebView(c).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        setBackgroundColor(android.graphics.Color.parseColor("#0B0C10"))
                        addJavascriptInterface(object {
                            @android.webkit.JavascriptInterface
                            fun geri() { post { guncelKapat.value() } }
                        }, "DedoHost")
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onShowFileChooser(v: android.webkit.WebView, geri: android.webkit.ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                                dosyaGeri?.onReceiveValue(null)
                                dosyaGeri = geri
                                return runCatching { secici.launch("image/*"); true }.getOrElse { dosyaGeri = null; false }
                            }
                        }
                        webViewClient = object : androidx.webkit.WebViewClientCompat() {
                            override fun shouldInterceptRequest(v: android.webkit.WebView, r: android.webkit.WebResourceRequest) =
                                yukleyici.shouldInterceptRequest(r.url)
                            override fun shouldOverrideUrlLoading(v: android.webkit.WebView, r: android.webkit.WebResourceRequest) =
                                r.url.host != androidx.webkit.WebViewAssetLoader.DEFAULT_DOMAIN
                        }
                        loadUrl("https://${androidx.webkit.WebViewAssetLoader.DEFAULT_DOMAIN}/assets/k3d/index.html?gomulu&kansiz=${if (kansiz) 1 else 0}")
                        web = this
                    }
                },
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            )
        }
    }
}
