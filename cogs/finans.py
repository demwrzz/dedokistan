from __future__ import annotations


import discord
from discord.ext import commands

from utils import BROWSER_UA, COLOR, GREEN, RED, APIError, pct, price, short

YAHOO = "https://query1.finance.yahoo.com/v8/finance/chart/"


class Finans(commands.Cog, name="Finans"):
    """Döviz, altın, gümüş, borsa."""

    emoji = "💰"
    sira = 4

    def __init__(self, bot):
        self.bot = bot

    # ----------------------------- yardımcı ----------------------------- #
    async def _yahoo(self, sembol: str) -> dict:
        d = await self.bot.get(
            YAHOO + sembol, params={"range": "1d", "interval": "1d"}, headers={"User-Agent": BROWSER_UA}, cache=60
        )
        res = ((d.get("chart") or {}).get("result") or [None])[0]
        if not res:
            raise APIError(f"`{sembol}` bulunamadı.")
        return res["meta"]

    async def _kurlar(self, baz: str = "USD") -> dict:
        d = await self.bot.get(f"https://open.er-api.com/v6/latest/{baz.upper()}", cache=600)
        if d.get("result") != "success":
            raise APIError("Döviz birimi tanınmadı.")
        return d

    # ------------------------------ döviz ------------------------------- #
    @commands.command(name="doviz", aliases=["döviz", "kur", "cevir-para", "para"], brief="Döviz kuru / çevirici")
    async def doviz(self, ctx: commands.Context, miktar: float = None, kaynak: str = None, hedef: str = "TRY"):
        """`.doviz` → güncel kurlar. `.doviz 100 usd try` → çevirme."""
        async with ctx.typing():
            if miktar is None or kaynak is None:
                d = await self._kurlar("TRY")
                r = d["rates"]
                bayrak = {"USD": "🇺🇸", "EUR": "🇪🇺", "GBP": "🇬🇧", "CHF": "🇨🇭", "JPY": "🇯🇵", "RUB": "🇷🇺", "SAR": "🇸🇦", "AZN": "🇦🇿", "CNY": "🇨🇳", "CAD": "🇨🇦"}
                lines = [f"{f} **1 {k}** = ₺{price(1 / r[k])}" for k, f in bayrak.items() if r.get(k)]
                e = discord.Embed(title="💱 Güncel döviz kurları", description="\n".join(lines), color=COLOR)
                e.set_footer(text=f"Son güncelleme: {d.get('time_last_update_utc', '')[:-6]}")
                return await ctx.send(embed=e)
            d = await self._kurlar(kaynak)
            rate = d["rates"].get(hedef.upper())
            if not rate:
                raise APIError(f"`{hedef.upper()}` para birimi bulunamadı.")
        await ctx.send(
            embed=discord.Embed(
                title="💱 Döviz çevirici",
                description=f"**{price(miktar)} {kaynak.upper()}** = **{price(miktar * rate)} {hedef.upper()}**\n\n1 {kaynak.upper()} = {price(rate)} {hedef.upper()}",
                color=COLOR,
            )
        )

    @commands.command(name="altin", aliases=["altın", "gold", "gumus", "gümüş"], brief="Altın & gümüş fiyatı")
    async def altin(self, ctx: commands.Context):
        """Ons ve gram altın / gümüş fiyatları (USD ve TL)."""
        async with ctx.typing():
            gold = await self._yahoo("GC=F")
            silver = await self._yahoo("SI=F")
            usdtry = (await self._kurlar("USD"))["rates"]["TRY"]
        ons = 31.1034768

        def satir(meta):
            p = meta.get("regularMarketPrice")
            prev = meta.get("chartPreviousClose") or meta.get("previousClose")
            ch = (p - prev) / prev * 100 if p and prev else None
            return p, ch

        gp, gch = satir(gold)
        sp, sch = satir(silver)
        e = discord.Embed(title="🪙 Altın & Gümüş", color=discord.Color.gold())
        e.add_field(name="🥇 Ons altın", value=f"${price(gp)}\n{pct(gch)}")
        e.add_field(name="🥇 Gram altın", value=f"₺{price(gp / ons * usdtry)}")
        e.add_field(name="🥇 Çeyrek (yaklaşık)", value=f"₺{price(gp / ons * usdtry * 1.75)}")
        e.add_field(name="🥈 Ons gümüş", value=f"${price(sp)}\n{pct(sch)}")
        e.add_field(name="🥈 Gram gümüş", value=f"₺{price(sp / ons * usdtry)}")
        e.add_field(name="💵 USD/TRY", value=f"₺{price(usdtry)}")
        e.set_footer(text="Gram fiyatları ons ve kur üzerinden hesaplanır, kuyumcu fiyatından farklı olabilir.")
        await ctx.send(embed=e)

    @commands.command(name="borsa", aliases=["hisse", "stock"], brief="Hisse senedi (.borsa THYAO / AAPL)")
    async def borsa(self, ctx: commands.Context, sembol: str):
        """BIST veya dünya borsalarından hisse fiyatı. Örn: `.borsa THYAO`, `.borsa AAPL`, `.borsa XU100`"""
        sembol = sembol.upper()
        async with ctx.typing():
            meta = None
            adaylar = [sembol] if "." in sembol or "=" in sembol or sembol.startswith("^") else [f"{sembol}.IS", sembol]
            for s in adaylar:
                try:
                    meta = await self._yahoo(s)
                    break
                except APIError:
                    continue
            if not meta:
                raise APIError(f"`{sembol}` hissesi bulunamadı.")
        p = meta.get("regularMarketPrice")
        prev = meta.get("chartPreviousClose") or meta.get("previousClose")
        ch = (p - prev) / prev * 100 if p and prev else None
        cur = meta.get("currency", "")
        e = discord.Embed(
            title=f"📈 {meta.get('longName') or meta.get('shortName') or meta.get('symbol')}",
            url=f"https://finance.yahoo.com/quote/{meta.get('symbol')}",
            color=GREEN if (ch or 0) >= 0 else RED,
        )
        e.add_field(name="Fiyat", value=f"{price(p)} {cur}")
        e.add_field(name="Değişim", value=pct(ch))
        e.add_field(name="Önceki kapanış", value=f"{price(prev)} {cur}")
        e.add_field(name="Gün en yüksek", value=f"{price(meta.get('regularMarketDayHigh'))} {cur}")
        e.add_field(name="Gün en düşük", value=f"{price(meta.get('regularMarketDayLow'))} {cur}")
        e.add_field(name="Hacim", value=short(meta.get("regularMarketVolume")))
        e.add_field(name="52H aralık", value=f"{price(meta.get('fiftyTwoWeekLow'))} - {price(meta.get('fiftyTwoWeekHigh'))}")
        e.add_field(name="Borsa", value=meta.get("fullExchangeName") or meta.get("exchangeName") or "-")
        e.set_footer(text=f"{meta.get('symbol')} • Veri: Yahoo Finance (gecikmeli olabilir)")
        await ctx.send(embed=e)


async def setup(bot):
    await bot.add_cog(Finans(bot))
