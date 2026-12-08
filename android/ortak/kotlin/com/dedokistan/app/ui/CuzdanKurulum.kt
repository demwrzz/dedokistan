package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.cuzdan.Anahtar
import com.dedokistan.app.cuzdan.Cuzdan
import kotlinx.coroutines.launch

private enum class Adim { Karsilama, Uyari, Kelimeler, Dogrula, IceAktar, Sifre }

/** Cüzdan yoksa: yeni oluştur veya 12 kelimeyle içe aktar. */
@Composable
fun CuzdanKurulum(kapat: () -> Unit) {
    var adim by remember { mutableStateOf(Adim.Karsilama) }
    var kelimeler by remember { mutableStateOf("") }
    var yeni by remember { mutableStateOf(true) }

    GeriTusu(true) {
        adim = when (adim) {
            Adim.Karsilama -> { kapat(); Adim.Karsilama }
            Adim.Uyari, Adim.IceAktar -> Adim.Karsilama
            Adim.Kelimeler -> Adim.Uyari
            Adim.Dogrula -> Adim.Kelimeler
            Adim.Sifre -> if (yeni) Adim.Karsilama else Adim.IceAktar
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        UstCubuk(
            when (adim) {
                Adim.Karsilama -> "Kripto Cüzdan"; Adim.Uyari -> "Önce bunu oku"; Adim.Kelimeler -> "Kurtarma kelimelerin"
                Adim.Dogrula -> "Kelimeleri doğrula"; Adim.IceAktar -> "Cüzdanı içe aktar"; Adim.Sifre -> "Cüzdan şifresi"
            },
        ) {
            adim = when (adim) {
                Adim.Karsilama -> { kapat(); Adim.Karsilama }
                Adim.Uyari, Adim.IceAktar -> Adim.Karsilama
                Adim.Kelimeler -> Adim.Uyari
                Adim.Dogrula -> Adim.Kelimeler
                Adim.Sifre -> if (yeni) Adim.Karsilama else Adim.IceAktar
            }
        }
        AnimatedContent(adim, transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() }, label = "kurulum") { a ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                when (a) {
                    Adim.Karsilama -> Karsilama(
                        yeniOlustur = { yeni = true; kelimeler = Anahtar.yeniKelimeler(); adim = Adim.Sifre },  // kelimeler sonra yedeklenebilir
                        iceAktar = { yeni = false; kelimeler = ""; adim = Adim.IceAktar },
                    )
                    Adim.Uyari -> Uyari { adim = Adim.Kelimeler }
                    Adim.Kelimeler -> { GizliEkran(); KelimeleriGoster(kelimeler) { adim = Adim.Dogrula } }
                    Adim.Dogrula -> { GizliEkran(); Dogrula(kelimeler) { adim = Adim.Sifre } }
                    Adim.IceAktar -> { GizliEkran(); IceAktar { kelimeler = it; adim = Adim.Sifre } }
                    Adim.Sifre -> SifreBelirle(kelimeler, yeni)
                }
            }
        }
    }
}

@Composable
private fun Karsilama(yeniOlustur: () -> Unit, iceAktar: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(12.dp))
        Box(Modifier.belir(0).size(80.dp).clip(RoundedCornerShape(24.dp)).background(Yuzey2).border(1.dp, Cizgi, RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.AccountBalanceWallet, null, Modifier.size(36.dp), tint = Metin)
        }
        Spacer(Modifier.height(20.dp))
        Text("Kripto cüzdan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.belir(1))
        Text("Anahtarı sende olan, gerçek bir cüzdan.", color = Soluk, textAlign = TextAlign.Center, modifier = Modifier.belir(1))
        Spacer(Modifier.height(24.dp))
        Kart(Modifier.fillMaxWidth().belir(2), ic = 4.dp) {
            Ozellik(Icons.Rounded.Lock, "Anahtarların yalnızca bu cihazda", "Şifreyle kilitlenir, hiçbir sunucuya gönderilmez")
            Ozellik(Icons.Rounded.Hub, "11 ağ", "Bitcoin, Solana, Ethereum, BNB, Litecoin, Dogecoin ve daha fazlası")
            Ozellik(Icons.Rounded.Toll, "Binlerce token", "USDT, USDC ve meme coinler; adıyla bul, ekle")
            Ozellik(Icons.Rounded.SyncAlt, "Diğer cüzdanlarla uyumlu", "Trust Wallet, Phantom, MetaMask ile aynı adresler")
        }
        Spacer(Modifier.height(24.dp))
        Button(yeniOlustur, Modifier.fillMaxWidth().height(52.dp).belir(3), shape = CircleShape) {
            Text("Yeni cüzdan oluştur", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(iceAktar, Modifier.fillMaxWidth().height(52.dp).belir(3), shape = CircleShape) {
            Text("Var olan cüzdanı içe aktar", color = Metin)
        }
    }
}

@Composable
private fun Ozellik(ikon: androidx.compose.ui.graphics.vector.ImageVector, baslik: String, alt: String) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        IkonKutusu({ Icon(ikon, null, Modifier.size(18.dp), tint = Metin) }, boyut = 36.dp)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(baslik, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            Text(alt, color = Soluk, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Uyari(devam: () -> Unit) {
    var a by remember { mutableStateOf(false) }
    var b by remember { mutableStateOf(false) }
    var c by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        IkonKutusu({ Icon(Icons.Rounded.WarningAmber, null, Modifier.size(28.dp), tint = Sari) }, boyut = 60.dp, renk = Sari.copy(alpha = .12f))
    }
    Text(
        "Birazdan 12 kelime göreceksin. Bu kelimeler cüzdanının ta kendisi: kelimeleri bilen herkes paranı alabilir.",
        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    )
    OnayKutusu(a, { a = it }, "Kelimeleri kaybedersem paramı geri alamam. Dedokistan bile kurtaramaz.")
    OnayKutusu(b, { b = it }, "Kelimeleri kimseyle paylaşmayacağım. Discord'da, DM'de, \"destek\" diyen birine bile.")
    OnayKutusu(c, { c = it }, "Kağıda yazıp güvenli bir yerde saklayacağım (ekran görüntüsü değil).")
    Spacer(Modifier.height(20.dp))
    Button(devam, Modifier.fillMaxWidth().height(52.dp), enabled = a && b && c, shape = CircleShape) {
        Text("Anladım, kelimeleri göster", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OnayKutusu(secili: Boolean, degis: (Boolean) -> Unit, metin: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(Yuzey)
            .border(1.dp, if (secili) Color(0x33FFFFFF) else Cizgi, RoundedCornerShape(14.dp))
            .clickable { degis(!secili) }.padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(secili, degis)
        Text(metin, fontSize = 14.sp)
    }
}

@Composable
fun KelimeIzgarasi(kelimeler: String) {
    val l = kelimeler.split(" ")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        l.chunked(3).forEachIndexed { satir, uc ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uc.forEachIndexed { i, k ->
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Yuzey2).padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${satir * 3 + i + 1}", color = Soluk, fontSize = 12.sp, modifier = Modifier.width(20.dp))
                        Text(k, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace, fontSize = 14.sp, maxLines = 1)
                    }
                }
                repeat(3 - uc.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun KelimeleriGoster(kelimeler: String, devam: () -> Unit) {
    var goster by remember { mutableStateOf(false) }
    Text("Bu 12 kelimeyi sırasıyla kağıda yaz. Bir sonraki adımda soracağız.", color = Soluk)
    Spacer(Modifier.height(16.dp))
    Box {
        KelimeIzgarasi(kelimeler)
        if (!goster) {
            Box(
                Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)).background(Yuzey).clickable { goster = true },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(36.dp))
                    Text("Görmek için dokun", fontWeight = FontWeight.SemiBold)
                    Text("Etrafında kimse olmadığından emin ol", color = Soluk, fontSize = 12.sp)
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Text("Ekran görüntüsü alma, kopyalayıp bir yere yapıştırma.", color = Kirmizi, fontSize = 13.sp)
    Spacer(Modifier.height(20.dp))
    Button(devam, Modifier.fillMaxWidth().height(52.dp), enabled = goster, shape = CircleShape) {
        Text("Yazdım, devam et", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun Dogrula(kelimeler: String, devam: () -> Unit) {
    val l = remember(kelimeler) { kelimeler.split(" ") }
    val sorular = remember(kelimeler) { l.indices.shuffled().take(3).sorted() }
    val secenekler = remember(kelimeler) {
        val havuz = Anahtar.ingilizceKelimeler()
        sorular.map { i -> (listOf(l[i]) + (havuz - l.toSet()).shuffled().take(3)).shuffled() }
    }
    val cevap = remember(kelimeler) { mutableStateListOf<String?>(null, null, null) }
    var hata by remember { mutableStateOf(false) }

    Text("Doğru kelimeleri seç.", color = Soluk)
    Spacer(Modifier.height(12.dp))
    sorular.forEachIndexed { s, i ->
        Text("${i + 1}. kelime", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            secenekler[s].forEach { k ->
                val sec = cevap[s] == k
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (sec) Mor.copy(alpha = .45f) else Yuzey2)
                        .border(1.dp, if (sec) Mor else Color.Transparent, RoundedCornerShape(12.dp))
                        .clickable { cevap[s] = k; hata = false }.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(k, fontFamily = FontFamily.Monospace, fontSize = 13.sp, maxLines = 1) }
            }
        }
    }
    if (hata) Text("Yanlış seçim var. Kağıdına tekrar bak.", color = Kirmizi, modifier = Modifier.padding(top = 14.dp))
    Spacer(Modifier.height(24.dp))
    Button(
        { if (sorular.indices.all { cevap[it] == l[sorular[it]] }) devam() else hata = true },
        Modifier.fillMaxWidth().height(52.dp), enabled = cevap.all { it != null }, shape = CircleShape,
    ) { Text("Doğrula", fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun IceAktar(devam: (String) -> Unit) {
    var metin by remember { mutableStateOf("") }
    val sayi = Anahtar.duzenle(metin).split(" ").count { it.isNotEmpty() }
    val gecerli = remember(metin) { Anahtar.gecerliMi(metin) }
    Text("Trust Wallet, Exodus, MetaMask veya başka bir cüzdandaki 12 (ya da 24) kelimeni boşlukla ayırarak yaz.", color = Soluk)
    Spacer(Modifier.height(14.dp))
    OutlinedTextField(
        metin, { metin = it }, Modifier.fillMaxWidth().heightIn(min = 140.dp),
        placeholder = { Text("kelime1 kelime2 kelime3 …") },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
        shape = CircleShape,
    )
    Text(
        when {
            sayi == 0 -> ""
            gecerli -> "Geçerli kurtarma ifadesi ($sayi kelime)"
            sayi in setOf(12, 15, 18, 21, 24) -> "Kelimelerden biri yanlış veya sıra hatalı"
            else -> "$sayi kelime"
        },
        color = if (gecerli) Yesil else Soluk, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
    )
    Spacer(Modifier.height(20.dp))
    Button({ devam(Anahtar.duzenle(metin)) }, Modifier.fillMaxWidth().height(52.dp), enabled = gecerli, shape = CircleShape) {
        Text("Devam", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SifreBelirle(kelimeler: String, yeni: Boolean) {
    var s1 by remember { mutableStateOf("") }
    var s2 by remember { mutableStateOf("") }
    var calisiyor by remember { mutableStateOf(false) }
    var hata by remember { mutableStateOf<String?>(null) }
    val kapsam = rememberCoroutineScope()
    Text(
        if (yeni) "Para gönderirken ve kelimeleri görürken bu şifre sorulacak. 12 kurtarma kelimeni sonra cüzdandan yedekleyebilirsin; biz ara ara hatırlatacağız."
        else "Para gönderirken ve kelimeleri görürken bu şifre sorulacak. Unutursan 12 kelimeyle geri yükleyebilirsin.",
        color = Soluk,
    )
    Spacer(Modifier.height(16.dp))
    SifreAlani(s1, { s1 = it; hata = null }, "Şifre (en az 8 karakter)")
    Spacer(Modifier.height(10.dp))
    SifreAlani(s2, { s2 = it; hata = null }, "Şifre tekrar")
    val guc = when {
        s1.length < 8 -> 0
        s1.length >= 12 && s1.any { it.isDigit() } && s1.any { it.isLetter() } && s1.any { !it.isLetterOrDigit() } -> 3
        s1.length >= 10 && s1.any { it.isDigit() } && s1.any { it.isLetter() } -> 2
        else -> 1
    }
    if (s1.isNotEmpty()) {
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { Box(Modifier.padding(end = 4.dp).width(40.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (it < guc) listOf(Kirmizi, Sari, Yesil)[guc - 1] else Yuzey2)) }
            Spacer(Modifier.width(8.dp))
            Text(listOf("Çok kısa", "Zayıf", "İyi", "Güçlü")[guc], color = Soluk, fontSize = 12.sp)
        }
    }
    hata?.let { Text(it, color = Kirmizi, modifier = Modifier.padding(top = 10.dp)) }
    Spacer(Modifier.height(24.dp))
    Button(
        {
            when {
                s1.length < 8 -> hata = "Şifre en az 8 karakter olmalı."
                s1 != s2 -> hata = "Şifreler aynı değil."
                else -> kapsam.launch {
                    calisiyor = true
                    try { Cuzdan.olustur(kelimeler, s1, yedekli = !yeni) } catch (e: Exception) { hata = e.message; calisiyor = false }
                }
            }
        },
        Modifier.fillMaxWidth().height(52.dp), enabled = !calisiyor && s1.isNotEmpty() && s2.isNotEmpty(), shape = CircleShape,
    ) {
        if (calisiyor) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Soluk); Spacer(Modifier.width(10.dp)); Text("Cüzdan kilitleniyor…") }
        else Text(if (yeni) "Cüzdanı oluştur" else "Cüzdanı içe aktar", fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SifreAlani(deger: String, degis: (String) -> Unit, etiket: String, modifier: Modifier = Modifier.fillMaxWidth()) {
    var goster by remember { mutableStateOf(false) }
    OutlinedTextField(
        deger, degis, modifier,
        label = { Text(etiket) }, singleLine = true,
        visualTransformation = if (goster) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        leadingIcon = { Icon(Icons.Rounded.Lock, null) },
        trailingIcon = { IconButton({ goster = !goster }) { Icon(if (goster) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, "Göster") } },
        shape = CircleShape,
    )
}

@Composable
fun UstCubuk(baslik: String, sag: @Composable RowScope.() -> Unit = {}, geri: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(geri) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri") }
        Text(baslik, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
        sag()
    }
}

private enum class YAdim { Uyari, Kelimeler, Dogrula }

/** Cüzdan oluşturulduktan sonra "Şimdi yedekle": uyarı → 12 kelime → doğrulama. */
@Composable
fun YedeklemeAkisi(kelimeler: String, bitti: () -> Unit, iptal: () -> Unit) {
    var adim by remember { mutableStateOf(YAdim.Uyari) }
    val geri = { when (adim) { YAdim.Uyari -> iptal(); YAdim.Kelimeler -> adim = YAdim.Uyari; YAdim.Dogrula -> adim = YAdim.Kelimeler } }
    GeriTusu(true) { geri() }
    GizliEkran()
    UstCubuk(when (adim) { YAdim.Uyari -> "Cüzdanı yedekle"; YAdim.Kelimeler -> "Kurtarma kelimelerin"; YAdim.Dogrula -> "Kelimeleri doğrula" }) { geri() }
    AnimatedContent(adim, transitionSpec = { (slideInHorizontally { it / 4 } + fadeIn()) togetherWith fadeOut() }, label = "yedek") { a ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
            when (a) {
                YAdim.Uyari -> Uyari { adim = YAdim.Kelimeler }
                YAdim.Kelimeler -> KelimeleriGoster(kelimeler) { adim = YAdim.Dogrula }
                YAdim.Dogrula -> Dogrula(kelimeler) { Cuzdan.yedeklendiIsaretle(); bitti() }
            }
        }
    }
}
