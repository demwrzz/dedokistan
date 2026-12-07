package com.dedokistan.app.cuzdan

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

class QrTest {
    /** Ekran görüntüsündeki QR (ortasında logo varken) okunabiliyor mu? QR_PNG=dosya ile çalışır. */
    @Test fun ekrandaki_qr_okunur() {
        val yol = System.getenv("QR_PNG") ?: return
        val im = ImageIO.read(File(yol))
        val px = IntArray(im.width * im.height).also { im.getRGB(0, 0, im.width, im.height, it, 0, im.width) }
        val sonuc = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(im.width, im.height, px))))
        println("QR: " + sonuc.text)
        assertEquals(System.getenv("QR_BEKLENEN"), sonuc.text)
    }
}
