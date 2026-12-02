# 🤖 Dedokistan Discord Botu

Her şey için her şey: Roblox, kripto, borsa, döviz, altın, hava durumu, haber, deprem, Vikipedi, TDK, çeviri, film/dizi/anime, müzik, Steam, oyunlar, moderasyon ve daha fazlası. **80+ komut**, ön ek: `.`

Tüm komutları görmek için Discord'da: **`.help`** — kategorili, butonlu ve açılır menülü yardım ekranı açılır. Bir komutun detayı için: **`.help kripto`**, bir kategori için: **`.help eglence`**

API anahtarı gerekmez, tüm veriler ücretsiz ve açık servislerden gelir. Tek gereken şey Discord bot token'ı.

---

## 🚀 Kurulum

### 1) Discord botunu oluştur
1. https://discord.com/developers/applications → **New Application**
2. Sol menü **Bot** → **Reset Token** → token'ı kopyala (kimseyle paylaşma!)
3. Aynı sayfada **Privileged Gateway Intents** altında şunları **AÇ**:
   - ✅ **MESSAGE CONTENT INTENT** (zorunlu, yoksa `.` komutları çalışmaz)
   - ✅ **SERVER MEMBERS INTENT**
4. **OAuth2 → URL Generator** → `bot` seç → izinlerden `Administrator` (veya gerekli izinler) → çıkan linkle botu sunucuna ekle.

### 2) Railway'de 7/24 çalıştır
1. https://railway.com → **New Project** → **Deploy from GitHub repo** → bu repoyu seç
2. Servise tıkla → **Variables** → **New Variable**:
   - `DISCORD_TOKEN` = kopyaladığın token
3. Deploy otomatik başlar. **Deployments → Logs** kısmında `Giriş yapıldı: ...` yazısını görünce bot aktiftir.

Repoda bir `Dockerfile` var; Railway bunu kullanarak müzik için gereken **ffmpeg**'i otomatik kurar, senin bir şey yapmana gerek yok.

`railway.json` içinde `restartPolicyType: ALWAYS` ayarlı; bot çökse bile Railway onu otomatik yeniden başlatır. Botun web sunucusu yok, o yüzden Railway'de domain/port ayarlamana gerek yok.

**Opsiyonel değişkenler:**
| Değişken | Açıklama |
|---|---|
| `PREFIX` | Komut ön eki (varsayılan `.`) |
| `COINGECKO_API_KEY` | **Önerilir.** Ücretsiz CoinGecko demo anahtarı (https://www.coingecko.com/en/api/pricing → Demo, kart gerekmez). Kripto komutları daha az sınıra takılır. Yoksa bot otomatik olarak CoinPaprika'ya geçer. |
| `HENRIK_API_KEY` | Opsiyonel. Valorant skinlerinde **kesin** mağaza fiyatı için ücretsiz HenrikDev anahtarı (https://docs.henrikdev.xyz → Discord'dan alınır). Yoksa fiyat skin seviyesine göre standart Riot fiyatından hesaplanır. |
| `VALORANT_KANAL` | `.check` komutunun çalışacağı kanal adı (varsayılan `valorant-skin`). Bot bu kanalı kendisi açar. |
| `YILBASI_KANAL` | 1 Ocak kutlamasının atılacağı kanal adı (boşsa sunucunun sistem kanalı / genel). |
| `MUZIK_KANAL` | Müzik ses kanalının adı (varsayılan `🎧 Spotify Takılmaca`). |
| `YTDLP_COOKIES` | Opsiyonel. YouTube "bot olmadığını doğrula" hatası verirse, bir YouTube hesabının `cookies.txt` içeriği. Yoksa bot SoundCloud'a geçer. |
| `NASA_API_KEY` | `.nasa` için kendi anahtarın (varsayılan `DEMO_KEY`, https://api.nasa.gov) |

### Bilgisayarında çalıştırmak istersen
```bash
pip install -r requirements.txt
export DISCORD_TOKEN=tokenin   # Windows: set DISCORD_TOKEN=tokenin
python bot.py
```

---

## 📚 Komutlar

| Kategori | Komutlar |
|---|---|
| ⭐ Genel | `.help` `.ping` `.botbilgi` `.davet` `.avatar` `.banner` `.kullanici` `.sunucu` |
| 🎮 Roblox | `.roblox` (en çok oynanan 10 oyun, resimli) `.robloxoyun <isim>` `.robloxuser <kullanıcı>` |
| 🎧 Müzik | `.play <şarkı/link>` `.soyle [kadın] <cümle>` `.sestest` `.skip` `.pause` `.durdur` `.kuyruk` `.np` `.ses` `.tekrar` `.karistir` `.cikar` — bot **🎧 Spotify Takılmaca** ses kanalında çalar |
| 🔫 Valorant | `.check <skin adı>` (VP fiyatı, seviye, resim, varyantlar — sadece `valorant-skin` kanalında) `.skinkanal` |
| 🎄 Yılbaşı | En üstte otomatik geri sayım kanalı, 1 Ocak 00:00'da @everyone kutlama • `.yilbasi` `.yilbasikur` |
| 🪙 Kripto | `.kripto <coin>` (canlı grafik + 24S/7G/30G/1Y butonları) `.kriptotop` (seçmeli menü) `.trend` |
| 💰 Finans | `.doviz [100 usd try]` `.altin` `.borsa <THYAO/AAPL>` |
| 🧠 Bilgi | `.wiki` `.hava` `.saat` `.ulke` `.tdk` `.ingilizce` `.ceviri` `.deprem` `.namaz` `.tatil` `.haber` `.ip` `.github` `.paket/.npm/.pypi` `.nasa` `.iss` `.astronot` `.urban` `.sayi` |
| 🎬 Film, Müzik & Oyun | `.film` `.dizi` `.anime` `.manga` `.muzik` `.sozler` `.steam` `.minecraft` `.pokemon` `.kitap` `.tarif` `.kokteyl` |
| 🎉 Eğlence | `.zar` `.yazitura` `.8ball` `.sec` `.rastgele` `.ask` `.espri` `.saka` `.tavsiye` `.bilgi` `.quiz` `.kedi` `.kopek` `.tilki` `.meme` |
| 🛠️ Araçlar | `.hesapla` `.birim` `.qr` `.kisalt` `.sifre` `.anket` `.hatirlat` `.base64` `.ters` `.say` `.renk` `.ekran` `.google` |
| 🛡️ Moderasyon | `.sil` `.at` `.yasakla` `.yasakkaldir` `.sustur` `.susturkaldir` `.yavasmod` |

Çoğu komutun Türkçe/İngilizce kısa adları da var (örn. `.coin btc`, `.c eth`, `.weather`, `.çeviri`). Hepsi `.help <komut>` ile görülebilir.

---

## 🧩 Yeni komut eklemek
`cogs/` klasörüne yeni bir `.py` dosyası ekle; bot açılışta hepsini otomatik yükler ve `.help` menüsüne kendiliğinden ekler. Komuta `brief="kısa açıklama"` vermen yeterli.
