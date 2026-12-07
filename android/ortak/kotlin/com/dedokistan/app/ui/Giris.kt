package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun Logo(boyut: Int = 96) {
    val t = rememberInfiniteTransition(label = "logo")
    val s by t.animateFloat(1f, 1.08f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
    val r by t.animateFloat(-6f, 6f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "r")
    Box(
        Modifier.size(boyut.dp).scale(s).rotate(r).clip(RoundedCornerShape((boyut / 3.5).dp)).background(AnaGradyan),
        contentAlignment = Alignment.Center,
    ) { Text("D", fontSize = (boyut / 2).sp, fontWeight = FontWeight.Black) }
}

@Composable
fun AcilisEkrani() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(110)
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(color = Pembe)
        }
    }
}

@Composable
fun GirisEkrani(onGiris: (Kullanici) -> Unit) {
    var kayitModu by remember { mutableStateOf(false) }
    var ad by remember { mutableStateOf("") }
    var sifre by remember { mutableStateOf("") }
    var sifreGoster by remember { mutableStateOf(false) }
    var sunucu by remember { mutableStateOf(Api.sunucu) }
    var sunucuAcik by remember { mutableStateOf(Api.sunucu.isBlank()) }
    var hata by remember { mutableStateOf<String?>(null) }
    var bekliyor by remember { mutableStateOf(false) }
    val kapsam = rememberCoroutineScope()

    fun gonder() {
        if (bekliyor) return
        hata = null
        if (sunucu.isBlank()) { hata = "Önce sunucu adresini yaz."; sunucuAcik = true; return }
        Api.sunucuAyarla(sunucu)
        bekliyor = true
        kapsam.launch {
            try {
                val r = Api.post(if (kayitModu) "/api/kayit" else "/api/giris", JSONObject().put("kullanici", ad.trim()).put("sifre", sifre))
                Api.tokenAyarla(r.getString("token"))
                onGiris(Kullanici.json(r.getJSONObject("kullanici")))
            } catch (e: ApiHata) {
                hata = e.message
            } finally { bekliyor = false }
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Spacer(Modifier.height(24.dp))
        Logo()
        Spacer(Modifier.height(20.dp))
        Text("Dedokistan", fontSize = 36.sp, fontWeight = FontWeight.Black)
        Text("Her şey için her şey. Artık cebinde. 📱", color = Soluk, textAlign = TextAlign.Center)
        Spacer(Modifier.height(28.dp))

        Kart(Modifier.fillMaxWidth()) {
            // Giriş / Kayıt seçici
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Arka.copy(alpha = .6f)).padding(4.dp)) {
                listOf(false to "Giriş yap", true to "Kayıt ol").forEach { (mod, yazi) ->
                    val secili = kayitModu == mod
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .then(if (secili) Modifier.background(AnaGradyan) else Modifier)
                            .clickableSade { kayitModu = mod; hata = null }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text(yazi, fontWeight = FontWeight.Bold, color = if (secili) androidx.compose.ui.graphics.Color.White else Soluk) }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                ad, { ad = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Kullanıcı adı") },
                leadingIcon = { Icon(Icons.Rounded.Person, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                sifre, { sifre = it }, Modifier.fillMaxWidth(), label = { Text("Şifre") },
                leadingIcon = { Icon(Icons.Rounded.Lock, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                visualTransformation = if (sifreGoster) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton({ sifreGoster = !sifreGoster }) {
                        Icon(if (sifreGoster) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { gonder() }),
            )
            AnimatedVisibility(sunucuAcik && !Api.sabitSunucu) {
                OutlinedTextField(
                    sunucu, { sunucu = it.trim() }, Modifier.fillMaxWidth().padding(top = 10.dp),
                    label = { Text("Sunucu adresi") }, placeholder = { Text("xxx.up.railway.app") },
                    leadingIcon = { Icon(Icons.Rounded.Dns, null) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            AnimatedVisibility(hata != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Text("⚠️ ${hata ?: ""}", color = Kirmizi, modifier = Modifier.padding(top = 12.dp))
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = ::gonder, enabled = !bekliyor && ad.length >= 3 && sifre.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
            ) {
                AnimatedContent(bekliyor, label = "btn") { b ->
                    if (b) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp, color = androidx.compose.ui.graphics.Color.White)
                    else Text(if (kayitModu) "Hesap oluştur 🚀" else "Giriş yap", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
        if (!Api.sabitSunucu) TextButton({ sunucuAcik = !sunucuAcik }, Modifier.padding(top = 8.dp)) {
            Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text("Sunucu ayarı", color = Soluk)
        }
    }
}

/** Dalga efekti olmayan sade tıklama. */
fun Modifier.clickableSade(onClick: () -> Unit): Modifier = composed {
    clickable(remember { MutableInteractionSource() }, null, onClick = onClick)
}

@Composable
fun AvatarBalon(avatar: String, boyut: Int = 44, online: Boolean? = null) {
    Box {
        Box(Modifier.size(boyut.dp).clip(CircleShape).background(Yuzey2), contentAlignment = Alignment.Center) {
            if (avatar.startsWith("http")) {
                coil3.compose.AsyncImage(avatar, null, Modifier.fillMaxSize().clip(CircleShape))
            } else Text(avatar, fontSize = (boyut / 2).sp)
        }
        if (online != null) {
            val t = rememberInfiniteTransition(label = "nabiz")
            val a by t.animateFloat(1f, .4f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
            Box(
                Modifier.align(Alignment.BottomEnd).size((boyut / 3.5).dp).clip(CircleShape).background(Arka).padding(2.dp)
                    .clip(CircleShape).background(if (online) Yesil.copy(alpha = a) else Soluk.copy(alpha = .5f))
            )
        }
    }
}
