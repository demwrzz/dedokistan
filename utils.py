"""Ortak yardımcılar: HTTP istekleri, sayı biçimlendirme, sabitler."""
from __future__ import annotations

import asyncio
from typing import Any

import aiohttp
import discord

USER_AGENT = "DedokistanBot/1.0 (Discord bot; +https://github.com)"
BROWSER_UA = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
    "(KHTML, like Gecko) Chrome/124.0 Safari/537.36"
)

COLOR = discord.Color.from_rgb(88, 101, 242)
GREEN = discord.Color.green()
RED = discord.Color.red()


class APIError(Exception):
    """Kullanıcıya gösterilecek, dış servis kaynaklı hata."""


class RateLimited(APIError):
    """Servis istek sınırına takıldık (HTTP 429)."""


async def request(
    session: aiohttp.ClientSession,
    method: str,
    url: str,
    *,
    params: dict | None = None,
    headers: dict | None = None,
    json: Any = None,
    text: bool = False,
    raw: bool = False,
    timeout: float = 15,
    retries: int = 2,
) -> Any:
    hdrs = {"User-Agent": USER_AGENT, "Accept": "application/json, text/plain, */*"}
    if headers:
        hdrs.update(headers)
    for deneme in range(retries + 1):
        try:
            async with session.request(
                method,
                url,
                params=params,
                headers=hdrs,
                json=json,
                timeout=aiohttp.ClientTimeout(total=timeout),
            ) as r:
                if r.status in (429, 502, 503, 504) and deneme < retries:
                    try:
                        bekle = float(r.headers.get("Retry-After", 0))
                    except ValueError:
                        bekle = 0
                    await asyncio.sleep(min(max(bekle, 1.0 + deneme), 4))
                    continue
                if r.status == 404:
                    raise APIError("Aradığın şey bulunamadı. 🔍")
                if r.status == 429:
                    raise RateLimited("Servis şu an çok yoğun, birkaç saniye sonra tekrar dene. ⏳")
                if r.status >= 400:
                    raise APIError(f"Servis hata döndürdü (HTTP {r.status}).")
                if raw:
                    return await r.read()
                if text:
                    return await r.text()
                return await r.json(content_type=None)
        except asyncio.TimeoutError:
            if deneme < retries:
                continue
            raise APIError("Servis zaman aşımına uğradı, tekrar dene. ⌛") from None
        except aiohttp.ClientError:
            if deneme < retries:
                await asyncio.sleep(1)
                continue
            raise APIError("Servise bağlanılamadı. 🌐") from None
        except ValueError:
            raise APIError("Servisten anlaşılamayan bir cevap geldi.") from None
    raise APIError("Servis cevap vermedi.")


def yukleniyor_embed(metin: str) -> discord.Embed:
    """Komut çalışırken gösterilen 'yükleniyor' kartı."""
    return discord.Embed(description=f"⏳ {metin}", color=COLOR)


def num(n: Any) -> str:
    """1234567 -> 1.234.567"""
    try:
        return f"{int(n):,}".replace(",", ".")
    except (TypeError, ValueError):
        return "?"


def short(n: Any) -> str:
    """1234567 -> 1,23 Mn"""
    try:
        n = float(n)
    except (TypeError, ValueError):
        return "?"
    for limit, suffix in ((1e12, " Tn"), (1e9, " Mr"), (1e6, " Mn"), (1e3, " B")):
        if abs(n) >= limit:
            return f"{n / limit:.2f}".replace(".", ",") + suffix
    return num(n)


def price(p: Any) -> str:
    try:
        p = float(p)
    except (TypeError, ValueError):
        return "?"
    if abs(p) >= 1:
        s = f"{p:,.2f}"
    elif p == 0:
        s = "0"
    else:
        s = f"{p:.8f}".rstrip("0")
    # 1,234.56 -> 1.234,56
    return s.replace(",", "X").replace(".", ",").replace("X", ".")


def pct(p: Any) -> str:
    try:
        p = float(p)
    except (TypeError, ValueError):
        return "?"
    arrow = "🟢 ▲" if p >= 0 else "🔴 ▼"
    return f"{arrow} %{abs(p):.2f}".replace(".", ",")


def cut(text: str | None, limit: int = 1000) -> str:
    if not text:
        return "-"
    text = text.strip()
    return text if len(text) <= limit else text[: limit - 1].rstrip() + "…"
