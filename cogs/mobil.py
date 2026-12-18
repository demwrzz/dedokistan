"""DedokCord (Dedokistan uygulaması) için online API.

Bot ile aynı süreçte, Railway'in verdiği $PORT üzerinde çalışan bir aiohttp web sunucusu:
  - Hesap sistemi (kayıt / giriş / profil), online kullanıcılar
  - Global sohbet; Discord'daki "📱・uygulama-sohbet" kanalıyla iki yönlü köprü
  - Botun veri kaynakları: hava, deprem, haber, Roblox, Valorant

Veriler SQLite'ta tutulur: $DATA_DIR/dedokistan.db. Railway'de Volume gerekmez: veritabanı her değişiklikten
sonra (en geç ~1 dk) Discord'daki gizli "🔒・dedokistan-yedek" kanalına yedeklenir ve bot yeniden
başladığında oradan geri yüklenir.
"""
from __future__ import annotations

import asyncio
import gzip
import hashlib
import hmac
import io
import logging
import os
import re
import secrets
import signal
import sqlite3
import tempfile
import time
import xml.etree.ElementTree as ET
from collections import defaultdict, deque
from datetime import datetime, timedelta, timezone
from pathlib import Path
from zoneinfo import ZoneInfo

import discord
from aiohttp import web
from discord.ext import commands, tasks

from utils import APIError, BROWSER_UA
from cord import VARLIKLAR, CordMixin, ana_sunucu_kur

log = logging.getLogger("dedokistan.mobil")

DATA_DIR = os.getenv("DATA_DIR") or ("/data" if os.path.isdir("/data") else "data")
PORT = int(os.getenv("PORT", "8080"))
SOHBET_KANAL = os.getenv("UYGULAMA_SOHBET_KANAL", "uygulama-sohbet")
ONLINE_SANIYE = 90
API_SURUM = 2  # 2: DedokCord mesaj özellikleri (yanıt, tepki, düzenleme, roller, varlık)

# iPhone için web uygulaması (Safari → Paylaş → Ana Ekrana Ekle)
WEB_KLASORU = Path(__file__).resolve().parent.parent / "web"
WEB_DOSYALARI = {
    "manifest.webmanifest": ("application/manifest+json", "no-cache"),
    "ses.html": ("text/html; charset=utf-8", "no-cache"),
    "cord.js": ("text/javascript; charset=utf-8", "no-cache"),
    "sw.js": ("text/javascript", "no-cache"),
    "ikon-180.png": ("image/png", "public, max-age=604800"),
    "ikon-192.png": ("image/png", "public, max-age=604800"),
    "ikon-512.png": ("image/png", "public, max-age=604800"),
}

YEDEK_KANAL = "dedokistan-yedek"
YEDEK_DOSYA = "dedokistan-db.gz"
YEDEK_SUNUCU = os.getenv("YEDEK_SUNUCU_ID", "")
APK_LINK = "https://github.com/demwrzz/dedokistan/releases/tag/latest"  # indirme sayfası
APK_DOSYA = "https://github.com/demwrzz/dedokistan/releases/download/latest/Dedokistan.apk"  # doğrudan APK
GITHUB_SURUM = "https://github.com/demwrzz/dedokistan/releases/download/latest"
KULLANICI_RE = re.compile(r"^[A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{3,20}$")
AVATARLAR = ["😎", "🦊", "🐱", "🐼", "🐸", "🦁", "🐺", "👾", "🤖", "🎮", "🔥", "⚡", "🍕", "👑", "💎", "🚀"]
TZ = ZoneInfo("Europe/Istanbul")



def hava_ikon(kod: int, gunduz: bool = True) -> str:
    """WMO hava kodunu OpenWeather'ın hava durumu ikonuna çevirir."""
    if kod == 0:
        k = "01"
    elif kod == 1:
        k = "02"
    elif kod == 2:
        k = "03"
    elif kod == 3:
        k = "04"
    elif kod in (45, 48):
        k = "50"
    elif kod in (61, 63, 65, 66, 67):
        k = "10"
    elif kod in (71, 73, 75, 77, 85, 86):
        k = "13"
    elif kod >= 95:
        k = "11"
    else:
        k = "09"
    return f"https://openweathermap.org/img/wn/{k}{'d' if gunduz else 'n'}@4x.png"


WMO = {
    0: ("Açık", "☀️"), 1: ("Az bulutlu", "🌤️"), 2: ("Parçalı bulutlu", "⛅"), 3: ("Kapalı", "☁️"),
    45: ("Sisli", "🌫️"), 48: ("Sisli", "🌫️"), 51: ("Çisenti", "🌦️"), 53: ("Çisenti", "🌦️"), 55: ("Çisenti", "🌧️"),
    61: ("Hafif yağmur", "🌦️"), 63: ("Yağmur", "🌧️"), 65: ("Şiddetli yağmur", "🌧️"), 71: ("Hafif kar", "🌨️"),
    73: ("Kar", "🌨️"), 75: ("Yoğun kar", "❄️"), 80: ("Sağanak", "🌦️"), 81: ("Sağanak", "🌧️"), 82: ("Şiddetli sağanak", "⛈️"),
    95: ("Fırtına", "⛈️"), 96: ("Dolulu fırtına", "⛈️"), 99: ("Dolulu fırtına", "⛈️"),
}


# ---------------------------------------------------------------------- #
#                               veritabanı                                #
# ---------------------------------------------------------------------- #
class DB:
    def __init__(self, yol: str):
        os.makedirs(os.path.dirname(yol), exist_ok=True)
        self.c = sqlite3.connect(yol, check_same_thread=False)
        self.c.row_factory = sqlite3.Row
        self.c.execute("PRAGMA journal_mode=WAL")
        self.sema()
        self.degisiklik = 0  # önemli yazma sayacı: yedek gerekip gerekmediğini anlamak için

    def sema(self) -> None:
        """Tabloları oluşturur. Eski bir yedek geri yüklendiğinde de çağrılır (yeni tablolar eksik kalmasın)."""
        self.c.executescript(
            """
            CREATE TABLE IF NOT EXISTS kullanicilar (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ad TEXT UNIQUE NOT NULL COLLATE NOCASE,
                sifre TEXT NOT NULL,
                tuz TEXT NOT NULL,
                avatar TEXT NOT NULL,
                bio TEXT NOT NULL DEFAULT '',
                olusturma INTEGER NOT NULL,
                son_gorulme INTEGER NOT NULL DEFAULT 0,
                mesaj_sayisi INTEGER NOT NULL DEFAULT 0
            );
            CREATE TABLE IF NOT EXISTS oturumlar (
                token TEXT PRIMARY KEY,
                kullanici_id INTEGER NOT NULL,
                olusturma INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS mesajlar (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kullanici_id INTEGER,
                kaynak TEXT NOT NULL,
                yazar TEXT NOT NULL,
                avatar TEXT NOT NULL,
                metin TEXT NOT NULL,
                zaman INTEGER NOT NULL
            );
            CREATE TABLE IF NOT EXISTS ayarlar (
                anahtar TEXT PRIMARY KEY,
                deger TEXT NOT NULL
            );
            CREATE TABLE IF NOT EXISTS arkadaslar (
                gonderen INTEGER NOT NULL,
                alan INTEGER NOT NULL,
                kabul INTEGER NOT NULL DEFAULT 0,
                zaman INTEGER NOT NULL,
                PRIMARY KEY (gonderen, alan)
            );
            CREATE TABLE IF NOT EXISTS dm (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                gonderen INTEGER NOT NULL,
                alan INTEGER NOT NULL,
                metin TEXT NOT NULL,
                zaman INTEGER NOT NULL,
                okundu INTEGER NOT NULL DEFAULT 0
            );
            CREATE INDEX IF NOT EXISTS dm_cift ON dm (gonderen, alan, id);
            CREATE INDEX IF NOT EXISTS dm_alan ON dm (alan, okundu);
            CREATE TABLE IF NOT EXISTS rozetler (
                kullanici_id INTEGER NOT NULL,
                anahtar TEXT NOT NULL,
                zaman INTEGER NOT NULL,
                bildirildi INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (kullanici_id, anahtar)
            );
            """
        )
        # Sonradan eklenen sütunlar (eski veritabanları için)
        var = {r[1] for r in self.c.execute("PRAGMA table_info(kullanicilar)")}
        for sutun, tanim in (("kapak", "TEXT NOT NULL DEFAULT 'kar'"), ("durum", "TEXT NOT NULL DEFAULT ''")):
            if sutun not in var:
                self.c.execute(f"ALTER TABLE kullanicilar ADD COLUMN {sutun} {tanim}")
        self.c.commit()
        ana_sunucu_kur(self.c)

    def bos(self) -> bool:
        return not self.bir("SELECT 1 FROM kullanicilar LIMIT 1") and not self.bir("SELECT 1 FROM mesajlar LIMIT 1")

    def disa_aktar(self) -> bytes:
        """Tutarlı bir anlık kopya alıp gzip'ler."""
        with tempfile.TemporaryDirectory() as d:
            yol = os.path.join(d, "y.db")
            hedef = sqlite3.connect(yol)
            self.c.backup(hedef)
            hedef.close()
            with open(yol, "rb") as f:
                return gzip.compress(f.read(), 9)

    def ice_aktar(self, veri: bytes) -> None:
        """Yedeği mevcut veritabanının yerine koyar."""
        with tempfile.TemporaryDirectory() as d:
            yol = os.path.join(d, "y.db")
            with open(yol, "wb") as f:
                f.write(gzip.decompress(veri))
            kaynak = sqlite3.connect(yol)
            if kaynak.execute("PRAGMA integrity_check").fetchone()[0] != "ok":
                kaynak.close()
                raise ValueError("Yedek dosyası bozuk.")
            kaynak.backup(self.c)
            kaynak.close()
        self.sema()

    def q(self, sql: str, *a) -> list[sqlite3.Row]:
        return self.c.execute(sql, a).fetchall()

    def bir(self, sql: str, *a) -> sqlite3.Row | None:
        return self.c.execute(sql, a).fetchone()

    def yaz(self, sql: str, *a, onemli: bool = True) -> int:
        cur = self.c.execute(sql, a)
        self.c.commit()
        if onemli:
            self.degisiklik += 1
        return cur.lastrowid


def tok_ozet(tok: str) -> str:
    """Oturum anahtarları veritabanında (ve yedekte) düz değil, özet olarak tutulur."""
    return hashlib.sha256(tok.encode()).hexdigest()


def sifre_ozet(sifre: str, tuz: str) -> str:
    return hashlib.pbkdf2_hmac("sha256", sifre.encode(), bytes.fromhex(tuz), 200_000).hex()


def hata(mesaj: str, durum: int = 400) -> web.Response:
    return web.json_response({"hata": mesaj}, status=durum)


def kullanici_json(r: sqlite3.Row, simdi: int | None = None) -> dict:
    simdi = simdi or int(time.time())
    anahtarlar = r.keys()
    secim = r["varlik"] if "varlik" in anahtarlar else "cevrimici"
    # "görünmez" seçen herkese çevrimdışı görünür
    online = simdi - r["son_gorulme"] < ONLINE_SANIYE and secim != "gorunmez"
    return {
        "id": r["id"], "ad": r["ad"], "avatar": r["avatar"], "bio": r["bio"],
        "olusturma": r["olusturma"], "son_gorulme": r["son_gorulme"],
        "online": online, "varlik": secim if online else "cevrimdisi", "mesaj_sayisi": r["mesaj_sayisi"],
        "kapak": r["kapak"] if "kapak" in anahtarlar else "kar", "durum": r["durum"] if "durum" in anahtarlar else "",
    }


def ben_json(r: sqlite3.Row) -> dict:
    """Kendi hesabın: seçtiğin varlık durumu da (görünmez dahil) gelir."""
    return kullanici_json(r) | {"varlik_secim": r["varlik"] if "varlik" in r.keys() else "cevrimici"}


KAPAKLAR = ("kar", "noel", "ayaz", "kuzey", "somine", "gece", "gunbatimi", "orman")

# Rozetler: (anahtar, ad, açıklama, emoji, hedef). Hedefi olanlar sayaçla, olmayanlar olayla kazanılır.
ROZETLER = [
    ("ilk10", "İlk 10", "Dedokistan'ın ilk 10 üyesinden biri", "🏅", None),
    ("ilk_mesaj", "İlk Söz", "Global sohbete ilk mesajını yaz", "💬", 1),
    ("geveze", "Geveze", "Global sohbete 100 mesaj yaz", "🗣️", 100),
    ("efsane", "Sohbet Efsanesi", "Global sohbete 1000 mesaj yaz", "👑", 1000),
    ("sosyal", "Sosyal Kelebek", "İlk arkadaşını ekle", "🤝", 1),
    ("populer", "Popüler", "10 arkadaşa ulaş", "⭐", 10),
    ("fisilti", "Fısıltı", "İlk özel mesajını gönder", "✉️", 1),
    ("kalem", "Kendini Anlat", "Profiline bir 'hakkımda' yaz", "✍️", None),
    ("mudavim", "Müdavim", "30 gündür üyesin", "📅", 30),
    ("kidemli", "Kıdemli", "1 yıldır üyesin", "🎖️", 365),
    ("gece", "Gece Kuşu", "Gece 02:00-05:00 arası sohbete yaz", "🦉", None),
    ("noel", "Noel Ruhu", "Aralık ayında uygulamaya gir", "🎄", None),
    ("yilbasi", "Yeni Yıl Gecesi", "Yılbaşı gecesi (23:00-01:00) online ol", "🎆", None),
]
ROZET_SOZLUK = {r[0]: r for r in ROZETLER}


class Mobil(CordMixin, commands.Cog, name="Mobil Uygulama"):
    """Android uygulaması için online sunucu."""

    emoji = "📱"
    sira = 9.5

    def __init__(self, bot):
        self.bot = bot
        self.db = DB(os.path.join(DATA_DIR, "dedokistan.db"))
        self.runner: web.AppRunner | None = None
        self.ip_sayac: dict[str, deque] = defaultdict(deque)
        self.son_mesaj: dict[int, float] = {}
        self.yeni_mesaj = asyncio.Event()  # uzun yoklama (long-poll) bekleyenleri uyandırır
        self.hazir = asyncio.Event()       # yedek geri yüklenene kadar API beklemede
        self.yedek_kilit = asyncio.Lock()
        self.son_yedek = 0                 # en son yedeklenen değişiklik sayacı
        self.yedek_hata_bildirildi = False
        self.cord_baslat()

    # ----------------------------- yaşam döngüsü ------------------------ #
    async def cog_load(self):
        app = web.Application(middlewares=[self._hata_ara])
        r = app.router
        r.add_get("/", self.kok)
        for dosya in WEB_DOSYALARI:
            r.add_get("/" + dosya, self.web_dosya)
        r.add_get("/api/durum", self.durum)
        r.add_post("/api/kayit", self.kayit)
        r.add_post("/api/giris", self.giris)
        r.add_post("/api/cikis", self.cikis)
        r.add_get("/api/ben", self.ben)
        r.add_post("/api/ben", self.ben_guncelle)
        r.add_get("/api/online", self.online)
        r.add_get("/api/kullanici/{ad}", self.kullanici)
        r.add_get("/api/sayaclar", self.sayaclar)
        r.add_get("/api/arkadaslar", self.arkadaslar)
        r.add_post("/api/arkadas", self.arkadas_islem)
        r.add_get("/api/dm", self.dm_liste)
        r.add_get("/api/dm-yeni", self.dm_yeni)
        r.add_get("/api/dm/{ad}", self.dm_al)
        r.add_post("/api/dm/{ad}", self.dm_gonder)
        r.add_get("/api/sohbet", self.sohbet_al)
        r.add_post("/api/sohbet", self.sohbet_gonder)
        r.add_get("/api/hava", self.hava)
        r.add_get("/api/deprem", self.deprem)
        r.add_get("/api/haber", self.haber)
        r.add_get("/api/roblox/top", self.roblox_top)
        r.add_get("/api/roblox/kullanici", self.roblox_kullanici)
        r.add_get("/api/roblox/limitedlar", self.roblox_limitedlar)
        r.add_get("/api/roblox/limited/{id}", self.roblox_limited)
        r.add_get("/api/roblox/avatar", self.roblox_avatar)
        r.add_get("/api/roblox/ayar", self.roblox_ayar)
        r.add_get("/api/valorant", self.valorant)
        self.cord_yollari(r)
        self.runner = web.AppRunner(app, access_log=None)
        await self.runner.setup()
        await web.TCPSite(self.runner, "0.0.0.0", PORT).start()
        log.info("Mobil API %d portunda çalışıyor (veri: %s)", PORT, DATA_DIR)
        self.yedek_dongusu.start()
        asyncio.get_running_loop().call_later(180, self.hazir.set)  # Discord hiç bağlanamazsa bile API açılsın
        try:
            asyncio.get_running_loop().add_signal_handler(signal.SIGTERM, lambda: asyncio.create_task(self._kapanis()))
        except (NotImplementedError, RuntimeError):
            pass

    async def _kapanis(self):
        """Railway yeniden deploy ederken SIGTERM gönderir: son değişiklikleri yedekleyip kapan."""
        log.info("SIGTERM alındı, son yedek alınıyor…")
        try:
            await asyncio.wait_for(self.yedekle(), 8)
        except Exception:  # noqa: BLE001
            log.exception("Kapanış yedeği alınamadı")
        await self.bot.close()

    async def cog_unload(self):
        self.yedek_dongusu.cancel()
        if self.runner:
            await self.runner.cleanup()
        self.db.c.close()

    @web.middleware
    async def _hata_ara(self, request: web.Request, handler):
        if not self.hazir.is_set() and request.path.startswith("/api/") and request.path != "/api/durum":
            return hata("Sunucu yeni açıldı, veriler yükleniyor. Birkaç saniye sonra tekrar dene. ⏳", 503)
        try:
            return await handler(request)
        except web.HTTPException:
            raise
        except APIError as ex:
            return hata(str(ex), 502)
        except Exception:  # noqa: BLE001
            log.exception("API hatası: %s", request.path)
            return hata("Sunucuda beklenmedik bir hata oluştu.", 500)

    # ------------------------------ yardımcı ---------------------------- #
    def _sinirla(self, request: web.Request, adet: int = 10, sure: int = 60) -> bool:
        ip = request.headers.get("X-Forwarded-For", request.remote or "?").split(",")[0].strip()
        # her uç noktanın sayacı ayrı (tepki atmak kayıt/giriş hakkını yemesin)
        kaynak = getattr(request.match_info.route, "resource", None)
        dq = self.ip_sayac[(ip, kaynak.canonical if kaynak else request.path)]
        simdi = time.monotonic()
        while dq and simdi - dq[0] > sure:
            dq.popleft()
        if len(dq) >= adet:
            return False
        dq.append(simdi)
        return True

    def _kim(self, request: web.Request) -> sqlite3.Row | None:
        tok = request.headers.get("Authorization", "").removeprefix("Bearer ").strip()
        if not tok:
            return None
        u = self.db.bir(
            "SELECT k.* FROM oturumlar o JOIN kullanicilar k ON k.id = o.kullanici_id WHERE o.token = ?", tok_ozet(tok)
        )
        # Arka plan bildirim servisi "X-Arka-Plan" gönderir: kullanıcıyı online göstermesin
        if u and request.headers.get("X-Arka-Plan") != "1":
            simdi = int(time.time())
            if simdi - u["son_gorulme"] > 15:
                self.db.yaz("UPDATE kullanicilar SET son_gorulme = ? WHERE id = ?", simdi, u["id"], onemli=False)
        return u

    def _giris_sart(self, request: web.Request) -> sqlite3.Row:
        u = self._kim(request)
        if not u:
            raise web.HTTPUnauthorized(text='{"hata": "Oturum açman gerekiyor."}', content_type="application/json")
        return u

    @staticmethod
    async def _govde(request: web.Request) -> dict:
        try:
            d = await request.json()
            return d if isinstance(d, dict) else {}
        except Exception:  # noqa: BLE001
            return {}

    def _cog(self, ad: str):
        c = self.bot.get_cog(ad)
        if not c:
            raise APIError(f"{ad} modülü yüklü değil.")
        return c

    # ------------------------------ genel ------------------------------- #
    async def kok(self, request):
        # iPhone/tarayıcı için web uygulaması (web/index.html); yoksa düz yazı
        sayfa = WEB_KLASORU / "index.html"
        if sayfa.is_file():
            return web.FileResponse(sayfa, headers={"Cache-Control": "no-cache"})
        return web.Response(text="Dedokistan API çalışıyor. 📱", content_type="text/plain")

    async def web_dosya(self, request):
        ad = request.path.lstrip("/")
        yol = WEB_KLASORU / ad
        if ad not in WEB_DOSYALARI or not yol.is_file():
            raise web.HTTPNotFound()
        tur, onbellek = WEB_DOSYALARI[ad]
        return web.FileResponse(yol, headers={"Content-Type": tur, "Cache-Control": onbellek})

    async def durum(self, request):
        simdi = int(time.time())
        online = self.db.bir("SELECT COUNT(*) n FROM kullanicilar WHERE son_gorulme > ? AND varlik != 'gorunmez'", simdi - ONLINE_SANIYE)["n"]
        toplam = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
        return web.json_response({
            "ok": True, "surum": API_SURUM,
            "bot": str(self.bot.user) if self.bot.user else None,
            "sunucu": len(self.bot.guilds), "online": online, "uye": toplam,
            "yilbasi": int(datetime(datetime.now(TZ).year + 1, 1, 1, tzinfo=TZ).timestamp()),
        })

    # ------------------------------ hesap ------------------------------- #
    async def kayit(self, request):
        if not self._sinirla(request, 5, 600):
            return hata("Çok fazla kayıt denemesi, biraz bekle.", 429)
        d = await self._govde(request)
        ad, sifre = str(d.get("kullanici", "")).strip(), str(d.get("sifre", ""))
        if not KULLANICI_RE.match(ad):
            return hata("Kullanıcı adı 3-20 karakter olmalı; harf, rakam, _ ve . kullanabilirsin.")
        if len(sifre) < 6 or len(sifre) > 100:
            return hata("Şifre en az 6 karakter olmalı.")
        if self.db.bir("SELECT 1 FROM kullanicilar WHERE ad = ?", ad):
            return hata("Bu kullanıcı adı alınmış.", 409)
        tuz = secrets.token_hex(16)
        ozet = await asyncio.get_running_loop().run_in_executor(None, sifre_ozet, sifre, tuz)
        simdi = int(time.time())
        uid = self.db.yaz(
            "INSERT INTO kullanicilar (ad, sifre, tuz, avatar, olusturma, son_gorulme) VALUES (?,?,?,?,?,?)",
            ad, ozet, tuz, secrets.choice(AVATARLAR), simdi, simdi,
        )
        self._okunan_kur(uid)  # yeni hesapta eski mesajlar okunmamış görünmesin
        return await self._oturum_ac(uid)

    async def giris(self, request):
        if not self._sinirla(request, 10, 60):
            return hata("Çok fazla giriş denemesi, 1 dakika bekle.", 429)
        d = await self._govde(request)
        ad, sifre = str(d.get("kullanici", "")).strip(), str(d.get("sifre", ""))
        u = self.db.bir("SELECT * FROM kullanicilar WHERE ad = ?", ad)
        if not u:
            return hata("Kullanıcı adı veya şifre yanlış.", 401)
        ozet = await asyncio.get_running_loop().run_in_executor(None, sifre_ozet, sifre, u["tuz"])
        if not hmac.compare_digest(ozet, u["sifre"]):
            return hata("Kullanıcı adı veya şifre yanlış.", 401)
        return await self._oturum_ac(u["id"])

    async def _oturum_ac(self, uid: int):
        tok = secrets.token_urlsafe(32)
        self.db.yaz("INSERT INTO oturumlar (token, kullanici_id, olusturma) VALUES (?,?,?)", tok_ozet(tok), uid, int(time.time()))
        u = self.db.bir("SELECT * FROM kullanicilar WHERE id = ?", uid)
        return web.json_response({"token": tok, "kullanici": ben_json(u)})

    async def cikis(self, request):
        tok = request.headers.get("Authorization", "").removeprefix("Bearer ").strip()
        self.db.yaz("DELETE FROM oturumlar WHERE token = ?", tok_ozet(tok))
        return web.json_response({"ok": True})

    async def ben(self, request):
        return web.json_response(ben_json(self._giris_sart(request)))

    async def ben_guncelle(self, request):
        u = self._giris_sart(request)
        d = await self._govde(request)
        avatar = str(d.get("avatar", u["avatar"]))[:8] or u["avatar"]
        bio = re.sub(r"\n{3,}", "\n\n", str(d.get("bio", u["bio"])))[:150]
        kapak = str(d.get("kapak", u["kapak"]))
        if kapak not in KAPAKLAR:
            kapak = u["kapak"]
        durum = " ".join(str(d.get("durum", u["durum"])).split())[:40]
        varlik = d.get("varlik", u["varlik"])
        if varlik not in VARLIKLAR:
            varlik = u["varlik"]
        self.db.yaz("UPDATE kullanicilar SET avatar = ?, bio = ?, kapak = ?, durum = ?, varlik = ? WHERE id = ?",
                    avatar, bio, kapak, durum, varlik, u["id"])
        self._rozet_denetle(u["id"])
        return web.json_response(ben_json(self.db.bir("SELECT * FROM kullanicilar WHERE id = ?", u["id"])))

    async def online(self, request):
        self._giris_sart(request)
        simdi = int(time.time())
        rows = self.db.q("SELECT * FROM kullanicilar ORDER BY son_gorulme DESC LIMIT 100")
        liste = [kullanici_json(r, simdi) for r in rows]
        return web.json_response({
            "online": sum(1 for x in liste if x["online"]),
            "uye": self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"],
            "kullanicilar": liste,
        })

    async def kullanici(self, request):
        ben = self._giris_sart(request)
        u = self.db.bir("SELECT * FROM kullanicilar WHERE ad = ?", request.match_info["ad"])
        if not u:
            return hata("Kullanıcı bulunamadı.", 404)
        if u["id"] == ben["id"]:
            self._rozet_denetle(u["id"])
        rozetler = self._rozetler(u)
        return web.json_response(kullanici_json(u) | {
            "ben": u["id"] == ben["id"],
            "arkadaslik": self._arkadaslik(ben["id"], u["id"]),
            "arkadas_sayisi": self._arkadas_sayisi(u["id"]),
            # Başkasının profilinde yalnızca kazanılan rozetler görünür
            "rozetler": rozetler if u["id"] == ben["id"] else [r for r in rozetler if r["kazanildi"]],
            "rozet_toplam": len(ROZETLER),
        })

    # ----------------------------- rozetler ----------------------------- #
    def _arkadas_sayisi(self, uid: int) -> int:
        return self.db.bir("SELECT COUNT(*) n FROM arkadaslar WHERE kabul = 1 AND (gonderen = ? OR alan = ?)", uid, uid)["n"]

    def _rozet_ver(self, uid: int, anahtar: str) -> bool:
        if self.db.bir("SELECT 1 FROM rozetler WHERE kullanici_id = ? AND anahtar = ?", uid, anahtar):
            return False
        self.db.yaz("INSERT OR IGNORE INTO rozetler (kullanici_id, anahtar, zaman) VALUES (?,?,?)", uid, anahtar, int(time.time()))
        return True

    def _ilerleme(self, u: sqlite3.Row) -> dict[str, int]:
        uid = u["id"]
        gun = (int(time.time()) - u["olusturma"]) // 86400
        arkadas = self._arkadas_sayisi(uid)
        dm = self.db.bir("SELECT COUNT(*) n FROM dm WHERE gonderen = ?", uid)["n"]
        m = u["mesaj_sayisi"]
        return {"ilk_mesaj": m, "geveze": m, "efsane": m, "sosyal": arkadas, "populer": arkadas,
                "fisilti": dm, "mudavim": gun, "kidemli": gun}

    def _rozet_denetle(self, uid: int) -> list[str]:
        """Kazanılmış ama verilmemiş rozetleri verir; yeni kazanılanları döndürür."""
        u = self.db.bir("SELECT * FROM kullanicilar WHERE id = ?", uid)
        if not u:
            return []
        yeni = []
        ilerleme = self._ilerleme(u)
        simdi = datetime.now(TZ)
        for anahtar, _, _, _, hedef in ROZETLER:
            if hedef is not None:
                kazandi = ilerleme.get(anahtar, 0) >= hedef
            elif anahtar == "ilk10":
                kazandi = uid <= 10
            elif anahtar == "kalem":
                kazandi = bool(u["bio"].strip())
            elif anahtar == "noel":
                kazandi = simdi.month == 12
            elif anahtar == "yilbasi":
                kazandi = (simdi.month == 12 and simdi.day == 31 and simdi.hour >= 23) or (simdi.month == 1 and simdi.day == 1 and simdi.hour < 1)
            else:
                kazandi = False  # olayla verilir (gece kuşu)
            if kazandi and self._rozet_ver(uid, anahtar):
                yeni.append(anahtar)
        return yeni

    def _rozetler(self, u: sqlite3.Row) -> list[dict]:
        alinan = {r["anahtar"]: r["zaman"] for r in self.db.q("SELECT * FROM rozetler WHERE kullanici_id = ?", u["id"])}
        ilerleme = self._ilerleme(u)
        out = []
        for anahtar, ad, aciklama, emoji, hedef in ROZETLER:
            out.append({
                "anahtar": anahtar, "ad": ad, "aciklama": aciklama, "emoji": emoji,
                "kazanildi": anahtar in alinan, "zaman": alinan.get(anahtar),
                "ilerleme": min(ilerleme.get(anahtar, 0), hedef) if hedef else None, "hedef": hedef,
            })
        out.sort(key=lambda r: (not r["kazanildi"], -(r["zaman"] or 0)))
        return out

    async def sayaclar(self, request):
        """Rozet/DM/istek sayaçları: uygulama ara ara çağırır, yeni rozetleri de bildirir."""
        u = self._giris_sart(request)
        self._rozet_denetle(u["id"])
        yeni = [r["anahtar"] for r in self.db.q("SELECT anahtar FROM rozetler WHERE kullanici_id = ? AND bildirildi = 0", u["id"])
                if r["anahtar"] in ROZET_SOZLUK]
        if yeni:
            self.db.yaz("UPDATE rozetler SET bildirildi = 1 WHERE kullanici_id = ?", u["id"])
        return web.json_response({
            "dm": self.db.bir("SELECT COUNT(*) n FROM dm WHERE alan = ? AND okundu = 0", u["id"])["n"],
            "istek": self.db.bir("SELECT COUNT(*) n FROM arkadaslar WHERE alan = ? AND kabul = 0", u["id"])["n"],
            "bahsetme": self._bahsetme_toplam(u["id"]),
            "varlik": u["varlik"],
            "yeni_rozetler": [
                {"anahtar": k, "ad": ROZET_SOZLUK[k][1], "aciklama": ROZET_SOZLUK[k][2], "emoji": ROZET_SOZLUK[k][3]} for k in yeni
            ],
        })

    # ---------------------------- arkadaşlık ---------------------------- #
    def _arkadaslik(self, ben: int, o: int) -> str:
        """yok | gonderildi | geldi | arkadas | ben"""
        if ben == o:
            return "ben"
        r = self.db.bir("SELECT * FROM arkadaslar WHERE (gonderen = ? AND alan = ?) OR (gonderen = ? AND alan = ?)", ben, o, o, ben)
        if not r:
            return "yok"
        if r["kabul"]:
            return "arkadas"
        return "gonderildi" if r["gonderen"] == ben else "geldi"

    async def arkadaslar(self, request):
        u = self._giris_sart(request)
        simdi = int(time.time())
        def liste(sql: str) -> list[dict]:
            return [kullanici_json(r, simdi) for r in self.db.q(sql, u["id"], u["id"]) if r["id"] != u["id"]]
        arkadas = liste("""SELECT k.* FROM arkadaslar a JOIN kullanicilar k ON k.id = CASE WHEN a.gonderen = ? THEN a.alan ELSE a.gonderen END
                           WHERE a.kabul = 1 AND ? IN (a.gonderen, a.alan) ORDER BY k.son_gorulme DESC""")
        gelen = [kullanici_json(r, simdi) for r in self.db.q(
            "SELECT k.* FROM arkadaslar a JOIN kullanicilar k ON k.id = a.gonderen WHERE a.alan = ? AND a.kabul = 0 ORDER BY a.zaman DESC", u["id"])]
        giden = [kullanici_json(r, simdi) for r in self.db.q(
            "SELECT k.* FROM arkadaslar a JOIN kullanicilar k ON k.id = a.alan WHERE a.gonderen = ? AND a.kabul = 0 ORDER BY a.zaman DESC", u["id"])]
        return web.json_response({"arkadaslar": arkadas, "gelen": gelen, "giden": giden})

    async def arkadas_islem(self, request):
        """{"ad": "...", "islem": "ekle" | "kabul" | "reddet" | "sil"}"""
        u = self._giris_sart(request)
        if not self._sinirla(request, 30, 60):
            return hata("Biraz yavaş ol.", 429)
        d = await self._govde(request)
        islem = str(d.get("islem", ""))
        o = self.db.bir("SELECT * FROM kullanicilar WHERE ad = ?", str(d.get("ad", ""))[:20])
        if not o:
            return hata("Kullanıcı bulunamadı.", 404)
        if o["id"] == u["id"]:
            return hata("Kendini arkadaş ekleyemezsin. 🙂")
        durum = self._arkadaslik(u["id"], o["id"])
        if islem == "ekle":
            if durum == "geldi":  # o zaten istek atmış: direkt arkadaş olun
                self.db.yaz("UPDATE arkadaslar SET kabul = 1, zaman = ? WHERE gonderen = ? AND alan = ?", int(time.time()), o["id"], u["id"])
            elif durum == "yok":
                bekleyen = self.db.bir("SELECT COUNT(*) n FROM arkadaslar WHERE gonderen = ? AND kabul = 0", u["id"])["n"]
                if bekleyen >= 50:
                    return hata("Çok fazla bekleyen isteğin var.")
                self.db.yaz("INSERT OR IGNORE INTO arkadaslar (gonderen, alan, kabul, zaman) VALUES (?,?,0,?)", u["id"], o["id"], int(time.time()))
        elif islem == "kabul":
            if durum != "geldi":
                return hata("Bekleyen bir istek yok.")
            self.db.yaz("UPDATE arkadaslar SET kabul = 1, zaman = ? WHERE gonderen = ? AND alan = ?", int(time.time()), o["id"], u["id"])
        elif islem in ("reddet", "sil"):
            self.db.yaz("DELETE FROM arkadaslar WHERE (gonderen = ? AND alan = ?) OR (gonderen = ? AND alan = ?)", u["id"], o["id"], o["id"], u["id"])
        else:
            return hata("Geçersiz işlem.")
        self._rozet_denetle(u["id"])
        self._rozet_denetle(o["id"])
        self._mesaj_haber()
        return web.json_response({"arkadaslik": self._arkadaslik(u["id"], o["id"])})

    # ------------------------------- DM -------------------------------- #
    @staticmethod
    def _dm_json(r: sqlite3.Row, ben_id: int) -> dict:
        return {"id": r["id"], "metin": r["metin"], "zaman": r["zaman"], "ben": r["gonderen"] == ben_id, "okundu": bool(r["okundu"])}

    async def dm_liste(self, request):
        u = self._giris_sart(request)
        simdi = int(time.time())
        rows = self.db.q(
            """SELECT k.*, d.metin son_metin, d.zaman son_zaman, d.gonderen son_gonderen,
                      (SELECT COUNT(*) FROM dm x WHERE x.gonderen = k.id AND x.alan = ? AND x.okundu = 0) okunmamis
               FROM (SELECT CASE WHEN gonderen = ? THEN alan ELSE gonderen END diger, MAX(id) son
                     FROM dm WHERE ? IN (gonderen, alan) GROUP BY diger) s
               JOIN dm d ON d.id = s.son JOIN kullanicilar k ON k.id = s.diger
               ORDER BY d.id DESC LIMIT 100""",
            u["id"], u["id"], u["id"],
        )
        return web.json_response({"sohbetler": [{
            "kullanici": kullanici_json(r, simdi), "son": r["son_metin"], "zaman": r["son_zaman"],
            "ben": r["son_gonderen"] == u["id"], "okunmamis": r["okunmamis"],
        } for r in rows]})

    async def dm_yeni(self, request):
        """Bildirim servisi için: ?sonra=<id> sonrası gelen okunmamış özel mesajlar (okundu işaretlemez)."""
        u = self._giris_sart(request)
        try:
            sonra = int(request.query.get("sonra", "0"))
        except ValueError:
            sonra = 0
        son = self.db.bir("SELECT MAX(id) m FROM dm WHERE alan = ?", u["id"])["m"] or 0
        if sonra <= 0:
            return web.json_response({"son": son, "mesajlar": []})
        rows = self.db.q(
            "SELECT d.id, d.metin, d.zaman, k.ad, k.avatar FROM dm d JOIN kullanicilar k ON k.id = d.gonderen "
            "WHERE d.alan = ? AND d.id > ? AND d.okundu = 0 ORDER BY d.id LIMIT 20", u["id"], sonra)
        return web.json_response({"son": son, "mesajlar": [
            {"id": r["id"], "yazar": r["ad"], "avatar": r["avatar"], "metin": r["metin"], "zaman": r["zaman"], "kaynak": "dm", "ben": False}
            for r in rows]})

    def _dm_karsi(self, request, u) -> sqlite3.Row:
        o = self.db.bir("SELECT * FROM kullanicilar WHERE ad = ?", request.match_info["ad"])
        if not o:
            raise web.HTTPNotFound(text='{"hata": "Kullanıcı bulunamadı."}', content_type="application/json")
        if o["id"] == u["id"]:
            raise web.HTTPBadRequest(text='{"hata": "Kendine mesaj atamazsın."}', content_type="application/json")
        return o

    async def dm_al(self, request):
        u = self._giris_sart(request)
        o = self._dm_karsi(request, u)
        try:
            sonra = int(request.query.get("sonra", "0"))
            bekle = min(max(float(request.query.get("bekle", "0")), 0), 30)
        except ValueError:
            sonra, bekle = 0, 0
        sql = "SELECT * FROM dm WHERE ((gonderen = ? AND alan = ?) OR (gonderen = ? AND alan = ?))"
        a = (u["id"], o["id"], o["id"], u["id"])
        if sonra > 0:
            rows = self.db.q(sql + " AND id > ? ORDER BY id LIMIT 100", *a, sonra)
            if not rows and bekle:
                try:
                    await asyncio.wait_for(self.yeni_mesaj.wait(), bekle)
                except asyncio.TimeoutError:
                    pass
                rows = self.db.q(sql + " AND id > ? ORDER BY id LIMIT 100", *a, sonra)
        else:
            rows = list(reversed(self.db.q(sql + " ORDER BY id DESC LIMIT 80", *a)))
        if any(r["alan"] == u["id"] and not r["okundu"] for r in rows):
            self.db.yaz("UPDATE dm SET okundu = 1 WHERE gonderen = ? AND alan = ? AND okundu = 0", o["id"], u["id"], onemli=False)
        # Karşı taraf en son neyi okudu (görüldü bilgisi)
        okunan = self.db.bir("SELECT MAX(id) m FROM dm WHERE gonderen = ? AND alan = ? AND okundu = 1", u["id"], o["id"])["m"] or 0
        return web.json_response({
            "kullanici": kullanici_json(o), "arkadaslik": self._arkadaslik(u["id"], o["id"]),
            "mesajlar": [self._dm_json(r, u["id"]) for r in rows], "goruldu": okunan,
        })

    async def dm_gonder(self, request):
        u = self._giris_sart(request)
        o = self._dm_karsi(request, u)
        d = await self._govde(request)
        metin = re.sub(r"\s+\n", "\n", str(d.get("metin", ""))).strip()[:1000]
        if not metin:
            return hata("Boş mesaj gönderilemez.")
        simdi = time.monotonic()
        if simdi - self.son_mesaj.get(-u["id"], 0) < 0.7:
            return hata("Çok hızlı yazıyorsun, yavaş ol. 🐢", 429)
        self.son_mesaj[-u["id"]] = simdi
        mid = self.db.yaz("INSERT INTO dm (gonderen, alan, metin, zaman) VALUES (?,?,?,?)", u["id"], o["id"], metin, int(time.time()))
        self._mesaj_haber()
        self._rozet_ver(u["id"], "fisilti")
        return web.json_response(self._dm_json(self.db.bir("SELECT * FROM dm WHERE id = ?", mid), u["id"]))

    # ------------------------------ sohbet ------------------------------ #
    @staticmethod
    def _mesaj_json(r: sqlite3.Row, ben_id: int) -> dict:
        return {
            "id": r["id"], "yazar": r["yazar"], "avatar": r["avatar"], "metin": r["metin"],
            "zaman": r["zaman"], "kaynak": r["kaynak"], "ben": r["kullanici_id"] == ben_id,
        }

    async def sohbet_al(self, request):
        u = self._giris_sart(request)
        try:
            sonra = int(request.query.get("sonra", "0"))
        except ValueError:
            sonra = 0
        try:
            bekle = min(max(float(request.query.get("bekle", "0")), 0), 30)
        except ValueError:
            bekle = 0
        if sonra > 0:
            rows = self.db.q("SELECT * FROM mesajlar WHERE id > ? AND silindi = 0 ORDER BY id LIMIT 100", sonra)
            if not rows and bekle:
                # Yeni mesaj gelene kadar (en fazla `bekle` sn) bağlantıyı açık tut
                olay = self.yeni_mesaj
                try:
                    await asyncio.wait_for(olay.wait(), bekle)
                except asyncio.TimeoutError:
                    pass
                rows = self.db.q("SELECT * FROM mesajlar WHERE id > ? AND silindi = 0 ORDER BY id LIMIT 100", sonra)
        else:
            rows = list(reversed(self.db.q("SELECT * FROM mesajlar WHERE silindi = 0 ORDER BY id DESC LIMIT 60")))
        return web.json_response({"mesajlar": [self._mesaj_json(r, u["id"]) for r in rows]})

    def _mesaj_haber(self):
        """Genel sohbete ya da DM'e yeni mesaj geldi: uzun yoklamada bekleyenleri uyandır."""
        self.yeni_mesaj.set()
        self.yeni_mesaj = asyncio.Event()
        self._kanal_haber(self._global_kid())
        self._bildirim_haber()

    async def sohbet_gonder(self, request):
        """Eski uygulamalar için genel sohbete yazma (yenisi /api/kanal/{id}/mesajlar)."""
        u = self._giris_sart(request)
        d = await self._govde(request)
        metin = re.sub(r"\s+\n", "\n", str(d.get("metin", ""))).strip()[:500]
        if not metin:
            return hata("Boş mesaj gönderilemez.")
        simdi = time.monotonic()
        if simdi - self.son_mesaj.get(u["id"], 0) < 1.0:
            return hata("Çok hızlı yazıyorsun, yavaş ol. 🐢", 429)
        self.son_mesaj[u["id"]] = simdi
        mid = self._global_yaz(u, metin)
        k, s = self._global_kanal(), self.db.bir("SELECT * FROM sunucular WHERE id = ?", self.ana_id)
        if k and s:
            self._bahsetmeleri_kaydet(k, s, mid, metin, u["id"])
            self._okundu_yaz(u["id"], k["id"], mid)
        r = self.db.bir("SELECT * FROM mesajlar WHERE id = ?", mid)
        return web.json_response(self._mesaj_json(r, u["id"]))

    def _mesaj_sonrasi(self, u: sqlite3.Row):
        """Uygulamadan atılan her mesajdan sonra: mesaj sayacı ve gece kuşu rozeti."""
        self.db.yaz("UPDATE kullanicilar SET mesaj_sayisi = mesaj_sayisi + 1 WHERE id = ?", u["id"])
        if 2 <= datetime.now(TZ).hour < 5:
            self._rozet_ver(u["id"], "gece")

    def _global_yaz(self, u: sqlite3.Row, metin: str, yanit: sqlite3.Row | None = None) -> int:
        """Ana sunucunun #genel kanalına (Discord'daki uygulama-sohbet kanalına köprülü) mesaj yazar."""
        yid = yanit["id"] if yanit is not None else None
        mid = self.db.yaz(
            "INSERT INTO mesajlar (kullanici_id, kaynak, yazar, avatar, metin, zaman, yanit_id, surum) VALUES (?,?,?,?,?,?,?,?)",
            u["id"], "app", u["ad"], u["avatar"], metin, int(time.time()), yid, self._surum_al(),
        )
        self._mesaj_sonrasi(u)
        self._mesaj_haber()
        asyncio.create_task(self._discorda_ilet(mid, u["avatar"], u["ad"], metin, yid))
        return mid

    def _sohbet_kanallari(self) -> list[discord.TextChannel]:
        return [c for g in self.bot.guilds for c in g.text_channels if SOHBET_KANAL in c.name.lower()]

    @staticmethod
    def _discord_yazisi(avatar: str, ad: str, metin: str) -> str:
        return f"📱 **{avatar} {discord.utils.escape_markdown(ad)}:** {discord.utils.escape_mentions(metin)}"[:2000]

    async def _discorda_ilet(self, mid: int, avatar: str, ad: str, metin: str, yanit_id: int | None = None):
        for ch in self._sohbet_kanallari():
            ref = None
            if yanit_id:
                e = self.db.bir("SELECT discord_id FROM discord_esler WHERE mesaj_id = ? AND discord_kanal = ?", yanit_id, ch.id)
                if e:
                    ref = discord.MessageReference(message_id=e["discord_id"], channel_id=ch.id, fail_if_not_exists=False)
            try:
                m = await ch.send(
                    self._discord_yazisi(avatar, ad, metin), reference=ref, mention_author=False,
                    allowed_mentions=discord.AllowedMentions.none(),
                )
            except discord.HTTPException:
                continue
            self.db.yaz(
                "INSERT OR REPLACE INTO discord_esler (discord_id, discord_kanal, mesaj_id, asil) VALUES (?,?,?,0)",
                m.id, ch.id, mid, onemli=False,
            )
            r = self.db.bir("SELECT silindi FROM mesajlar WHERE id = ?", mid)
            if r and r["silindi"]:  # gönderilirken uygulamada silindiyse
                try:
                    await m.delete()
                except discord.HTTPException:
                    pass

    async def _discord_duzenle(self, mid: int, avatar: str, ad: str, metin: str):
        for e in self.db.q("SELECT * FROM discord_esler WHERE mesaj_id = ? AND asil = 0", mid):
            ch = self.bot.get_channel(e["discord_kanal"])
            if isinstance(ch, discord.TextChannel):
                try:
                    await ch.get_partial_message(e["discord_id"]).edit(
                        content=self._discord_yazisi(avatar, ad, metin), allowed_mentions=discord.AllowedMentions.none())
                except discord.HTTPException:
                    pass

    async def _discord_sil(self, mid: int):
        for e in self.db.q("SELECT * FROM discord_esler WHERE mesaj_id = ? AND asil = 0", mid):
            ch = self.bot.get_channel(e["discord_kanal"])
            if isinstance(ch, discord.TextChannel):
                try:
                    await ch.get_partial_message(e["discord_id"]).delete()
                except discord.HTTPException:
                    pass

    async def kanal_kur(self, guild: discord.Guild):
        if any(SOHBET_KANAL in c.name.lower() for c in guild.text_channels):
            return
        if not guild.me.guild_permissions.manage_channels:
            return
        try:
            ch = await guild.create_text_channel(
                f"📱・{SOHBET_KANAL}", topic="Dedokistan mobil uygulamasının sohbeti. Buraya yazılanlar uygulamada da görünür!",
                reason="Mobil uygulama sohbet köprüsü",
            )
            await ch.send("📱 Bu kanal **Dedokistan** mobil uygulamasının sohbetine bağlı. Buraya yazdıkların uygulamada, uygulamada yazılanlar burada görünür!")
        except discord.HTTPException:
            pass

    @commands.Cog.listener()
    async def on_ready(self):
        if not self.hazir.is_set():
            try:
                await self.geri_yukle()
            except Exception:  # noqa: BLE001
                log.exception("Yedek geri yüklenemedi")
            self.son_yedek = self.db.degisiklik
            self.hazir.set()
        for g in self.bot.guilds:
            await self.kanal_kur(g)

    # ------------------------------ yedekleme --------------------------- #
    def _yedek_kanallari(self) -> list[discord.TextChannel]:
        return [c for g in self.bot.guilds for c in g.text_channels if YEDEK_KANAL in c.name.lower()]

    async def _yedek_kanali(self) -> discord.TextChannel | None:
        kanallar = self._yedek_kanallari()
        if YEDEK_SUNUCU:
            kanallar = [c for c in kanallar if str(c.guild.id) == YEDEK_SUNUCU] or kanallar
        if kanallar:
            return kanallar[0]
        adaylar = [g for g in self.bot.guilds if g.me.guild_permissions.manage_channels]
        if YEDEK_SUNUCU:
            adaylar = [g for g in adaylar if str(g.id) == YEDEK_SUNUCU] or adaylar
        if not adaylar:
            return None
        g = min(adaylar, key=lambda x: x.id)
        try:
            ch = await g.create_text_channel(
                f"🔒・{YEDEK_KANAL}",
                overwrites={
                    g.default_role: discord.PermissionOverwrite(view_channel=False),
                    g.me: discord.PermissionOverwrite(view_channel=True, send_messages=True, attach_files=True, read_message_history=True, manage_messages=True),
                },
                topic="Dedokistan uygulamasının otomatik veritabanı yedekleri. Bu kanalı SİLME, mesajlarına dokunma!",
                reason="Mobil uygulama veritabanı yedeği",
            )
            await ch.send(
                "🔒 Bu kanal **Dedokistan uygulamasının hesap ve sohbet yedeklerini** tutar. Bot yeniden başladığında verileri buradan geri yükler.\n"
                "⚠️ **Kanalı silme, dosyalara dokunma.** Şifreler şifrelenmiş halde saklanır."
            )
            return ch
        except discord.HTTPException:
            log.exception("Yedek kanalı açılamadı")
            return None

    async def geri_yukle(self):
        if not self.db.bos():
            log.info("Yerel veritabanı dolu, yedekten geri yükleme gerekmiyor.")
            return
        en_yeni: discord.Attachment | None = None
        zaman = None
        for ch in self._yedek_kanallari():
            try:
                async for m in ch.history(limit=50):
                    if m.author.id != self.bot.user.id:
                        continue
                    for a in m.attachments:
                        if a.filename == YEDEK_DOSYA and (zaman is None or m.created_at > zaman):
                            en_yeni, zaman = a, m.created_at
                    if en_yeni and m.created_at <= zaman:
                        break
            except discord.HTTPException:
                continue
        if not en_yeni:
            log.info("Discord'da yedek bulunamadı, boş veritabanıyla başlanıyor.")
            return
        veri = await en_yeni.read()
        await asyncio.get_running_loop().run_in_executor(None, self.db.ice_aktar, veri)
        uye = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
        mesaj = self.db.bir("SELECT COUNT(*) n FROM mesajlar")["n"]
        log.info("Yedek geri yüklendi (%s): %d üye, %d mesaj", zaman, uye, mesaj)

    async def yedekle(self, zorla: bool = False) -> bool:
        async with self.yedek_kilit:
            surum = self.db.degisiklik
            if not zorla and surum == self.son_yedek:
                return False
            ch = await self._yedek_kanali()
            if not ch:
                if not self.yedek_hata_bildirildi:
                    log.warning("Yedek kanalı yok ve açılamıyor (botun 'Kanalları Yönet' izni gerekli).")
                    self.yedek_hata_bildirildi = True
                return False
            self.db.yaz("DELETE FROM mesajlar WHERE id <= (SELECT MAX(id) - 5000 FROM mesajlar)", onemli=False)
            self.db.yaz("DELETE FROM kanal_mesaj WHERE id <= (SELECT MAX(id) - 30000 FROM kanal_mesaj)", onemli=False)
            gk = self._global_kid()
            for kosul, tablo in (("kanal_id = ?", "mesajlar"), ("kanal_id != ?", "kanal_mesaj")):
                for ek in ("tepkiler", "bahsetmeler"):
                    self.db.yaz(f"DELETE FROM {ek} WHERE {kosul} AND mesaj_id < (SELECT COALESCE(MIN(id), 0) FROM {tablo})", gk, onemli=False)
            self.db.yaz("DELETE FROM discord_esler WHERE mesaj_id < (SELECT COALESCE(MIN(id), 0) FROM mesajlar)", onemli=False)
            self.db.yaz("DELETE FROM oturumlar WHERE olusturma < ?", int(time.time()) - 180 * 86400, onemli=False)
            veri = await asyncio.get_running_loop().run_in_executor(None, self.db.disa_aktar)
            uye = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
            mesaj = self.db.bir("SELECT COUNT(*) n FROM mesajlar")["n"]
            yeni = await ch.send(
                f"🗄️ Uygulama yedeği • 👥 {uye} üye • 💬 {mesaj} mesaj • <t:{int(time.time())}:R>",
                file=discord.File(io.BytesIO(veri), filename=YEDEK_DOSYA),
                allowed_mentions=discord.AllowedMentions.none(),
            )
            self.son_yedek = surum
            # Son 3 yedeği tut, eskilerini sil
            tutulan = 0
            async for m in ch.history(limit=50):
                if m.author.id == self.bot.user.id and any(a.filename == YEDEK_DOSYA for a in m.attachments):
                    tutulan += 1
                    if tutulan > 3 and m.id != yeni.id:
                        try:
                            await m.delete()
                        except discord.HTTPException:
                            pass
            return True

    @tasks.loop(minutes=1)
    async def yedek_dongusu(self):
        if not self.hazir.is_set() or not self.bot.is_ready():
            return
        try:
            await self.yedekle()
        except Exception:  # noqa: BLE001
            log.exception("Yedekleme başarısız")

    @commands.command(name="yedekal", brief="Uygulama verilerini hemen Discord'a yedekle (admin)", hidden=True)
    @commands.has_permissions(administrator=True)
    async def yedekal(self, ctx: commands.Context):
        ok = await self.yedekle(zorla=True)
        await ctx.send("✅ Yedek alındı." if ok else "❌ Yedek alınamadı: botun **Kanalları Yönet** izni olmalı.")

    def deneme_yeri(self) -> int | None:
        """Deneme odası Roblox place ID'si: önce .robloxyer ile kaydedilen, yoksa ROBLOX_DENEME_YERI."""
        r = self.db.bir("SELECT deger FROM ayarlar WHERE anahtar='roblox_yer'")
        deger = (r["deger"] if r else "") or os.getenv("ROBLOX_DENEME_YERI", "")
        return int(deger) if deger.isdigit() and 0 < int(deger) < 10**17 else None

    @commands.command(name="robloxyer", brief="Uygulamadaki Roblox deneme odasının place ID'sini ayarla (admin)", hidden=True)
    @commands.has_permissions(administrator=True)
    async def robloxyer(self, ctx: commands.Context, yer: str = ""):
        yer = yer.strip()
        m = re.search(r"/games/(\d+)", yer)
        if m:
            yer = m.group(1)
        if yer in ("sil", "kapat"):
            self.db.yaz("DELETE FROM ayarlar WHERE anahtar='roblox_yer'")
            return await ctx.send("🗑️ Deneme odası kapatıldı.")
        if not yer.isdigit() or not 0 < int(yer) < 10**17:
            simdi = self.deneme_yeri()
            return await ctx.send(
                f"🎮 **Roblox Deneme Odası** · şu an: {f'https://www.roblox.com/games/{simdi}' if simdi else '`ayarlı değil`'}\n"
                "1. Repodaki `roblox/DedokistanDenemeOdasi.rbxlx` dosyasını Roblox Studio'da aç\n"
                "2. **File → Publish to Roblox** ile yayınla, Game Settings'ten **Public** yap\n"
                "3. Buraya yaz: `.robloxyer <place ID veya oyun linki>` (kapatmak için `.robloxyer sil`)")
        self.db.yaz("INSERT OR REPLACE INTO ayarlar(anahtar, deger) VALUES('roblox_yer', ?)", yer)
        await ctx.send(f"✅ Deneme odası ayarlandı: https://www.roblox.com/games/{yer}\nUygulamada **Giy ve kuleye tırman** butonu artık çalışıyor.")

    @commands.Cog.listener()
    async def on_guild_join(self, guild):
        await self.kanal_kur(guild)

    @commands.Cog.listener()
    async def on_message(self, m: discord.Message):
        if m.author.bot or not m.guild or not isinstance(m.channel, discord.TextChannel):
            return
        if SOHBET_KANAL not in m.channel.name.lower():
            return
        metin = self._discord_metni(m)
        if not metin or metin.startswith(tuple(await self.bot.get_prefix(m) or [])):
            return
        yanit = None
        if m.reference and m.reference.message_id:
            e = self.db.bir("SELECT mesaj_id FROM discord_esler WHERE discord_id = ?", m.reference.message_id)
            if e:
                yanit = self.db.bir("SELECT * FROM mesajlar WHERE id = ? AND silindi = 0", e["mesaj_id"])
        mid = self.db.yaz(
            "INSERT INTO mesajlar (kullanici_id, kaynak, yazar, avatar, metin, zaman, yanit_id, surum) VALUES (?,?,?,?,?,?,?,?)",
            None, "discord", m.author.display_name, m.author.display_avatar.with_size(64).url, metin[:1000], int(time.time()),
            yanit["id"] if yanit else None, self._surum_al(),
        )
        self.db.yaz("INSERT OR REPLACE INTO discord_esler (discord_id, discord_kanal, mesaj_id, asil) VALUES (?,?,?,1)",
                    m.id, m.channel.id, mid, onemli=False)
        k, s = self._global_kanal(), self.db.bir("SELECT * FROM sunucular WHERE id = ?", self.ana_id)
        if k and s:
            self._bahsetmeleri_kaydet(k, s, mid, metin, None, yanit)
        self._mesaj_haber()

    @staticmethod
    def _discord_metni(m: discord.Message) -> str:
        metin = m.clean_content.strip()
        if m.attachments:
            metin = (metin + " " + " ".join(a.url for a in m.attachments)).strip()
        return metin

    @commands.Cog.listener()
    async def on_raw_message_edit(self, p: discord.RawMessageUpdateEvent):
        """Discord'da düzenlenen mesaj uygulamada da düzenlenir."""
        if "content" not in p.data:
            return  # yalnızca bağlantı önizlemesi eklendi
        e = self.db.bir("SELECT * FROM discord_esler WHERE discord_id = ? AND asil = 1", p.message_id)
        if not e:
            return
        ch = self.bot.get_channel(p.channel_id)
        if not isinstance(ch, discord.TextChannel):
            return
        try:
            m = await ch.fetch_message(p.message_id)
        except discord.HTTPException:
            return
        metin = self._discord_metni(m)[:1000]
        r = self.db.bir("SELECT * FROM mesajlar WHERE id = ?", e["mesaj_id"])
        k, s = self._global_kanal(), self.db.bir("SELECT * FROM sunucular WHERE id = ?", self.ana_id)
        if not r or r["silindi"] or not metin or r["metin"] == metin or not k or not s:
            return
        self.db.yaz("UPDATE mesajlar SET metin = ?, duzenlendi = ?, surum = ? WHERE id = ?", metin, int(time.time()), self._surum_al(), r["id"])
        self.db.yaz("DELETE FROM bahsetmeler WHERE kanal_id = ? AND mesaj_id = ?", k["id"], r["id"])
        yanit = self.db.bir("SELECT * FROM mesajlar WHERE id = ? AND silindi = 0", r["yanit_id"]) if r["yanit_id"] else None
        self._bahsetmeleri_kaydet(k, s, r["id"], metin, None, yanit)
        self._kanal_haber(k["id"])

    @commands.Cog.listener()
    async def on_raw_message_delete(self, p: discord.RawMessageDeleteEvent):
        await self._discordda_silindi([p.message_id])

    @commands.Cog.listener()
    async def on_raw_bulk_message_delete(self, p: discord.RawBulkMessageDeleteEvent):
        await self._discordda_silindi(list(p.message_ids))

    async def _discordda_silindi(self, idler: list[int]):
        """Discord'da silinen mesaj (ya da moderatörün sildiği köprü kopyası) uygulamadan da silinir."""
        k = self._global_kanal()
        if not k:
            return
        degisti = False
        for did in idler:
            e = self.db.bir("SELECT * FROM discord_esler WHERE discord_id = ?", did)
            if not e:
                continue
            self.db.yaz("DELETE FROM discord_esler WHERE discord_id = ?", did, onemli=False)
            r = self.db.bir("SELECT silindi FROM mesajlar WHERE id = ?", e["mesaj_id"])
            if r and not r["silindi"]:
                self._mesaj_sil(k, e["mesaj_id"])
                degisti = True
                await self._discord_sil(e["mesaj_id"])  # diğer sunuculardaki kopyalar
        if degisti:
            self._kanal_haber(k["id"])

    @commands.command(name="uygulama", aliases=["app", "apk", "mobil"], brief="DedokCord uygulamasını indir")
    async def uygulama(self, ctx: commands.Context):
        simdi = int(time.time())
        online = self.db.bir("SELECT COUNT(*) n FROM kullanicilar WHERE son_gorulme > ? AND varlik != 'gorunmez'", simdi - ONLINE_SANIYE)["n"]
        uye = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
        e = discord.Embed(
            title="📱💻 DedokCord (Telefon + PC + iPhone)",
            description=(
                "Kendi **sunucunu** kur, arkadaşlarını davet et, **metin ve sesli kanallarda** takıl; "
                "**kamera** ve **ekran paylaşımı** da var. Hava, deprem, haber, Roblox ve Valorant da cebinde!\n\n"
                f"**[⬇️ İndirme sayfası]({APK_LINK})** — telefon için APK, Windows için .exe\n"
                f"💬 Uygulama sohbeti Discord'da: {' '.join(c.mention for c in self._sohbet_kanallari() if c.guild == ctx.guild) or '`#uygulama-sohbet`'}"
            ),
            color=0x8E54FF,
        )
        e.add_field(name="🟢 Online", value=str(online))
        e.add_field(name="👥 Üye", value=str(uye))
        domain = os.getenv("RAILWAY_PUBLIC_DOMAIN")
        if domain:
            e.add_field(
                name="🍎 iPhone / iPad",
                value=f"Safari'de **https://{domain}** aç → **Paylaş** → **Ana Ekrana Ekle**. Uygulama gibi çalışır!",
                inline=False,
            )
        v = discord.ui.View()
        v.add_item(discord.ui.Button(label="Android (APK indir)", emoji="📱", url=APK_DOSYA))
        v.add_item(discord.ui.Button(label="Bilgisayar (Windows)", emoji="💻", url="https://github.com/demwrzz/dedokistan/releases/download/latest/Dedokistan-Kurulum.exe"))
        if domain:
            v.add_item(discord.ui.Button(label="iPhone (Web)", emoji="🍎", url=f"https://{domain}"))
        await ctx.send(embed=e, view=v)

    @commands.command(name="yenilikler", aliases=["guncellemeler", "changelog", "updatelog", "neyeni"], brief="Bota ve uygulamaya gelen son yenilikler")
    async def yenilikler(self, ctx: commands.Context):
        try:
            d = await self.bot.get(f"{GITHUB_SURUM}/degisiklikler.json", cache=600)
        except APIError:
            d = None
        liste = (d or {}).get("degisiklikler") if isinstance(d, dict) else None
        if not liste:
            return await ctx.send("📝 Yenilik listesi şu an alınamadı, biraz sonra tekrar dene.")
        e = discord.Embed(title="📝 Dedokistan — Yenilikler", color=0x8E54FF, url=APK_LINK)
        for g in liste[:8]:
            maddeler = "\n".join(f"• {m}" for m in g.get("maddeler", [])[:5])
            e.add_field(
                name=f"{g.get('baslik', '')[:240]}",
                value=(f"-# {g.get('tarih', '')}\n" + maddeler)[:1024] or "—",
                inline=False,
            )
        e.set_footer(text=f"Uygulama sürümü {d.get('surum', '?')} • Telefon/PC: .uygulama")
        await ctx.send(embed=e)

    # ------------------------------ veriler ----------------------------- #
    async def hava(self, request):
        self._giris_sart(request)
        sehir = request.query.get("sehir", "İstanbul").strip() or "İstanbul"
        g = await self.bot.get(
            "https://geocoding-api.open-meteo.com/v1/search",
            params={"name": sehir, "count": 1, "language": "tr", "format": "json"}, cache=86400,
        )
        if not g.get("results"):
            return hata(f"'{sehir}' bulunamadı.", 404)
        k = g["results"][0]
        d = await self.bot.get(
            "https://api.open-meteo.com/v1/forecast",
            params={
                "latitude": k["latitude"], "longitude": k["longitude"],
                "current": "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,is_day",
                "daily": "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max",
                "timezone": "auto", "forecast_days": 5,
            },
            cache=600,
        )
        c, dl = d["current"], d["daily"]
        gunler = []
        for i, t in enumerate(dl["time"]):
            ad, ikon = WMO.get(dl["weather_code"][i], ("?", "❔"))
            gunler.append({"tarih": t, "durum": ad, "ikon": ikon, "ikon_url": hava_ikon(dl["weather_code"][i]), "min": dl["temperature_2m_min"][i],
                           "max": dl["temperature_2m_max"][i], "yagis": dl["precipitation_probability_max"][i] or 0})
        ad, ikon = WMO.get(c["weather_code"], ("?", "❔"))
        return web.json_response({
            "yer": ", ".join(x for x in (k.get("name"), k.get("admin1"), k.get("country")) if x),
            "sicaklik": c["temperature_2m"], "hissedilen": c["apparent_temperature"], "nem": c["relative_humidity_2m"],
            "ruzgar": c["wind_speed_10m"], "durum": ad, "ikon": ikon, "gunler": gunler,
            "ikon_url": hava_ikon(c["weather_code"], bool(c.get("is_day", 1))),
        })

    async def deprem(self, request):
        self._giris_sart(request)
        liste = []
        try:
            now = datetime.now(timezone.utc)
            d = await self.bot.get(
                "https://deprem.afad.gov.tr/apiv2/event/filter",
                params={"start": (now - timedelta(days=2)).strftime("%Y-%m-%dT%H:%M:%S"), "end": now.strftime("%Y-%m-%dT%H:%M:%S"),
                        "orderby": "timedesc", "limit": 30, "format": "json"},
                cache=60,
            )
            for q in d[:30]:
                t = datetime.fromisoformat(q["date"].replace("Z", "")).replace(tzinfo=timezone.utc)
                liste.append({"buyukluk": float(q["magnitude"]), "yer": q["location"], "derinlik": float(q["depth"]),
                              "zaman": int(t.timestamp()), "enlem": float(q["latitude"]), "boylam": float(q["longitude"])})
            kaynak = "AFAD"
        except (APIError, KeyError, TypeError, ValueError):
            d = await self.bot.get("https://api.orhanaydogdu.com.tr/deprem/kandilli/live", cache=60)
            for q in (d.get("result") or [])[:30]:
                try:
                    t = datetime.strptime(q["date_time"], "%Y-%m-%d %H:%M:%S").replace(tzinfo=TZ)
                    zaman = int(t.timestamp())
                except (KeyError, ValueError):
                    zaman = int(time.time())
                koor = ((q.get("geojson") or {}).get("coordinates") or [0, 0])
                liste.append({"buyukluk": float(q["mag"]), "yer": q["title"], "derinlik": float(q.get("depth") or 0),
                              "zaman": zaman, "enlem": koor[1], "boylam": koor[0]})
            kaynak = "Kandilli"
        return web.json_response({"kaynak": kaynak, "depremler": liste})

    async def haber(self, request):
        self._giris_sart(request)
        konu = request.query.get("q", "").strip()
        params = {"hl": "tr", "gl": "TR", "ceid": "TR:tr"}
        if konu:
            params["q"] = konu
        raw = await self.bot.get("https://news.google.com/rss" + ("/search" if konu else ""), params=params, text=True, cache=300,
                                 headers={"User-Agent": BROWSER_UA})
        try:
            root = ET.fromstring(raw)
        except ET.ParseError:
            raise APIError("Haberler okunamadı.") from None
        out = []
        for it in root.findall(".//item")[:25]:
            baslik, kaynak = it.findtext("title") or "", it.findtext("source") or ""
            kaynak_url = (it.find("source").get("url") if it.find("source") is not None else "") or ""
            alan = re.sub(r"^https?://", "", kaynak_url).split("/")[0]
            if kaynak and baslik.endswith(f" - {kaynak}"):
                baslik = baslik[: -len(kaynak) - 3]
            out.append({"baslik": baslik, "link": it.findtext("link") or "", "kaynak": kaynak, "tarih": it.findtext("pubDate") or "",
                        "logo": f"https://www.google.com/s2/favicons?domain={alan}&sz=64" if alan else None})
        return web.json_response({"haberler": out})

    async def roblox_kullanici(self, request):
        self._giris_sart(request)
        q = request.query.get("q", "").strip().lstrip("@")
        if len(q) < 3:
            return hata("En az 3 harf yaz.")
        cog = self._cog("Roblox")
        tam, benzer = await asyncio.gather(cog.kullanici_veri(q), cog.kullanici_ara(q))
        if tam:
            benzer = [x for x in benzer if x["id"] != tam["id"]]
        return web.json_response({"kullanici": tam, "sonuclar": benzer})

    async def roblox_top(self, request):
        self._giris_sart(request)
        games, icons, banners = await self._cog("Roblox").top_veri()
        return web.json_response({"oyunlar": [
            {"id": g["id"], "ad": g.get("name"), "aktif": g.get("playing") or 0, "ziyaret": g.get("visits") or 0,
             "favori": g.get("favoritedCount") or 0, "yapimci": (g.get("creator") or {}).get("name"),
             "ikon": icons.get(g["id"]), "kapak": banners.get(g["id"]) or icons.get(g["id"]),
             "link": f"https://www.roblox.com/games/{g.get('rootPlaceId')}"}
            for g in games
        ]})

    async def roblox_limitedlar(self, request):
        """?q=arama &sirala=deger|rap|ad|talep &filtre=projected|hyped|nadir|degerli &sayfa=0"""
        self._giris_sart(request)
        cog = self._cog("Roblox")
        try:
            liste = await cog.limitedlar()
        except Exception:
            return hata("Limited listesi şu an alınamadı, biraz sonra tekrar dene.", 503)
        q = request.query.get("q", "").strip().lower()
        if q:
            liste = [x for x in liste if q in x["ad"].lower() or (x["kisa"] and q == x["kisa"].lower()) or q == str(x["id"])]
        filtre = request.query.get("filtre", "")
        if filtre in ("projected", "hyped", "nadir", "degerli"):
            liste = [x for x in liste if x[filtre]]
        sirala = request.query.get("sirala", "deger")
        talep_sira = {v: k for k, v in cog.TALEP.items()}
        anahtar = {
            "deger": lambda x: -x["deger"], "rap": lambda x: -x["rap"], "ad": lambda x: x["ad"].lower(),
            "ucuz": lambda x: x["deger"] or 10**12, "talep": lambda x: (-talep_sira.get(x["talep"], -1), -x["deger"]),
        }.get(sirala, lambda x: -x["deger"])
        liste = sorted(liste, key=anahtar)
        try:
            sayfa = max(0, int(request.query.get("sayfa", "0")))
        except ValueError:
            sayfa = 0
        boy = 40
        parca = liste[sayfa * boy:(sayfa + 1) * boy]
        resimler = await cog.esya_resimleri([x["id"] for x in parca])
        return web.json_response({
            "toplam": len(liste), "sayfa": sayfa, "devam": (sayfa + 1) * boy < len(liste),
            "limitedlar": [{**x, "resim": resimler.get(x["id"])} for x in parca],
        })

    async def roblox_limited(self, request):
        self._giris_sart(request)
        try:
            aid = int(request.match_info["id"])
        except ValueError:
            return hata("Geçersiz eşya.")
        try:
            return web.json_response(await self._cog("Roblox").limited_detay(aid))
        except APIError as e:
            return hata(str(e), 404)

    async def roblox_avatar(self, request):
        self._giris_sart(request)
        q = request.query.get("q", "").strip().lstrip("@")
        if len(q) < 3:
            return hata("Roblox kullanıcı adını yaz (en az 3 harf).")
        try:
            a = await self._cog("Roblox").avatar_veri(q)
        except APIError as e:
            return hata(str(e), 502)
        if not a:
            return hata("Bu isimde Roblox kullanıcısı bulunamadı.", 404)
        return web.json_response(a)

    async def roblox_ayar(self, request):
        self._giris_sart(request)
        return web.json_response({"yer": self.deneme_yeri()})

    async def valorant(self, request):
        self._giris_sart(request)
        q = request.query.get("q", "").strip()
        if not q:
            return hata("Skin adı yaz.")
        cog = self._cog("Valorant")
        sonuc = (await cog.ara(q))[:15]
        out = []
        for s in sonuc:
            f = await cog.fiyat(s)
            out.append({
                "ad": s["tr"], "ad_en": s["en"], "silah": s["silah"], "resim": s["ikon"], "vp": f["vp"],
                "yaklasik": f["yaklasik"], "not": f["not"], "seviye": f["tier"], "seviye_ikon": f["tier_ikon"],
                "renk": f"#{f['renk']:06x}", "varyantlar": [c["resim"] for c in s["chromas"] if c.get("resim")],
                "video": s.get("video"), "videolar": s.get("videolar") or [], "yeni": bool(s.get("yeni")),
            })
        return web.json_response({"skinler": out})


async def setup(bot):
    await bot.add_cog(Mobil(bot))
