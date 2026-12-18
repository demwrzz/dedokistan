package com.dedokistan.app

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.isSpecified
import kotlinx.coroutines.flow.debounce
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.*
import com.dedokistan.app.ui.DedokistanTema
import com.dedokistan.app.ui.Uygulama
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

/** Pencere boyutu ve tam ekran durumu bir sonraki açılışta hatırlansın (geniş ekranda sunucu + kanal + üyeler yan yana). */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
private fun pencereDurumu(): WindowState {
    val d = Api.depo
    val durum = rememberWindowState(
        size = DpSize(d.sayi("pencere_gen").takeIf { it >= 380 }?.toInt()?.dp ?: 480.dp, d.sayi("pencere_yuk").takeIf { it >= 600 }?.toInt()?.dp ?: 900.dp),
        position = WindowPosition(Alignment.Center),
        placement = if (d.mantik("pencere_buyuk", false)) WindowPlacement.Maximized else WindowPlacement.Floating,
    )
    LaunchedEffect(durum) {
        snapshotFlow { durum.size to durum.placement }.debounce(800).collect { (b, y) ->
            if (y == WindowPlacement.Floating && b.isSpecified) {
                d.sayiKoy("pencere_gen", b.width.value.toLong()); d.sayiKoy("pencere_yuk", b.height.value.toLong())
            }
            if (y != WindowPlacement.Fullscreen) d.mantikKoy("pencere_buyuk", y == WindowPlacement.Maximized)
        }
    }
    return durum
}

fun main() {
    Platform.baslat()
    application {
        val ikon = remember { BitmapPainter(useResource("ikon.png", ::loadImageBitmap)) }
        val tray = rememberTrayState()
        var gorunur by remember { mutableStateOf(true) }
        val trayVar = remember { isTraySupported }
        Platform.tray = tray

        LaunchedEffect(Unit) { MasaustuBildirim.dongu() }

        if (trayVar) {
            Tray(
                icon = ikon, state = tray, tooltip = "DedokCord",
                onAction = { gorunur = true },
                menu = {
                    Item("DedokCord'u aç", onClick = { gorunur = true })
                    Separator()
                    Item("Çıkış", onClick = ::exitApplication)
                },
            )
        }

        Window(
            onCloseRequest = {
                if (trayVar) {
                    gorunur = false
                    if (!Api.depo.mantik("tray_bilgi", false)) {
                        Api.depo.mantikKoy("tray_bilgi", true)
                        Platform.bildirimGoster("DedokCord arka planda çalışıyor", "Mesaj gelince haber vereceğim. Tamamen kapatmak için sağ alttaki simgeye sağ tıkla → Çıkış.")
                    }
                } else exitApplication()
            },
            visible = gorunur,
            title = "DedokCord",
            icon = ikon,
            state = pencereDurumu(),
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(380, 600)
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: WindowEvent?) { Platform.pencereAktif = true }
                    override fun windowLostFocus(e: WindowEvent?) { Platform.pencereAktif = false }
                })
                window.addWindowListener(object : WindowAdapter() {
                    override fun windowIconified(e: WindowEvent?) { Platform.pencereAktif = false }
                })
            }
            LaunchedEffect(gorunur) { if (!gorunur) Platform.pencereAktif = false else window.toFront() }
            DedokistanTema { Uygulama() }
        }
    }
}
