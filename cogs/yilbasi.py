"""Yılbaşı geri sayımı.

- Her sunucuda en üstte kilitli bir ses kanalı açar: "🎄 Yılbaşına 30 gün"
  Kanal adı kendini günceller (son gün saat, son saat dakika gösterir).
- 1 Ocak 00:00'da (Türkiye saati) @everyone atıp kutlama mesajı gönderir.
"""
from __future__ import annotations

import asyncio
import logging
import math
import os
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

import discord
from discord.ext import commands, tasks

from utils import APIError

log = logging.getLogger("dedokistan.yilbasi")
TZ = ZoneInfo("Europe/Istanbul")
ONEK = ("🎄 Yılbaşına", "🎉 Mutlu Yıllar")
KUTLAMA_KANALI = os.getenv("YILBASI_KANAL", "")  # boşsa sistem kanalı / genel


def simdi() -> datetime:
    return datetime.now(TZ)


def sonraki_yilbasi(t: datetime | None = None) -> datetime:
    t = t or simdi()
    return datetime(t.year + 1, 1, 1, tzinfo=TZ)


def kanal_adi(t: datetime | None = None) -> str:
    t = t or simdi()
    if t.month == 1 and t.day == 1:
        return f"🎉 Mutlu Yıllar {t.year}!"
    kalan = sonraki_yilbasi(t) - t
    saniye = kalan.total_seconds()
    if saniye > 86400:
        return f"🎄 Yılbaşına {kalan.days + (1 if kalan.seconds else 0)} gün"
    if saniye > 3600:
        return f"🎄 Yılbaşına {math.ceil(saniye / 3600)} saat"
    return f"🎄 Yılbaşına {max(1, math.ceil(saniye / 60))} dk"


def sayac_mi(ch) -> bool:
    return isinstance(ch, discord.VoiceChannel) and ch.name.startswith(ONEK)


class Yilbasi(commands.Cog, name="Yılbaşı"):
    """Yılbaşı geri sayımı ve kutlama."""

    emoji = "🎄"
    sira = 8.5

    def __init__(self, bot):
        self.bot = bot
        self.kutlama_gorevi: asyncio.Task | None = None
        self.sayac_dongusu.start()

    def cog_unload(self):
        self.sayac_dongusu.cancel()
        if self.kutlama_gorevi:
            self.kutlama_gorevi.cancel()

    # ------------------------------------------------------------------ #
    async def sayac_kur(self, guild: discord.Guild) -> discord.VoiceChannel | None:
        ad = kanal_adi()
        for ch in guild.voice_channels:
            if sayac_mi(ch):
                if ch.name != ad:
                    try:
                        await ch.edit(name=ad, reason="Yılbaşı sayacı")
                    except discord.HTTPException:
                        pass
                return ch
        if not guild.me.guild_permissions.manage_channels:
            return None
        try:
            ow = {
                guild.default_role: discord.PermissionOverwrite(connect=False, view_channel=True),
                guild.me: discord.PermissionOverwrite(connect=True, manage_channels=True, view_channel=True),
            }
            ch = await guild.create_voice_channel(ad, overwrites=ow, position=0, reason="Yılbaşı geri sayım kanalı")
            await ch.edit(position=0)
            return ch
        except discord.HTTPException as ex:
            log.warning("Sayaç kanalı açılamadı (%s): %s", guild.name, ex)
            return None

    @tasks.loop(minutes=10)
    async def sayac_dongusu(self):
        for g in self.bot.guilds:
            await self.sayac_kur(g)
            await asyncio.sleep(1)

    @sayac_dongusu.before_loop
    async def _hazir(self):
        await self.bot.wait_until_ready()
        if not self.kutlama_gorevi:
            self.kutlama_gorevi = asyncio.create_task(self._kutlama_bekle())

    @commands.Cog.listener()
    async def on_guild_join(self, guild: discord.Guild):
        await self.sayac_kur(guild)

    # ------------------------------------------------------------------ #
    def _kutlama_kanali(self, g: discord.Guild) -> discord.TextChannel | None:
        def yazabilir(c):
            p = c.permissions_for(g.me)
            return p.send_messages and p.view_channel

        if KUTLAMA_KANALI:
            for c in g.text_channels:
                if KUTLAMA_KANALI.lower() in c.name.lower() and yazabilir(c):
                    return c
        if g.system_channel and yazabilir(g.system_channel):
            return g.system_channel
        for isim in ("genel", "general", "sohbet", "chat"):
            for c in g.text_channels:
                if isim in c.name.lower() and yazabilir(c):
                    return c
        return next((c for c in g.text_channels if yazabilir(c)), None)

    def kutlama_embed(self, yil: int) -> discord.Embed:
        e = discord.Embed(
            title=f"🎄🎉 MERRY CHRISTMAS & MUTLU YILLAR {yil}! 🎉🎄",
            description=(
                "❄️ ☃️ ❄️ ☃️ ❄️ ☃️ ❄️ ☃️ ❄️\n\n"
                f"**{yil}** yılına hep birlikte girdik! 🥳\n"
                "Yeni yılın herkese **sağlık, mutluluk, bol kahkaha ve bol VP** getirmesini dileriz! 💎\n\n"
                "🎆 Geçen yıl burada olan herkese teşekkürler, iyi ki varsınız! 🎆\n\n"
                "🎁 🍾 🎇 🥂 🎊 🎅 🎁 🍾 🎇"
            ),
            color=0xC0392B,
        )
        e.set_footer(text=f"Dedokistan • {yil} 🎄")
        e.timestamp = discord.utils.utcnow()
        return e

    async def _zaten_atildi(self, ch: discord.TextChannel, yil: int) -> bool:
        try:
            async for m in ch.history(limit=50, after=datetime(yil, 1, 1, tzinfo=TZ) - timedelta(minutes=5)):
                if m.author.id == self.bot.user.id and m.embeds and f"MUTLU YILLAR {yil}" in (m.embeds[0].title or ""):
                    return True
        except discord.HTTPException:
            pass
        return False

    async def kutla(self, yil: int):
        for g in self.bot.guilds:
            ch = self._kutlama_kanali(g)
            if not ch or await self._zaten_atildi(ch, yil):
                continue
            try:
                m = await ch.send(
                    content="@everyone 🎄🎅🎉",
                    embed=self.kutlama_embed(yil),
                    allowed_mentions=discord.AllowedMentions(everyone=True),
                )
                for r in ("🎄", "🎉", "🥳", "🎆", "❤️"):
                    await m.add_reaction(r)
            except discord.HTTPException as ex:
                log.warning("Kutlama gönderilemedi (%s): %s", g.name, ex)
        # Kanal adını hemen "Mutlu Yıllar" yap
        for g in self.bot.guilds:
            await self.sayac_kur(g)

    async def _kutlama_bekle(self):
        while True:
            t = simdi()
            # Bot 1 Ocak'ın ilk saatinde açıldıysa ve mesaj atılmadıysa hemen at
            if t.month == 1 and t.day == 1 and t.hour == 0:
                await self.kutla(t.year)
            hedef = sonraki_yilbasi(t)
            log.info("Yılbaşı kutlaması için bekleniyor: %s", hedef.isoformat())
            await discord.utils.sleep_until(hedef)
            await self.kutla(hedef.year)
            await asyncio.sleep(120)

    # ------------------------------------------------------------------ #
    @commands.command(name="yilbasi", aliases=["yılbaşı", "christmas", "noel", "geri-sayim", "gerisayim"], brief="Yılbaşına ne kadar kaldı")
    async def yilbasi(self, ctx: commands.Context):
        """Yılbaşına kalan gün, saat, dakika ve saniye."""
        t = simdi()
        hedef = sonraki_yilbasi(t)
        if t.month == 1 and t.day == 1:
            return await ctx.send(embed=self.kutlama_embed(t.year))
        kalan = hedef - t
        s = int(kalan.total_seconds())
        g, s = divmod(s, 86400)
        sa, s = divmod(s, 3600)
        dk, sn = divmod(s, 60)
        e = discord.Embed(
            title=f"🎄 {hedef.year} Yılbaşına Geri Sayım",
            description=(
                f"# {g} gün {sa} saat {dk} dk {sn} sn\n"
                f"🎅 Yılbaşı: {discord.utils.format_dt(hedef, 'F')} ({discord.utils.format_dt(hedef, 'R')})\n\n"
                f"{'🎁' * min(10, max(1, 10 - g // 36))}"
            ),
            color=0x27AE60,
        )
        e.set_footer(text="1 Ocak 00:00'da @everyone ile kutlama yapılacak 🎉")
        await ctx.send(embed=e)

    @commands.command(name="yilbasikur", aliases=["sayackur"], brief="Yılbaşı sayaç kanalını kur")
    @commands.guild_only()
    @commands.has_permissions(manage_channels=True)
    async def yilbasikur(self, ctx: commands.Context):
        """En üste yılbaşı geri sayım kanalını oluşturur / düzeltir."""
        ch = await self.sayac_kur(ctx.guild)
        if not ch:
            raise APIError("Kanalı oluşturamadım, bana **Kanalları Yönet** izni ver.")
        try:
            await ch.edit(position=0)
        except discord.HTTPException:
            pass
        hedef = self._kutlama_kanali(ctx.guild)
        await ctx.send(
            f"✅ Sayaç kanalı: {ch.mention}\n🎉 1 Ocak kutlaması şu kanala atılacak: {hedef.mention if hedef else '❌ yazabileceğim kanal yok'}"
        )

    @commands.command(name="yilbasitest", hidden=True)
    @commands.guild_only()
    @commands.has_permissions(administrator=True)
    async def yilbasitest(self, ctx: commands.Context):
        """Kutlama mesajının önizlemesi (everyone atmaz)."""
        await ctx.send(content="(önizleme — 1 Ocak'ta burada @everyone olacak)", embed=self.kutlama_embed(sonraki_yilbasi().year))


async def setup(bot):
    await bot.add_cog(Yilbasi(bot))
