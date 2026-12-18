"""DedokCord: sunucular, metin/ses kanalları, roller, mesaj özellikleri ve sesli sohbet sinyalleşmesi.

`cogs/mobil.py` içindeki Mobil cog'u bu sınıftan türer; veritabanı ve oturum yardımcılarını oradan kullanır.

Mesajlar: yanıt, düzenleme, silme, emoji tepkileri, sabitleme, @bahsetme ve "yazıyor…" desteklenir. Her değişiklik
artan bir "sürüm" numarası alır; uygulamalar `?surum=X&bekle=25` ile uzun yoklama yapıp yalnızca değişenleri alır.
Okundu bilgisi sunucuda tutulur (cihazlar arasında aynı kalır).

Sesli sohbet tarayıcılar/telefonlar arasında doğrudan (WebRTC, eşler arası örgü) akar. Sunucu yalnızca
kimin hangi kanalda olduğunu tutar ve bağlantı kurulum mesajlarını (SDP/ICE) ilgili kişiye iletir; ses ve
görüntü normalde sunucudan geçmez. İki kişi arasında doğrudan bağlantı kurulamazsa (mobil operatör NAT'ı vb.)
ses aynı WebSocket üzerinden sunucu aktarır ("aktarım"); bu yüzden TURN şart değil. İsteğe bağlı TURN
sunucusu ortam değişkenleriyle verilebilir (görüntü de doğrudan gidemiyorsa işe yarar).
"""
from __future__ import annotations

import asyncio
import json
import logging
import os
import re
import secrets
import sqlite3
import time
import unicodedata

from aiohttp import WSMsgType, web

log = logging.getLogger("dedokistan.cord")

CORD_SEMA = """
CREATE TABLE IF NOT EXISTS sunucular (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    ad TEXT NOT NULL,
    ikon TEXT NOT NULL,
    renk TEXT NOT NULL,
    sahip INTEGER NOT NULL,
    davet TEXT UNIQUE NOT NULL,
    olusturma INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS uyeler (
    sunucu_id INTEGER NOT NULL,
    kullanici_id INTEGER NOT NULL,
    zaman INTEGER NOT NULL,
    PRIMARY KEY (sunucu_id, kullanici_id)
);
CREATE INDEX IF NOT EXISTS uye_kullanici ON uyeler (kullanici_id);
CREATE TABLE IF NOT EXISTS kanallar (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sunucu_id INTEGER NOT NULL,
    ad TEXT NOT NULL,
    tur TEXT NOT NULL,
    sira INTEGER NOT NULL DEFAULT 0,
    ozel TEXT NOT NULL DEFAULT ''
);
CREATE INDEX IF NOT EXISTS kanal_sunucu ON kanallar (sunucu_id, sira);
CREATE TABLE IF NOT EXISTS kanal_mesaj (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    kanal_id INTEGER NOT NULL,
    kullanici_id INTEGER NOT NULL,
    metin TEXT NOT NULL,
    zaman INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS km_kanal ON kanal_mesaj (kanal_id, id);
CREATE TABLE IF NOT EXISTS tepkiler (
    kanal_id INTEGER NOT NULL,
    mesaj_id INTEGER NOT NULL,
    kullanici_id INTEGER NOT NULL,
    emoji TEXT NOT NULL,
    zaman INTEGER NOT NULL,
    PRIMARY KEY (kanal_id, mesaj_id, emoji, kullanici_id)
);
CREATE TABLE IF NOT EXISTS bahsetmeler (
    kullanici_id INTEGER NOT NULL,
    kanal_id INTEGER NOT NULL,
    mesaj_id INTEGER NOT NULL,
    PRIMARY KEY (kullanici_id, kanal_id, mesaj_id)
);
CREATE INDEX IF NOT EXISTS bahsetme_mesaj ON bahsetmeler (kanal_id, mesaj_id);
CREATE TABLE IF NOT EXISTS okunan (
    kullanici_id INTEGER NOT NULL,
    kanal_id INTEGER NOT NULL,
    son_id INTEGER NOT NULL,
    PRIMARY KEY (kullanici_id, kanal_id)
);
CREATE TABLE IF NOT EXISTS roller (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    sunucu_id INTEGER NOT NULL,
    ad TEXT NOT NULL,
    renk TEXT NOT NULL DEFAULT '',
    sira INTEGER NOT NULL DEFAULT 1,
    yetki INTEGER NOT NULL DEFAULT 0,
    ayri INTEGER NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS rol_sunucu ON roller (sunucu_id, sira);
CREATE TABLE IF NOT EXISTS uye_rolleri (
    sunucu_id INTEGER NOT NULL,
    kullanici_id INTEGER NOT NULL,
    rol_id INTEGER NOT NULL,
    PRIMARY KEY (sunucu_id, kullanici_id, rol_id)
);
CREATE TABLE IF NOT EXISTS bildirim_ayar (
    kullanici_id INTEGER NOT NULL,
    sunucu_id INTEGER NOT NULL,
    seviye TEXT NOT NULL,
    PRIMARY KEY (kullanici_id, sunucu_id)
);
CREATE TABLE IF NOT EXISTS discord_esler (
    discord_id INTEGER PRIMARY KEY,
    discord_kanal INTEGER NOT NULL,
    mesaj_id INTEGER NOT NULL,
    asil INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS de_mesaj ON discord_esler (mesaj_id);
"""

ANA_DAVET = "dedokistan"          # herkesin otomatik üyesi olduğu ana sunucu
SES_SINIR = 10                    # bir sesli kanalda en fazla kişi (eşler arası örgü)
AKTARIM_PAKET = 2048               # sunucu üzerinden aktarılan bir ses paketinin en büyük boyutu (bayt)
SUNUCU_SAHIP_SINIR = 10
SUNUCU_UYE_SINIR = 50
KANAL_SINIR = 30
ROL_SINIR = 25
SABIT_SINIR = 50
TEPKI_SINIR = 20                   # bir mesajdaki farklı emoji sayısı
MESAJ_SINIR = 2000
GLOBAL_SINIR = 1000                # Discord'a da gittiği için daha kısa
YAZIYOR_SN = 8
SAYFA = 50
RENKLER = ("#6C5CE7", "#00B894", "#E17055", "#0984E3", "#E84393", "#FDCB6E", "#00CEC9", "#D63031")
TUR_ADI = {"metin": "metin", "ses": "ses"}
VARLIKLAR = ("cevrimici", "bosta", "rahatsiz", "gorunmez")
BILDIRIM_SEVIYE = ("tum", "bahsetme", "hic")

# yetkiler (bit maskesi)
Y_YONETICI = 1     # her şey
Y_SUNUCU = 2       # sunucu adı/simgesi, davet bağlantısını yenileme
Y_KANAL = 4        # kanal aç, sil, adlandır, konu, sırala
Y_ROL = 8          # rolleri yönet ve üyelere ver (kendi rolünün altındakileri)
Y_AT = 16          # üye at
Y_MESAJ = 32       # başkasının mesajını sil, mesaj sabitle
Y_HERKES = 64      # @herkes ile herkese bildirim
TUM_YETKI = 127
SAHIP_SIRA = 1_000_000

BAHSET_RE = re.compile(r"(?<![\w@])@([A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{2,20})")
HERKES = ("herkes", "everyone")
RENK_RE = re.compile(r"#[0-9A-Fa-f]{6}")


def _sutun_ekle(c: sqlite3.Connection, tablo: str, sutun: str, tanim: str) -> None:
    if sutun not in {r[1] for r in c.execute(f"PRAGMA table_info({tablo})")}:
        c.execute(f"ALTER TABLE {tablo} ADD COLUMN {sutun} {tanim}")


def cord_gocu(c: sqlite3.Connection) -> None:
    """Eski veritabanlarına sonradan eklenen sütunlar."""
    for tablo in ("mesajlar", "kanal_mesaj"):
        _sutun_ekle(c, tablo, "yanit_id", "INTEGER")
        _sutun_ekle(c, tablo, "duzenlendi", "INTEGER NOT NULL DEFAULT 0")
        _sutun_ekle(c, tablo, "silindi", "INTEGER NOT NULL DEFAULT 0")
        _sutun_ekle(c, tablo, "surum", "INTEGER NOT NULL DEFAULT 0")
        _sutun_ekle(c, tablo, "sabit", "INTEGER NOT NULL DEFAULT 0")
    _sutun_ekle(c, "kanallar", "konu", "TEXT NOT NULL DEFAULT ''")
    _sutun_ekle(c, "kullanicilar", "varlik", "TEXT NOT NULL DEFAULT 'cevrimici'")
    c.commit()
    c.executescript(
        "CREATE INDEX IF NOT EXISTS mesaj_surum ON mesajlar (surum);"
        "CREATE INDEX IF NOT EXISTS km_surum ON kanal_mesaj (kanal_id, surum);"
    )


def ana_sunucu_kur(c: sqlite3.Connection) -> None:
    """Ana "Dedokistan" sunucusu ve kanalları yoksa oluşturur (eski yedek geri yüklendiğinde de çalışır)."""
    c.executescript(CORD_SEMA)
    cord_gocu(c)
    if c.execute("SELECT 1 FROM sunucular WHERE davet = ?", (ANA_DAVET,)).fetchone():
        return
    cur = c.execute(
        "INSERT INTO sunucular (ad, ikon, renk, sahip, davet, olusturma) VALUES (?,?,?,?,?,?)",
        ("Dedokistan", "🏰", "#8E54FF", 0, ANA_DAVET, int(time.time())),
    )
    sid = cur.lastrowid
    for sira, (ad, tur, ozel) in enumerate((
        ("genel", "metin", "global"), ("oyun", "metin", ""), ("medya", "metin", ""),
        ("Sohbet Odası", "ses", ""), ("Oyun", "ses", ""), ("Müzik", "ses", ""),
    )):
        c.execute("INSERT INTO kanallar (sunucu_id, ad, tur, sira, ozel) VALUES (?,?,?,?,?)", (sid, ad, tur, sira, ozel))
    c.commit()


def kanal_adi_duzelt(ad: str, tur: str) -> str:
    ad = re.sub(r"\s+", " ", str(ad or "")).strip()[:32]
    if tur == "metin":
        ad = re.sub(r"[^\w\-çğıöşüÇĞİÖŞÜ]+", "-", ad.lower()).strip("-")[:32]
    return ad


def metin_duzelt(metin, sinir: int) -> str:
    metin = str(metin or "").replace("\r\n", "\n").replace("\r", "\n")
    metin = re.sub(r"[ \t]+\n", "\n", metin)
    metin = re.sub(r"\n{4,}", "\n\n\n", metin)
    return metin.strip()[:sinir]


def emoji_duzelt(e) -> str:
    """Yalnızca emoji kabul edilir (harf/rakam tepkisi olmaz). Bileşik emojiler (👍🏽, 👨‍👩‍👧, 🇹🇷, 1️⃣) olur."""
    e = str(e or "").strip()
    if not e or len(e) > 16:
        return ""
    tus = "\u20e3" in e  # 1️⃣ #️⃣ gibi tuş emojileri
    sembol = False
    for ch in e:
        kat = unicodedata.category(ch)
        if kat == "So":
            sembol = True
        elif kat in ("Sk", "Cf", "Mn", "Me"):
            continue
        elif tus and ch in "0123456789#*":
            sembol = True
        else:
            return ""
    return e if sembol else ""


def sayi(x, varsayilan: int = 0) -> int:
    try:
        return int(x)
    except (TypeError, ValueError):
        return varsayilan


class SesKatilimci:
    __slots__ = ("ws", "uid", "ad", "avatar", "kanal", "durum", "sayac", "pencere", "aktar_iste", "gonderiyor")

    def __init__(self, ws, u, kanal: int):
        self.ws = ws
        self.uid = u["id"]
        self.ad = u["ad"]
        self.avatar = u["avatar"]
        self.kanal = kanal
        self.durum = {"sessiz": False, "sagir": False, "kamera": False, "ekran": False}
        self.sayac = 0
        self.pencere = time.monotonic()
        self.aktar_iste: set[int] = set()  # sesini sunucu üzerinden almak istediği kişiler
        self.gonderiyor = False             # sesini sunucuya göndermesi gerekiyor mu

    def json(self) -> dict:
        return {"id": self.uid, "ad": self.ad, "avatar": self.avatar, **self.durum}


def _hata(mesaj: str, durum: int = 400) -> web.Response:
    return web.json_response({"hata": mesaj}, status=durum)


def _dur(mesaj: str, sinif=web.HTTPBadRequest):
    """İşleyicinin ortasında JSON hata ile çıkmak için."""
    return sinif(text=json.dumps({"hata": mesaj}, ensure_ascii=False), content_type="application/json")


class CordMixin:
    """Mobil cog'una eklenen DedokCord uçları. self.db, self._giris_sart, self._govde, hata() kullanır."""

    def cord_baslat(self):
        self.kanal_olay: dict[int, asyncio.Event] = {}
        self.ses_odalari: dict[int, dict[int, SesKatilimci]] = {}
        self.ses_biletleri: dict[str, tuple[int, int, float]] = {}
        self.son_kanal_mesaj: dict[int, float] = {}
        self.yazanlar: dict[int, dict[int, tuple[str, float]]] = {}
        self.bildirim_olay = asyncio.Event()

    def cord_yollari(self, r: web.UrlDispatcher):
        r.add_get("/api/sunucular", self.sunucular)
        r.add_post("/api/sunucular", self.sunucu_olustur)
        r.add_post("/api/sunucular/katil", self.sunucu_katil)
        r.add_get("/api/davet/{kod}", self.davet_bilgi)
        r.add_post("/api/sunucu/{id}", self.sunucu_islem)
        r.add_get("/api/sunucu/{id}/uyeler", self.sunucu_uyeler)
        r.add_post("/api/sunucu/{id}/kanallar", self.kanal_olustur)
        r.add_post("/api/sunucu/{id}/roller", self.rol_islem)
        r.add_post("/api/sunucu/{id}/uye", self.uye_islem)
        r.add_post("/api/kanal/{id}", self.kanal_islem)
        r.add_get("/api/kanal/{id}/mesajlar", self.kanal_mesajlar)
        r.add_post("/api/kanal/{id}/mesajlar", self.kanal_mesaj_gonder)
        r.add_post("/api/kanal/{id}/mesaj/{mid}", self.mesaj_islem)
        r.add_post("/api/kanal/{id}/yaziyor", self.yaziyor)
        r.add_post("/api/kanal/{id}/okundu", self.okundu)
        r.add_get("/api/bildirimler", self.bildirimler)
        r.add_post("/api/ses/bilet", self.ses_bilet)
        r.add_get("/api/ses/ws", self.ses_ws)
        r.add_get("/davet/{kod}", self.davet_yonlendir)

    # ------------------------------ yardımcı ---------------------------- #
    @property
    def ana_id(self) -> int:
        r = self.db.bir("SELECT id FROM sunucular WHERE davet = ?", ANA_DAVET)
        return r["id"] if r else -1

    def _global_kanal(self) -> sqlite3.Row | None:
        return self.db.bir("SELECT * FROM kanallar WHERE ozel = 'global' ORDER BY id LIMIT 1")

    def _global_kid(self) -> int:
        k = self._global_kanal()
        return k["id"] if k else -1

    def _uye_mi(self, sid: int, uid: int) -> bool:
        if sid == self.ana_id:
            return True
        return bool(self.db.bir("SELECT 1 FROM uyeler WHERE sunucu_id = ? AND kullanici_id = ?", sid, uid))

    def _sunucu(self, request, u) -> sqlite3.Row:
        try:
            sid = int(request.match_info["id"])
        except (KeyError, ValueError):
            raise web.HTTPNotFound()
        s = self.db.bir("SELECT * FROM sunucular WHERE id = ?", sid)
        if not s or not self._uye_mi(sid, u["id"]):
            raise _dur("Sunucu bulunamadı.", web.HTTPNotFound)
        return s

    def _kanal(self, request, u) -> tuple[sqlite3.Row, sqlite3.Row]:
        try:
            kid = int(request.match_info["id"])
        except (KeyError, ValueError):
            raise web.HTTPNotFound()
        k = self.db.bir("SELECT * FROM kanallar WHERE id = ?", kid)
        if not k:
            raise _dur("Kanal bulunamadı.", web.HTTPNotFound)
        s = self.db.bir("SELECT * FROM sunucular WHERE id = ?", k["sunucu_id"])
        if not s or not self._uye_mi(s["id"], u["id"]):
            raise _dur("Kanal bulunamadı.", web.HTTPNotFound)
        return k, s

    @staticmethod
    def _yetkisiz(mesaj: str = "Bunun için yetkin yok."):
        return _hata(mesaj, 403)

    def _yetki(self, s, uid: int) -> tuple[int, int]:
        """(yetki bitleri, en yüksek rol sırası). Sahip her şeyi yapar."""
        if uid and s["sahip"] == uid:
            return TUM_YETKI, SAHIP_SIRA
        if s["davet"] == ANA_DAVET:
            return 0, 0
        bit, ust = 0, 0
        for r in self.db.q(
            "SELECT r.yetki, r.sira FROM uye_rolleri ur JOIN roller r ON r.id = ur.rol_id "
            "WHERE ur.sunucu_id = ? AND ur.kullanici_id = ?", s["id"], uid,
        ):
            bit |= r["yetki"]
            ust = max(ust, r["sira"])
        if bit & Y_YONETICI:
            bit = TUM_YETKI
        return bit, ust

    def _yeni_davet(self) -> str:
        while True:
            kod = "".join(secrets.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(7))
            if not self.db.bir("SELECT 1 FROM sunucular WHERE davet = ?", kod):
                return kod

    def _surum_al(self) -> int:
        """Her mesaj değişikliğinde artan, hiç geri gitmeyen sayaç (uzun yoklamada "şundan sonrakileri ver")."""
        self.db.c.execute(
            "INSERT INTO ayarlar (anahtar, deger) VALUES ('surum', '1') "
            "ON CONFLICT(anahtar) DO UPDATE SET deger = CAST(deger AS INTEGER) + 1"
        )
        return int(self.db.bir("SELECT deger FROM ayarlar WHERE anahtar = 'surum'")["deger"])

    def _surum_simdi(self) -> int:
        r = self.db.bir("SELECT deger FROM ayarlar WHERE anahtar = 'surum'")
        return int(r["deger"]) if r else 0

    def _kanal_son(self, k) -> int:
        """Kanalın silinmemiş en son mesajı."""
        if k["ozel"] == "global":
            r = self.db.bir("SELECT id FROM mesajlar WHERE silindi = 0 ORDER BY id DESC LIMIT 1")
        else:
            r = self.db.bir("SELECT id FROM kanal_mesaj WHERE kanal_id = ? AND silindi = 0 ORDER BY id DESC LIMIT 1", k["id"])
        return r["id"] if r else 0

    def _okuma(self, uid: int) -> tuple[dict[int, int], dict[int, int]]:
        """(kanal → okunan son mesaj, kanal → okunmamış bahsetme sayısı)"""
        okunan = {r["kanal_id"]: r["son_id"] for r in self.db.q("SELECT kanal_id, son_id FROM okunan WHERE kullanici_id = ?", uid)}
        bahs = {r["kanal_id"]: r["n"] for r in self.db.q(
            "SELECT b.kanal_id, COUNT(*) n FROM bahsetmeler b LEFT JOIN okunan o "
            "ON o.kullanici_id = b.kullanici_id AND o.kanal_id = b.kanal_id "
            "WHERE b.kullanici_id = ? AND b.mesaj_id > COALESCE(o.son_id, 0) GROUP BY b.kanal_id", uid)}
        return okunan, bahs

    def _bahsetme_toplam(self, uid: int) -> int:
        return self.db.bir(
            "SELECT COUNT(*) n FROM bahsetmeler b LEFT JOIN okunan o ON o.kullanici_id = b.kullanici_id AND o.kanal_id = b.kanal_id "
            "WHERE b.kullanici_id = ? AND b.mesaj_id > COALESCE(o.son_id, 0)", uid)["n"]

    def _okundu_yaz(self, uid: int, kid: int, son: int):
        self.db.yaz(
            "INSERT INTO okunan (kullanici_id, kanal_id, son_id) VALUES (?,?,?) "
            "ON CONFLICT(kullanici_id, kanal_id) DO UPDATE SET son_id = MAX(son_id, excluded.son_id)",
            uid, kid, son, onemli=False,
        )

    def _okunan_sunucu(self, uid: int, sid: int, bahsetme_kalsin: bool = False):
        """Sunucunun bütün metin kanallarını şu ana kadar okunmuş say."""
        for k in self.db.q("SELECT * FROM kanallar WHERE sunucu_id = ? AND tur = 'metin'", sid):
            son = self._kanal_son(k)
            if bahsetme_kalsin:  # okunmamış bahsetmeler okunmamış kalsın
                ilk = self.db.bir("SELECT MIN(mesaj_id) m FROM bahsetmeler WHERE kullanici_id = ? AND kanal_id = ?", uid, k["id"])["m"]
                if ilk:
                    son = min(son, ilk - 1)
            self._okundu_yaz(uid, k["id"], son)

    def _okunan_kur(self, uid: int):
        """Okundu bilgisi sunucuya taşınmadan önceki hesaplar: ilk açılışta eski mesajlar okunmamış görünmesin."""
        if self.db.bir("SELECT 1 FROM okunan WHERE kullanici_id = ? AND kanal_id = 0", uid):
            return
        for s in self.db.q(
            "SELECT id FROM sunucular WHERE davet = ? UNION SELECT sunucu_id FROM uyeler WHERE kullanici_id = ?", ANA_DAVET, uid,
        ):
            self._okunan_sunucu(uid, s["id"], bahsetme_kalsin=True)
        self.db.yaz("INSERT OR IGNORE INTO okunan (kullanici_id, kanal_id, son_id) VALUES (?, 0, 0)", uid, onemli=False)

    def _bildirim_seviye(self, uid: int, s) -> str:
        r = self.db.bir("SELECT seviye FROM bildirim_ayar WHERE kullanici_id = ? AND sunucu_id = ?", uid, s["id"])
        if r and r["seviye"] in BILDIRIM_SEVIYE:
            return r["seviye"]
        return "bahsetme" if s["davet"] == ANA_DAVET else "tum"

    def _kanal_json(self, k, okuma=None) -> dict:
        d = {"id": k["id"], "ad": k["ad"], "tur": k["tur"], "global": k["ozel"] == "global", "konu": k["konu"]}
        if k["tur"] == "ses":
            d["ses"] = [p.json() for p in self.ses_odalari.get(k["id"], {}).values()]
        else:
            d["son"] = self._kanal_son(k)
            if okuma:
                d["okunan"] = okuma[0].get(k["id"], 0)
                d["bahsetme"] = okuma[1].get(k["id"], 0)
        return d

    @staticmethod
    def _rol_json(r) -> dict:
        return {"id": r["id"], "ad": r["ad"], "renk": r["renk"], "sira": r["sira"], "yetki": r["yetki"], "ayri": bool(r["ayri"])}

    def _sunucu_json(self, s, uid: int, okuma=None) -> dict:
        ana = s["davet"] == ANA_DAVET
        if okuma is None:
            okuma = self._okuma(uid)
        if ana:
            uye = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
        else:
            uye = self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE sunucu_id = ?", s["id"])["n"]
        kanallar = [self._kanal_json(k, okuma) for k in self.db.q("SELECT * FROM kanallar WHERE sunucu_id = ? ORDER BY sira, id", s["id"])]
        yetki, ust = self._yetki(s, uid)
        return {
            "id": s["id"], "ad": s["ad"], "ikon": s["ikon"], "renk": s["renk"], "davet": s["davet"],
            "sahip": s["sahip"] == uid, "ana": ana, "uye_sayisi": uye, "kanallar": kanallar,
            "yetki": yetki, "ust_sira": ust,
            "roller": [self._rol_json(r) for r in self.db.q("SELECT * FROM roller WHERE sunucu_id = ? ORDER BY sira DESC", s["id"])],
            "okunmamis": any(k.get("son", 0) > k.get("okunan", k.get("son", 0)) for k in kanallar),
            "bahsetme": sum(k.get("bahsetme", 0) for k in kanallar),
            "bildirim": self._bildirim_seviye(uid, s),
        }

    def _kanal_haber(self, kid: int):
        olay = self.kanal_olay.pop(kid, None)
        if olay:
            olay.set()

    def _bildirim_haber(self):
        self.bildirim_olay.set()
        self.bildirim_olay = asyncio.Event()

    def _sunucudan_cikar(self, sid: int, uid: int):
        self.db.yaz("DELETE FROM uyeler WHERE sunucu_id = ? AND kullanici_id = ?", sid, uid)
        self.db.yaz("DELETE FROM uye_rolleri WHERE sunucu_id = ? AND kullanici_id = ?", sid, uid)
        self.db.yaz("DELETE FROM bildirim_ayar WHERE sunucu_id = ? AND kullanici_id = ?", sid, uid)
        self.db.yaz(
            "DELETE FROM bahsetmeler WHERE kullanici_id = ? AND kanal_id IN (SELECT id FROM kanallar WHERE sunucu_id = ?)", uid, sid,
        )

    def _kanal_temizle(self, kid: int):
        for tablo in ("kanal_mesaj", "tepkiler", "bahsetmeler", "okunan"):
            self.db.yaz(f"DELETE FROM {tablo} WHERE kanal_id = ?", kid)
        self.yazanlar.pop(kid, None)

    # ------------------------------ sunucular --------------------------- #
    async def sunucular(self, request):
        u = self._giris_sart(request)
        self._okunan_kur(u["id"])
        rows = self.db.q(
            "SELECT s.* FROM sunucular s WHERE s.davet = ? UNION "
            "SELECT s.* FROM sunucular s JOIN uyeler m ON m.sunucu_id = s.id WHERE m.kullanici_id = ?",
            ANA_DAVET, u["id"],
        )
        # ana sunucu en başta, diğerleri katılma sırasına göre
        sira = {r["sunucu_id"]: r["zaman"] for r in self.db.q("SELECT * FROM uyeler WHERE kullanici_id = ?", u["id"])}
        rows = sorted(rows, key=lambda s: (s["davet"] != ANA_DAVET, sira.get(s["id"], 0), s["id"]))
        okuma = self._okuma(u["id"])
        return web.json_response({
            "sunucular": [self._sunucu_json(s, u["id"], okuma) for s in rows],
            "bahsetme": sum(okuma[1].values()),
        })

    async def sunucu_olustur(self, request):
        u = self._giris_sart(request)
        if not self._sinirla(request, 6, 3600):
            return _hata("Çok fazla sunucu kurdun, biraz bekle.", 429)
        d = await self._govde(request)
        ad = re.sub(r"\s+", " ", str(d.get("ad", ""))).strip()[:40]
        if len(ad) < 2:
            return _hata("Sunucu adı en az 2 karakter olmalı.")
        ikon = str(d.get("ikon", "")).strip()[:8] or ad[0].upper()
        if self.db.bir("SELECT COUNT(*) n FROM sunucular WHERE sahip = ?", u["id"])["n"] >= SUNUCU_SAHIP_SINIR:
            return _hata(f"En fazla {SUNUCU_SAHIP_SINIR} sunucu kurabilirsin.")
        if self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE kullanici_id = ?", u["id"])["n"] >= SUNUCU_UYE_SINIR:
            return _hata(f"En fazla {SUNUCU_UYE_SINIR} sunucuda olabilirsin.")
        simdi = int(time.time())
        sid = self.db.yaz(
            "INSERT INTO sunucular (ad, ikon, renk, sahip, davet, olusturma) VALUES (?,?,?,?,?,?)",
            ad, ikon, secrets.choice(RENKLER), u["id"], self._yeni_davet(), simdi,
        )
        self.db.yaz("INSERT INTO uyeler (sunucu_id, kullanici_id, zaman) VALUES (?,?,?)", sid, u["id"], simdi)
        for sira, (kad, tur) in enumerate((("genel", "metin"), ("Genel", "ses"))):
            self.db.yaz("INSERT INTO kanallar (sunucu_id, ad, tur, sira) VALUES (?,?,?,?)", sid, kad, tur, sira)
        return web.json_response(self._sunucu_json(self.db.bir("SELECT * FROM sunucular WHERE id = ?", sid), u["id"]))

    def _davet_coz(self, kod: str) -> sqlite3.Row | None:
        kod = str(kod or "").strip()
        kod = kod.rsplit("/", 1)[-1].lower()  # "…/davet/abc1234" bağlantısı da olur
        if not re.fullmatch(r"[a-z0-9]{3,20}", kod):
            return None
        return self.db.bir("SELECT * FROM sunucular WHERE davet = ?", kod)

    async def davet_yonlendir(self, request):
        """Paylaşılan davet bağlantısı: web uygulamasını davetle açar."""
        kod = re.sub(r"[^a-z0-9]", "", request.match_info.get("kod", "").lower())[:20]
        raise web.HTTPFound(f"/?davet={kod}")

    async def davet_bilgi(self, request):
        self._giris_sart(request)
        s = self._davet_coz(request.match_info.get("kod", ""))
        if not s:
            return _hata("Davet geçersiz ya da süresi dolmuş.", 404)
        n = self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE sunucu_id = ?", s["id"])["n"]
        return web.json_response({"id": s["id"], "ad": s["ad"], "ikon": s["ikon"], "renk": s["renk"], "uye_sayisi": n})

    async def sunucu_katil(self, request):
        u = self._giris_sart(request)
        if not self._sinirla(request, 20, 600):
            return _hata("Çok fazla deneme yaptın, biraz bekle.", 429)
        d = await self._govde(request)
        s = self._davet_coz(d.get("davet", ""))
        if not s:
            return _hata("Davet kodu geçersiz.", 404)
        if not self._uye_mi(s["id"], u["id"]):
            if self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE kullanici_id = ?", u["id"])["n"] >= SUNUCU_UYE_SINIR:
                return _hata(f"En fazla {SUNUCU_UYE_SINIR} sunucuda olabilirsin.")
            self.db.yaz("INSERT INTO uyeler (sunucu_id, kullanici_id, zaman) VALUES (?,?,?)", s["id"], u["id"], int(time.time()))
            self._okunan_sunucu(u["id"], s["id"])
        return web.json_response(self._sunucu_json(s, u["id"]))

    async def sunucu_islem(self, request):
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        d = await self._govde(request)
        islem = d.get("islem")
        # herkesin (ana sunucuda da) yapabildikleri
        if islem == "bildirim":
            seviye = d.get("seviye")
            if seviye not in BILDIRIM_SEVIYE:
                return _hata("Geçersiz bildirim ayarı.")
            self.db.yaz(
                "INSERT OR REPLACE INTO bildirim_ayar (kullanici_id, sunucu_id, seviye) VALUES (?,?,?)", u["id"], s["id"], seviye,
            )
            return web.json_response(self._sunucu_json(s, u["id"]))
        if islem == "okundu":
            self._okunan_sunucu(u["id"], s["id"])
            return web.json_response(self._sunucu_json(s, u["id"]))
        if s["davet"] == ANA_DAVET:
            return _hata("Ana sunucu değiştirilemez.")
        yetki, ust = self._yetki(s, u["id"])
        if islem == "ayril":
            if s["sahip"] == u["id"]:
                return _hata("Sahibi olduğun sunucudan ayrılamazsın, silebilirsin.")
            self._sunucudan_cikar(s["id"], u["id"])
            for k in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ? AND tur = 'ses'", s["id"]):
                p = self.ses_odalari.get(k["id"], {}).get(u["id"])
                if p:
                    await self._ses_at(p, "Sunucudan ayrıldın.")
            return web.json_response({"tamam": True})
        if islem == "sil":
            if s["sahip"] != u["id"]:
                return self._yetkisiz("Sunucuyu yalnızca sahibi silebilir.")
            for k in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ?", s["id"]):
                await self._ses_kanal_kapat(k["id"])
                self._kanal_temizle(k["id"])
            for tablo in ("kanallar", "uyeler", "roller", "uye_rolleri", "bildirim_ayar"):
                self.db.yaz(f"DELETE FROM {tablo} WHERE sunucu_id = ?", s["id"])
            self.db.yaz("DELETE FROM sunucular WHERE id = ?", s["id"])
            return web.json_response({"tamam": True})
        if islem == "duzenle":
            if not yetki & Y_SUNUCU:
                return self._yetkisiz()
            ad = re.sub(r"\s+", " ", str(d.get("ad", s["ad"]))).strip()[:40]
            ikon = str(d.get("ikon", s["ikon"])).strip()[:8] or s["ikon"]
            if len(ad) < 2:
                return _hata("Sunucu adı en az 2 karakter olmalı.")
            self.db.yaz("UPDATE sunucular SET ad = ?, ikon = ? WHERE id = ?", ad, ikon, s["id"])
        elif islem == "davet_yenile":
            if not yetki & Y_SUNUCU:
                return self._yetkisiz()
            self.db.yaz("UPDATE sunucular SET davet = ? WHERE id = ?", self._yeni_davet(), s["id"])
        elif islem == "at":
            if not yetki & Y_AT:
                return self._yetkisiz()
            hedef = self.db.bir("SELECT id FROM kullanicilar WHERE ad = ?", str(d.get("kullanici", "")))
            if not hedef or hedef["id"] == u["id"] or not self._uye_mi(s["id"], hedef["id"]):
                return _hata("Kullanıcı bulunamadı.", 404)
            if self._yetki(s, hedef["id"])[1] >= ust:
                return self._yetkisiz("Senden yüksek ya da senle aynı roldeki birini atamazsın.")
            self._sunucudan_cikar(s["id"], hedef["id"])
            for k in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ? AND tur = 'ses'", s["id"]):
                p = self.ses_odalari.get(k["id"], {}).get(hedef["id"])
                if p:
                    await self._ses_at(p, "Sunucudan çıkarıldın.")
        else:
            return _hata("Bilinmeyen işlem.")
        return web.json_response(self._sunucu_json(self.db.bir("SELECT * FROM sunucular WHERE id = ?", s["id"]), u["id"]))

    def _uyeler_json(self, s, rows) -> list[dict]:
        from cogs.mobil import kullanici_json  # döngüsel içe aktarmayı önlemek için burada
        simdi = int(time.time())
        roller = {r["id"]: r for r in self.db.q("SELECT * FROM roller WHERE sunucu_id = ?", s["id"])}
        uye_rol: dict[int, list] = {}
        for r in self.db.q("SELECT kullanici_id, rol_id FROM uye_rolleri WHERE sunucu_id = ?", s["id"]):
            if r["rol_id"] in roller:
                uye_rol.setdefault(r["kullanici_id"], []).append(roller[r["rol_id"]])
        out = []
        for r in rows:
            rl = sorted(uye_rol.get(r["id"], []), key=lambda x: -x["sira"])
            out.append({
                **kullanici_json(r, simdi), "sahip": r["id"] == s["sahip"],
                "roller": [x["id"] for x in rl],
                "renk": next((x["renk"] for x in rl if x["renk"]), ""),
                "ayri_rol": next((x["id"] for x in rl if x["ayri"]), 0),
                "ust_sira": SAHIP_SIRA if r["id"] == s["sahip"] else (rl[0]["sira"] if rl else 0),
            })
        out.sort(key=lambda x: (not x["online"], -x["ust_sira"], x["ad"].lower()))
        return out

    async def sunucu_uyeler(self, request):
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        if s["davet"] == ANA_DAVET:
            rows = self.db.q("SELECT * FROM kullanicilar ORDER BY son_gorulme DESC LIMIT 200")
        else:
            rows = self.db.q(
                "SELECT k.* FROM uyeler m JOIN kullanicilar k ON k.id = m.kullanici_id WHERE m.sunucu_id = ? "
                "ORDER BY k.son_gorulme DESC", s["id"],
            )
        return web.json_response({"uyeler": self._uyeler_json(s, rows)})

    # ------------------------------ roller ------------------------------ #
    async def rol_islem(self, request):
        """{"islem": "ekle" | "duzenle" | "sil" | "tasi", "rol": id, "ad", "renk", "yetki", "ayri", "yon"}"""
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        if s["davet"] == ANA_DAVET:
            return _hata("Ana sunucuda rol yok.")
        yetki, ust = self._yetki(s, u["id"])
        if not yetki & Y_ROL:
            return self._yetkisiz()
        d = await self._govde(request)
        islem = d.get("islem")

        def rol_al() -> sqlite3.Row:
            r = self.db.bir("SELECT * FROM roller WHERE id = ? AND sunucu_id = ?", sayi(d.get("rol")), s["id"])
            if not r:
                raise _dur("Rol bulunamadı.", web.HTTPNotFound)
            if r["sira"] >= ust:
                raise _dur("Bu rol senin en yüksek rolünden yüksek ya da aynı.", web.HTTPForbidden)
            return r

        def ad_al(eski: str = "") -> str:
            ad = re.sub(r"\s+", " ", str(d.get("ad", eski))).strip()[:24]
            if not ad:
                raise _dur("Rol adı boş olamaz.")
            return ad

        def renk_al(eski: str = "") -> str:
            renk = str(d.get("renk", eski) or "")
            return renk.upper() if RENK_RE.fullmatch(renk) else ""

        if islem == "ekle":
            if self.db.bir("SELECT COUNT(*) n FROM roller WHERE sunucu_id = ?", s["id"])["n"] >= ROL_SINIR:
                return _hata(f"Bir sunucuda en fazla {ROL_SINIR} rol olabilir.")
            ad, renk = ad_al("yeni rol"), renk_al()
            bit = sayi(d.get("yetki")) & TUM_YETKI & yetki
            self.db.yaz("UPDATE roller SET sira = sira + 1 WHERE sunucu_id = ?", s["id"])
            self.db.yaz(
                "INSERT INTO roller (sunucu_id, ad, renk, sira, yetki, ayri) VALUES (?,?,?,1,?,?)",
                s["id"], ad, renk, bit, 1 if d.get("ayri", True) else 0,
            )
        elif islem == "duzenle":
            r = rol_al()
            bit = r["yetki"]
            if "yetki" in d:
                yeni = sayi(d.get("yetki")) & TUM_YETKI
                bit = (yeni & yetki) | (r["yetki"] & ~yetki)  # sahip olmadığın yetkiyi veremez/alamazsın
            ayri = (1 if d.get("ayri") else 0) if "ayri" in d else r["ayri"]
            self.db.yaz(
                "UPDATE roller SET ad = ?, renk = ?, yetki = ?, ayri = ? WHERE id = ?",
                ad_al(r["ad"]), renk_al(r["renk"]), bit, ayri, r["id"],
            )
        elif islem == "sil":
            r = rol_al()
            self.db.yaz("DELETE FROM roller WHERE id = ?", r["id"])
            self.db.yaz("DELETE FROM uye_rolleri WHERE rol_id = ?", r["id"])
            self.db.yaz("UPDATE roller SET sira = sira - 1 WHERE sunucu_id = ? AND sira > ?", s["id"], r["sira"])
        elif islem == "tasi":
            r = rol_al()
            hedef = r["sira"] + (1 if sayi(d.get("yon")) > 0 else -1)
            komsu = self.db.bir("SELECT * FROM roller WHERE sunucu_id = ? AND sira = ?", s["id"], hedef)
            if komsu:
                if komsu["sira"] >= ust:
                    return self._yetkisiz("Rolü kendi rolünün üstüne taşıyamazsın.")
                self.db.yaz("UPDATE roller SET sira = ? WHERE id = ?", r["sira"], komsu["id"])
                self.db.yaz("UPDATE roller SET sira = ? WHERE id = ?", hedef, r["id"])
        else:
            return _hata("Bilinmeyen işlem.")
        return web.json_response(self._sunucu_json(s, u["id"]))

    async def uye_islem(self, request):
        """Üyeye rol ver/al: {"kullanici": ad, "rol": id, "ver": true|false}"""
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        if s["davet"] == ANA_DAVET:
            return _hata("Ana sunucuda rol yok.")
        yetki, ust = self._yetki(s, u["id"])
        if not yetki & Y_ROL:
            return self._yetkisiz()
        d = await self._govde(request)
        hedef = self.db.bir("SELECT * FROM kullanicilar WHERE ad = ?", str(d.get("kullanici", ""))[:20])
        if not hedef or not self._uye_mi(s["id"], hedef["id"]):
            return _hata("Üye bulunamadı.", 404)
        rol = self.db.bir("SELECT * FROM roller WHERE id = ? AND sunucu_id = ?", sayi(d.get("rol")), s["id"])
        if not rol:
            return _hata("Rol bulunamadı.", 404)
        if rol["sira"] >= ust:
            return self._yetkisiz("Bu rol senin en yüksek rolünden yüksek ya da aynı.")
        if hedef["id"] != u["id"] and self._yetki(s, hedef["id"])[1] >= ust:
            return self._yetkisiz("Senden yüksek ya da senle aynı roldeki birinin rollerini değiştiremezsin.")
        if d.get("ver", True):
            self.db.yaz("INSERT OR IGNORE INTO uye_rolleri (sunucu_id, kullanici_id, rol_id) VALUES (?,?,?)", s["id"], hedef["id"], rol["id"])
        else:
            self.db.yaz("DELETE FROM uye_rolleri WHERE sunucu_id = ? AND kullanici_id = ? AND rol_id = ?", s["id"], hedef["id"], rol["id"])
        return web.json_response({"uye": self._uyeler_json(s, [hedef])[0]})

    # ------------------------------ kanallar ---------------------------- #
    async def kanal_olustur(self, request):
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        if not self._yetki(s, u["id"])[0] & Y_KANAL:
            return self._yetkisiz()
        d = await self._govde(request)
        tur = d.get("tur") if d.get("tur") in TUR_ADI else "metin"
        ad = kanal_adi_duzelt(d.get("ad", ""), tur)
        if len(ad) < 1:
            return _hata("Kanal adı boş olamaz.")
        if self.db.bir("SELECT COUNT(*) n FROM kanallar WHERE sunucu_id = ?", s["id"])["n"] >= KANAL_SINIR:
            return _hata(f"Bir sunucuda en fazla {KANAL_SINIR} kanal olabilir.")
        sira = (self.db.bir("SELECT MAX(sira) m FROM kanallar WHERE sunucu_id = ?", s["id"])["m"] or 0) + 1
        konu = re.sub(r"\s+", " ", str(d.get("konu", ""))).strip()[:120]
        self.db.yaz("INSERT INTO kanallar (sunucu_id, ad, tur, sira, konu) VALUES (?,?,?,?,?)", s["id"], ad, tur, sira, konu)
        return web.json_response(self._sunucu_json(s, u["id"]))

    async def kanal_islem(self, request):
        u = self._giris_sart(request)
        k, s = self._kanal(request, u)
        if not self._yetki(s, u["id"])[0] & Y_KANAL:
            return self._yetkisiz()
        d = await self._govde(request)
        islem = d.get("islem")
        if islem == "sil":
            if self.db.bir("SELECT COUNT(*) n FROM kanallar WHERE sunucu_id = ?", s["id"])["n"] <= 1:
                return _hata("Sunucunun son kanalı silinemez.")
            await self._ses_kanal_kapat(k["id"])
            self._kanal_temizle(k["id"])
            self.db.yaz("DELETE FROM kanallar WHERE id = ?", k["id"])
        elif islem == "adlandir":
            ad = kanal_adi_duzelt(d.get("ad", ""), k["tur"])
            if not ad:
                return _hata("Kanal adı boş olamaz.")
            self.db.yaz("UPDATE kanallar SET ad = ? WHERE id = ?", ad, k["id"])
        elif islem == "konu":
            konu = re.sub(r"\s+", " ", str(d.get("konu", ""))).strip()[:120]
            self.db.yaz("UPDATE kanallar SET konu = ? WHERE id = ?", konu, k["id"])
            self._kanal_haber(k["id"])
        elif islem == "tasi":
            idler = [x["id"] for x in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ? AND tur = ? ORDER BY sira, id", s["id"], k["tur"])]
            i = idler.index(k["id"])
            j = i + (1 if sayi(d.get("yon")) > 0 else -1)
            if 0 <= j < len(idler):
                idler[i], idler[j] = idler[j], idler[i]
                for n, kid in enumerate(idler):
                    self.db.yaz("UPDATE kanallar SET sira = ? WHERE id = ?", n, kid)
        else:
            return _hata("Bilinmeyen işlem.")
        return web.json_response(self._sunucu_json(s, u["id"]))

    # ------------------------------ mesajlar ---------------------------- #
    def _mq(self, k, kosul: str, args: tuple = (), son: str = "") -> list[sqlite3.Row]:
        """Kanalın mesajları: genel kanal (Discord köprülü) "mesajlar" tablosunda, diğerleri "kanal_mesaj"ta."""
        if k["ozel"] == "global":
            return self.db.q(f"SELECT m.*, m.yazar ad_, m.avatar av_ FROM mesajlar m WHERE {kosul} {son}", *args)
        return self.db.q(
            "SELECT m.*, COALESCE(u.ad, 'silinmiş hesap') ad_, COALESCE(u.avatar, '👻') av_, 'app' kaynak "
            f"FROM kanal_mesaj m LEFT JOIN kullanicilar u ON u.id = m.kullanici_id WHERE m.kanal_id = ? AND {kosul} {son}",
            k["id"], *args,
        )

    def _mesaj_bul(self, k, mid: int) -> sqlite3.Row | None:
        rows = self._mq(k, "m.id = ?", (mid,))
        return rows[0] if rows else None

    def _mesajlar_json(self, k, rows, uid: int) -> list[dict]:
        if not rows:
            return []
        idler = [r["id"] for r in rows]
        yer = ",".join("?" * len(idler))
        tepki: dict[int, list] = {}
        for t in self.db.q(
            f"SELECT mesaj_id, emoji, COUNT(*) n, MAX(kullanici_id = ?) ben, MIN(rowid) ilk FROM tepkiler "
            f"WHERE kanal_id = ? AND mesaj_id IN ({yer}) GROUP BY mesaj_id, emoji ORDER BY ilk, emoji", uid, k["id"], *idler,
        ):
            tepki.setdefault(t["mesaj_id"], []).append({"e": t["emoji"], "n": t["n"], "ben": bool(t["ben"])})
        bahs = {r["mesaj_id"] for r in self.db.q(
            f"SELECT mesaj_id FROM bahsetmeler WHERE kullanici_id = ? AND kanal_id = ? AND mesaj_id IN ({yer})", uid, k["id"], *idler)}
        yanitlar: dict[int, dict] = {}
        yidler = list({r["yanit_id"] for r in rows if r["yanit_id"]})
        if yidler:
            for y in self._mq(k, f"m.id IN ({','.join('?' * len(yidler))})", tuple(yidler)):
                yanitlar[y["id"]] = {
                    "id": y["id"], "yazar": y["ad_"], "avatar": y["av_"], "silindi": bool(y["silindi"]),
                    "metin": "" if y["silindi"] else y["metin"][:160], "ben": y["kullanici_id"] == uid and y["kaynak"] == "app",
                }
        # vurgulanacak @adlar (gerçekten var olan hesaplar)
        adaylar: set[str] = set()
        for r in rows:
            if not r["silindi"]:
                for m in BAHSET_RE.finditer(r["metin"]):
                    adaylar.add(m.group(1).lower())
                    adaylar.add(m.group(1).rstrip(".").lower())
        gercek: dict[str, str] = {}
        if adaylar:
            liste = list(adaylar)[:200]
            gercek = {x["ad"].lower(): x["ad"] for x in self.db.q(f"SELECT ad FROM kullanicilar WHERE ad IN ({','.join('?' * len(liste))})", *liste)}
        # rol renkleri
        renk: dict[int, str] = {}
        if k["ozel"] != "global":
            yazarlar = list({r["kullanici_id"] for r in rows if r["kullanici_id"]})
            if yazarlar:
                for x in self.db.q(
                    f"SELECT ur.kullanici_id, r.renk FROM uye_rolleri ur JOIN roller r ON r.id = ur.rol_id "
                    f"WHERE ur.sunucu_id = ? AND r.renk != '' AND ur.kullanici_id IN ({','.join('?' * len(yazarlar))}) "
                    f"ORDER BY r.sira", k["sunucu_id"], *yazarlar,
                ):
                    renk[x["kullanici_id"]] = x["renk"]  # en son (en yüksek sıralı) rol kazanır
        out = []
        for r in rows:
            sil = bool(r["silindi"])
            adlar = []
            if not sil:
                for m in BAHSET_RE.finditer(r["metin"]):
                    t = m.group(1).lower()
                    ad = gercek.get(t) or gercek.get(t.rstrip("."))
                    if ad and ad not in adlar:
                        adlar.append(ad)
            yid = r["yanit_id"] or 0
            out.append({
                "id": r["id"], "yazar": r["ad_"], "avatar": r["av_"], "metin": "" if sil else r["metin"],
                "zaman": r["zaman"], "kaynak": r["kaynak"], "ben": r["kullanici_id"] == uid and r["kaynak"] == "app",
                "kid": r["kullanici_id"] if r["kaynak"] == "app" else None, "renk": renk.get(r["kullanici_id"], ""),
                "yanit_id": yid,
                "yanit": (yanitlar.get(yid) or {"id": yid, "yazar": "", "avatar": "", "metin": "", "silindi": True, "ben": False}) if yid else None,
                "duzenlendi": r["duzenlendi"], "silindi": sil, "sabit": bool(r["sabit"]),
                "tepkiler": tepki.get(r["id"], []), "bahsetti": r["id"] in bahs, "bahsedilenler": adlar,
                "surum": r["surum"],
            })
        return out

    def _yazanlar(self, kid: int, haric: int) -> list[str]:
        d = self.yazanlar.get(kid)
        if not d:
            return []
        simdi = time.monotonic()
        for uid in [x for x, (_, son) in d.items() if son <= simdi]:
            del d[uid]
        return [ad for x, (ad, _) in d.items() if x != haric]

    async def kanal_mesajlar(self, request):
        """
        Parametresiz: son 50 mesaj + "surum" + "okunan" (yeni mesajlar çizgisi için).
        ?surum=X&bekle=25 → X'ten sonra eklenen/değişen/silinen mesajlar (yoksa bekler) + yazanlar.
        ?once=ID → daha eski 50 mesaj.  ?sabit=1 → sabitlenmiş mesajlar.
        ?sonra=ID&bekle=20 → eski uygulamalar için yalnızca yeni mesajlar.
        """
        u = self._giris_sart(request)
        k, _ = self._kanal(request, u)
        q = request.query
        if k["tur"] != "metin":
            return web.json_response({"mesajlar": [], "surum": 0, "yazanlar": []})
        try:
            bekle = min(max(float(q.get("bekle", "0")), 0), 30)
        except ValueError:
            bekle = 0
        if "surum" in q:
            x = max(sayi(q.get("surum")), 0)
            rows = self._mq(k, "m.surum > ?", (x,), "ORDER BY m.surum LIMIT 100")
            if not rows and bekle:
                olay = self.kanal_olay.setdefault(k["id"], asyncio.Event())
                try:
                    await asyncio.wait_for(olay.wait(), bekle)
                except asyncio.TimeoutError:
                    pass
                rows = self._mq(k, "m.surum > ?", (x,), "ORDER BY m.surum LIMIT 100")
                k = self.db.bir("SELECT * FROM kanallar WHERE id = ?", k["id"]) or k  # konu değişmiş olabilir
            yeni = max((r["surum"] for r in rows), default=None)
            if yeni is None:
                yeni = max(x, self._surum_simdi())
            return web.json_response({
                "mesajlar": self._mesajlar_json(k, rows, u["id"]), "surum": yeni,
                "yazanlar": self._yazanlar(k["id"], u["id"]), "konu": k["konu"],
            })
        if "once" in q:
            rows = list(reversed(self._mq(k, "m.silindi = 0 AND m.id < ?", (sayi(q.get("once")),), f"ORDER BY m.id DESC LIMIT {SAYFA}")))
            return web.json_response({"mesajlar": self._mesajlar_json(k, rows, u["id"]), "daha": len(rows) == SAYFA})
        if q.get("sabit"):
            rows = self._mq(k, "m.silindi = 0 AND m.sabit = 1", (), "ORDER BY m.id DESC LIMIT 50")
            return web.json_response({"mesajlar": self._mesajlar_json(k, rows, u["id"])})
        if "sonra" in q and k["ozel"] == "global":
            return await self.sohbet_al(request)  # eski uygulamalar
        if "sonra" in q:
            sonra = sayi(q.get("sonra"))
            artimli = bekle > 0  # bekle verilmişse kanal boşken sonra=0 da "yalnızca yeniler" demek
            if sonra > 0 or artimli:
                rows = self._mq(k, "m.silindi = 0 AND m.id > ?", (sonra,), "ORDER BY m.id LIMIT 100")
                if artimli and not rows:
                    olay = self.kanal_olay.setdefault(k["id"], asyncio.Event())
                    try:
                        await asyncio.wait_for(olay.wait(), bekle)
                    except asyncio.TimeoutError:
                        pass
                    rows = self._mq(k, "m.silindi = 0 AND m.id > ?", (sonra,), "ORDER BY m.id LIMIT 100")
                return web.json_response({"mesajlar": self._mesajlar_json(k, rows, u["id"])})
        surum = self._surum_simdi()
        rows = list(reversed(self._mq(k, "m.silindi = 0", (), f"ORDER BY m.id DESC LIMIT {SAYFA}")))
        okunan = self.db.bir("SELECT son_id FROM okunan WHERE kullanici_id = ? AND kanal_id = ?", u["id"], k["id"])
        return web.json_response({
            "mesajlar": self._mesajlar_json(k, rows, u["id"]), "surum": surum, "daha": len(rows) == SAYFA,
            "okunan": okunan["son_id"] if okunan else 0, "yazanlar": self._yazanlar(k["id"], u["id"]), "konu": k["konu"],
        })

    def _bahsetmeleri_kaydet(self, k, s, mid: int, metin: str, yazar: int | None, yanit=None) -> set[int]:
        """Mesajdaki @adlar, @herkes ve yanıtlanan kişi için bahsetme kaydı (okunmamış rozeti + bildirim)."""
        ana = s["davet"] == ANA_DAVET
        adlar: set[str] = set()
        herkes = False
        for m in BAHSET_RE.finditer(metin):
            t = m.group(1)
            if t.rstrip(".").lower() in HERKES:
                herkes = True
                continue
            adlar.add(t)
            adlar.add(t.rstrip("."))
        hedef: set[int] = set()
        if adlar:
            liste = list(adlar)[:40]
            for r in self.db.q(f"SELECT id FROM kullanicilar WHERE ad IN ({','.join('?' * len(liste))})", *liste):
                if ana or self._uye_mi(s["id"], r["id"]):
                    hedef.add(r["id"])
            hedef = set(list(hedef)[:20])
        if herkes and not ana and yazar and self._yetki(s, yazar)[0] & Y_HERKES:
            hedef |= {r["kullanici_id"] for r in self.db.q("SELECT kullanici_id FROM uyeler WHERE sunucu_id = ?", s["id"])}
        if yanit is not None and yanit["kaynak"] == "app" and yanit["kullanici_id"] and (ana or self._uye_mi(s["id"], yanit["kullanici_id"])):
            hedef.add(yanit["kullanici_id"])
        hedef.discard(yazar or 0)
        for uid in hedef:
            self.db.yaz("INSERT OR IGNORE INTO bahsetmeler (kullanici_id, kanal_id, mesaj_id) VALUES (?,?,?)", uid, k["id"], mid, onemli=False)
        return hedef

    def _mesaj_sil(self, k, mid: int):
        tablo = "mesajlar" if k["ozel"] == "global" else "kanal_mesaj"
        self.db.yaz(f"UPDATE {tablo} SET silindi = 1, metin = '', sabit = 0, surum = ? WHERE id = ?", self._surum_al(), mid)
        self.db.yaz("DELETE FROM tepkiler WHERE kanal_id = ? AND mesaj_id = ?", k["id"], mid)
        self.db.yaz("DELETE FROM bahsetmeler WHERE kanal_id = ? AND mesaj_id = ?", k["id"], mid)

    def _yanit_bul(self, k, yid) -> sqlite3.Row | None:
        yid = sayi(yid)
        if yid <= 0:
            return None
        r = self._mesaj_bul(k, yid)
        return r if r and not r["silindi"] else None

    async def kanal_mesaj_gonder(self, request):
        u = self._giris_sart(request)
        k, s = self._kanal(request, u)
        if k["tur"] != "metin":
            return _hata("Sesli kanala yazı yazılamaz.")
        d = await self._govde(request)
        glob = k["ozel"] == "global"
        metin = metin_duzelt(d.get("metin"), GLOBAL_SINIR if glob else MESAJ_SINIR)
        if not metin:
            return _hata("Boş mesaj gönderilemez.")
        simdi = time.monotonic()
        sozluk = self.son_mesaj if glob else self.son_kanal_mesaj
        if simdi - sozluk.get(u["id"], 0) < (1.0 if glob else .7):
            return _hata("Çok hızlı yazıyorsun, yavaş ol. 🐢", 429)
        sozluk[u["id"]] = simdi
        yanit = self._yanit_bul(k, d.get("yanit"))
        if glob:
            mid = self._global_yaz(u, metin, yanit)
        else:
            mid = self.db.yaz(
                "INSERT INTO kanal_mesaj (kanal_id, kullanici_id, metin, zaman, yanit_id, surum) VALUES (?,?,?,?,?,?)",
                k["id"], u["id"], metin, int(time.time()), yanit["id"] if yanit else None, self._surum_al(),
            )
            self._mesaj_sonrasi(u)
        self._bahsetmeleri_kaydet(k, s, mid, metin, u["id"], yanit)
        self._okundu_yaz(u["id"], k["id"], mid)
        self.yazanlar.get(k["id"], {}).pop(u["id"], None)
        self._kanal_haber(k["id"])
        self._bildirim_haber()
        return web.json_response(self._mesajlar_json(k, [self._mesaj_bul(k, mid)], u["id"])[0])

    async def mesaj_islem(self, request):
        """{"islem": "duzenle", "metin"} | {"islem": "sil"} | {"islem": "tepki", "emoji", "ekle"?} | {"islem": "sabitle" | "birak"}"""
        u = self._giris_sart(request)
        k, s = self._kanal(request, u)
        m = self._mesaj_bul(k, sayi(request.match_info.get("mid")))
        if not m or m["silindi"]:
            return _hata("Mesaj bulunamadı ya da silinmiş.", 404)
        d = await self._govde(request)
        islem = d.get("islem")
        glob = k["ozel"] == "global"
        tablo = "mesajlar" if glob else "kanal_mesaj"
        benim = m["kaynak"] == "app" and m["kullanici_id"] == u["id"]
        yetki = self._yetki(s, u["id"])[0]
        if islem == "duzenle":
            if not benim:
                return self._yetkisiz("Yalnızca kendi mesajını düzenleyebilirsin.")
            if not self._sinirla(request, 30, 60):
                return _hata("Biraz yavaş ol.", 429)
            metin = metin_duzelt(d.get("metin"), GLOBAL_SINIR if glob else MESAJ_SINIR)
            if not metin:
                return _hata("Mesaj boş olamaz. Silmek istiyorsan sil'e bas.")
            if metin != m["metin"]:
                self.db.yaz(f"UPDATE {tablo} SET metin = ?, duzenlendi = ?, surum = ? WHERE id = ?", metin, int(time.time()), self._surum_al(), m["id"])
                self.db.yaz("DELETE FROM bahsetmeler WHERE kanal_id = ? AND mesaj_id = ?", k["id"], m["id"])
                self._bahsetmeleri_kaydet(k, s, m["id"], metin, u["id"], self._yanit_bul(k, m["yanit_id"]))
                if glob:
                    asyncio.create_task(self._discord_duzenle(m["id"], u["avatar"], u["ad"], metin))
        elif islem == "sil":
            if not benim and not yetki & Y_MESAJ:
                return self._yetkisiz("Başkasının mesajını silmek için yetkin yok.")
            self._mesaj_sil(k, m["id"])
            if glob:
                asyncio.create_task(self._discord_sil(m["id"]))
        elif islem == "tepki":
            emoji = emoji_duzelt(d.get("emoji"))
            if not emoji:
                return _hata("Tepki yalnızca emoji olabilir.")
            if not self._sinirla(request, 40, 20):
                return _hata("Biraz yavaş ol.", 429)
            var = self.db.bir(
                "SELECT 1 FROM tepkiler WHERE kanal_id = ? AND mesaj_id = ? AND kullanici_id = ? AND emoji = ?", k["id"], m["id"], u["id"], emoji,
            )
            ekle = bool(d["ekle"]) if "ekle" in d else not var
            if ekle and not var:
                farkli = {r["emoji"] for r in self.db.q("SELECT DISTINCT emoji FROM tepkiler WHERE kanal_id = ? AND mesaj_id = ?", k["id"], m["id"])}
                if emoji not in farkli and len(farkli) >= TEPKI_SINIR:
                    return _hata(f"Bir mesaja en fazla {TEPKI_SINIR} farklı tepki eklenebilir.")
                self.db.yaz(
                    "INSERT OR IGNORE INTO tepkiler (kanal_id, mesaj_id, kullanici_id, emoji, zaman) VALUES (?,?,?,?,?)",
                    k["id"], m["id"], u["id"], emoji, int(time.time()),
                )
            elif not ekle and var:
                self.db.yaz("DELETE FROM tepkiler WHERE kanal_id = ? AND mesaj_id = ? AND kullanici_id = ? AND emoji = ?", k["id"], m["id"], u["id"], emoji)
            else:
                return web.json_response(self._mesajlar_json(k, [m], u["id"])[0])
            self.db.yaz(f"UPDATE {tablo} SET surum = ? WHERE id = ?", self._surum_al(), m["id"])
        elif islem in ("sabitle", "birak"):
            if not yetki & Y_MESAJ:
                return self._yetkisiz("Mesaj sabitlemek için yetkin yok.")
            if islem == "sabitle" and not m["sabit"]:
                if glob:
                    n = self.db.bir("SELECT COUNT(*) n FROM mesajlar WHERE sabit = 1 AND silindi = 0")["n"]
                else:
                    n = self.db.bir("SELECT COUNT(*) n FROM kanal_mesaj WHERE kanal_id = ? AND sabit = 1 AND silindi = 0", k["id"])["n"]
                if n >= SABIT_SINIR:
                    return _hata(f"Bir kanalda en fazla {SABIT_SINIR} sabit mesaj olabilir.")
            self.db.yaz(f"UPDATE {tablo} SET sabit = ?, surum = ? WHERE id = ?", 1 if islem == "sabitle" else 0, self._surum_al(), m["id"])
        else:
            return _hata("Bilinmeyen işlem.")
        self._kanal_haber(k["id"])
        return web.json_response(self._mesajlar_json(k, [self._mesaj_bul(k, m["id"])], u["id"])[0])

    async def yaziyor(self, request):
        u = self._giris_sart(request)
        k, _ = self._kanal(request, u)
        if k["tur"] == "metin":
            d = self.yazanlar.setdefault(k["id"], {})
            simdi = time.monotonic()
            eski = d.get(u["id"])
            d[u["id"]] = (u["ad"], simdi + YAZIYOR_SN)
            # yeni başladıysa ya da 3 sn'den uzun süredir bildirmediyse bekleyenleri uyandır (ekranda tazelensin)
            if not eski or eski[1] - simdi < YAZIYOR_SN - 3:
                self._kanal_haber(k["id"])
        return web.json_response({"tamam": True})

    async def okundu(self, request):
        u = self._giris_sart(request)
        k, _ = self._kanal(request, u)
        d = await self._govde(request)
        son = min(max(sayi(d.get("son")), 0), self._kanal_son(k))
        self._okundu_yaz(u["id"], k["id"], son)
        return web.json_response({"okunan": son})

    # ------------------------------ bildirimler ------------------------- #
    def _bildirim_topla(self, u, km: int, gm: int, dm: int) -> dict:
        uid = u["id"]
        ana = self.db.bir("SELECT * FROM sunucular WHERE davet = ?", ANA_DAVET)
        ana_id = ana["id"] if ana else -1
        ayar = {r["sunucu_id"]: r["seviye"] for r in self.db.q("SELECT * FROM bildirim_ayar WHERE kullanici_id = ?", uid)}
        uyelik = {r["sunucu_id"] for r in self.db.q("SELECT sunucu_id FROM uyeler WHERE kullanici_id = ?", uid)}

        def seviye(sid: int) -> str:
            return ayar.get(sid) or ("bahsetme" if sid == ana_id else "tum")

        out = []
        # sunucu kanalları
        rows = self.db.q(
            "SELECT m.id, m.kanal_id, m.kullanici_id, m.metin, m.zaman, m.silindi, u.ad yazar, u.avatar, "
            "c.ad kanal, c.sunucu_id, s.ad sunucu, s.ikon FROM kanal_mesaj m JOIN kanallar c ON c.id = m.kanal_id "
            "JOIN sunucular s ON s.id = c.sunucu_id LEFT JOIN kullanicilar u ON u.id = m.kullanici_id "
            "WHERE m.id > ? ORDER BY m.id LIMIT 100", km,
        )
        yeni_km = max((r["id"] for r in rows), default=km)
        bahs = {(r["kanal_id"], r["mesaj_id"]) for r in self.db.q(
            "SELECT kanal_id, mesaj_id FROM bahsetmeler WHERE kullanici_id = ? AND mesaj_id > ? AND kanal_id != ?", uid, km, self._global_kid())}
        for r in rows:
            if r["silindi"] or r["kullanici_id"] == uid or (r["sunucu_id"] != ana_id and r["sunucu_id"] not in uyelik):
                continue
            b = (r["kanal_id"], r["id"]) in bahs
            sv = seviye(r["sunucu_id"])
            if sv == "hic" or (sv == "bahsetme" and not b):
                continue
            out.append({"tur": "kanal", "id": r["id"], "kanal_id": r["kanal_id"], "kanal": r["kanal"], "sunucu_id": r["sunucu_id"],
                        "sunucu": r["sunucu"], "ikon": r["ikon"], "yazar": r["yazar"] or "?", "avatar": r["avatar"] or "🙂",
                        "metin": r["metin"], "zaman": r["zaman"], "bahsetme": b})
        # ana sunucunun genel kanalı (Discord köprülü)
        gk = self._global_kanal()
        rows = self.db.q("SELECT * FROM mesajlar WHERE id > ? ORDER BY id LIMIT 100", gm)
        yeni_gm = max((r["id"] for r in rows), default=gm)
        if gk and rows:
            gbahs = {r["mesaj_id"] for r in self.db.q(
                "SELECT mesaj_id FROM bahsetmeler WHERE kullanici_id = ? AND kanal_id = ? AND mesaj_id > ?", uid, gk["id"], gm)}
            sv = seviye(ana_id)
            for r in rows:
                if r["silindi"] or (r["kaynak"] == "app" and r["kullanici_id"] == uid):
                    continue
                b = r["id"] in gbahs
                if sv == "hic" or (sv == "bahsetme" and not b):
                    continue
                out.append({"tur": "kanal", "id": r["id"], "kanal_id": gk["id"], "kanal": gk["ad"], "sunucu_id": ana_id,
                            "sunucu": ana["ad"] if ana else "", "ikon": ana["ikon"] if ana else "", "yazar": r["yazar"],
                            "avatar": r["avatar"], "metin": r["metin"], "zaman": r["zaman"], "bahsetme": b})
        # özel mesajlar
        yeni_dm = self.db.bir("SELECT MAX(id) m FROM dm WHERE alan = ?", uid)["m"] or 0
        for r in self.db.q(
            "SELECT d.id, d.metin, d.zaman, k.ad, k.avatar FROM dm d JOIN kullanicilar k ON k.id = d.gonderen "
            "WHERE d.alan = ? AND d.id > ? AND d.okundu = 0 ORDER BY d.id LIMIT 20", uid, dm,
        ):
            out.append({"tur": "dm", "id": r["id"], "yazar": r["ad"], "avatar": r["avatar"], "metin": r["metin"], "zaman": r["zaman"], "bahsetme": True})
        rahatsiz = (u["varlik"] if "varlik" in u.keys() else "") == "rahatsiz"
        return {"km": yeni_km, "gm": yeni_gm, "dm": max(yeni_dm, dm), "rahatsiz": rahatsiz,
                "mesajlar": [] if rahatsiz else sorted(out, key=lambda x: x["zaman"])[-30:]}

    async def bildirimler(self, request):
        """Bildirim servisi: ?km=&gm=&dm=&bekle=25 → o noktalardan sonraki bildirilecek mesajlar.
        Parametresiz çağrı yalnızca başlangıç noktalarını döndürür (eski mesajlar için bildirim atılmaz)."""
        u = self._giris_sart(request)
        q = request.query
        if "km" not in q:
            return web.json_response({
                "km": self.db.bir("SELECT MAX(id) m FROM kanal_mesaj")["m"] or 0,
                "gm": self.db.bir("SELECT MAX(id) m FROM mesajlar")["m"] or 0,
                "dm": self.db.bir("SELECT MAX(id) m FROM dm WHERE alan = ?", u["id"])["m"] or 0,
                "rahatsiz": u["varlik"] == "rahatsiz", "mesajlar": [],
            })
        km, gm, dm = (max(sayi(q.get(a)), 0) for a in ("km", "gm", "dm"))
        try:
            bekle = min(max(float(q.get("bekle", "0")), 0), 30)
        except ValueError:
            bekle = 0
        sonuc = self._bildirim_topla(u, km, gm, dm)
        if not sonuc["mesajlar"] and bekle:
            olay = self.bildirim_olay
            try:
                await asyncio.wait_for(olay.wait(), bekle)
            except asyncio.TimeoutError:
                pass
            u = self.db.bir("SELECT * FROM kullanicilar WHERE id = ?", u["id"]) or u
            sonuc = self._bildirim_topla(u, km, gm, dm)
        return web.json_response(sonuc)

    # ------------------------------ sesli sohbet ------------------------ #
    @staticmethod
    def ice_sunuculari() -> list[dict]:
        liste = [{"urls": ["stun:stun.l.google.com:19302", "stun:stun.cloudflare.com:3478"]}]
        turn = [x.strip() for x in os.getenv("TURN_URL", "").split(",") if x.strip()]
        if turn:
            liste.append({"urls": turn, "username": os.getenv("TURN_KULLANICI", ""), "credential": os.getenv("TURN_SIFRE", "")})
        return liste

    async def ses_bilet(self, request):
        """Ses sayfası (ses.html) oturum anahtarını görmeden bağlansın diye tek kullanımlık, kısa ömürlü bilet."""
        u = self._giris_sart(request)
        d = await self._govde(request)
        try:
            kid = int(d.get("kanal", 0))
        except (TypeError, ValueError):
            kid = 0
        k = self.db.bir("SELECT * FROM kanallar WHERE id = ? AND tur = 'ses'", kid)
        if not k or not self._uye_mi(k["sunucu_id"], u["id"]):
            return web.json_response({"hata": "Sesli kanal bulunamadı."}, status=404)
        oda = self.ses_odalari.get(kid, {})
        if len(oda) >= SES_SINIR and u["id"] not in oda:
            return web.json_response({"hata": f"Bu sesli kanal dolu (en fazla {SES_SINIR} kişi)."}, status=400)
        bilet = self._bilet_ver(u["id"], kid, 120)
        s = self.db.bir("SELECT * FROM sunucular WHERE id = ?", k["sunucu_id"])
        return web.json_response({"bilet": bilet, "kanal": k["ad"], "sunucu": s["ad"], "yol": f"/ses.html#b={bilet}"})

    def _bilet_ver(self, uid: int, kid: int, sure: float) -> str:
        simdi = time.monotonic()
        for b, (_, _, son) in list(self.ses_biletleri.items()):
            if simdi > son:
                del self.ses_biletleri[b]
        bilet = secrets.token_urlsafe(24)
        self.ses_biletleri[bilet] = (uid, kid, simdi + sure)
        return bilet

    async def _ses_yay(self, kid: int, mesaj: dict, haric: int | None = None):
        veri = json.dumps(mesaj)
        for p in list(self.ses_odalari.get(kid, {}).values()):
            if p.uid != haric and not p.ws.closed:
                try:
                    await p.ws.send_str(veri)
                except Exception:  # noqa: BLE001
                    pass

    async def _aktarim_guncelle(self, kid: int):
        """Kimin sesi en az bir kişi tarafından aktarımla isteniyorsa ona "gönder" de, istenmiyorsa "dur"."""
        oda = self.ses_odalari.get(kid, {})
        for q in list(oda.values()):
            istenen = any(q.uid in r.aktar_iste for r in oda.values() if r is not q)
            if istenen != q.gonderiyor:
                q.gonderiyor = istenen
                try:
                    await q.ws.send_str(json.dumps({"t": "aktar", "gonder": istenen}))
                except Exception:  # noqa: BLE001
                    pass

    async def _ses_at(self, p: SesKatilimci, neden: str):
        try:
            await p.ws.send_str(json.dumps({"t": "atildi", "neden": neden}))
            await p.ws.close()
        except Exception:  # noqa: BLE001
            pass

    async def _ses_kanal_kapat(self, kid: int):
        for p in list(self.ses_odalari.get(kid, {}).values()):
            await self._ses_at(p, "Kanal kapatıldı.")
        self.ses_odalari.pop(kid, None)

    async def ses_ws(self, request):
        bilet = request.query.get("bilet", "")
        kayit = self.ses_biletleri.pop(bilet, None)
        if not kayit or time.monotonic() > kayit[2]:
            return web.json_response({"hata": "Bilet geçersiz. Kanala yeniden katıl."}, status=401)
        uid, kid, _ = kayit
        u = self.db.bir("SELECT * FROM kullanicilar WHERE id = ?", uid)
        k = self.db.bir("SELECT * FROM kanallar WHERE id = ?", kid)
        if not u or not k:
            raise web.HTTPNotFound()
        ws = web.WebSocketResponse(heartbeat=25, max_msg_size=256 * 1024)
        await ws.prepare(request)
        # aynı kişi başka bir kanalda/cihazda bağlıysa oradan çıkar
        for okid, oda in list(self.ses_odalari.items()):
            eski = oda.get(uid)
            if eski:
                await self._ses_at(eski, "Başka bir yerden sesli kanala katıldın.")
        oda = self.ses_odalari.setdefault(kid, {})
        if len(oda) >= SES_SINIR:
            await ws.send_str(json.dumps({"t": "atildi", "neden": "Kanal dolu."}))
            await ws.close()
            return ws
        p = SesKatilimci(ws, u, kid)
        oda[uid] = p
        s = self.db.bir("SELECT * FROM sunucular WHERE id = ?", k["sunucu_id"])
        await ws.send_str(json.dumps({
            "t": "hos", "ben": p.json(), "kanal": {"id": kid, "ad": k["ad"]}, "sunucu": s["ad"] if s else "",
            "kim": [x.json() for x in oda.values() if x.uid != uid], "ice": self.ice_sunuculari(), "aktarim": True,
            # bağlantı koparsa sayfa bununla aynı kanala yeniden bağlanır (10 dk geçerli, tek kullanımlık)
            "tekrar": self._bilet_ver(uid, kid, 600),
        }))
        await self._ses_yay(kid, {"t": "geldi", "k": p.json()}, haric=uid)
        try:
            async for m in ws:
                if m.type not in (WSMsgType.TEXT, WSMsgType.BINARY):
                    if m.type == WSMsgType.ERROR:
                        break
                    continue
                simdi = time.monotonic()
                if simdi - p.pencere > 1:
                    p.pencere, p.sayac = simdi, 0
                p.sayac += 1
                if p.sayac > 200:  # saniyede 200'den fazla mesaj: kötüye kullanım
                    break
                if m.type == WSMsgType.BINARY:
                    # aktarım: [1][ses verisi] → isteyenlere [1][gönderen id, 4 bayt][ses verisi]
                    veri = m.data
                    if not p.gonderiyor or not (2 <= len(veri) <= AKTARIM_PAKET) or veri[0] != 1:
                        continue
                    paket = b"\x01" + uid.to_bytes(4, "big") + veri[1:]
                    for r in list(oda.values()):
                        if r is not p and uid in r.aktar_iste and not r.ws.closed:
                            try:
                                await r.ws.send_bytes(paket)
                            except Exception:  # noqa: BLE001
                                pass
                    continue
                try:
                    d = json.loads(m.data)
                except ValueError:
                    continue
                if not isinstance(d, dict):
                    continue
                t = d.get("t")
                if t == "sinyal":
                    hedef = oda.get(d.get("kime")) if isinstance(d.get("kime"), int) else None
                    if hedef and not hedef.ws.closed:
                        await hedef.ws.send_str(json.dumps({"t": "sinyal", "kimden": uid, "veri": d.get("veri")}))
                elif t == "durum":
                    for anahtar in p.durum:
                        if anahtar in d:
                            p.durum[anahtar] = bool(d[anahtar])
                    await self._ses_yay(kid, {"t": "durum", "k": p.json()}, haric=uid)
                elif t == "aktarim":
                    idler = d.get("idler")
                    if isinstance(idler, list):
                        p.aktar_iste = {i for i in idler[:SES_SINIR] if isinstance(i, int) and i in oda and i != uid}
                        await self._aktarim_guncelle(kid)
                elif t == "ping":
                    await ws.send_str('{"t":"pong"}')
        finally:
            if self.ses_odalari.get(kid, {}).get(uid) is p:
                del self.ses_odalari[kid][uid]
                for r in self.ses_odalari[kid].values():
                    r.aktar_iste.discard(uid)
                if not self.ses_odalari[kid]:
                    del self.ses_odalari[kid]
                await self._ses_yay(kid, {"t": "gitti", "id": uid})
                await self._aktarim_guncelle(kid)
        return ws
