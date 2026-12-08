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

`railway.json` içinde `restartPolicyType: ALWAYS` ayarlı; bot çökse bile Railway onu otomatik yeniden başlatır.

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
| `YEDEK_SUNUCU_ID` | Bot birden fazla sunucudaysa yedek kanalının açılacağı sunucunun ID'si (boşsa en eski sunucu). |
| `DATA_DIR` | Uygulama hesaplarının ve sohbetin saklandığı klasör (varsayılan: `/data` varsa orası). |
| `UYGULAMA_SOHBET_KANAL` | Uygulama sohbetinin bağlı olduğu Discord kanalı (varsayılan `uygulama-sohbet`, bot kendisi açar). |
| `NASA_API_KEY` | `.nasa` için kendi anahtarın (varsayılan `DEMO_KEY`, https://api.nasa.gov) |

---

## 📱 Dedokistan Android Uygulaması (online)

Telefonda çalışan, **hesaplı ve online** uygulama. Bot, Railway'de aynı zamanda uygulamanın sunucusu olarak çalışır.

**Özellikler:** kayıt / giriş • 💬 global sohbet (Discord'daki `📱・uygulama-sohbet` kanalıyla **iki yönlü** bağlı) • 🟢 kim online listesi • profil (avatar + hakkımda) • 🎄 yılbaşı sayacı • 🪙 kripto (canlı grafik) • 💵 döviz/altın • 🌤️ hava • 🌍 deprem • 📰 haber • 🎮 Roblox top oyunlar • 🔫 Valorant skin fiyatları. Animasyonlu koyu tema.

### Kurulum (bir kere)
1. **Railway → servis → Settings → Networking → Generate Domain**. Port sorarsa `8080` yaz. Çıkan adres (örn. `dedokistan-production.up.railway.app`) uygulamanın sunucu adresidir. Tarayıcıda açınca Dedokistan web uygulaması (giriş ekranı) açılmalı.
2. **Yedekleme otomatik, bir şey yapmana gerek yok.** Bot hesapları ve sohbeti her değişiklikten sonra (en geç 1 dk içinde) Discord'da kendi açtığı gizli **`🔒・dedokistan-yedek`** kanalına yedekler, Railway botu yeniden başlattığında oradan geri yükler. Bu kanalı **silme**. Botun **Kanalları Yönet** izni olmalı. Hemen yedek almak için: `.yedekal` (sadece admin). *(İstersen Railway'de `/data` yoluna bir Volume da bağlayabilirsin, şart değil.)*
3. Railway adresini **`android/sunucu.txt`** dosyasına yaz (ya da GitHub → Settings → Secrets and variables → Actions → Variables → `DEDOKISTAN_SUNUCU`). Adres gömülü olunca uygulama girişte **sunucu sormaz**, herkes direkt kullanıcı adı + şifreyle girer.

### 👛 Kripto Cüzdan (uygulama içinde)
Ana sayfadaki **Kripto Cüzdanım** butonu, Trust Wallet / Exodus mantığında **anahtarı sende olan** bir cüzdan açar:
- **Desteklenenler:** Bitcoin, Litecoin, Dogecoin, Solana, Ethereum, BNB Smart Chain, Polygon, Base, Arbitrum, Optimism, Avalanche; USDT/USDC
- **Tüm tokenler:** Token → *Adıyla ara* ile EVM ağlarındaki ve Solana'daki her tokeni (PEPE, SHIB, BONK, WIF… meme coinler dahil) bul ve ekle, ya da sözleşme/mint adresiyle ekle. Sahip olduğun tokenler kendiliğinden listeye gelir.
- Eski cüzdanlarda Solana/Litecoin/Dogecoin, cüzdandaki *Yeni ağlar* şeridinden şifreyle tek dokunuşla açılır.
- **Al:** QR kod + adres kopyalama • **Gönder:** adres kontrolü, MAX, ağ ücreti gösterimi, BTC için yavaş/normal/hızlı
- **Güvenlik:** 12 kelime (BIP39) yalnızca cihazda, şifreyle AES-256-GCM kilitli; telefonda ayrıca Android Keystore. Sunucuya hiçbir şey gitmez, bakiyeler doğrudan blokzincirden okunur. Kelimeler ekran görüntüsüne ve yedeklemeye kapalıdır.
- **Yeni cüzdan** 12 kelimeyi göstermeden hemen açılır; yedeklenene kadar cüzdanda uyarı şeridi ve 6 saatte bir hatırlatma çıkar (Cüzdanım → Yedekle).
- Aynı 12 kelime Trust Wallet / Exodus / MetaMask'ta da aynı adresleri verir (ETH m/44'/60'/0'/0/0, BTC m/84'/0'/0'/0/0, LTC m/84'/2'/0'/0/0, DOGE m/44'/3'/0'/0/0, SOL m/44'/501'/0'/0' — Phantom ile aynı).
- Testler: `cd android && ./gradlew :masaustu:test` (BIP39/84/143/173/350, SLIP-10 test vektörleri; canlı ağ testleri için `CANLI=1`)

### 🍎 iPhone / iPad (web uygulaması)
App Store'suz iPhone'a uygulama kurmanın yolu: bot kendi adresinde web uygulaması da sunar.
1. iPhone'da **Safari**'yle Railway adresini aç (`https://….up.railway.app`, Discord'da `.uygulama` yazınca **🍎 iPhone (Web)** butonu da açar).
2. **Paylaş** → **Ana Ekrana Ekle** → **Ekle**. Simgesiyle açılır, adres çubuğu olmadan tam ekran çalışır.
- Aynı hesap, aynı global sohbet; Keşfet'teki kripto, döviz, hava, deprem, haber, Roblox, Valorant hepsi var.
- Kripto cüzdan güvenlik için yalnızca Android ve Windows uygulamasında.
- Kod: `web/` (tek sayfa `index.html`, `manifest.webmanifest`, `sw.js`).

### 💻 Bilgisayar (Windows) sürümü
Telefondakinin aynısı, aynı hesapla giriş yapılır. GitHub → **Releases → `latest`** → **Dedokistan-Kurulum.exe**'yi indirip çalıştır; masaüstüne ve Başlat menüsüne kısayol eklenir.
- Windows "bilinmeyen yayımcı" uyarısı verirse: **Ek bilgi → Yine de çalıştır**.
- Pencereyi kapatınca uygulama sağ alttaki simge alanında çalışmaya devam eder ve mesaj gelince Windows bildirimi gösterir. Tamamen kapatmak için simgeye sağ tık → **Çıkış**.
- Yeni sürüm çıkınca uygulama içinden **"Şimdi güncelle"** ile kendini günceller.
- Kod: `android/ortak/` (telefon ve PC'nin ortak arayüzü), `android/masaustu/` (PC'ye özel kısım).

### APK'yı telefona kurmak
- GitHub'da repo → **Releases → `latest`** → **Dedokistan.apk**'yı telefondan indir ve aç ("bilinmeyen kaynaklara izin ver" de).
- `android/` klasöründe her değişiklik olduğunda GitHub Actions APK'yı kendisi derleyip bu sürüme yükler. **Uygulama yeni sürümü kendisi fark eder** ve alttan "Şimdi güncelle" kartı çıkarır (Profil → "Güncellemeleri denetle" ile de bakılabilir). Hesabın gitmez.
- Kendin derlemek istersen: `cd android && ./gradlew assembleRelease` (Android SDK gerekir).

> Not: APK imzalama anahtarı (`android/app/dedokistan.jks`) repoda duruyor ki güncellemeler eskisinin üstüne kurulabilsin. Repo herkese açık olduğu için bu sadece hobi kullanımı içindir.

---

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
| 📱 Uygulama | `.uygulama` (telefon + PC indirme linki) `.yenilikler` (update log) |
| ⭐ Genel | `.help` `.ping` `.botbilgi` `.davet` `.avatar` `.banner` `.kullanici` `.sunucu` |
| 🎮 Roblox | `.roblox` (en çok oynanan 10 oyun, resimli) `.robloxoyun <isim>` `.robloxuser <kullanıcı>` (bulamazsa benzerlerini önerir) |
| 🎧 Müzik | `.play <şarkı/link>` `.soyle [kadın] <cümle>` `.sestest` `.skip` `.pause` `.durdur` `.kuyruk` `.np` `.ses` `.tekrar` `.karistir` `.cikar` — bot **🎧 Spotify Takılmaca** ses kanalında çalar |
| 🔫 Valorant | `.check <skin adı>` (VP fiyatı, seviye, resim, varyantlar, 🎬 oyun içi videolar — sadece `valorant-skin` kanalında) `.skinkanal` |
| 🎄 Yılbaşı | En üstte otomatik geri sayım kanalı, 1 Ocak 00:00'da @everyone kutlama • `.yilbasi` `.yilbasikur` |
| 🪙 Kripto | `.kripto <coin>` (canlı grafik + 24S/7G/30G/1Y butonları) `.kriptotop` (seçmeli menü) `.trend` |
| 💰 Finans | `.doviz [100 usd try]` `.altin` `.borsa <THYAO/AAPL>` |
| 🧠 Bilgi | `.wiki` `.hava` `.saat` `.ulke` `.tdk` `.ingilizce` `.ceviri` `.deprem` `.namaz` `.tatil` `.haber` `.ip` `.github` `.paket/.npm/.pypi` `.nasa` `.iss` `.astronot` `.urban` `.sayi` |
| 🎬 Film, Müzik & Oyun | `.film` `.dizi` `.anime` `.manga` `.muzik` `.sozler` `.steam` `.minecraft` `.pokemon` `.kitap` `.tarif` `.kokteyl` |
| 📖 Argo Sözlük | `.yeni sözlük` (rastgele 10 kelime ve küfürlü karşılığı, 🔄 ile yenile) |
| 🎉 Eğlence | `.zar` `.yazitura` `.8ball` `.sec` `.rastgele` `.ask` `.espri` `.saka` `.tavsiye` `.bilgi` `.quiz` `.kedi` `.kopek` `.tilki` `.meme` |
| 🛠️ Araçlar | `.hesapla` `.birim` `.qr` `.kisalt` `.sifre` `.anket` `.hatirlat` `.base64` `.ters` `.say` `.renk` `.ekran` `.google` |
| 🛡️ Moderasyon | `.sil` `.at` `.yasakla` `.yasakkaldir` `.sustur` `.susturkaldir` `.yavasmod` |

Çoğu komutun Türkçe/İngilizce kısa adları da var (örn. `.coin btc`, `.c eth`, `.weather`, `.çeviri`). Hepsi `.help <komut>` ile görülebilir.

---

## 🧩 Yeni komut eklemek
`cogs/` klasörüne yeni bir `.py` dosyası ekle; bot açılışta hepsini otomatik yükler ve `.help` menüsüne kendiliğinden ekler. Komuta `brief="kısa açıklama"` vermen yeterli.
