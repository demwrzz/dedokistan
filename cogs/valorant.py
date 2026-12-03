"""Valorant skin checker.

`.check <skin adı>` → skinin VP fiyatı, seviyesi, resmi ve varyantları.
Komut sadece adında `valorant-skin` geçen kanalda çalışır; bot bu kanalı
her sunucuda kendisi oluşturur (Kanalları Yönet izni gerekir).

Veri: valorant-api.com (anahtarsız).
Fiyat: HENRIK_API_KEY varsa HenrikDev store-offers'tan kesin fiyat,
yoksa skin seviyesine göre Riot'un standart fiyatı.
"""
from __future__ import annotations

import os
import re

import discord
from discord.ext import commands

from utils import RED, APIError, cut, num, yukleniyor_embed

KANAL_ADI = os.getenv("VALORANT_KANAL", "valorant-skin")
VAPI = "https://valorant-api.com/v1"

# Riot'un standart fiyatları (tier devName → (silah, bıçak))
STANDART_FIYAT = {
    "Select": (875, 1750),
    "Deluxe": (1275, 2550),
    "Premium": (1775, 3550),
    "Exclusive": (2175, 4350),
    "Ultra": (2475, 4950),
}
DEGISKEN = {"Exclusive", "Ultra"}  # bu seviyelerde fiyat skine göre değişebiliyor
TIER_EMOJI = {"Select": "🔵", "Deluxe": "🟢", "Premium": "🟣", "Exclusive": "🟠", "Ultra": "🟡"}


def _norm(s: str) -> str:
    s = (s or "").translate(str.maketrans("çğıöşüÇĞİÖŞÜI", "cgiosucgiosui")).lower()
    return re.sub(r"[^a-z0-9 ]", "", s).strip()


def kanal_mi(ch) -> bool:
    return isinstance(ch, discord.TextChannel) and KANAL_ADI in ch.name.lower()


class Valorant(commands.Cog, name="Valorant"):
    """Valorant skin fiyatları ve görselleri."""

    emoji = "🔫"
    sira = 2.5

    def __init__(self, bot):
        self.bot = bot

    # ------------------------------------------------------------------ #
    #                                 veri                               #
    # ------------------------------------------------------------------ #
    async def _skinler(self) -> list[dict]:
        tr = await self.bot.get(f"{VAPI}/weapons", params={"language": "tr-TR"}, cache=6 * 3600, timeout=30)
        en = await self.bot.get(f"{VAPI}/weapons", params={"language": "en-US"}, cache=6 * 3600, timeout=30)
        en_ad = {s["uuid"]: s["displayName"] for w in en.get("data", []) for s in w.get("skins", [])}
        en_silah = {w["uuid"]: w["displayName"] for w in en.get("data", [])}
        out = []
        for w in tr.get("data", []):
            bicak = "Melee" in (w.get("category") or "")
            for s in w.get("skins", []):
                ad_en = en_ad.get(s["uuid"], s["displayName"])
                if ad_en.startswith("Standard") or ad_en in ("Random Favorite Skin", en_silah.get(w["uuid"]), "Melee"):
                    continue
                levels = s.get("levels") or []
                chromas = s.get("chromas") or []
                video = next((l.get("streamedVideo") for l in reversed(levels) if l.get("streamedVideo")), None)
                ikon = s.get("displayIcon") or (levels[0].get("displayIcon") if levels else None) or (chromas[0].get("fullRender") if chromas else None)
                out.append({
                    "uuid": s["uuid"],
                    "tr": s["displayName"],
                    "en": ad_en,
                    "silah": w["displayName"],
                    "silah_en": en_silah.get(w["uuid"], w["displayName"]),
                    "bicak": bicak,
                    "tier": s.get("contentTierUuid"),
                    "ikon": ikon,
                    "seviye": len(levels),
                    "level1": levels[0]["uuid"] if levels else None,
                    "video": video,
                    "chromas": [
                        {"ad": c.get("displayName") or s["displayName"], "resim": c.get("fullRender") or c.get("displayIcon"), "swatch": c.get("swatch")}
                        for c in chromas if (c.get("fullRender") or c.get("displayIcon"))
                    ],
                    "n": _norm(s["displayName"]),
                    "n_en": _norm(ad_en),
                })
        return out

    async def _tierler(self) -> dict:
        d = await self.bot.get(f"{VAPI}/contenttiers", params={"language": "tr-TR"}, cache=24 * 3600)
        return {t["uuid"]: t for t in d.get("data", [])}

    async def _henrik_fiyatlar(self) -> dict[str, int]:
        key = os.getenv("HENRIK_API_KEY")
        if not key:
            return {}
        try:
            d = await self.bot.get(
                "https://api.henrikdev.xyz/valorant/v2/store-offers",
                headers={"Authorization": key}, cache=12 * 3600, retries=1,
            )
        except APIError:
            return {}
        fiyat: dict[str, int] = {}
        for o in (d.get("data") or {}).get("offers", []) if isinstance(d.get("data"), dict) else []:
            cost = o.get("cost")
            if isinstance(cost, dict):
                cost = next(iter(cost.values()), None)
            if not isinstance(cost, (int, float)):
                continue
            for k in ("offer_id", "skin_id", "content_id", "id"):
                if o.get(k):
                    fiyat[str(o[k]).lower()] = int(cost)
        return fiyat

    async def ara(self, sorgu: str) -> list[dict]:
        q = _norm(sorgu)
        if not q:
            return []
        tokens = q.split()
        sonuc = []
        for s in await self._skinler():
            for ad in (s["n"], s["n_en"]):
                if ad == q:
                    puan = 0
                elif ad.startswith(q):
                    puan = 1
                elif q in ad:
                    puan = 2
                elif all(t in ad for t in tokens):
                    puan = 3
                else:
                    continue
                sonuc.append((puan, len(ad), s))
                break
        sonuc.sort(key=lambda x: (x[0], x[1]))
        return [s for _, _, s in sonuc]

    async def fiyat(self, s: dict) -> dict:
        """Skin fiyat/seviye bilgisi (Discord ve mobil API ortak kullanır)."""
        tierler = await self._tierler()
        t = tierler.get(s["tier"] or "") or {}
        dev = t.get("devName")
        fiyatlar = await self._henrik_fiyatlar()
        kesin = fiyatlar.get((s["level1"] or "").lower()) or fiyatlar.get(s["uuid"].lower())
        if kesin:
            vp, yaklasik, metin = kesin, False, "Kesin fiyat (mağaza verisi)"
        elif dev in STANDART_FIYAT:
            vp = STANDART_FIYAT[dev][1 if s["bicak"] else 0]
            yaklasik = dev in DEGISKEN
            metin = "Seviyeye göre standart fiyat" + (" (bu seviyede skine göre değişebilir)" if yaklasik else "")
        else:
            vp, yaklasik, metin = None, False, "Battle Pass / etkinlik / ücretsiz skin"
        renk = 0xFF4655
        if t.get("highlightColor"):
            try:
                renk = int(t["highlightColor"][:6], 16)
            except ValueError:
                pass
        return {"vp": vp, "yaklasik": yaklasik, "not": metin, "tier": t.get("displayName") or dev,
                "tier_dev": dev, "tier_ikon": t.get("displayIcon"), "renk": renk, "_t": t}

    async def kart(self, s: dict, varyant: int = 0) -> discord.Embed:
        f = await self.fiyat(s)
        t, dev, renk = f["_t"] or None, f["tier_dev"], f["renk"]
        if f["vp"]:
            fiyat_txt = f"**{'~' if f['yaklasik'] else ''}{num(f['vp'])} VP**"
        else:
            fiyat_txt = "**Mağazada satılmıyor**"
        not_txt = f["not"]

        e = discord.Embed(title=f"🔫 {s['tr']}", color=renk)
        if s["en"] != s["tr"]:
            e.description = f"*{s['en']}*"
        e.add_field(name="💎 Fiyat", value=f"{fiyat_txt}\n-# {not_txt}", inline=True)
        e.add_field(name="🏷️ Seviye", value=f"{TIER_EMOJI.get(dev, '⚪')} {(t or {}).get('displayName') or dev or 'Yok'}", inline=True)
        e.add_field(name="🔧 Silah", value=s["silah"], inline=True)
        e.add_field(name="⬆️ Yükseltme", value=f"{s['seviye']} seviye", inline=True)
        e.add_field(name="🎨 Varyant", value=f"{len(s['chromas'])} renk", inline=True)

        resim = s["ikon"]
        if s["chromas"]:
            varyant %= len(s["chromas"])
            ch = s["chromas"][varyant]
            resim = ch["resim"] or resim
            if len(s["chromas"]) > 1:
                e.add_field(name="🖼️ Gösterilen", value=f"{varyant + 1}/{len(s['chromas'])} • {cut(ch['ad'], 80)}", inline=False)
            if ch.get("swatch"):
                e.set_thumbnail(url=ch["swatch"])
        elif t and t.get("displayIcon"):
            e.set_thumbnail(url=t["displayIcon"])
        if resim:
            e.set_image(url=resim)
        e.set_footer(text="Valorant Skin Checker • Veri: valorant-api.com", icon_url=(t or {}).get("displayIcon") or None)
        return e

    # ------------------------------------------------------------------ #
    #                                kanal                               #
    # ------------------------------------------------------------------ #
    async def kanal_kur(self, guild: discord.Guild) -> discord.TextChannel | None:
        for ch in guild.text_channels:
            if kanal_mi(ch):
                return ch
        if not guild.me.guild_permissions.manage_channels:
            return None
        try:
            ch = await guild.create_text_channel(
                f"🔫・{KANAL_ADI}",
                topic="Valorant skin fiyatı ve resmi için: .check <skin adı>  (örn: .check prime vandal)",
                reason="Valorant skin checker kanalı",
            )
        except discord.HTTPException:
            return None
        e = discord.Embed(
            title="🔫 Valorant Skin Checker",
            description=(
                "Bu kanalda herhangi bir Valorant skininin **VP fiyatını**, **seviyesini** ve **resmini** görebilirsin.\n\n"
                "**Kullanım:** `.check <skin adı>`\n"
                "**Örnekler:** `.check prime vandal` • `.check reaver` • `.check elderflame operator` • `.check karambit`\n\n"
                "🎨 Varyantları butonlarla gezebilir, benzer skinleri menüden seçebilirsin."
            ),
            color=0xFF4655,
        )
        try:
            m = await ch.send(embed=e)
            await m.pin()
        except discord.HTTPException:
            pass
        return ch

    @commands.Cog.listener()
    async def on_ready(self):
        for g in self.bot.guilds:
            await self.kanal_kur(g)

    @commands.Cog.listener()
    async def on_guild_join(self, guild: discord.Guild):
        await self.kanal_kur(guild)

    # ------------------------------------------------------------------ #
    #                               komutlar                             #
    # ------------------------------------------------------------------ #
    @commands.command(name="check", aliases=["skin", "vp", "skincheck"], brief="Valorant skin fiyatı ve resmi")
    @commands.guild_only()
    @commands.cooldown(3, 10, commands.BucketType.user)
    async def check(self, ctx: commands.Context, *, skin_adi: str):
        """Valorant skininin kaç VP olduğunu, seviyesini, resmini ve varyantlarını gösterir.
        **Sadece `valorant-skin` kanalında çalışır.** Örn: `.check prime vandal`"""
        if not kanal_mi(ctx.channel):
            ch = await self.kanal_kur(ctx.guild)
            yer = ch.mention if ch else f"`{KANAL_ADI}` adlı kanal"
            await ctx.reply(
                embed=discord.Embed(description=f"🔫 Bu komut sadece {yer} kanalında kullanılabilir.", color=RED),
                mention_author=False, delete_after=10,
            )
            try:
                await ctx.message.delete(delay=10)
            except discord.HTTPException:
                pass
            return

        msg = await ctx.send(embed=yukleniyor_embed(f"**{cut(skin_adi, 50)}** aranıyor... 🔫"))
        try:
            sonuc = await self.ara(skin_adi)
            if not sonuc:
                raise APIError(f"`{cut(skin_adi, 50)}` diye bir skin bulamadım. Silah adıyla birlikte yazmayı dene (örn: `prime vandal`).")
            e = await self.kart(sonuc[0])
        except APIError as ex:
            return await msg.edit(embed=discord.Embed(description=f"❌ {ex}", color=RED))
        view = SkinView(self, sonuc[0], sonuc[1:25], ctx.author.id)
        view.message = msg
        await msg.edit(embed=e, view=view)

    @commands.command(name="skinkanal", aliases=["valorantkanal"], brief="Skin checker kanalını kur")
    @commands.guild_only()
    @commands.has_permissions(manage_channels=True)
    async def skinkanal(self, ctx: commands.Context):
        """Valorant skin checker kanalını oluşturur (zaten varsa gösterir)."""
        ch = await self.kanal_kur(ctx.guild)
        if not ch:
            raise APIError("Kanalı oluşturamadım, bana **Kanalları Yönet** izni ver.")
        await ctx.send(f"✅ Skin checker kanalı: {ch.mention}")


class SkinView(discord.ui.View):
    def __init__(self, cog: Valorant, skin: dict, digerleri: list[dict], sahip: int):
        super().__init__(timeout=300)
        self.cog, self.skin, self.sahip = cog, skin, sahip
        self.varyant = 0
        self.message: discord.Message | None = None
        self.digerleri = digerleri
        self._kur()

    def _kur(self):
        self.clear_items()
        if len(self.skin["chromas"]) > 1:
            geri = discord.ui.Button(emoji="◀️", label="Varyant", style=discord.ButtonStyle.secondary, row=0)
            ileri = discord.ui.Button(emoji="▶️", label="Varyant", style=discord.ButtonStyle.secondary, row=0)
            geri.callback = self._yon(-1)
            ileri.callback = self._yon(1)
            self.add_item(geri)
            self.add_item(ileri)
        if self.skin.get("video"):
            self.add_item(discord.ui.Button(emoji="🎬", label="Videoyu izle", url=self.skin["video"], row=0))
        if self.digerleri:
            sec = discord.ui.Select(
                placeholder="🔎 Bunu mu demek istedin? Diğer sonuçlar...",
                options=[
                    discord.SelectOption(label=cut(s["tr"], 100), value=s["uuid"], description=cut(s["silah"] + (f" • {s['en']}" if s["en"] != s["tr"] else ""), 100))
                    for s in self.digerleri[:25]
                ],
                row=1,
            )
            sec.callback = self._sec
            self.sec = sec
            self.add_item(sec)

    def _yon(self, d: int):
        async def cb(inter: discord.Interaction):
            self.varyant = (self.varyant + d) % len(self.skin["chromas"])
            await inter.response.edit_message(embed=await self.cog.kart(self.skin, self.varyant), view=self)
        return cb

    async def _sec(self, inter: discord.Interaction):
        uuid = self.sec.values[0]
        yeni = next((s for s in self.digerleri if s["uuid"] == uuid), None)
        if not yeni:
            return await inter.response.defer()
        self.digerleri = [self.skin] + [s for s in self.digerleri if s["uuid"] != uuid]
        self.skin, self.varyant = yeni, 0
        self._kur()
        await inter.response.edit_message(embed=await self.cog.kart(self.skin), view=self)

    async def interaction_check(self, inter: discord.Interaction) -> bool:
        if inter.user.id != self.sahip:
            await inter.response.send_message("Bu arama senin değil, kendin `.check <skin>` yaz 😊", ephemeral=True)
            return False
        return True

    async def on_timeout(self):
        for item in self.children:
            if not getattr(item, "url", None):
                item.disabled = True
        if self.message:
            try:
                await self.message.edit(view=self)
            except discord.HTTPException:
                pass


async def setup(bot):
    await bot.add_cog(Valorant(bot))
