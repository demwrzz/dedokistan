package com.dedokistan.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dedokistan.app.Api
import com.dedokistan.app.ApiHata
import com.dedokistan.app.Kullanici
import com.dedokistan.app.Mesaj
import com.dedokistan.app.harita
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val saatFmt = SimpleDateFormat("HH:mm", Locale("tr"))

@Composable
fun MesajBalonu(m: Mesaj, grupBasi: Boolean = true, grupSonu: Boolean = true, modifier: Modifier = Modifier, isimGoster: Boolean = true) {
    val profil = Modifier.then(if (!m.ben && m.kaynak == "app") Modifier.clickableSade { Sosyal.ac(Ust.Profil(m.yazar)) } else Modifier)
    val buyuk = 20.dp; val kucuk = 6.dp
    val sekil = if (m.ben) RoundedCornerShape(buyuk, if (grupBasi) buyuk else kucuk, if (grupSonu) buyuk else kucuk, buyuk)
        else RoundedCornerShape(if (grupBasi) buyuk else kucuk, buyuk, buyuk, if (grupSonu) buyuk else kucuk)
    Row(modifier.fillMaxWidth(), horizontalArrangement = if (m.ben) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Bottom) {
        if (!m.ben) {
            if (grupSonu) Box(profil) { AvatarBalon(m.avatar, 30) } else Spacer(Modifier.width(30.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.widthIn(max = 300.dp)) {
            if (!m.ben && grupBasi && isimGoster) Row(profil.padding(start = 12.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(m.yazar, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = Soluk)
                if (m.kaynak == "discord") { Spacer(Modifier.width(6.dp)); Rozet("Discord", Mavi) }
            }
            Row(
                Modifier.clip(sekil).background(if (m.ben) Mor else Yuzey2).padding(start = 13.dp, end = 10.dp, top = 8.dp, bottom = 7.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Text(m.metin, fontSize = 15.sp, color = if (m.ben) Arka else Metin, lineHeight = 20.sp, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(saatFmt.format(Date(m.zaman * 1000)), fontSize = 10.sp, color = if (m.ben) Arka.copy(alpha = .5f) else Soluk2, style = Rakam)
            }
        }
    }
}
