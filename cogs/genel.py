from __future__ import annotations

import platform
import time
from datetime import timedelta

import discord
from discord.ext import commands

from utils import COLOR, num


class Genel(commands.Cog, name="Genel"):
    """Bot, sunucu ve kullanıcı bilgileri."""

    emoji = "⭐"
    sira = 1

    def __init__(self, bot):
        self.bot = bot

    @commands.command(name="ping", aliases=["gecikme"], brief="Botun gecikmesi")
    async def ping(self, ctx: commands.Context):
        """Botun Discord'a olan gecikmesini gösterir."""
        t = time.perf_counter()
        msg = await ctx.send("🏓 Ölçülüyor...")
        api = (time.perf_counter() - t) * 1000
        await msg.edit(content=f"🏓 Pong! WebSocket: **{self.bot.latency * 1000:.0f} ms** • Mesaj: **{api:.0f} ms**")

    @commands.command(name="botbilgi", aliases=["bot", "uptime", "istatistik"], brief="Bot istatistikleri")
    async def botbilgi(self, ctx: commands.Context):
        """Botun ne kadar süredir açık olduğu, sunucu sayısı vb."""
        up = timedelta(seconds=int(time.time() - self.bot.started_at))
        e = discord.Embed(title=f"🤖 {self.bot.user.name}", color=COLOR)
        e.add_field(name="⏱️ Açık kalma", value=str(up))
        e.add_field(name="🏠 Sunucu", value=num(len(self.bot.guilds)))
        e.add_field(name="👥 Kullanıcı", value=num(sum(g.member_count or 0 for g in self.bot.guilds)))
        e.add_field(name="⌨️ Komut", value=str(len([c for c in self.bot.commands if not c.hidden])))
        e.add_field(name="🏓 Gecikme", value=f"{self.bot.latency * 1000:.0f} ms")
        e.add_field(name="🐍 Python / discord.py", value=f"{platform.python_version()} / {discord.__version__}")
        e.set_thumbnail(url=self.bot.user.display_avatar.url)
        await ctx.send(embed=e)

    @commands.command(name="davet", aliases=["invite"], brief="Botu sunucuna ekle")
    async def davet(self, ctx: commands.Context):
        """Botun davet linki."""
        url = discord.utils.oauth_url(self.bot.user.id, permissions=discord.Permissions(permissions=1376805891158))
        await ctx.send(embed=discord.Embed(description=f"➕ [Beni sunucuna eklemek için tıkla]({url})", color=COLOR))

    @commands.command(name="avatar", aliases=["pp", "av"], brief="Profil fotoğrafı")
    async def avatar(self, ctx: commands.Context, uye: discord.User = None):
        """Bir kullanıcının profil fotoğrafını büyük boyutta gösterir."""
        uye = uye or ctx.author
        e = discord.Embed(title=f"🖼️ {uye.display_name}", color=COLOR, url=uye.display_avatar.url)
        e.set_image(url=uye.display_avatar.with_size(1024).url)
        await ctx.send(embed=e)

    @commands.command(name="banner", brief="Profil kapağı")
    async def banner(self, ctx: commands.Context, uye: discord.User = None):
        """Kullanıcının profil banner'ı."""
        u = await self.bot.fetch_user((uye or ctx.author).id)
        if not u.banner:
            return await ctx.send("Bu kullanıcının banner'ı yok.")
        await ctx.send(embed=discord.Embed(title=f"🖼️ {u.display_name}", color=COLOR).set_image(url=u.banner.with_size(1024).url))

    @commands.command(name="kullanici", aliases=["kullanıcı", "kim", "userinfo", "profil"], brief="Kullanıcı bilgisi")
    async def kullanici(self, ctx: commands.Context, uye: discord.Member = None):
        """Bir üyenin hesap ve sunucu bilgileri."""
        if ctx.guild is None and uye is None:
            uye = ctx.author
        uye = uye or ctx.author
        e = discord.Embed(title=f"👤 {uye}", color=getattr(uye, "color", COLOR) or COLOR)
        e.set_thumbnail(url=uye.display_avatar.url)
        e.add_field(name="🆔 ID", value=uye.id)
        e.add_field(name="🤖 Bot mu", value="Evet" if uye.bot else "Hayır")
        e.add_field(name="📅 Hesap açılış", value=discord.utils.format_dt(uye.created_at, "D") + "\n" + discord.utils.format_dt(uye.created_at, "R"))
        if isinstance(uye, discord.Member):
            if uye.joined_at:
                e.add_field(name="📥 Sunucuya katılım", value=discord.utils.format_dt(uye.joined_at, "D") + "\n" + discord.utils.format_dt(uye.joined_at, "R"))
            roller = [r.mention for r in reversed(uye.roles) if r != ctx.guild.default_role]
            e.add_field(name=f"🎭 Roller ({len(roller)})", value=" ".join(roller[:15]) or "-", inline=False)
        await ctx.send(embed=e)

    @commands.command(name="sunucu", aliases=["server", "serverinfo"], brief="Sunucu bilgisi")
    @commands.guild_only()
    async def sunucu(self, ctx: commands.Context):
        """Bu sunucunun bilgileri."""
        g = ctx.guild
        e = discord.Embed(title=f"🏠 {g.name}", description=g.description, color=COLOR)
        if g.icon:
            e.set_thumbnail(url=g.icon.url)
        e.add_field(name="👑 Sahip", value=g.owner.mention if g.owner else f"<@{g.owner_id}>")
        e.add_field(name="👥 Üye", value=num(g.member_count))
        e.add_field(name="📅 Kuruluş", value=discord.utils.format_dt(g.created_at, "D"))
        e.add_field(name="💬 Kanallar", value=f"{len(g.text_channels)} yazı • {len(g.voice_channels)} ses")
        e.add_field(name="🎭 Rol", value=str(len(g.roles)))
        e.add_field(name="😀 Emoji", value=str(len(g.emojis)))
        e.add_field(name="🚀 Boost", value=f"Seviye {g.premium_tier} ({g.premium_subscription_count} boost)")
        e.add_field(name="🆔 ID", value=g.id)
        if g.banner:
            e.set_image(url=g.banner.url)
        await ctx.send(embed=e)


async def setup(bot):
    await bot.add_cog(Genel(bot))
