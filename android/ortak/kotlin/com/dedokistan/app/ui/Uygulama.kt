package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.dedokistan.app.Api
import com.dedokistan.app.Platform
import com.dedokistan.app.Gezinti
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import kotlinx.coroutines.delay

enum class Sekme(val ad: String, val ikon: ImageVector, val bos: ImageVector) {
    Ana("Ana Sayfa", Icons.Rounded.Home, Icons.Outlined.Home),
    Sohbet("Sohbet", Icons.Rounded.Forum, Icons.Outlined.Forum),
    Kesfet("Keşfet", Icons.Rounded.Explore, Icons.Outlined.Explore),
    Online("Online", Icons.Rounded.Group, Icons.Outlined.Group),
    Profil("Profil", Icons.Rounded.Person, Icons.Outlined.Person),
}

/** Uygulamanın kökü: giriş yapılmamışsa giriş ekranı, yapılmışsa sekmeli ana ekran. */
@Composable
fun Uygulama() {
    var ben by remember { mutableStateOf<Kullanici?>(null) }
    var kontrol by remember { mutableStateOf(Api.token != null) }

    // Kayıtlı oturum varsa doğrula
    LaunchedEffect(Unit) {
        if (Api.token != null) {
            try {
                ben = Kullanici.json(Api.get("/api/ben"))
            } catch (e: ApiHata) {
                if (e.kod == 401) Api.tokenAyarla(null)
            }
            kontrol = false
        }
    }

    // Cüzdan hesaba özeldir: kim giriş yaptıysa yalnızca onun cüzdanı yüklenir
    remember(ben?.id, kontrol) { if (!kontrol) com.dedokistan.app.cuzdan.Cuzdan.kullaniciAyarla(ben?.id); 0 }

    // Giriş yapılınca bildirimleri hazırla (izin, arka plan servisi…)
    OturumKancasi(ben?.id)

    // Arka planda düzenli "buradayım" sinyali: online listesinde görünmek için
    LaunchedEffect(ben?.id) {
        while (ben != null) {
            delay(45_000)
            try { ben = Kullanici.json(Api.get("/api/ben")) } catch (e: ApiHata) {
                if (e.kod == 401) { Api.tokenAyarla(null); ben = null }
            }
        }
    }

    CanliArkaPlan {
        AnimatedContent(
            targetState = when { kontrol -> 0; ben == null -> 1; else -> 2 },
            transitionSpec = { (fadeIn(tween(420, 80, Vurgulu)) + scaleIn(tween(420, 80, Vurgulu), initialScale = .97f)) togetherWith fadeOut(tween(160)) },
            label = "kok",
        ) { ekran ->
            when (ekran) {
                0 -> AcilisEkrani()
                1 -> GirisEkrani(onGiris = { ben = it })
                else -> ben?.let { k ->
                    AnaIskelet(ben = k, benGuncelle = { ben = it }, cikis = {
                        Platform.cikisYapildi(); Api.tokenAyarla(null); com.dedokistan.app.cuzdan.Cuzdan.kullaniciAyarla(null); ben = null
                    })
                }
            }
        }
        GuncellemeDenetleyici()
    }
}

@Composable
fun AnaIskelet(ben: Kullanici, benGuncelle: (Kullanici) -> Unit, cikis: () -> Unit) {
    var sekme by rememberSaveable { mutableStateOf(Sekme.Ana) }
    var detay by remember { mutableStateOf<KesfetOgesi?>(null) }
    var cuzdanAcik by rememberSaveable { mutableStateOf(false) }

    // Güncellemeden sonra yenilikleri göster
    YeniliklerKancasi()

    // Bildirime dokunulunca sohbet sekmesine geç
    LaunchedEffect(Gezinti.istenenSekme) {
        if (Gezinti.istenenSekme == "sohbet") { sekme = Sekme.Sohbet; detay = null }
        Gezinti.istenenSekme = null
    }

    GeriTusu(detay != null || sekme != Sekme.Ana) {
        if (detay != null) detay = null else sekme = Sekme.Ana
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = Metin,
        bottomBar = { AltMenu(sekme) { s -> sekme = s; if (s != Sekme.Kesfet) detay = null } },
    ) { ic ->
        Box(Modifier.padding(ic).fillMaxSize()) {
            AnimatedContent(
                targetState = sekme,
                // "Fade through": eski sekme hızla söner, yenisi hafifçe büyüyerek gelir
                transitionSpec = {
                    (fadeIn(tween(260, 70, Vurgulu)) + scaleIn(tween(260, 70, Vurgulu), initialScale = .985f)) togetherWith fadeOut(tween(90))
                },
                label = "sekme",
            ) { s ->
                when (s) {
                    Sekme.Ana -> AnaSayfa(ben, git = { o -> detay = o; sekme = Sekme.Kesfet }, sohbet = { sekme = Sekme.Sohbet }, cuzdan = { cuzdanAcik = true })
                    Sekme.Sohbet -> SohbetEkrani(ben)
                    Sekme.Kesfet -> KesfetEkrani(detay, sec = { detay = it })
                    Sekme.Online -> OnlineEkrani(ben)
                    Sekme.Profil -> ProfilEkrani(ben, benGuncelle, cikis)
                }
            }
        }
    }

    // Kripto cüzdan tam ekran açılır
    AnimatedVisibility(
        cuzdanAcik,
        enter = slideInVertically(tween(380, easing = Vurgulu)) { it / 6 } + fadeIn(tween(240)),
        exit = slideOutVertically(tween(220, easing = VurguluCikis)) { it / 8 } + fadeOut(tween(180)),
    ) {
        CuzdanEkrani { cuzdanAcik = false }
    }
}

/** Alt menü: seçili sekmenin arkasında kayan bir hap, dolu/boş ikon geçişi. */
@Composable
fun AltMenu(secili: Sekme, sec: (Sekme) -> Unit) {
    val h = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().background(Arka.copy(alpha = .96f))) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Cizgi))
        BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp)) {
            val adet = Sekme.entries.size
            val genislik = maxWidth / adet
            val x by animateDpAsState(genislik * secili.ordinal, spring(.78f, Spring.StiffnessMediumLow), label = "hap")
            Box(
                Modifier.offset(x = x + (genislik - 56.dp) / 2, y = 8.dp).size(56.dp, 30.dp)
                    .clip(CircleShape).background(Yuzey3)
            )
            Row(Modifier.fillMaxSize()) {
                Sekme.entries.forEach { s ->
                    val aktif = s == secili
                    val renk by animateColorAsState(if (aktif) Metin else Soluk2, tween(200), label = "r")
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clickableSade {
                            if (!aktif) h.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            sec(s)
                        }.padding(top = 11.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Crossfade(aktif, animationSpec = tween(180), label = "ikon") { a ->
                            Icon(if (a) s.ikon else s.bos, s.ad, Modifier.size(22.dp), tint = renk)
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(s.ad, color = renk, fontSize = 11.sp, fontWeight = if (aktif) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}
