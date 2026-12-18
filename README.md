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
| `TURN_URL` | Opsiyonel. Sesli kanallar için TURN sunucusu, virgülle birden fazla (örn. `turn:turn.ornek.com:3478,turns:turn.ornek.com:443`). Şart değil: doğrudan bağlanamayanların sesi zaten bot üzerinden gider. Sadece kamera/ekran görüntüsünün de her ağda gitmesi için. |
| `TURN_KULLANICI`, `TURN_SIFRE` | TURN sunucusunun kullanıcı adı ve şifresi. |

---

## 📱 DedokCord (Android, Windows, iPhone)

Dedokistan'ın kendi sohbet uygulaması: **sunucular, metin ve sesli kanallar, kamera ve ekran paylaşımı**. Hesaplı ve online. Bot Railway'de çalışırken aynı zamanda uygulamanın sunucusudur. Telefonda, bilgisayarda ve iPhone'da aynı hesapla girilir.

**Neler var?**
- 🏰 **Sunucular:** soldaki şeritten sunucu kur (ad + simge), davet bağlantısıyla arkadaşlarını çağır. Herkes otomatik olarak **Dedokistan** sunucusunda.
  - Sunucu sahibi kanal ekler, kanalı yeniden adlandırır ya da siler, sunucuyu düzenler, üyeyi çıkarır, davet bağlantısını yeniler.
  - Davet bağlantısı: `https://<adres>/davet/<kod>`. Açınca "Sunucuya katıl" kartı çıkar. Uygulamada **+ → Davetle katıl** kısmına kod ya da bağlantı da yapıştırılabilir.
- `#` **Metin kanalları:** Dedokistan'ın **#genel** kanalı Discord'daki `📱・uygulama-sohbet` kanalıyla iki yönlü bağlı.
  - ↩️ **Yanıtla**, 😀 **emoji tepkisi**, ✏️ **düzenle**, 🗑️ **sil**, 📌 **sabitle**: mesaja basılı tut (PC'de sağ tık ya da fareyle üstüne gel).
  - **@bahsetme:** `@` yazınca üye önerileri çıkar. Sana bahsedilen mesajlar renkli görünür, kanalda ve sunucuda kırmızı sayı çıkar. Yetkisi olan `@herkes` yazabilir.
  - "**ali yazıyor…**" göstergesi, okunmamışlar için **YENİ** çizgisi, gün ayraçları, yukarı kaydırınca eski mesajlar.
  - Yazı biçimi: `**kalın**`, `*eğik*`, `__altı çizili__`, `~~üstü çizili~~`, `` `kod` ``, ```` ``` ```` kod bloğu, `> alıntı`, `- madde`, `# başlık`, `||spoiler||`. Tek başına emoji büyük görünür, resim bağlantıları önizlenir.
  - Kanal konusu, sabitlenmiş mesajlar listesi, kanal sıralama.
- 🛡️ **Roller:** renkli roller ve yetkiler (yönetici, sunucuyu / kanalları / rolleri yönet, üye at, mesajları yönet, @herkes). Üye listesinde rol rengi görünür; "ayrı göster" açık roller listede kendi başlığında durur.
- 🟡 **Durum:** Çevrimiçi, Boşta, Rahatsız Etmeyin (bildirim gelmez), Görünmez + özel durum yazısı ("🎮 Oyunda" gibi). Sohbet sekmesinin altındaki adına dokun.
- 🔕 **Sunucu bildirimleri:** her sunucu için "tüm mesajlar", "yalnızca @bahsetmeler" ya da "hiçbiri". Sunucu adına dokun → Bildirim ayarları.
- 🖥️ **Geniş ekran:** bilgisayarda pencere büyüyünce soldan sağa sunucular, kanallar, sohbet ve üye listesi yan yana. Enter gönderir, Shift+Enter yeni satır, ↑ son mesajını düzenler, Esc iptal eder. Pencere boyutu hatırlanır.
- 🔊 **Sesli kanallar:** dokun ve katıl. Kimin seste olduğu, kimin konuştuğu, kimin sesi kapalı kanal listesinde görünür.
  - 🎙️ Mikrofon ve 🎧 kulaklık kapatma, 📷 kamera, 🖥️ **ekran paylaşımı** (bilgisayar tarayıcısında), kişi başı ses ayarı.
  - Kanaldan çıkmadan küçültülür, altta **"Seste"** barı kalır; uygulamada gezinirken ses devam eder. Android'de telefon kilitliyken de sürer.
  - Bir kanalda en fazla 10 kişi. Ses doğrudan kişiler arasında gider (WebRTC); bot sadece bağlantıyı kurar.
  - PC uygulamasında sesli kanal tarayıcıda açılır (ekran paylaşımı orada çalışır). iPhone'da web uygulamasının içinde açılır.
- ✉️ **Özel mesajlar (DM)** ve 👥 **arkadaşlık:** şeridin en üstündeki mesaj simgesinden.
- 🟢 **Online:** kimin çevrimiçi olduğunu gösterir.
- 🙂 **Profil:** avatar, hakkımda, profil kapağı ve rozetler. Başkalarının profiline de bakılabilir.
- 🧭 **Keşfet:**
  - 🌤️ Hava: 5 günlük tahmin
  - 🌍 Son depremler
  - 📰 Haberler
  - 🎮 Roblox: limitedlar, avatarda dene, en çok oynanan oyunlar
  - 🔫 Valorant: skin fiyatları ve oyun içi videolar
- 🎄 **Yılbaşı:** geri sayım ve kış teması (kar, kızak, ışıklar). Profil'den kapatılabilir.
- 🆕 **Yenilikler ekranı** ve **kendini güncelleme:** yeni sürüm çıkınca "Şimdi güncelle" kartı çıkar, hesabın gitmez.
- 🔔 **Bildirimler:** uygulama kapalıyken bile sunuculardan, kanallardan ve özel mesajlardan haber verir. Bildirime dokununca o kanal açılır. Açık olan kanaldan bildirim gelmez.

> **Mobil internette bağlantı:** bazı operatörler kişiler arası doğrudan bağlantıya izin vermez. O durumda uygulama bunu 8 saniye içinde fark eder ve **sesi otomatik olarak botun kendi sunucusu üzerinden** aktarır (kişinin karosunda 📡 görünür). Ayar ya da ek hesap gerekmez. Bu yoldan sadece ses gider; kamera ve ekran görüntüsünün de her ağda gitmesi istenirse isteğe bağlı bir TURN sunucusu eklenebilir (aşağıdaki `TURN_URL` değişkenleri).

### Kurulum (bir kere)
1. **Railway → servis → Settings → Networking → Generate Domain**. Port sorarsa `8080` yaz. Çıkan adres (örn. `dedokistan-production.up.railway.app`) uygulamanın sunucu adresidir. Tarayıcıda açınca DedokCord'un giriş ekranı açılmalı.
2. **Yedekleme otomatik, bir şey yapmana gerek yok.** Bot hesapları ve sohbeti her değişiklikten sonra (en geç 1 dk içinde) Discord'da kendi açtığı gizli **`🔒・dedokistan-yedek`** kanalına yedekler. Railway botu yeniden başlattığında oradan geri yükler.
   - Bu kanalı **silme**.
   - Botun **Kanalları Yönet** izni olmalı.
   - Hemen yedek almak için: `.yedekal` (sadece admin).
   - İstersen Railway'de `/data` yoluna bir Volume da bağlayabilirsin, şart değil.
3. Railway adresini **`android/sunucu.txt`** dosyasına yaz (ya da GitHub → Settings → Secrets and variables → Actions → Variables → `DEDOKISTAN_SUNUCU`). Adres gömülü olunca uygulama girişte sunucu sormaz, herkes direkt kullanıcı adı ve şifreyle girer.

### 🤖 Android (APK)
- GitHub'da repo → **Releases → `latest`** → **Dedokistan.apk**'yı telefondan indir ve aç ("bilinmeyen kaynaklara izin ver" de).
- `android/` klasöründe her değişiklik olduğunda GitHub Actions APK'yı kendisi derleyip bu sürüme yükler. Uygulama yeni sürümü kendisi fark eder; Profil → "Güncellemeleri denetle" ile de bakılabilir.
- Kendin derlemek istersen: `cd android && ./gradlew assembleRelease` (Android SDK gerekir).

> Not: APK imzalama anahtarı (`android/app/dedokistan.jks`) repoda duruyor ki güncellemeler eskisinin üstüne kurulabilsin. Repo herkese açık olduğu için bu sadece hobi kullanımı içindir.

### 💻 Bilgisayar (Windows)
Telefondakinin aynısı. GitHub → **Releases → `latest`** → **Dedokistan-Kurulum.exe**'yi indirip çalıştır. Masaüstüne ve Başlat menüsüne kısayol eklenir.
- Windows "bilinmeyen yayımcı" uyarısı verirse: **Ek bilgi → Yine de çalıştır**.
- Pencereyi kapatınca uygulama sağ alttaki simge alanında çalışmaya devam eder ve mesaj gelince Windows bildirimi gösterir. Tamamen kapatmak için simgeye sağ tık → **Çıkış**.
- Yeni sürüm çıkınca uygulama içinden **"Şimdi güncelle"** ile kendini günceller.

### 🍎 iPhone / iPad (web uygulaması)
App Store olmadan iPhone'a kurmanın yolu: bot kendi adresinde web uygulaması da sunar.
1. iPhone'da **Safari**'yle Railway adresini aç (`https://….up.railway.app`). Discord'da `.uygulama` yazınca çıkan **🍎 iPhone (Web)** butonu da açar.
2. **Paylaş** → **Ana Ekrana Ekle** → **Ekle**. Simgesiyle açılır, adres çubuğu olmadan tam ekran çalışır.
- Aynı hesap, aynı sohbet, aynı Keşfet ekranı.

### 🗂️ Kod nerede?
| Klasör | İçerik |
|---|---|
| `bot.py`, `cogs/` | Discord botu; `cogs/mobil.py` uygulamanın sunucusu (API + web sayfası) |
| `cord.py` | DedokCord: sunucular, kanallar, mesajlar (yanıt, tepki, düzenleme, bahsetme), roller, bildirimler, davetler ve sesli kanal bağlantısı (WebSocket) |
| `android/ortak/` | Telefon ve PC'nin ortak arayüzü (Compose) |
| `android/app/` | Android'e özel kısım |
| `android/masaustu/` | Windows'a özel kısım |
| `web/` | iPhone web uygulaması (`index.html`, `manifest.webmanifest`, `sw.js`) ve sesli kanal sayfası (`ses.html`) |
| `roblox/` | Roblox oyunları |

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
