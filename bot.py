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

from utils import RED, APIError, request
from yardim import YardimKomutu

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
        self._cache: dict = {}

    async def get(self, url: str, *, cache: float = 0, **kw):
        """GET isteği. `cache` saniye verilirse aynı istek o süre boyunca tekrar atılmaz."""
        if not cache:
            return await request(self.session, "GET", url, **kw)
        key = (url, tuple(sorted((kw.get("params") or {}).items())), kw.get("text"), kw.get("raw"))
        hit = self._cache.get(key)
        now = time.monotonic()
        if hit and now - hit[0] < cache:
            return hit[1]
        data = await request(self.session, "GET", url, **kw)
        if len(self._cache) > 500:
            self._cache = {k: v for k, v in self._cache.items() if now - v[0] < 600}
        self._cache[key] = (now, data)
        return data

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


def main() -> None:
    token = os.getenv("DISCORD_TOKEN")
    if not token:
        raise SystemExit("DISCORD_TOKEN ortam değişkeni ayarlanmamış! Railway > Variables kısmına ekle.")
    Dedokistan().run(token, log_handler=None)


if __name__ == "__main__":
    main()
