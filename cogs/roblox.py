from __future__ import annotations

import asyncio
import time
import uuid

import discord
from discord.ext import commands

from utils import COLOR, RED, APIError, cut, num, short, yukleniyor_embed

# Explore API çalışmazsa kullanılacak popüler oyunların universe ID'leri.
# Bunların anlık oyuncu sayıları çekilip sıralanır.
YEDEK_OYUNLAR = [
    7436755782,  # Grow a Garden
    7709344486,  # Steal a Brainrot
    7326934954,  # 99 Nights in the Forest
    1686885941,  # Brookhaven
    994732206,   # Blox Fruits
    383310974,   # Adopt Me
    5203828273,  # Dress to Impress
    66654135,    # Murder Mystery 2
    703124385,   # Tower of Hell
    2440500124,  # DOORS
    601130232,   # Bee Swarm Simulator
    111958650,   # Arsenal
    245662005,   # Jailbreak
    1008451066,  # Da Hood
    4777817887,  # Blade Ball
    3317771874,  # Pet Simulator 99
    65241,       # Natural Disaster Survival
    735030788,   # Royale High
    3260590327,  # Tower Defense Simulator
    4924922222,  # Fisch / diğer
]


def png_sinirlari(veri: bytes) -> dict | None:
    """RGBA PNG'de görünen (saydam olmayan) bölgenin sınırları, 0-1 arası.
    Avatarın kafasının nerede olduğunu bulmak için: {sol, sag, ust, alt, kafa_x}."""
    import struct
    import zlib

    if veri[:8] != b"\x89PNG\r\n\x1a\n":
        return None
    i, idat, gen = 8, b"", None
    while i < len(veri):
        n, tur = struct.unpack(">I4s", veri[i:i + 8])
        govde = veri[i + 8:i + 8 + n]
        if tur == b"IHDR":
            gen, yuk, derinlik, renk, _, _, aralik = struct.unpack(">IIBBBBB", govde)
            if derinlik != 8 or renk not in (4, 6) or aralik:  # gri+alfa ya da RGBA
                return None
        elif tur == b"IDAT":
            idat += govde
        elif tur == b"IEND":
            break
        i += 12 + n
    if not gen:
        return None
    ham = zlib.decompress(idat)
    bpp = 4 if renk == 6 else 2
    satir = gen * bpp
    onceki = bytearray(satir)
    alfa: list[bytearray] = []
    p = 0
    for _ in range(yuk):
        f = ham[p]; s = bytearray(ham[p + 1:p + 1 + satir]); p += 1 + satir
        for x in range(satir):
            a = s[x - bpp] if x >= bpp else 0
            b = onceki[x]
            c = onceki[x - bpp] if x >= bpp else 0
            if f == 1: s[x] = (s[x] + a) & 255
            elif f == 2: s[x] = (s[x] + b) & 255
            elif f == 3: s[x] = (s[x] + ((a + b) >> 1)) & 255
            elif f == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                s[x] = (s[x] + (a if pa <= pb and pa <= pc else b if pb <= pc else c)) & 255
        alfa.append(s[bpp - 1::bpp]); onceki = s
    satirlar = {}
    for y in range(yuk):
        xs = [x for x in range(gen) if alfa[y][x] > 40]
        if xs:
            satirlar[y] = (xs[0], xs[-1])
    if not satirlar:
        return None
    ust, alt = min(satirlar), max(satirlar)
    boy = max(1, alt - ust)
    # Kafa genişliği: üst %15'lik bölgedeki satırların ortanca genişliği
    ustler = sorted(b - a for y, (a, b) in satirlar.items() if y <= ust + boy * 0.15)
    kafa_g = ustler[len(ustler) // 2] if ustler else boy * 0.25
    # Boyun/omuz çizgisi: genişliğin kafanın ~1,6 katına sıçradığı ilk satır
    boyun = next((y for y in range(int(ust + boy * 0.08), alt) if y in satirlar and satirlar[y][1] - satirlar[y][0] > kafa_g * 1.6),
                 int(ust + boy * 0.28))
    kafa = [(a + b) / 2 for y, (a, b) in satirlar.items() if ust <= y < boyun]
    return {"sol": min(a for a, _ in satirlar.values()) / gen, "sag": max(b for _, b in satirlar.values()) / gen,
            "ust": ust / yuk, "alt": alt / yuk, "boyun": boyun / yuk, "kafa_g": kafa_g / gen,
            "kafa_x": (sum(kafa) / len(kafa) / gen) if kafa else 0.5}


class Roblox(commands.Cog, name="Roblox"):
    """Roblox oyunları ve kullanıcıları."""

    emoji = "🎮"
    sira = 2

    def __init__(self, bot):
        self.bot = bot
        self._sinir_onbellek: dict[str, dict | None] = {}

    # ------------------------------------------------------------------ #
    async def _explore_oyunlar(self) -> list[int]:
        sid = str(uuid.uuid4())
        base = "https://apis.roblox.com/explore-api/v1"
        params = {"sessionId": sid, "device": "computer", "country": "all", "cpuCores": "8"}
        try:
            data = await self.bot.get(f"{base}/get-sort-content", params={**params, "sortId": "top-playing-now"})
            games = data.get("games") or []
            if games:
                return [g["universeId"] for g in games if g.get("universeId")]
        except APIError:
            pass
        try:
            data = await self.bot.get(f"{base}/get-sorts", params=params)
            for s in data.get("sorts", []):
                key = f"{s.get('sortId', '')} {s.get('sortDisplayName', '')}".lower()
                if "playing" in key and s.get("games"):
                    return [g["universeId"] for g in s["games"] if g.get("universeId")]
        except APIError:
            pass
        return []

    async def _detaylar(self, ids: list[int]) -> list[dict]:
        out: list[dict] = []
        for i in range(0, len(ids), 50):
            part = ids[i : i + 50]
            data = await self.bot.get(
                "https://games.roblox.com/v1/games", params={"universeIds": ",".join(map(str, part))}
            )
            out.extend(data.get("data", []))
        return out

    async def _resimler(self, ids: list[int]) -> tuple[dict, dict]:
        ids_s = ",".join(map(str, ids))
        icons, banners = {}, {}
        try:
            d = await self.bot.get(
                "https://thumbnails.roblox.com/v1/games/icons",
                params={"universeIds": ids_s, "size": "512x512", "format": "Png", "isCircular": "false", "returnPolicy": "PlaceHolder"},
            )
            icons = {x["targetId"]: x.get("imageUrl") for x in d.get("data", [])}
        except APIError:
            pass
        try:
            d = await self.bot.get(
                "https://thumbnails.roblox.com/v1/games/multiget/thumbnails",
                params={"universeIds": ids_s, "countPerUniverse": "1", "size": "768x432", "format": "Png", "isCircular": "false", "defaults": "true"},
            )
            for x in d.get("data", []):
                th = x.get("thumbnails") or []
                if th and th[0].get("imageUrl"):
                    banners[x["universeId"]] = th[0]["imageUrl"]
        except APIError:
            pass
        return icons, banners

    # ------------------------------------------------------------------ #
    async def top_veri(self) -> tuple[list[dict], dict, dict]:
        """En çok oynanan 10 oyun + ikon ve kapak resimleri (Discord ve mobil API ortak)."""
        ids = await self._explore_oyunlar()
        if not ids:
            ids = YEDEK_OYUNLAR
        ids = list(dict.fromkeys(ids))[:40]
        games = await self._detaylar(ids)
        if not games:
            raise APIError("Roblox'tan oyun listesi alınamadı, biraz sonra tekrar dene.")
        games.sort(key=lambda g: g.get("playing") or 0, reverse=True)
        games = games[:10]
        icons, banners = await self._resimler([g["id"] for g in games])
        return games, icons, banners

    async def top_liste(self) -> tuple[str, list[discord.Embed], list[dict]]:
        games, icons, banners = await self.top_veri()

        toplam = sum(g.get("playing") or 0 for g in games)
        enfazla = max(games[0].get("playing") or 1, 1)
        embeds = []
        madalya = {1: "🥇", 2: "🥈", 3: "🥉"}
        renk = {1: 0xF1C40F, 2: 0xBDC3C7, 3: 0xCD7F32}
        for i, g in enumerate(games, 1):
            oran = (g.get("playing") or 0) / enfazla
            bar = "🟩" * max(1, round(oran * 10)) + "⬛" * (10 - max(1, round(oran * 10)))
            e = discord.Embed(
                title=f"{madalya.get(i, f'#{i}')} {g.get('name', '?')}",
                url=f"https://www.roblox.com/games/{g.get('rootPlaceId')}",
                color=renk.get(i, COLOR),
                description=(
                    f"👥 **{num(g.get('playing'))}** kişi oynuyor\n{bar}\n"
                    f"👁️ {short(g.get('visits'))} ziyaret  •  ⭐ {short(g.get('favoritedCount'))} favori\n"
                    f"🛠️ {(g.get('creator') or {}).get('name', '?')}"
                ),
            )
            icon = icons.get(g["id"])
            if icon:
                e.set_thumbnail(url=icon)
            img = banners.get(g["id"]) or icon
            if img:
                e.set_image(url=img)
            embeds.append(e)
        embeds[-1].set_footer(text=f"Bu 10 oyunda toplam {num(toplam)} oyuncu • Detay için aşağıdan seç")
        embeds[-1].timestamp = discord.utils.utcnow()
        return "🎮 **Roblox'ta şu an en çok oynanan 10 oyun**", embeds, games

    async def oyun_karti(self, uid: int) -> discord.Embed:
        g = (await self._detaylar([uid]))[0]
        icons, banners = await self._resimler([uid])
        e = discord.Embed(
            title=f"🎮 {g.get('name')}",
            url=f"https://www.roblox.com/games/{g.get('rootPlaceId')}",
            description=cut(g.get("description"), 500),
            color=COLOR,
        )
        e.add_field(name="👥 Aktif", value=num(g.get("playing")))
        e.add_field(name="👁️ Ziyaret", value=num(g.get("visits")))
        e.add_field(name="⭐ Favori", value=num(g.get("favoritedCount")))
        e.add_field(name="🛠️ Yapımcı", value=(g.get("creator") or {}).get("name", "?"))
        e.add_field(name="🎯 Tür", value=g.get("genre") or "-")
        e.add_field(name="🧍 Sunucu kapasitesi", value=str(g.get("maxPlayers", "?")))
        if g.get("created"):
            e.add_field(name="📅 Oluşturulma", value=g["created"][:10])
        if g.get("updated"):
            e.add_field(name="🔄 Güncelleme", value=g["updated"][:10])
        if icons.get(uid):
            e.set_thumbnail(url=icons[uid])
        if banners.get(uid):
            e.set_image(url=banners[uid])
        return e

    @commands.command(name="roblox", aliases=["rbx", "robloxtop"], brief="En çok oynanan 10 Roblox oyunu")
    @commands.cooldown(1, 10, commands.BucketType.channel)
    async def roblox(self, ctx: commands.Context):
        """Roblox'ta şu an en çok oynanan aktif 10 oyunu resimleriyle gösterir.
        Alttaki menüden bir oyun seçip detayını açabilir, 🔄 ile listeyi yenileyebilirsin."""
        msg = await ctx.send(embed=yukleniyor_embed("Roblox sunucularından en popüler oyunlar çekiliyor... 🎮"))
        try:
            content, embeds, games = await self.top_liste()
        except APIError as ex:
            return await msg.edit(embed=discord.Embed(description=f"❌ {ex}", color=RED))
        view = RobloxView(self, games)
        view.message = msg
        await msg.edit(content=content, embeds=embeds, view=view)

    @commands.command(name="robloxoyun", aliases=["rbxoyun", "rgame"], brief="Roblox oyunu ara")
    async def robloxoyun(self, ctx: commands.Context, *, isim: str):
        """Roblox'ta isme göre oyun arar ve bilgilerini gösterir."""
        async with ctx.typing():
            data = await self.bot.get(
                "https://apis.roblox.com/search-api/omni-search",
                params={"searchQuery": isim, "sessionId": str(uuid.uuid4()), "pageType": "all"},
            )
            uid = None
            for grp in data.get("searchResults", []):
                for c in grp.get("contents", []):
                    if c.get("universeId"):
                        uid = c["universeId"]
                        break
                if uid:
                    break
            if not uid:
                raise APIError("Bu isimde Roblox oyunu bulunamadı.")
            e = await self.oyun_karti(uid)
        await ctx.send(embed=e)

    async def kullanici_veri(self, kullanici_adi: str) -> dict | None:
        """Tam kullanıcı adıyla profil; yoksa None."""
        d = await self.bot.post(
            "https://users.roblox.com/v1/usernames/users",
            json={"usernames": [kullanici_adi], "excludeBannedUsers": False},
        )
        if not d.get("data"):
            return None
        uid = d["data"][0]["id"]
        u = await self.bot.get(f"https://users.roblox.com/v1/users/{uid}", cache=300)

        async def say(url):
            try:
                return (await self.bot.get(url, cache=300)).get("count")
            except APIError:
                return None

        arkadas, takipci, takip = await asyncio.gather(
            say(f"https://friends.roblox.com/v1/users/{uid}/friends/count"),
            say(f"https://friends.roblox.com/v1/users/{uid}/followers/count"),
            say(f"https://friends.roblox.com/v1/users/{uid}/followings/count"),
        )
        avatar = (await self.avatarlar([uid], "avatar", "420x420")).get(uid)
        kafa = (await self.avatarlar([uid])).get(uid)
        return {
            "id": uid, "ad": u.get("name"), "gorunen": u.get("displayName"), "aciklama": u.get("description") or "",
            "katilim": (u.get("created") or "")[:10], "banli": bool(u.get("isBanned")), "dogrulanmis": bool(u.get("hasVerifiedBadge")),
            "arkadas": arkadas, "takipci": takipci, "takip": takip, "avatar": avatar, "kafa": kafa,
            "link": f"https://www.roblox.com/users/{uid}/profile",
        }

    async def avatarlar(self, ids: list[int], tur: str = "avatar-headshot", boyut: str = "150x150") -> dict[int, str]:
        if not ids:
            return {}
        try:
            a = await self.bot.get(
                f"https://thumbnails.roblox.com/v1/users/{tur}",
                params={"userIds": ",".join(map(str, ids)), "size": boyut, "format": "Png", "isCircular": "false"}, cache=600,
            )
            return {x["targetId"]: x.get("imageUrl") for x in a.get("data") or [] if x.get("imageUrl")}
        except APIError:
            return {}

    async def kullanici_ara(self, sorgu: str) -> list[dict]:
        """Kullanıcı adına benzeyenleri arar (en fazla 10)."""
        try:
            d = await self.bot.get("https://users.roblox.com/v1/users/search", params={"keyword": sorgu, "limit": 10}, cache=300)
        except APIError:
            return []
        liste = d.get("data") or []
        kafalar = await self.avatarlar([x["id"] for x in liste])
        return [{"id": x["id"], "ad": x.get("name"), "gorunen": x.get("displayName"), "dogrulanmis": bool(x.get("hasVerifiedBadge")),
                 "kafa": kafalar.get(x["id"])} for x in liste]

    # ------------------------------ limitedlar ------------------------------ #
    # Rolimons alanları: [ad, kısaltma, rap, değer, varsayılan değer, talep, eğilim, projected, hyped, nadir]
    TALEP = {0: "Çok düşük", 1: "Düşük", 2: "Normal", 3: "Yüksek", 4: "Çok yüksek"}
    EGILIM = {0: "Düşüyor", 1: "Dengesiz", 2: "Sabit", 3: "Yükseliyor", 4: "Dalgalı"}
    TURLER = {
        8: "Şapka", 41: "Saç", 42: "Yüz aksesuarı", 43: "Boyun", 44: "Omuz", 45: "Ön", 46: "Sırt", 47: "Bel",
        18: "Yüz", 19: "Gear", 17: "Kafa", 11: "Gömlek", 12: "Pantolon", 2: "T-Shirt",
    }

    async def limitedlar(self) -> list[dict]:
        """Tüm limitedlar (Rolimons), 5 dk önbellekli."""
        d = await self.bot.get("https://www.rolimons.com/itemapi/itemdetails", cache=300)
        out = []
        for i, v in (d.get("items") or {}).items():
            ad, kisa, rap, deger, varsayilan, talep, egilim, projected, hyped, nadir = (list(v) + [-1] * 10)[:10]
            out.append({
                "id": int(i), "ad": ad, "kisa": kisa or "", "rap": rap if rap and rap > 0 else 0,
                "deger": varsayilan if varsayilan and varsayilan > 0 else (rap or 0),
                "degerli": bool(deger and deger > 0),  # Rolimons'un elle belirlediği değer var mı
                "talep": self.TALEP.get(talep), "egilim": self.EGILIM.get(egilim),
                "projected": projected == 1, "hyped": hyped == 1, "nadir": nadir == 1,
            })
        return out

    async def esya_resimleri(self, ids: list[int], boyut: str = "150x150") -> dict[int, str]:
        out: dict[int, str] = {}
        for p in range(0, len(ids), 100):
            parca = ids[p:p + 100]
            try:
                a = await self.bot.get("https://thumbnails.roblox.com/v1/assets",
                                       params={"assetIds": ",".join(map(str, parca)), "size": boyut, "format": "Png"}, cache=3600)
                out.update({x["targetId"]: x.get("imageUrl") for x in a.get("data") or [] if x.get("imageUrl")})
            except APIError:
                pass
        return out

    async def limited_detay(self, aid: int) -> dict:
        liste = {x["id"]: x for x in await self.limitedlar()}
        temel = liste.get(aid)
        if not temel:
            raise APIError("Bu eşya bir limited değil.")

        async def guvenli(url, **kw):
            try:
                return await self.bot.get(url, **kw)
            except APIError:
                return {}

        det, satis, resim = await asyncio.gather(
            guvenli(f"https://economy.roblox.com/v2/assets/{aid}/details", cache=3600),
            guvenli(f"https://economy.roblox.com/v1/assets/{aid}/resale-data", cache=600),
            self.esya_resimleri([aid], "420x420"),
        )
        gecmis = sorted(
            ({"t": x.get("date", "")[:10], "f": x.get("value")} for x in satis.get("priceDataPoints") or [] if x.get("value")),
            key=lambda x: x["t"],
        )
        tur = det.get("AssetTypeId")
        esya_sinir = None
        if resim.get(aid):
            esya_sinir = self._sinir_onbellek.get(resim[aid])
            if esya_sinir is None:
                try:
                    esya_sinir = await asyncio.to_thread(png_sinirlari, await self.bot.get(resim[aid], raw=True))
                    self._sinir_onbellek[resim[aid]] = esya_sinir
                except Exception:
                    esya_sinir = None
        return {**temel,
                "resim": resim.get(aid), "sinir": esya_sinir, "tur": tur, "tur_ad": self.TURLER.get(tur, "Eşya"),
                "aciklama": (det.get("Description") or "")[:600], "olusturma": (det.get("Created") or "")[:10],
                "orijinal": det.get("PriceInRobux"), "satis": satis.get("sales"), "kalan": satis.get("numberRemaining"),
                "stok": satis.get("assetStock"), "ort_fiyat": satis.get("recentAveragePrice"), "gecmis": gecmis[-180:],
                "link": f"https://www.roblox.com/catalog/{aid}",
                "rolimons": f"https://www.rolimons.com/item/{aid}"}

    async def avatar_veri(self, kullanici_adi: str) -> dict | None:
        """Kullanıcının tam boy avatarı + avatarın resimdeki yeri (aksesuar yerleştirmek için)."""
        d = await self.bot.post("https://users.roblox.com/v1/usernames/users",
                                json={"usernames": [kullanici_adi], "excludeBannedUsers": True})
        if not d.get("data"):
            return None
        u = d["data"][0]
        uid = u["id"]
        resim = (await self.avatarlar([uid], "avatar", "420x420")).get(uid)
        try:
            av = await self.bot.get(f"https://avatar.roblox.com/v1/users/{uid}/avatar", cache=300)
        except APIError:
            av = {}
        sinir = self._sinir_onbellek.get(resim) if resim else None
        if resim and sinir is None:
            try:
                sinir = await asyncio.to_thread(png_sinirlari, await self.bot.get(resim, raw=True))
                if len(self._sinir_onbellek) > 300:
                    self._sinir_onbellek.clear()
                self._sinir_onbellek[resim] = sinir
            except Exception:
                sinir = None
        return {"id": uid, "ad": u.get("name"), "gorunen": u.get("displayName"), "resim": resim,
                "tip": av.get("playerAvatarType") or "R15", "sinir": sinir,
                "esyalar": [{"id": a["id"], "ad": a.get("name"), "tur": (a.get("assetType") or {}).get("id")}
                            for a in av.get("assets") or []]}

    @commands.command(name="robloxuser", aliases=["rbxuser", "robloxkullanici", "rkullanici"], brief="Roblox profili")
    async def robloxuser(self, ctx: commands.Context, kullanici_adi: str):
        """Roblox kullanıcısının profil bilgilerini ve avatarını gösterir."""
        async with ctx.typing():
            k = await self.kullanici_veri(kullanici_adi)
            if not k:
                benzer = await self.kullanici_ara(kullanici_adi)
                ek = ("\nBunu mu demek istedin: " + ", ".join(f"`{x['ad']}`" for x in benzer[:5])) if benzer else ""
                raise APIError("Böyle bir Roblox kullanıcısı yok." + ek)
            uid, avatar = k["id"], k["avatar"]
            u = {"displayName": k["gorunen"], "name": k["ad"], "description": k["aciklama"], "created": k["katilim"],
                 "isBanned": k["banli"], "hasVerifiedBadge": k["dogrulanmis"]}
            arkadas, takipci, takip = k["arkadas"], k["takipci"], k["takip"]

        e = discord.Embed(
            title=f"{u.get('displayName')} (@{u.get('name')})",
            url=f"https://www.roblox.com/users/{uid}/profile",
            description=cut(u.get("description"), 500) if u.get("description") else None,
            color=COLOR,
        )
        e.add_field(name="🆔 ID", value=str(uid))
        e.add_field(name="📅 Katılım", value=(u.get("created") or "?")[:10])
        e.add_field(name="🚫 Banlı", value="Evet" if u.get("isBanned") else "Hayır")
        e.add_field(name="🤝 Arkadaş", value=num(arkadas))
        e.add_field(name="👥 Takipçi", value=num(takipci))
        e.add_field(name="➡️ Takip", value=num(takip))
        if u.get("hasVerifiedBadge"):
            e.set_footer(text="✔️ Doğrulanmış hesap")
        if avatar:
            e.set_image(url=avatar)
        await ctx.send(embed=e)


class RobloxView(discord.ui.View):
    def __init__(self, cog: Roblox, games: list[dict]):
        super().__init__(timeout=300)
        self.cog = cog
        self.message: discord.Message | None = None
        self.son_yenileme = 0.0
        self._menu_kur(games)

    def _menu_kur(self, games: list[dict]):
        for item in list(self.children):
            if isinstance(item, discord.ui.Select):
                self.remove_item(item)
        sec = discord.ui.Select(
            placeholder="🔎 Detayını görmek istediğin oyunu seç...",
            options=[
                discord.SelectOption(label=cut(g.get("name", "?"), 100), value=str(g["id"]), emoji=["🥇", "🥈", "🥉"][i] if i < 3 else "🎮", description=f"{num(g.get('playing'))} kişi oynuyor")
                for i, g in enumerate(games[:25])
            ],
            row=0,
        )
        sec.callback = self._sec
        self.sec = sec
        self.add_item(sec)

    async def _sec(self, inter: discord.Interaction):
        await inter.response.defer(ephemeral=True, thinking=True)
        try:
            e = await self.cog.oyun_karti(int(self.sec.values[0]))
        except APIError as ex:
            return await inter.followup.send(f"❌ {ex}", ephemeral=True)
        await inter.followup.send(embed=e, ephemeral=True)

    @discord.ui.button(emoji="🔄", label="Yenile", style=discord.ButtonStyle.success, row=1)
    async def yenile(self, inter: discord.Interaction, button: discord.ui.Button):
        if time.monotonic() - self.son_yenileme < 30:
            return await inter.response.send_message("⏳ Liste az önce yenilendi, 30 saniye bekle.", ephemeral=True)
        self.son_yenileme = time.monotonic()
        button.disabled = True
        button.label = "Yenileniyor..."
        await inter.response.edit_message(view=self)
        try:
            content, embeds, games = await self.cog.top_liste()
            self._menu_kur(games)
        except APIError as ex:
            content, embeds = None, None
            await inter.followup.send(f"❌ {ex}", ephemeral=True)
        button.disabled = False
        button.label = "Yenile"
        kw = {"view": self}
        if embeds:
            kw.update(content=content, embeds=embeds)
        await inter.edit_original_response(**kw)

    async def on_timeout(self):
        for item in self.children:
            item.disabled = True
        if self.message:
            try:
                await self.message.edit(view=self)
            except discord.HTTPException:
                pass


async def setup(bot):
    await bot.add_cog(Roblox(bot))
