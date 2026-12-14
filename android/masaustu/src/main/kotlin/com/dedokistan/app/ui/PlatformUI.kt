package com.dedokistan.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dedokistan.app.*
import java.io.File
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.system.exitProcess

/** PC'de geri tuşu yok; ekrandaki geri okları kullanılıyor. */
@Composable
fun GeriTusu(aktif: Boolean, f: () -> Unit) {}

@Composable
fun OturumKancasi(benId: Int?) {}

@Composable
fun SohbetGorunurlukKancasi() {
    DisposableEffect(Unit) {
        Platform.sohbetGorunuyor = true
        onDispose { Platform.sohbetGorunuyor = false }
    }
}

@Composable
fun GuncellemeKancasi() {}

/** Yeni kurulum dosyasını indirip çalıştırır ve uygulamayı kapatır; kurulum eskisinin üstüne yazar. */
@Composable
fun rememberGuncellemeUygulayici(): suspend (YeniSurum) -> Unit = remember {
    { s ->
        val d = GuncellemeDurumu
        val klasor = File(System.getProperty("java.io.tmpdir"), "dedokistan-guncelleme")
        val f = Guncelleme.indir(klasor, "Dedokistan-${s.kod}.exe", s) { d.ilerleme = it }
        ProcessBuilder(f.absolutePath).start()
        exitProcess(0)
    }
}

@Composable
fun BildirimAyari() {
    var acik by remember { mutableStateOf(Api.depo.mantik("bildirim", true)) }
    Kart(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Sohbet bildirimleri", fontWeight = FontWeight.Bold)
                Text("Pencere kapalıyken de (sağ alttaki simgede çalışırken) yeni mesajlardan haberin olsun", color = Soluk, fontSize = 12.sp)
            }
            Switch(acik, { acik = it; Api.depo.mantikKoy("bildirim", it) })
        }
    }
}

/** PC'de video varsayılan tarayıcıda/oynatıcıda açılır. */
@Composable
fun VideoDiyalogu(baslik: String, url: String, kapat: () -> Unit) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    LaunchedEffect(url) {
        runCatching { uri.openUri(url) }
        kapat()
    }
}

@Composable
fun GizliEkran() {}

/** PC'de Roblox sayfası (gerçek 3D "Try On") varsayılan tarayıcıda açılır. */
@Composable
fun RobloxTarayici(url: String, kapat: () -> Unit) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    LaunchedEffect(url) {
        runCatching { uri.openUri(url) }
        kapat()
    }
}

private fun resimKlasoru() = File(System.getProperty("user.home"), ".dedokistan").also { it.mkdirs() }

/** Kukla yüzü için bilgisayardan fotoğraf seçer. */
@Composable
fun rememberResimSecici(sonuc: (androidx.compose.ui.graphics.ImageBitmap?) -> Unit): () -> Unit {
    val guncel = rememberUpdatedState(sonuc)
    return remember {
        {
            val yol = System.getenv("DEDO_TEST_FOTO") ?: run {
                val d = java.awt.FileDialog(null as java.awt.Frame?, "Yüz fotoğrafı seç", java.awt.FileDialog.LOAD)
                d.setFilenameFilter { _, n -> n.lowercase().let { it.endsWith(".png") || it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".webp") || it.endsWith(".bmp") || it.endsWith(".gif") } }
                d.isVisible = true
                d.file?.let { File(d.directory, it).path }
            }
            guncel.value(yol?.let { runCatching { resimCoz(File(it).readBytes()) }.getOrNull() })
        }
    }
}

private fun resimCoz(b: ByteArray): androidx.compose.ui.graphics.ImageBitmap {
    val img = org.jetbrains.skia.Image.makeFromEncoded(b)
    val m = maxOf(img.width, img.height)
    if (m <= 1600) return img.toComposeImageBitmap()
    val w = img.width * 1600 / m; val h = img.height * 1600 / m
    val yuzey = org.jetbrains.skia.Surface.makeRasterN32Premul(w, h)
    yuzey.canvas.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(img.width.toFloat(), img.height.toFloat()), org.jetbrains.skia.Rect.makeWH(w.toFloat(), h.toFloat()), org.jetbrains.skia.SamplingMode.LINEAR, null, true)
    return yuzey.makeImageSnapshot().toComposeImageBitmap()
}

fun resimKaydet(ad: String, img: androidx.compose.ui.graphics.ImageBitmap?) {
    val f = File(resimKlasoru(), "$ad.png")
    if (img == null) { f.delete(); return }
    val veri = org.jetbrains.skia.Image.makeFromBitmap(img.asSkiaBitmap()).encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG) ?: return
    f.writeBytes(veri.bytes)
}

fun resimYukle(ad: String): androidx.compose.ui.graphics.ImageBitmap? {
    val f = File(resimKlasoru(), "$ad.png")
    if (!f.exists()) return null
    return runCatching { resimCoz(f.readBytes()) }.getOrNull()
}

/** PC'de 3D kukla varsayılan tarayıcıda açılır (Compose penceresinde WebGL yok). */
const val UC_TARAYICIDA = true

/**
 * Jar'ın içindeki k3d/ sayfasını yalnızca bu bilgisayardan (127.0.0.1) erişilebilen küçük bir
 * sunucuyla yayınlar. Kayıtlar (ayarlar, hafıza) tarayıcıda kalsın diye hep aynı port denenir.
 */
internal object K3dSunucu {
    private var adres: String? = null
    private val TURLER = mapOf("html" to "text/html; charset=utf-8", "js" to "text/javascript", "json" to "application/json",
        "glb" to "model/gltf-binary", "webp" to "image/webp", "txt" to "text/plain; charset=utf-8")
    private val YOL_RE = Regex("^(index\\.html|k3d\\.js|v/[A-Za-z0-9_.-]+)$")

    @Synchronized
    fun baslat(): String {
        adres?.let { return it }
        val sunucu = listOf(47813, 47814, 0).firstNotNullOf { p ->
            runCatching { com.sun.net.httpserver.HttpServer.create(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), p), 0) }.getOrNull()
        }
        sunucu.createContext("/k3d/") { x ->
            x.use {
                val ad = x.requestURI.path.removePrefix("/k3d/").ifEmpty { "index.html" }
                val veri = if (x.requestMethod == "GET" && YOL_RE.matches(ad) && !ad.contains(".."))
                    K3dSunucu::class.java.getResourceAsStream("/k3d/$ad")?.use { s -> s.readBytes() } else null
                if (veri == null) { x.sendResponseHeaders(404, -1); return@use }
                x.responseHeaders.add("Content-Type", TURLER[ad.substringAfterLast('.')] ?: "application/octet-stream")
                x.responseHeaders.add("Cache-Control", if (ad.startsWith("v/")) "max-age=86400" else "no-cache")
                x.sendResponseHeaders(200, veri.size.toLong())
                x.responseBody.write(veri)
            }
        }
        sunucu.executor = java.util.concurrent.Executors.newFixedThreadPool(4) { r -> Thread(r, "k3d").apply { isDaemon = true } }
        sunucu.start()
        return "http://127.0.0.1:${sunucu.address.port}/k3d/".also { adres = it }
    }
}

@Composable
fun Kukla3D(kansiz: Boolean, kapat: () -> Unit) {
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    LaunchedEffect(Unit) {
        val url = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { K3dSunucu.baslat() }.getOrNull() }
        if (url != null) runCatching { uri.openUri(url + "?kansiz=" + (if (kansiz) 1 else 0)) }
        kapat()
    }
}
