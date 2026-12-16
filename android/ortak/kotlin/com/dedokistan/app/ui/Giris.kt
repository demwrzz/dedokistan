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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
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

/** Marka işareti: turuncu kare üzerinde "D". İlk açılışta bir kez yaylanarak belirir. */
@Composable
fun Logo(boyut: Int = 72, animasyon: Boolean = true) {
    val s = remember { Animatable(if (animasyon) .6f else 1f) }
    val a = remember { Animatable(if (animasyon) 0f else 1f) }
    LaunchedEffect(Unit) {
        launch { s.animateTo(1f, spring(.55f, Spring.StiffnessLow)) }
        a.animateTo(1f, tween(300))
    }
    Box(
        Modifier.size(boyut.dp).graphicsLayer { scaleX = s.value; scaleY = s.value; alpha = a.value }
            .clip(RoundedCornerShape((boyut * .28f).dp)).background(AnaGradyan),
        contentAlignment = Alignment.Center,
    ) { Text("D", fontSize = (boyut * .52f).sp, fontWeight = FontWeight.Black, color = androidx.compose.ui.graphics.Color.White, letterSpacing = (-1).sp) }
}

@Composable
fun AcilisEkrani() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Logo(80)
        LinearProgressIndicator(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp).width(96.dp).height(2.dp).clip(CircleShape),
            color = Metin, trackColor = Yuzey3,
        )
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
        Spacer(Modifier.height(22.dp))
        Text("DedokCord", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold, modifier = Modifier.belir(1))
        Text("Sunucular, sesli sohbet ve ekran paylaşımı.", color = Soluk, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).belir(2))
        Spacer(Modifier.height(32.dp))

        Column(Modifier.widthIn(max = 440.dp).fillMaxWidth().belir(3)) {
            // Giriş / Kayıt seçici: altında kayan beyaz hap
            BoxWithConstraints(Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(Yuzey).border(1.dp, Cizgi, CircleShape).padding(4.dp)) {
                val yarim = maxWidth / 2
                val x by animateDpAsState(if (kayitModu) yarim else 0.dp, spring(.8f, Spring.StiffnessMediumLow), label = "secici")
                Box(Modifier.offset(x = x).width(yarim).fillMaxHeight().clip(CircleShape).background(Mor))
                Row(Modifier.fillMaxSize()) {
                    listOf(false to "Giriş yap", true to "Kayıt ol").forEach { (mod, yazi) ->
                        val renk by animateColorAsState(if (kayitModu == mod) Arka else Soluk, tween(200), label = "y")
                        Box(Modifier.weight(1f).fillMaxHeight().clickableSade { kayitModu = mod; hata = null }, contentAlignment = Alignment.Center) {
                            Text(yazi, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = renk)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                ad, { ad = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Kullanıcı adı") },
                leadingIcon = { Icon(Icons.Rounded.Person, null) }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = alanRenkleri(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                sifre, { sifre = it }, Modifier.fillMaxWidth(), label = { Text("Şifre") },
                leadingIcon = { Icon(Icons.Rounded.Lock, null) }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = alanRenkleri(),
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
                    leadingIcon = { Icon(Icons.Rounded.Dns, null) }, singleLine = true, shape = RoundedCornerShape(14.dp), colors = alanRenkleri(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }
            AnimatedVisibility(hata != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(16.dp), tint = Kirmizi); Spacer(Modifier.width(6.dp))
                    Text(hata ?: "", color = Kirmizi, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = ::gonder, enabled = !bekliyor && ad.length >= 3 && sifre.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = CircleShape,
            ) {
                AnimatedContent(bekliyor to kayitModu, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(100)) }, label = "btn") { (b, k) ->
                    if (b) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Arka)
                    else Text(if (k) "Hesap oluştur" else "Giriş yap", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                }
            }
        }
        if (!Api.sabitSunucu) TextButton({ sunucuAcik = !sunucuAcik }, Modifier.padding(top = 8.dp)) {
            Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text("Sunucu ayarı", color = Soluk)
        }
    }
}

/** Metin alanları için ortak renkler: dolgulu koyu zemin, odakta beyaz çerçeve. */
@Composable
fun alanRenkleri() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Yuzey, unfocusedContainerColor = Yuzey, disabledContainerColor = Yuzey,
    focusedBorderColor = Color(0x66FFFFFF), unfocusedBorderColor = Cizgi,
    focusedLabelColor = Soluk, unfocusedLabelColor = Soluk, focusedLeadingIconColor = Metin, unfocusedLeadingIconColor = Soluk,
    unfocusedTrailingIconColor = Soluk, focusedTrailingIconColor = Metin, cursorColor = Pembe,
    focusedPlaceholderColor = Soluk2, unfocusedPlaceholderColor = Soluk2,
)

@Composable
fun AvatarBalon(avatar: String, boyut: Int = 44, online: Boolean? = null) {
    Box {
        Box(Modifier.size(boyut.dp).clip(CircleShape).background(Yuzey3), contentAlignment = Alignment.Center) {
            if (avatar.startsWith("http")) {
                coil3.compose.AsyncImage(avatar, null, Modifier.fillMaxSize().clip(CircleShape))
            } else Text(avatar, fontSize = (boyut * .48f).sp)
        }
        if (online != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).size((boyut / 3.6).dp.coerceAtLeast(10.dp)).clip(CircleShape).background(Arka).padding(2.dp)
                    .clip(CircleShape).background(if (online) Yesil else Soluk2)
            )
        }
    }
}
