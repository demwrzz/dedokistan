package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Bildirim
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dedokistan.app.Kullanici
import com.dedokistan.app.Mesaj
import com.dedokistan.app.harita
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SohbetEkrani(ben: Kullanici) {
    val mesajlar = remember { mutableStateListOf<Mesaj>() }
    var yazi by remember { mutableStateOf("") }
    var hata by remember { mutableStateOf<String?>(null) }
    var gonderiyor by remember { mutableStateOf(false) }
    var ilkYukleme by remember { mutableStateOf(true) }
    val liste = rememberLazyListState()
    val kapsam = rememberCoroutineScope()

    fun ekle(yeni: List<Mesaj>) {
        val varOlan = mesajlar.map { it.id }.toHashSet()
        yeni.filter { it.id !in varOlan }.let { if (it.isNotEmpty()) mesajlar.addAll(it) }
    }

    // Sohbet ekrandayken bildirim gösterme, birikenleri temizle
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        Bildirim.sohbetGorunuyor = true; Bildirim.temizle(ctx)
        onDispose { Bildirim.sohbetGorunuyor = false }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Bildirim.sohbetGorunuyor = true; Bildirim.temizle(ctx) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { Bildirim.sohbetGorunuyor = false }

    // Yeni mesajları uzun yoklamayla çek: sunucu mesaj gelince anında cevap verir
    LaunchedEffect(Unit) {
        while (true) {
            val son = mesajlar.lastOrNull()?.id ?: 0
            try {
                val r = Api.get("/api/sohbet?sonra=$son&bekle=20").getJSONArray("mesajlar").harita(Mesaj::json)
                ekle(r)
                hata = null
                delay(if (son == 0L) 3000 else 250)
            } catch (e: ApiHata) { hata = e.message; delay(3000) }
            ilkYukleme = false
        }
    }
    LaunchedEffect(mesajlar.size) {
        if (mesajlar.isNotEmpty()) liste.animateScrollToItem(mesajlar.size - 1)
    }

    fun gonder() {
        val m = yazi.trim()
        if (m.isEmpty() || gonderiyor) return
        gonderiyor = true
        kapsam.launch {
            try {
                ekle(listOf(Mesaj.json(Api.post("/api/sohbet", JSONObject().put("metin", m)))))
                yazi = ""
            } catch (e: ApiHata) { hata = e.message } finally { gonderiyor = false }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Global Sohbet", fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("📱 Uygulama + 💬 Discord", color = Soluk, fontSize = 13.sp)
            }
        }
        AnimatedVisibility(hata != null) {
            Text("⚠️ ${hata ?: ""}", color = Kirmizi, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp))
        }
        Box(Modifier.weight(1f)) {
            if (ilkYukleme && mesajlar.isEmpty()) YukleniyorListe(5, 54)
            else if (mesajlar.isEmpty()) Text("Henüz mesaj yok. İlk sen yaz! 👋", Modifier.align(Alignment.Center), color = Soluk)
            LazyColumn(state = liste, contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(mesajlar, key = { it.id }) { m -> MesajBalonu(m, Modifier.animateItem()) }
            }
        }
        Row(
            Modifier.fillMaxWidth().background(Yuzey.copy(alpha = .95f)).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                yazi, { yazi = it.take(500) }, Modifier.weight(1f), placeholder = { Text("Mesaj yaz…") },
                shape = RoundedCornerShape(24.dp), maxLines = 4,
            )
            Spacer(Modifier.width(8.dp))
            val aktif = yazi.isNotBlank() && !gonderiyor
            FilledIconButton(onClick = ::gonder, enabled = aktif, modifier = Modifier.size(52.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Send, "Gönder")
            }
        }
    }
}

private val saatFmt = SimpleDateFormat("HH:mm", Locale("tr"))

@Composable
fun MesajBalonu(m: Mesaj, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (m.ben) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!m.ben) { AvatarBalon(m.avatar, 34); Spacer(Modifier.width(8.dp)) }
        Column(
            Modifier.widthIn(max = 290.dp)
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = if (m.ben) 18.dp else 4.dp, bottomEnd = if (m.ben) 4.dp else 18.dp))
                .then(if (m.ben) Modifier.background(Brush.linearGradient(listOf(Mor, Pembe.copy(alpha = .85f)))) else Modifier.background(Yuzey2))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (!m.ben) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(m.yazar, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (m.kaynak == "discord") Mavi else Sari)
                    if (m.kaynak == "discord") {
                        Spacer(Modifier.width(4.dp))
                        Text("DISCORD", fontSize = 9.sp, fontWeight = FontWeight.Black, modifier = Modifier.clip(CircleShape).background(Mavi.copy(alpha = .3f)).padding(horizontal = 5.dp, vertical = 1.dp))
                    }
                }
            }
            Text(m.metin, fontSize = 15.sp)
            Text(saatFmt.format(Date(m.zaman * 1000)), fontSize = 10.sp, color = androidx.compose.ui.graphics.Color.White.copy(alpha = .6f), modifier = Modifier.align(Alignment.End))
        }
    }
}
