"""Dedokistan Discord botu - her şey için her şey.

Railway üzerinde 7/24 çalışmak için tasarlandı.
Gerekli ortam değişkeni: DISCORD_TOKEN
"""
from __future__ import annotations

import logging
import os
import time
from pathlib import Path

import aiohttp
import discord
from discord.ext import commands, tasks

from utils import COLOR, RED, APIError, request

logging.basicConfig(
    level=logging.INFO, format="%(asctime)s | %(levelname)s | %(name)s | %(message)s"
)
log = logging.getLogger("dedokistan")

PREFIX = os.getenv("PREFIX", ".")


class Dedokistan(commands.Bot):
    def __init__(self) -> None:
        intents = discord.Intents.default()
        intents.message_content = True
        intents.members = True
        super().__init__(
            command_prefix=commands.when_mentioned_or(PREFIX),
            intents=intents,
            case_insensitive=True,
            strip_after_prefix=True,
            help_command=YardimKomutu(),
            allowed_mentions=discord.AllowedMentions(everyone=False, roles=False),
        )
        self.session: aiohttp.ClientSession | None = None
        self.started_at = time.time()

    async def get(self, url: str, **kw):
        return await request(self.session, "GET", url, **kw)

    async def post(self, url: str, **kw):
        return await request(self.session, "POST", url, **kw)

    async def setup_hook(self) -> None:
        self.session = aiohttp.ClientSession()
        for f in sorted(Path(__file__).parent.joinpath("cogs").glob("*.py")):
            if f.stem.startswith("_"):
                continue
            await self.load_extension(f"cogs.{f.stem}")
            log.info("Modül yüklendi: %s", f.stem)
        self.durum_dongusu.start()

    async def close(self) -> None:
        if self.session:
            await self.session.close()
        await super().close()

    async def on_ready(self) -> None:
        log.info("Giriş yapıldı: %s (%s) | %d sunucu", self.user, self.user.id, len(self.guilds))

    @tasks.loop(minutes=10)
    async def durum_dongusu(self) -> None:
        await self.change_presence(
            activity=discord.Game(name=f"{PREFIX}help | {len(self.guilds)} sunucu")
        )

    @durum_dongusu.before_loop
    async def _bekle(self) -> None:
        await self.wait_until_ready()

    async def on_command_error(self, ctx: commands.Context, error: Exception) -> None:
        if isinstance(error, commands.CommandNotFound):
            return
        original = getattr(error, "original", error)

        if isinstance(original, APIError):
            msg = str(original)
        elif isinstance(error, commands.MissingRequiredArgument):
            msg = (
                f"Eksik bilgi: `{error.param.name}`\n"
                f"Kullanım: `{PREFIX}{ctx.command.qualified_name} {ctx.command.signature}`"
            )
        elif isinstance(error, (commands.BadArgument, commands.BadUnionArgument)):
            msg = (
                f"Hatalı kullanım. Doğrusu: "
                f"`{PREFIX}{ctx.command.qualified_name} {ctx.command.signature}`"
            )
        elif isinstance(error, commands.CommandOnCooldown):
            msg = f"Yavaş ol! {error.retry_after:.1f} saniye sonra tekrar dene. 🐢"
        elif isinstance(error, commands.MissingPermissions):
            msg = "Bu komut için yetkin yok. 🚫"
        elif isinstance(error, commands.BotMissingPermissions):
            msg = "Benim bu işlem için yetkim yok: " + ", ".join(error.missing_permissions)
        elif isinstance(error, commands.NoPrivateMessage):
            msg = "Bu komut sadece sunucularda çalışır."
        elif isinstance(error, commands.CheckFailure):
            msg = "Bu komutu burada kullanamazsın."
        else:
            log.exception("Komut hatası (%s)", ctx.command, exc_info=original)
            msg = "Beklenmedik bir hata oluştu. 😵"

        try:
            await ctx.reply(embed=discord.Embed(description=f"❌ {msg}", color=RED), mention_author=False)
        except discord.HTTPException:
            pass


# --------------------------------------------------------------------------- #
#                                 .help                                       #
# --------------------------------------------------------------------------- #
class YardimKomutu(commands.HelpCommand):
    def __init__(self) -> None:
        super().__init__(
            command_attrs={
                "aliases": ["yardim", "yardım", "komutlar", "h"],
                "brief": "Tüm komutları gösterir",
                "help": "Tüm komutları kategorilere göre listeler. Bir komutun detayı için `.help komut`.",
            }
        )

    async def send_bot_help(self, mapping) -> None:
        p = self.context.clean_prefix
        embed = discord.Embed(
            title="📚 Dedokistan Bot - Tüm Komutlar",
            description=(
                f"Ön ek: **`{p}`**  •  Komut detayı için: **`{p}help <komut>`**\n"
                "Her şey için her şey: oyun, kripto, borsa, hava, haber, film, anime, çeviri ve daha fazlası!"
            ),
            color=COLOR,
        )
        toplam = 0
        for cog, cmds in sorted(
            mapping.items(), key=lambda kv: getattr(kv[0], "sira", 99) if kv[0] else 100
        ):
            cmds = await self.filter_commands(cmds, sort=False)
            if not cmds:
                continue
            toplam += len(cmds)
            name = f"{getattr(cog, 'emoji', '📦')} {cog.qualified_name}" if cog else "📦 Diğer"
            lines = [f"`{p}{c.name}` {c.brief or ''}" for c in cmds]
            # Discord alan sınırı 1024 karakter; gerekirse böl
            chunk: list[str] = []
            first = True
            for line in lines:
                if sum(len(x) + 1 for x in chunk) + len(line) > 1000:
                    embed.add_field(name=name if first else f"{name} (devam)", value="\n".join(chunk), inline=False)
                    chunk, first = [], False
                chunk.append(line)
            if chunk:
                embed.add_field(name=name if first else f"{name} (devam)", value="\n".join(chunk), inline=False)
        embed.set_footer(text=f"Toplam {toplam} komut • Dedokistan")
        if self.context.bot.user:
            embed.set_thumbnail(url=self.context.bot.user.display_avatar.url)
        await self.get_destination().send(embed=embed)

    async def send_command_help(self, command: commands.Command) -> None:
        p = self.context.clean_prefix
        embed = discord.Embed(
            title=f"ℹ️ {p}{command.qualified_name}",
            description=command.help or command.brief or "-",
            color=COLOR,
        )
        embed.add_field(
            name="Kullanım", value=f"`{p}{command.qualified_name} {command.signature}`".replace(" `", "`"), inline=False
        )
        if command.aliases:
            embed.add_field(name="Diğer isimleri", value=", ".join(f"`{p}{a}`" for a in command.aliases), inline=False)
        await self.get_destination().send(embed=embed)

    async def send_group_help(self, group: commands.Group) -> None:
        await self.send_command_help(group)

    async def send_cog_help(self, cog: commands.Cog) -> None:
        p = self.context.clean_prefix
        cmds = await self.filter_commands(cog.get_commands())
        embed = discord.Embed(
            title=f"{getattr(cog, 'emoji', '📦')} {cog.qualified_name}",
            description="\n".join(f"`{p}{c.name} {c.signature}`".replace(" `", "`") + f" — {c.brief or ''}" for c in cmds),
            color=COLOR,
        )
        await self.get_destination().send(embed=embed)

    async def send_error_message(self, error: str) -> None:
        await self.get_destination().send(
            embed=discord.Embed(description=f"❌ Böyle bir komut yok. `{self.context.clean_prefix}help` yaz.", color=RED)
        )


def main() -> None:
    token = os.getenv("DISCORD_TOKEN")
    if not token:
        raise SystemExit("DISCORD_TOKEN ortam değişkeni ayarlanmamış! Railway > Variables kısmına ekle.")
    Dedokistan().run(token, log_handler=None)


if __name__ == "__main__":
    main()
