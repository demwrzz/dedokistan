package com.dedokistan.app

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.res.useResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.*
import com.dedokistan.app.ui.DedokistanTema
import com.dedokistan.app.ui.Uygulama
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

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
                icon = ikon, state = tray, tooltip = "Dedokistan",
                onAction = { gorunur = true },
                menu = {
                    Item("Dedokistan'ı aç", onClick = { gorunur = true })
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
                        Platform.bildirimGoster("Dedokistan arka planda çalışıyor", "Mesaj gelince haber vereceğim. Tamamen kapatmak için sağ alttaki simgeye sağ tıkla → Çıkış.")
                    }
                } else exitApplication()
            },
            visible = gorunur,
            title = "Dedokistan",
            icon = ikon,
            state = rememberWindowState(size = DpSize(480.dp, 900.dp), position = WindowPosition(Alignment.Center)),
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
