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

/** PC'de sesli kanal (ekran paylaşımıyla birlikte) varsayılan tarayıcıda açılır. */
const val SES_UYGULAMADA = false

/** PC arayüzü: Enter gönderir, Shift+Enter yeni satır; fareyle üstüne gelince araçlar. */
const val MASAUSTU = true

/** Kanal ekranı açıkken o kanaldan bildirim gelmesin. Pencere odaktaysa true döner. */
@Composable
fun KanalGorunurlukKancasi(kid: Int): Boolean {
    DisposableEffect(kid) {
        Platform.gorunenKanal = kid
        onDispose { if (Platform.gorunenKanal == kid) Platform.gorunenKanal = 0 }
    }
    return androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
}

@Composable
fun SesKatmani() {}
