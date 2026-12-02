from __future__ import annotations

from datetime import timedelta

import discord
from discord.ext import commands

from utils import COLOR, GREEN, APIError


class Moderasyon(commands.Cog, name="Moderasyon"):
    """Sunucu yönetimi (yetki gerektirir)."""

    emoji = "🛡️"
    sira = 9

    def __init__(self, bot):
        self.bot = bot

    async def cog_check(self, ctx: commands.Context) -> bool:
        if ctx.guild is None:
            raise commands.NoPrivateMessage()
        return True

    @staticmethod
    def _ust_mu(ctx: commands.Context, uye: discord.Member) -> None:
        if uye == ctx.author:
            raise APIError("Kendine bunu yapamazsın. 😅")
        if uye == ctx.guild.owner or (ctx.author != ctx.guild.owner and uye.top_role >= ctx.author.top_role):
            raise APIError("Bu kişinin rolü seninkinden yüksek veya eşit.")
        if uye.top_role >= ctx.guild.me.top_role:
            raise APIError("Bu kişinin rolü benimkinden yüksek, işlem yapamam.")

    @commands.command(name="sil", aliases=["temizle", "purge", "clear"], brief="Mesaj sil (.sil 20)")
    @commands.has_permissions(manage_messages=True)
    @commands.bot_has_permissions(manage_messages=True)
    async def sil(self, ctx: commands.Context, adet: int = 10):
        """Kanaldaki son mesajları siler (en fazla 100)."""
        adet = max(1, min(adet, 100))
        silinen = await ctx.channel.purge(limit=adet + 1)
        await ctx.send(f"🧹 {len(silinen) - 1} mesaj silindi.", delete_after=4)

    @commands.command(name="at", aliases=["kick"], brief="Üyeyi at")
    @commands.has_permissions(kick_members=True)
    @commands.bot_has_permissions(kick_members=True)
    async def at(self, ctx: commands.Context, uye: discord.Member, *, sebep: str = "Sebep belirtilmedi"):
        """Üyeyi sunucudan atar."""
        self._ust_mu(ctx, uye)
        await uye.kick(reason=f"{ctx.author}: {sebep}")
        await ctx.send(embed=discord.Embed(description=f"👢 **{uye}** atıldı. Sebep: {sebep}", color=GREEN))

    @commands.command(name="yasakla", aliases=["ban"], brief="Üyeyi yasakla")
    @commands.has_permissions(ban_members=True)
    @commands.bot_has_permissions(ban_members=True)
    async def yasakla(self, ctx: commands.Context, uye: discord.Member, *, sebep: str = "Sebep belirtilmedi"):
        """Üyeyi sunucudan yasaklar."""
        self._ust_mu(ctx, uye)
        await uye.ban(reason=f"{ctx.author}: {sebep}", delete_message_seconds=0)
        await ctx.send(embed=discord.Embed(description=f"🔨 **{uye}** yasaklandı. Sebep: {sebep}", color=GREEN))

    @commands.command(name="yasakkaldir", aliases=["unban"], brief="Yasağı kaldır (ID ile)")
    @commands.has_permissions(ban_members=True)
    @commands.bot_has_permissions(ban_members=True)
    async def yasakkaldir(self, ctx: commands.Context, kullanici_id: int):
        """Kullanıcının yasağını ID ile kaldırır."""
        try:
            await ctx.guild.unban(discord.Object(id=kullanici_id))
        except discord.NotFound:
            raise APIError("Bu ID'ye sahip yasaklı kullanıcı yok.") from None
        await ctx.send(embed=discord.Embed(description=f"✅ <@{kullanici_id}> yasağı kaldırıldı.", color=GREEN))

    @commands.command(name="sustur", aliases=["timeout", "mute"], brief="Üyeyi sustur (.sustur @x 10)")
    @commands.has_permissions(moderate_members=True)
    @commands.bot_has_permissions(moderate_members=True)
    async def sustur(self, ctx: commands.Context, uye: discord.Member, dakika: int = 10, *, sebep: str = "Sebep belirtilmedi"):
        """Üyeyi belirtilen dakika boyunca susturur (zaman aşımı)."""
        self._ust_mu(ctx, uye)
        dakika = max(1, min(dakika, 40320))
        await uye.timeout(timedelta(minutes=dakika), reason=f"{ctx.author}: {sebep}")
        await ctx.send(embed=discord.Embed(description=f"🔇 **{uye}** {dakika} dakika susturuldu. Sebep: {sebep}", color=GREEN))

    @commands.command(name="susturkaldir", aliases=["unmute", "untimeout"], brief="Susturmayı kaldır")
    @commands.has_permissions(moderate_members=True)
    @commands.bot_has_permissions(moderate_members=True)
    async def susturkaldir(self, ctx: commands.Context, uye: discord.Member):
        """Üyenin susturmasını kaldırır."""
        await uye.timeout(None)
        await ctx.send(embed=discord.Embed(description=f"🔊 **{uye}** artık konuşabilir.", color=GREEN))

    @commands.command(name="yavasmod", aliases=["yavaşmod", "slowmode"], brief="Yavaş mod ayarla")
    @commands.has_permissions(manage_channels=True)
    @commands.bot_has_permissions(manage_channels=True)
    async def yavasmod(self, ctx: commands.Context, saniye: int = 0):
        """Kanala yavaş mod koyar. 0 = kapat."""
        saniye = max(0, min(saniye, 21600))
        await ctx.channel.edit(slowmode_delay=saniye)
        await ctx.send(embed=discord.Embed(description=f"🐢 Yavaş mod: **{saniye} sn**" if saniye else "🐇 Yavaş mod kapatıldı.", color=COLOR))


async def setup(bot):
    await bot.add_cog(Moderasyon(bot))
