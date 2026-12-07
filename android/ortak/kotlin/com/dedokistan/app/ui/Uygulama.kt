package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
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

enum class Sekme(val ad: String, val ikon: ImageVector) {
    Ana("Ana Sayfa", Icons.Rounded.Home),
    Sohbet("Sohbet", Icons.Rounded.Forum),
    Kesfet("Keşfet", Icons.Rounded.Explore),
    Online("Online", Icons.Rounded.Group),
    Profil("Profil", Icons.Rounded.Person),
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
            transitionSpec = { (fadeIn(tween(500)) + scaleIn(initialScale = .92f)) togetherWith fadeOut(tween(250)) },
            label = "kok",
        ) { ekran ->
            when (ekran) {
                0 -> AcilisEkrani()
                1 -> GirisEkrani(onGiris = { ben = it })
                else -> ben?.let { k ->
                    AnaIskelet(ben = k, benGuncelle = { ben = it }, cikis = {
                        Platform.cikisYapildi(); Api.tokenAyarla(null); ben = null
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
        contentColor = Color.White,
        bottomBar = {
            NavigationBar(containerColor = Yuzey.copy(alpha = .92f)) {
                Sekme.entries.forEach { s ->
                    NavigationBarItem(
                        selected = sekme == s,
                        onClick = { sekme = s; if (s != Sekme.Kesfet) detay = null },
                        icon = { Icon(s.ikon, s.ad) },
                        label = { Text(s.ad, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Mor.copy(alpha = .35f)),
                    )
                }
            }
        },
    ) { ic ->
        Box(Modifier.padding(ic).fillMaxSize()) {
            AnimatedContent(
                targetState = sekme,
                transitionSpec = {
                    val ileri = targetState.ordinal > initialState.ordinal
                    (slideInHorizontally(tween(320)) { if (ileri) it / 4 else -it / 4 } + fadeIn(tween(320))) togetherWith
                        (slideOutHorizontally(tween(250)) { if (ileri) -it / 4 else it / 4 } + fadeOut(tween(200)))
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
    AnimatedVisibility(cuzdanAcik, enter = slideInVertically { it / 3 } + fadeIn(), exit = slideOutVertically { it / 3 } + fadeOut()) {
        CuzdanEkrani { cuzdanAcik = false }
    }
}
