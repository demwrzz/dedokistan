# DEDOKİSTAN · Deneme Odası (Roblox)

> Oyun artık **Dedokistan Tower** (İngilizce): 13 kat türünden rastgele 8 kat, kontrol noktası yok, 7 dakikalık turlar, coin sistemi, mağaza (iz, aura, perk), global liderlik tablosu, günlük ödül + görevler, Forge (7 kılıç, PvP, cooldown), herkes R6 (`Karakter.server.luau`). Kayıt: `Veri.module.luau` (DataStore). Limited giydirme (launchData + 👕 Wardrobe) aynen çalışır.

Uygulamadaki **"Roblox'ta giy ve yürü"** butonu bu Roblox oyununu açar. Seçtiğin limitedlar
oyuna `launchData` ile gider; sunucu her ID'yi Roblox kataloğundan doğrular ve
`HumanoidDescription` ile **gerçek avatarına** giydirir. Sonra normal bir Roblox oyunu gibi gezersin.

## Bir kerelik kurulum

1. `python3 roblox/derle.py` → `roblox/DedokistanDenemeOdasi.rbxlx` (repoda hazır).
2. Dosyayı **Roblox Studio**'da aç → **File > Publish to Roblox** → yeni oyun olarak yayınla.
3. Game Settings → Permissions → **Public** yap (herkes girebilsin).
4. Discord'da (admin): `.robloxyer <place ID veya oyun linki>`
   - ya da sunucu ortamına `ROBLOX_DENEME_YERI=<place ID>` ekle.

## Dosyalar

| Dosya | Ne yapar |
| --- | --- |
| `src/DenemeOdasi.server.luau` | launchData'yı okur, eşyaları doğrular ve giydirir; uzak olayları doğrular + hız sınırı |
| `src/Dunya.server.luau` | Podyum, defile pisti, ışıklar, küçük parkur |
| `src/Dolap.client.luau` | Oyun içi "Dolabım" paneli: giyilenler, çıkar, ID ile giy, kendi avatarına dön |

Oyun hiçbir şey satmaz ve kimseden şifre/çerez istemez; giydirme yalnızca o oyunun içinde görünür.
