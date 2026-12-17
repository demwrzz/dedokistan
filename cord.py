"""DedokCord: sunucular, metin/ses kanalları ve sesli sohbet sinyalleşmesi.

`cogs/mobil.py` içindeki Mobil cog'u bu sınıftan türer; veritabanı ve oturum yardımcılarını oradan kullanır.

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
"""

ANA_DAVET = "dedokistan"          # herkesin otomatik üyesi olduğu ana sunucu
SES_SINIR = 10                    # bir sesli kanalda en fazla kişi (eşler arası örgü)
AKTARIM_PAKET = 2048               # sunucu üzerinden aktarılan bir ses paketinin en büyük boyutu (bayt)
SUNUCU_SAHIP_SINIR = 10
SUNUCU_UYE_SINIR = 50
KANAL_SINIR = 30
RENKLER = ("#6C5CE7", "#00B894", "#E17055", "#0984E3", "#E84393", "#FDCB6E", "#00CEC9", "#D63031")
TUR_ADI = {"metin": "metin", "ses": "ses"}


def ana_sunucu_kur(c: sqlite3.Connection) -> None:
    """Ana "Dedokistan" sunucusu ve kanalları yoksa oluşturur (eski yedek geri yüklendiğinde de çalışır)."""
    c.executescript(CORD_SEMA)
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


class CordMixin:
    """Mobil cog'una eklenen DedokCord uçları. self.db, self._giris_sart, self._govde, hata() kullanır."""

    def cord_baslat(self):
        self.kanal_olay: dict[int, asyncio.Event] = {}
        self.ses_odalari: dict[int, dict[int, SesKatilimci]] = {}
        self.ses_biletleri: dict[str, tuple[int, int, float]] = {}
        self.son_kanal_mesaj: dict[int, float] = {}

    def cord_yollari(self, r: web.UrlDispatcher):
        r.add_get("/api/sunucular", self.sunucular)
        r.add_post("/api/sunucular", self.sunucu_olustur)
        r.add_post("/api/sunucular/katil", self.sunucu_katil)
        r.add_get("/api/davet/{kod}", self.davet_bilgi)
        r.add_post("/api/sunucu/{id}", self.sunucu_islem)
        r.add_get("/api/sunucu/{id}/uyeler", self.sunucu_uyeler)
        r.add_post("/api/sunucu/{id}/kanallar", self.kanal_olustur)
        r.add_post("/api/kanal/{id}", self.kanal_islem)
        r.add_get("/api/kanal/{id}/mesajlar", self.kanal_mesajlar)
        r.add_post("/api/kanal/{id}/mesajlar", self.kanal_mesaj_gonder)
        r.add_post("/api/ses/bilet", self.ses_bilet)
        r.add_get("/api/ses/ws", self.ses_ws)
        r.add_get("/davet/{kod}", self.davet_yonlendir)

    # ------------------------------ yardımcı ---------------------------- #
    @property
    def ana_id(self) -> int:
        r = self.db.bir("SELECT id FROM sunucular WHERE davet = ?", ANA_DAVET)
        return r["id"] if r else -1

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
            raise web.HTTPNotFound(text='{"hata": "Sunucu bulunamadı."}', content_type="application/json")
        return s

    def _kanal(self, request, u) -> tuple[sqlite3.Row, sqlite3.Row]:
        try:
            kid = int(request.match_info["id"])
        except (KeyError, ValueError):
            raise web.HTTPNotFound()
        k = self.db.bir("SELECT * FROM kanallar WHERE id = ?", kid)
        if not k:
            raise web.HTTPNotFound(text='{"hata": "Kanal bulunamadı."}', content_type="application/json")
        s = self.db.bir("SELECT * FROM sunucular WHERE id = ?", k["sunucu_id"])
        if not s or not self._uye_mi(s["id"], u["id"]):
            raise web.HTTPNotFound(text='{"hata": "Kanal bulunamadı."}', content_type="application/json")
        return k, s

    @staticmethod
    def _yetkisiz():
        return web.json_response({"hata": "Bunu yalnızca sunucunun sahibi yapabilir."}, status=403)

    def _sahip_mi(self, s, u) -> bool:
        return s["sahip"] == u["id"]

    def _yeni_davet(self) -> str:
        while True:
            kod = "".join(secrets.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(7))
            if not self.db.bir("SELECT 1 FROM sunucular WHERE davet = ?", kod):
                return kod

    def _kanal_json(self, k) -> dict:
        d = {"id": k["id"], "ad": k["ad"], "tur": k["tur"], "global": k["ozel"] == "global"}
        if k["tur"] == "ses":
            d["ses"] = [p.json() for p in self.ses_odalari.get(k["id"], {}).values()]
        else:
            if k["ozel"] == "global":
                r = self.db.bir("SELECT MAX(id) m FROM mesajlar")
            else:
                r = self.db.bir("SELECT MAX(id) m FROM kanal_mesaj WHERE kanal_id = ?", k["id"])
            d["son"] = (r["m"] if r else None) or 0
        return d

    def _sunucu_json(self, s, uid: int) -> dict:
        ana = s["davet"] == ANA_DAVET
        if ana:
            uye = self.db.bir("SELECT COUNT(*) n FROM kullanicilar")["n"]
        else:
            uye = self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE sunucu_id = ?", s["id"])["n"]
        kanallar = self.db.q("SELECT * FROM kanallar WHERE sunucu_id = ? ORDER BY sira, id", s["id"])
        return {
            "id": s["id"], "ad": s["ad"], "ikon": s["ikon"], "renk": s["renk"], "davet": s["davet"],
            "sahip": s["sahip"] == uid, "ana": ana, "uye_sayisi": uye,
            "kanallar": [self._kanal_json(k) for k in kanallar],
        }

    def _kanal_haber(self, kid: int):
        olay = self.kanal_olay.pop(kid, None)
        if olay:
            olay.set()

    # ------------------------------ sunucular --------------------------- #
    async def sunucular(self, request):
        u = self._giris_sart(request)
        rows = self.db.q(
            "SELECT s.* FROM sunucular s WHERE s.davet = ? UNION "
            "SELECT s.* FROM sunucular s JOIN uyeler m ON m.sunucu_id = s.id WHERE m.kullanici_id = ?",
            ANA_DAVET, u["id"],
        )
        # ana sunucu en başta, diğerleri katılma sırasına göre
        sira = {r["sunucu_id"]: r["zaman"] for r in self.db.q("SELECT * FROM uyeler WHERE kullanici_id = ?", u["id"])}
        rows = sorted(rows, key=lambda s: (s["davet"] != ANA_DAVET, sira.get(s["id"], 0), s["id"]))
        return web.json_response({"sunucular": [self._sunucu_json(s, u["id"]) for s in rows]})

    async def sunucu_olustur(self, request):
        u = self._giris_sart(request)
        if not self._sinirla(request, 6, 3600):
            return web.json_response({"hata": "Çok fazla sunucu kurdun, biraz bekle."}, status=429)
        d = await self._govde(request)
        ad = re.sub(r"\s+", " ", str(d.get("ad", ""))).strip()[:40]
        if len(ad) < 2:
            return web.json_response({"hata": "Sunucu adı en az 2 karakter olmalı."}, status=400)
        ikon = str(d.get("ikon", "")).strip()[:8] or ad[0].upper()
        if self.db.bir("SELECT COUNT(*) n FROM sunucular WHERE sahip = ?", u["id"])["n"] >= SUNUCU_SAHIP_SINIR:
            return web.json_response({"hata": f"En fazla {SUNUCU_SAHIP_SINIR} sunucu kurabilirsin."}, status=400)
        if self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE kullanici_id = ?", u["id"])["n"] >= SUNUCU_UYE_SINIR:
            return web.json_response({"hata": f"En fazla {SUNUCU_UYE_SINIR} sunucuda olabilirsin."}, status=400)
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
            return web.json_response({"hata": "Davet geçersiz ya da süresi dolmuş."}, status=404)
        n = self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE sunucu_id = ?", s["id"])["n"]
        return web.json_response({"id": s["id"], "ad": s["ad"], "ikon": s["ikon"], "renk": s["renk"], "uye_sayisi": n})

    async def sunucu_katil(self, request):
        u = self._giris_sart(request)
        if not self._sinirla(request, 20, 600):
            return web.json_response({"hata": "Çok fazla deneme yaptın, biraz bekle."}, status=429)
        d = await self._govde(request)
        s = self._davet_coz(d.get("davet", ""))
        if not s:
            return web.json_response({"hata": "Davet kodu geçersiz."}, status=404)
        if not self._uye_mi(s["id"], u["id"]):
            if self.db.bir("SELECT COUNT(*) n FROM uyeler WHERE kullanici_id = ?", u["id"])["n"] >= SUNUCU_UYE_SINIR:
                return web.json_response({"hata": f"En fazla {SUNUCU_UYE_SINIR} sunucuda olabilirsin."}, status=400)
            self.db.yaz("INSERT INTO uyeler (sunucu_id, kullanici_id, zaman) VALUES (?,?,?)", s["id"], u["id"], int(time.time()))
        return web.json_response(self._sunucu_json(s, u["id"]))

    async def sunucu_islem(self, request):
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        d = await self._govde(request)
        islem = d.get("islem")
        if s["davet"] == ANA_DAVET:
            return web.json_response({"hata": "Ana sunucu değiştirilemez."}, status=400)
        if islem == "ayril":
            if self._sahip_mi(s, u):
                return web.json_response({"hata": "Sahibi olduğun sunucudan ayrılamazsın, silebilirsin."}, status=400)
            self.db.yaz("DELETE FROM uyeler WHERE sunucu_id = ? AND kullanici_id = ?", s["id"], u["id"])
            return web.json_response({"tamam": True})
        if not self._sahip_mi(s, u):
            return self._yetkisiz()
        if islem == "sil":
            kanallar = [k["id"] for k in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ?", s["id"])]
            for kid in kanallar:
                await self._ses_kanal_kapat(kid)
                self.db.yaz("DELETE FROM kanal_mesaj WHERE kanal_id = ?", kid)
            self.db.yaz("DELETE FROM kanallar WHERE sunucu_id = ?", s["id"])
            self.db.yaz("DELETE FROM uyeler WHERE sunucu_id = ?", s["id"])
            self.db.yaz("DELETE FROM sunucular WHERE id = ?", s["id"])
            return web.json_response({"tamam": True})
        if islem == "duzenle":
            ad = re.sub(r"\s+", " ", str(d.get("ad", s["ad"]))).strip()[:40]
            ikon = str(d.get("ikon", s["ikon"])).strip()[:8] or s["ikon"]
            if len(ad) < 2:
                return web.json_response({"hata": "Sunucu adı en az 2 karakter olmalı."}, status=400)
            self.db.yaz("UPDATE sunucular SET ad = ?, ikon = ? WHERE id = ?", ad, ikon, s["id"])
        elif islem == "davet_yenile":
            self.db.yaz("UPDATE sunucular SET davet = ? WHERE id = ?", self._yeni_davet(), s["id"])
        elif islem == "at":
            hedef = self.db.bir("SELECT id FROM kullanicilar WHERE ad = ?", str(d.get("kullanici", "")))
            if not hedef or hedef["id"] == u["id"]:
                return web.json_response({"hata": "Kullanıcı bulunamadı."}, status=404)
            self.db.yaz("DELETE FROM uyeler WHERE sunucu_id = ? AND kullanici_id = ?", s["id"], hedef["id"])
            for k in self.db.q("SELECT id FROM kanallar WHERE sunucu_id = ? AND tur = 'ses'", s["id"]):
                p = self.ses_odalari.get(k["id"], {}).get(hedef["id"])
                if p:
                    await self._ses_at(p, "Sunucudan çıkarıldın.")
        else:
            return web.json_response({"hata": "Bilinmeyen işlem."}, status=400)
        return web.json_response(self._sunucu_json(self.db.bir("SELECT * FROM sunucular WHERE id = ?", s["id"]), u["id"]))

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
        from cogs.mobil import kullanici_json  # döngüsel içe aktarmayı önlemek için burada
        simdi = int(time.time())
        return web.json_response({"uyeler": [{**kullanici_json(r, simdi), "sahip": r["id"] == s["sahip"]} for r in rows]})

    # ------------------------------ kanallar ---------------------------- #
    async def kanal_olustur(self, request):
        u = self._giris_sart(request)
        s = self._sunucu(request, u)
        if not self._sahip_mi(s, u):
            return self._yetkisiz()
        d = await self._govde(request)
        tur = d.get("tur") if d.get("tur") in TUR_ADI else "metin"
        ad = kanal_adi_duzelt(d.get("ad", ""), tur)
        if len(ad) < 1:
            return web.json_response({"hata": "Kanal adı boş olamaz."}, status=400)
        if self.db.bir("SELECT COUNT(*) n FROM kanallar WHERE sunucu_id = ?", s["id"])["n"] >= KANAL_SINIR:
            return web.json_response({"hata": f"Bir sunucuda en fazla {KANAL_SINIR} kanal olabilir."}, status=400)
        sira = (self.db.bir("SELECT MAX(sira) m FROM kanallar WHERE sunucu_id = ?", s["id"])["m"] or 0) + 1
        self.db.yaz("INSERT INTO kanallar (sunucu_id, ad, tur, sira) VALUES (?,?,?,?)", s["id"], ad, tur, sira)
        return web.json_response(self._sunucu_json(s, u["id"]))

    async def kanal_islem(self, request):
        u = self._giris_sart(request)
        k, s = self._kanal(request, u)
        if not self._sahip_mi(s, u):
            return self._yetkisiz()
        d = await self._govde(request)
        islem = d.get("islem")
        if islem == "sil":
            if self.db.bir("SELECT COUNT(*) n FROM kanallar WHERE sunucu_id = ?", s["id"])["n"] <= 1:
                return web.json_response({"hata": "Sunucunun son kanalı silinemez."}, status=400)
            await self._ses_kanal_kapat(k["id"])
            self.db.yaz("DELETE FROM kanal_mesaj WHERE kanal_id = ?", k["id"])
            self.db.yaz("DELETE FROM kanallar WHERE id = ?", k["id"])
        elif islem == "adlandir":
            ad = kanal_adi_duzelt(d.get("ad", ""), k["tur"])
            if not ad:
                return web.json_response({"hata": "Kanal adı boş olamaz."}, status=400)
            self.db.yaz("UPDATE kanallar SET ad = ? WHERE id = ?", ad, k["id"])
        else:
            return web.json_response({"hata": "Bilinmeyen işlem."}, status=400)
        return web.json_response(self._sunucu_json(s, u["id"]))

    # ------------------------------ mesajlar ---------------------------- #
    def _km_json(self, r, ben: int) -> dict:
        return {
            "id": r["id"], "yazar": r["ad"], "avatar": r["avatar"], "metin": r["metin"],
            "zaman": r["zaman"], "kaynak": "app", "ben": r["kullanici_id"] == ben,
        }

    def _km_sorgu(self, kid: int, sonra: int, artimli: bool = False) -> list:
        if sonra > 0 or artimli:
            return self.db.q(
                "SELECT m.*, k.ad, k.avatar FROM kanal_mesaj m JOIN kullanicilar k ON k.id = m.kullanici_id "
                "WHERE m.kanal_id = ? AND m.id > ? ORDER BY m.id LIMIT 100", kid, sonra,
            )
        return list(reversed(self.db.q(
            "SELECT m.*, k.ad, k.avatar FROM kanal_mesaj m JOIN kullanicilar k ON k.id = m.kullanici_id "
            "WHERE m.kanal_id = ? ORDER BY m.id DESC LIMIT 60", kid,
        )))

    async def kanal_mesajlar(self, request):
        u = self._giris_sart(request)
        k, _ = self._kanal(request, u)
        if k["ozel"] == "global":
            return await self.sohbet_al(request)
        if k["tur"] != "metin":
            return web.json_response({"mesajlar": []})
        try:
            sonra = int(request.query.get("sonra", "0"))
        except ValueError:
            sonra = 0
        try:
            bekle = min(max(float(request.query.get("bekle", "0")), 0), 30)
        except ValueError:
            bekle = 0
        # bekle verilmişse yalnızca "sonra"dan yeni mesajlar istenir (kanal boşken sonra=0 da olur)
        artimli = bekle > 0 and "sonra" in request.query
        rows = self._km_sorgu(k["id"], sonra, artimli)
        if artimli and not rows:
            olay = self.kanal_olay.setdefault(k["id"], asyncio.Event())
            try:
                await asyncio.wait_for(olay.wait(), bekle)
            except asyncio.TimeoutError:
                pass
            rows = self._km_sorgu(k["id"], sonra, True)
        return web.json_response({"mesajlar": [self._km_json(r, u["id"]) for r in rows]})

    async def kanal_mesaj_gonder(self, request):
        u = self._giris_sart(request)
        k, _ = self._kanal(request, u)
        if k["ozel"] == "global":
            return await self.sohbet_gonder(request)
        if k["tur"] != "metin":
            return web.json_response({"hata": "Sesli kanala yazı yazılamaz."}, status=400)
        d = await self._govde(request)
        metin = re.sub(r"\s+\n", "\n", str(d.get("metin", ""))).strip()[:1000]
        if not metin:
            return web.json_response({"hata": "Boş mesaj gönderilemez."}, status=400)
        simdi = time.monotonic()
        if simdi - self.son_kanal_mesaj.get(u["id"], 0) < .7:
            return web.json_response({"hata": "Çok hızlı yazıyorsun, yavaş ol. 🐢"}, status=429)
        self.son_kanal_mesaj[u["id"]] = simdi
        mid = self.db.yaz(
            "INSERT INTO kanal_mesaj (kanal_id, kullanici_id, metin, zaman) VALUES (?,?,?,?)",
            k["id"], u["id"], metin, int(time.time()),
        )
        self._kanal_haber(k["id"])
        r = self.db.bir(
            "SELECT m.*, k.ad, k.avatar FROM kanal_mesaj m JOIN kullanicilar k ON k.id = m.kullanici_id WHERE m.id = ?", mid,
        )
        return web.json_response(self._km_json(r, u["id"]))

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
