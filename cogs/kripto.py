"""Kripto para komutları.

Veri kaynakları (sırayla denenir, biri sınıra takılırsa diğerine geçilir):
  1. CoinGecko  (COINGECKO_API_KEY verilirse ücretsiz demo anahtarıyla, çok daha az sınır)
  2. CoinPaprika (anahtarsız, yedek)
Grafik mumları: KuCoin → CoinGecko. Grafik çizimi: QuickChart.
"""
from __future__ import annotations

import io
import os
import re
import time
from dataclasses import dataclass
from datetime import datetime, timezone

import discord
from discord.ext import commands

from utils import COLOR, GREEN, RED, APIError, RateLimited, cut, pct, price, short, yukleniyor_embed

CG = "https://api.coingecko.com/api/v3"
PP = "https://api.coinpaprika.com/v1"

# Sık kullanılan coinler için arama isteğine gerek kalmasın
KISAYOL = {
    "btc": ("bitcoin", "btc-bitcoin"), "bitcoin": ("bitcoin", "btc-bitcoin"),
    "eth": ("ethereum", "eth-ethereum"), "ethereum": ("ethereum", "eth-ethereum"),
    "usdt": ("tether", "usdt-tether"), "bnb": ("binancecoin", "bnb-binance-coin"),
    "sol": ("solana", "sol-solana"), "solana": ("solana", "sol-solana"),
    "xrp": ("ripple", "xrp-xrp"), "ripple": ("ripple", "xrp-xrp"),
    "usdc": ("usd-coin", "usdc-usd-coin"), "doge": ("dogecoin", "doge-dogecoin"),
    "dogecoin": ("dogecoin", "doge-dogecoin"), "ada": ("cardano", "ada-cardano"),
    "trx": ("tron", "trx-tron"), "avax": ("avalanche-2", "avax-avalanche"),
    "ton": ("the-open-network", "ton-toncoin"), "shib": ("shiba-inu", "shib-shiba-inu"),
    "dot": ("polkadot", "dot-polkadot"), "link": ("chainlink", "link-chainlink"),
    "ltc": ("litecoin", "ltc-litecoin"), "pepe": ("pepe", "pepe-pepe"),
    "matic": ("matic-network", "matic-polygon"), "pol": ("polygon-ecosystem-token", "pol-polygon-ecosystem-token"),
    "sui": ("sui", "sui-sui"), "near": ("near", "near-near-protocol"),
    "atom": ("cosmos", "atom-cosmos"), "xlm": ("stellar", "xlm-stellar"),
    "bch": ("bitcoin-cash", "bch-bitcoin-cash"), "uni": ("uniswap", "uni-uniswap"),
    "apt": ("aptos", "apt-aptos"), "arb": ("arbitrum", "arb-arbitrum"),
    "op": ("optimism", "op-optimism"), "fet": ("fetch-ai", "fet-fetchai"),
    "render": ("render-token", "render-render"), "floki": ("floki", "floki-floki-inu"),
    "bonk": ("bonk", "bonk-bonk"), "wif": ("dogwifcoin", "wif-dogwifhat"),
    "chz": ("chiliz", "chz-chiliz"), "etc": ("ethereum-classic", "etc-ethereum-classic"),
}

ARALIKLAR = {
    # etiket: (gün, kucoin mum tipi, başlık)
    "24S": (1, "15min", "24 saat"),
    "7G": (7, "2hour", "7 gün"),
    "30G": (30, "8hour", "30 gün"),
    "1Y": (365, "1day", "1 yıl"),
}

# Uygulamadaki kategori sekmeleri → CoinGecko kategori kimlikleri
KATEGORILER = {
    "meme": "meme-token",
    "ai": "artificial-intelligence",
    "defi": "decentralized-finance-defi",
    "layer1": "layer-1",
    "oyun": "gaming",
    "solana": "solana-ecosystem",
    "stabil": "stablecoins",
}

STABIL = {"usdt", "usdc", "dai", "fdusd", "tusd", "usde", "busd"}


@dataclass
class Coin:
    name: str
    symbol: str
    cg_id: str | None = None
    pp_id: str | None = None
    rank: int | None = None
    image: str | None = None
    usd: float | None = None
    try_: float | None = None
    ch1h: float | None = None
    ch24h: float | None = None
    ch7d: float | None = None
    ch30d: float | None = None
    mcap: float | None = None
    vol: float | None = None
    supply: float | None = None
    max_supply: float | None = None
    high24: float | None = None
    low24: float | None = None
    ath: float | None = None
    ath_pct: float | None = None
    desc: str | None = None
    kaynak: str = ""


class Kripto(commands.Cog, name="Kripto"):
    """Canlı kripto fiyatları, grafikler, top listeler."""

    emoji = "🪙"
    sira = 3

    def __init__(self, bot):
        self.bot = bot
        self._cg_kapali_til = 0.0  # CoinGecko 429 verince bir süre doğrudan yedeğe geç

    # ------------------------------------------------------------------ #
    #                             veri çekme                             #
    # ------------------------------------------------------------------ #
    def _cg_headers(self) -> dict:
        key = os.getenv("COINGECKO_API_KEY")
        return {"x-cg-demo-api-key": key} if key else {}

    def _cg_acik(self) -> bool:
        return time.monotonic() >= self._cg_kapali_til

    def _cg_sinir(self) -> None:
        self._cg_kapali_til = time.monotonic() + 60

    async def _cg(self, path: str, params: dict | None = None, cache: float = 60):
        if not self._cg_acik():
            raise APIError("CoinGecko geçici olarak devre dışı")
        try:
            return await self.bot.get(f"{CG}{path}", params=params, headers=self._cg_headers(), cache=cache, retries=1)
        except RateLimited:
            self._cg_sinir()
            raise

    async def _usdtry(self) -> float | None:
        try:
            d = await self.bot.get("https://open.er-api.com/v6/latest/USD", cache=600)
            return d["rates"]["TRY"]
        except (APIError, KeyError):
            return None

    async def _cg_coin(self, sorgu: str, cid: str | None = None) -> Coin:
        cid = cid or KISAYOL.get(sorgu, (None, None))[0]
        if not cid:
            d = await self._cg("/search", {"query": sorgu}, cache=3600)
            coins = d.get("coins") or []
            if not coins:
                raise APIError(f"`{sorgu}` adında bir coin bulunamadı.")
            rank = lambda c: c.get("market_cap_rank") or 10**9  # noqa: E731
            tam = [c for c in coins if sorgu in (c.get("symbol", "").lower(), c.get("id"), c.get("name", "").lower())]
            cid = min(tam or coins, key=rank)["id"]
        d = await self._cg(
            f"/coins/{cid}",
            {"localization": "false", "tickers": "false", "community_data": "false", "developer_data": "false", "sparkline": "false"},
        )
        m = d.get("market_data") or {}
        g = lambda k, cur="usd": (m.get(k) or {}).get(cur) if isinstance(m.get(k), dict) else m.get(k)  # noqa: E731
        desc = ((d.get("description") or {}).get("en") or "").split(". ")[0]
        return Coin(
            name=d.get("name"), symbol=(d.get("symbol") or "").upper(), cg_id=cid,
            pp_id=KISAYOL.get(sorgu, (None, None))[1],
            rank=d.get("market_cap_rank"), image=(d.get("image") or {}).get("large"),
            usd=g("current_price"), try_=g("current_price", "try"),
            ch1h=g("price_change_percentage_1h_in_currency"), ch24h=m.get("price_change_percentage_24h"),
            ch7d=m.get("price_change_percentage_7d"), ch30d=m.get("price_change_percentage_30d"),
            mcap=g("market_cap"), vol=g("total_volume"), supply=m.get("circulating_supply"),
            max_supply=m.get("max_supply"), high24=g("high_24h"), low24=g("low_24h"),
            ath=g("ath"), ath_pct=g("ath_change_percentage"),
            desc=re.sub(r"<[^>]+>", "", desc) + "." if desc else None, kaynak="CoinGecko",
        )

    async def _pp_coin(self, sorgu: str) -> Coin:
        pid = KISAYOL.get(sorgu, (None, None))[1]
        if not pid:
            d = await self.bot.get(f"{PP}/search", params={"q": sorgu, "c": "currencies", "limit": 10}, cache=3600)
            cs = [c for c in d.get("currencies") or [] if c.get("is_active", True)]
            if not cs:
                raise APIError(f"`{sorgu}` adında bir coin bulunamadı.")
            rank = lambda c: c.get("rank") or 10**9  # noqa: E731
            tam = [c for c in cs if sorgu in (c.get("symbol", "").lower(), c.get("name", "").lower(), c.get("id"))]
            pid = min(tam or cs, key=rank)["id"]
        t = await self.bot.get(f"{PP}/tickers/{pid}", cache=60)
        q = (t.get("quotes") or {}).get("USD") or {}
        usdtry = await self._usdtry()
        return Coin(
            name=t.get("name"), symbol=(t.get("symbol") or "").upper(), pp_id=pid,
            cg_id=KISAYOL.get(sorgu, (None, None))[0], rank=t.get("rank") or None,
            image=f"https://static.coinpaprika.com/coin/{pid}/logo.png",
            usd=q.get("price"), try_=q["price"] * usdtry if usdtry and q.get("price") else None,
            ch1h=q.get("percent_change_1h"), ch24h=q.get("percent_change_24h"),
            ch7d=q.get("percent_change_7d"), ch30d=q.get("percent_change_30d"),
            mcap=q.get("market_cap"), vol=q.get("volume_24h"), supply=t.get("circulating_supply"),
            max_supply=t.get("max_supply") or None, ath=q.get("ath_price"), ath_pct=q.get("percent_from_price_ath"),
            kaynak="CoinPaprika",
        )

    async def coin_getir(self, sorgu: str, cg_id: str | None = None) -> Coin:
        """Coin bilgisi. `cg_id` (CoinGecko kimliği) verilirse aynı sembollü coinler karışmaz."""
        sorgu = (sorgu or cg_id or "").strip().lower()
        cg_id = (cg_id or "").strip().lower() or None
        if cg_id and not re.fullmatch(r"[a-z0-9-]{1,100}", cg_id):
            cg_id = None
        for f in (self._cg_coin, self._pp_coin):
            try:
                return await (f(sorgu, cg_id) if f is self._cg_coin else f(sorgu))
            except RateLimited:
                continue
            except APIError:
                if f is self._pp_coin:
                    raise
        raise APIError("Kripto servislerinin hepsi şu an yoğun, 1 dakika sonra tekrar dene. ⏳")

    async def _mumlar(self, coin: Coin, aralik: str) -> list[tuple[float, float]]:
        gun, tip, _ = ARALIKLAR[aralik]
        now = int(time.time())
        # 1) KuCoin (anahtarsız, sınırı geniş)
        if coin.symbol.lower() not in STABIL:
            try:
                d = await self.bot.get(
                    "https://api.kucoin.com/api/v1/market/candles",
                    params={"type": tip, "symbol": f"{coin.symbol}-USDT", "startAt": now - gun * 86400, "endAt": now},
                    cache=120, retries=1,
                )
                rows = d.get("data") or []
                if len(rows) > 5:
                    return sorted((float(r[0]), float(r[2])) for r in rows)
            except (APIError, ValueError, TypeError, IndexError):
                pass
        # 2) CoinGecko
        if coin.cg_id:
            try:
                d = await self._cg(f"/coins/{coin.cg_id}/market_chart", {"vs_currency": "usd", "days": gun}, cache=300)
                return [(p[0] / 1000, p[1]) for p in d.get("prices", [])]
            except APIError:
                pass
        return []

    async def grafik(self, coin: Coin, aralik: str) -> discord.File | None:
        veri = await self._mumlar(coin, aralik)
        if len(veri) < 2:
            return None
        adim = max(1, len(veri) // 120)
        veri = veri[::adim] + ([veri[-1]] if (len(veri) - 1) % adim else [])
        gun = ARALIKLAR[aralik][0]
        fmt = "%H:%M" if gun <= 1 else "%d.%m" if gun <= 90 else "%m.%Y"
        labels = [datetime.fromtimestamp(t, timezone.utc).strftime(fmt) for t, _ in veri]
        fiyatlar = [round(p, 10) for _, p in veri]
        yukari = fiyatlar[-1] >= fiyatlar[0]
        renk = "87,242,135" if yukari else "237,66,69"
        cfg = {
            "type": "line",
            "data": {
                "labels": labels,
                "datasets": [{
                    "data": fiyatlar, "fill": True, "pointRadius": 0, "borderWidth": 3, "lineTension": 0.25,
                    "borderColor": f"rgb({renk})", "backgroundColor": f"rgba({renk},0.18)",
                }],
            },
            "options": {
                "legend": {"display": False},
                "title": {"display": True, "text": f"{coin.symbol}/USD • {ARALIKLAR[aralik][2]}", "fontColor": "#f2f3f5", "fontSize": 18},
                "scales": {
                    "xAxes": [{"ticks": {"fontColor": "#b5bac1", "maxTicksLimit": 7, "maxRotation": 0}, "gridLines": {"color": "rgba(255,255,255,0.04)"}}],
                    "yAxes": [{"position": "right", "ticks": {"fontColor": "#b5bac1", "maxTicksLimit": 6}, "gridLines": {"color": "rgba(255,255,255,0.08)"}}],
                },
            },
        }
        try:
            png = await self.bot.post(
                "https://quickchart.io/chart",
                json={"chart": cfg, "width": 900, "height": 420, "backgroundColor": "#1e1f22", "format": "png", "devicePixelRatio": 1},
                raw=True, timeout=20, retries=1,
            )
        except APIError:
            return None
        if not png or png[:4] != b"\x89PNG":
            return None
        return discord.File(io.BytesIO(png), filename="grafik.png")

    def kart(self, c: Coin, aralik: str, grafik_var: bool) -> discord.Embed:
        yon = c.ch24h or 0
        e = discord.Embed(
            title=f"{'📈' if yon >= 0 else '📉'} {c.name} ({c.symbol})",
            url=f"https://www.coingecko.com/tr/coins/{c.cg_id}" if c.cg_id else f"https://coinpaprika.com/coin/{c.pp_id}/",
            description=(f"# ${price(c.usd)}\n" + (f"**₺{price(c.try_)}**  •  " if c.try_ else "") + f"24s: {pct(c.ch24h)}"),
            color=GREEN if yon >= 0 else RED,
        )
        e.add_field(name="⏱️ 1 saat", value=pct(c.ch1h))
        e.add_field(name="🗓️ 7 gün", value=pct(c.ch7d))
        e.add_field(name="📆 30 gün", value=pct(c.ch30d))
        e.add_field(name="🏆 Sıralama", value=f"#{c.rank or '?'}")
        e.add_field(name="📊 Piyasa değeri", value=f"${short(c.mcap)}")
        e.add_field(name="🔁 24s hacim", value=f"${short(c.vol)}")
        if c.high24 and c.low24:
            e.add_field(name="↕️ 24s aralık", value=f"${price(c.low24)} – ${price(c.high24)}")
        e.add_field(name="🪙 Dolaşım", value=short(c.supply) + (f" / {short(c.max_supply)}" if c.max_supply else ""))
        if c.ath:
            e.add_field(name="🚀 Zirve (ATH)", value=f"${price(c.ath)}  {pct(c.ath_pct)}")
        if c.desc:
            e.add_field(name="ℹ️ Hakkında", value=cut(c.desc, 300), inline=False)
        if c.image:
            e.set_thumbnail(url=c.image)
        if grafik_var:
            e.set_image(url="attachment://grafik.png")
        e.set_footer(text=f"Veri: {c.kaynak} • Grafik: {ARALIKLAR[aralik][2]} • Butonlarla değiştir")
        e.timestamp = discord.utils.utcnow()
        return e

    # ------------------------------------------------------------------ #
    #                              komutlar                              #
    # ------------------------------------------------------------------ #
    @commands.command(name="kripto", aliases=["coin", "crypto", "c"], brief="Coin bilgisi + canlı grafik (.kripto btc)")
    @commands.cooldown(3, 10, commands.BucketType.user)
    async def kripto(self, ctx: commands.Context, *, coin: str = None):
        """Bir kripto paranın fiyatı (USD/TL), değişimleri, piyasa değeri ve **fiyat grafiği**.
        Mesajın altındaki butonlarla 24s / 7g / 30g / 1y grafiği arasında geçiş yapabilir, 🔄 ile yenileyebilirsin.
        Coin yazmazsan en büyük 10 coin listelenir."""
        if not coin:
            return await self.kriptotop(ctx)
        msg = await ctx.send(embed=yukleniyor_embed(f"**{cut(coin, 50)}** piyasadan çekiliyor..."))
        try:
            c = await self.coin_getir(coin)
            f = await self.grafik(c, "7G")
        except APIError as ex:
            await msg.edit(embed=discord.Embed(description=f"❌ {ex}", color=RED))
            return
        view = KriptoView(self, c, coin, "7G")
        view.message = msg
        await msg.edit(embed=self.kart(c, "7G", f is not None), attachments=[f] if f else [], view=view)

    @staticmethod
    def _cg_satir(c: dict) -> dict:
        return {
            "id": c.get("id"), "rank": c.get("market_cap_rank"), "name": c.get("name"),
            "symbol": (c.get("symbol") or "").upper(), "usd": c.get("current_price"),
            "ch": c.get("price_change_percentage_24h"), "mcap": c.get("market_cap"), "image": c.get("image"),
        }

    async def piyasa(self, sayfa: int = 1, adet: int = 50, kategori: str | None = None) -> list[dict]:
        """Piyasa değerine göre sıralı coin listesi (sayfalı, isteğe bağlı kategori)."""
        sayfa = max(1, min(int(sayfa), 200))
        adet = max(1, min(int(adet), 100))
        kat = KATEGORILER.get((kategori or "").lower())
        p = {"vs_currency": "usd", "order": "market_cap_desc", "per_page": adet, "page": sayfa, "price_change_percentage": "24h"}
        if kat:
            p["category"] = kat
        try:
            return [self._cg_satir(c) for c in await self._cg("/coins/markets", p, cache=90)]
        except APIError:
            if kat:
                raise APIError("Kategori listesi şu an alınamadı, biraz sonra tekrar dene. ⏳")
        # Yedek: CoinPaprika (kategori yok)
        d = await self.bot.get(f"{PP}/tickers", cache=120)
        d = sorted((c for c in d if c.get("rank")), key=lambda c: c["rank"])[(sayfa - 1) * adet: sayfa * adet]
        return [
            {"id": None, "rank": c["rank"], "name": c["name"], "symbol": c["symbol"], "usd": c["quotes"]["USD"]["price"], "ch": c["quotes"]["USD"].get("percent_change_24h"), "mcap": c["quotes"]["USD"].get("market_cap"), "image": f"https://static.coinpaprika.com/coin/{c['id']}/logo.png"}
            for c in d
        ]

    async def _top_liste(self) -> list[dict]:
        return await self.piyasa(1, 10)

    async def ara(self, sorgu: str) -> list[dict]:
        """Ada ya da sembole göre coin arar (meme coinler dahil ~17 bin coin), fiyatlarıyla döner."""
        q = sorgu.strip().lower()
        if not q:
            return []
        try:
            d = await self._cg("/search", {"query": q}, cache=600)
            bulunan = (d.get("coins") or [])[:30]
            # Tam sembol/ad eşleşmesi üste, sonra piyasa sırası
            bulunan.sort(key=lambda c: (q not in ((c.get("symbol") or "").lower(), (c.get("name") or "").lower(), c.get("id")), c.get("market_cap_rank") or 10**9))
            sonuc = [
                {"id": c["id"], "rank": c.get("market_cap_rank"), "name": c.get("name"), "symbol": (c.get("symbol") or "").upper(),
                 "usd": None, "ch": None, "mcap": None, "image": c.get("large") or c.get("thumb")}
                for c in bulunan[:25]
            ]
            if sonuc:
                try:  # fiyatları tek istekte ekle
                    fiyat = await self._cg("/coins/markets", {"vs_currency": "usd", "ids": ",".join(c["id"] for c in sonuc), "per_page": 50, "price_change_percentage": "24h"}, cache=90)
                    fm = {c["id"]: c for c in fiyat}
                    for c in sonuc:
                        if f := fm.get(c["id"]):
                            c.update(usd=f.get("current_price"), ch=f.get("price_change_percentage_24h"), mcap=f.get("market_cap"))
                except APIError:
                    pass
            return sonuc
        except APIError:
            d = await self.bot.get(f"{PP}/search", params={"q": q, "c": "currencies", "limit": 25}, cache=600)
            return [
                {"id": None, "rank": c.get("rank") or None, "name": c.get("name"), "symbol": c.get("symbol"), "usd": None, "ch": None, "mcap": None,
                 "image": f"https://static.coinpaprika.com/coin/{c['id']}/logo.png"}
                for c in d.get("currencies") or [] if c.get("is_active", True)
            ]

    @commands.command(name="kriptotop", aliases=["topcoin", "coinler", "top10"], brief="En büyük 10 kripto")
    @commands.cooldown(2, 10, commands.BucketType.user)
    async def kriptotop(self, ctx: commands.Context):
        """Piyasa değerine göre en büyük 10 kripto para."""
        msg = await ctx.send(embed=yukleniyor_embed("Piyasa verileri yükleniyor..."))
        try:
            liste = await self._top_liste()
        except APIError as ex:
            return await msg.edit(embed=discord.Embed(description=f"❌ {ex}", color=RED))
        madalya = {1: "🥇", 2: "🥈", 3: "🥉"}
        lines = [
            f"{madalya.get(c['rank']) or '`#' + str(c['rank']) + '`'} **{c['name']}** `{c['symbol']}`\n┗ ${price(c['usd'])} • {pct(c['ch'])} • MC ${short(c['mcap'])}"
            for c in liste
        ]
        e = discord.Embed(title="🏆 En büyük 10 kripto para", description="\n".join(lines), color=COLOR)
        e.set_footer(text="Detay ve grafik için aşağıdan seç veya .kripto <coin>")
        e.timestamp = discord.utils.utcnow()
        view = TopView(self, liste)
        view.message = msg
        await msg.edit(embed=e, view=view)

    @commands.command(name="trend", aliases=["trendcoin"], brief="Trend olan coinler")
    async def trend(self, ctx: commands.Context):
        """CoinGecko'da son 24 saatte en çok aranan coinler."""
        async with ctx.typing():
            d = await self._cg("/search/trending", cache=300)
        lines = []
        for i, c in enumerate(d.get("coins", [])[:10], 1):
            it = c["item"]
            p = (it.get("data") or {}).get("price")
            ch = ((it.get("data") or {}).get("price_change_percentage_24h") or {}).get("usd")
            lines.append(f"`{i:>2}.` **{it['name']}** `{it['symbol']}` • #{it.get('market_cap_rank') or '?'}" + (f" • ${price(p)}" if isinstance(p, (int, float)) else "") + (f" {pct(ch)}" if ch is not None else ""))
        await ctx.send(embed=discord.Embed(title="🔥 Trend coinler", description="\n".join(lines) or "-", color=COLOR))


# ---------------------------------------------------------------------- #
#                               arayüzler                                #
# ---------------------------------------------------------------------- #
class KriptoView(discord.ui.View):
    def __init__(self, cog: Kripto, coin: Coin, sorgu: str, aralik: str):
        super().__init__(timeout=300)
        self.cog, self.coin, self.sorgu, self.aralik = cog, coin, sorgu, aralik
        self.message: discord.Message | None = None
        for etiket in ARALIKLAR:
            b = discord.ui.Button(label=etiket, style=discord.ButtonStyle.primary if etiket == aralik else discord.ButtonStyle.secondary, row=0)
            b.callback = self._aralik_cb(etiket)
            self.add_item(b)
        yenile = discord.ui.Button(emoji="🔄", label="Yenile", style=discord.ButtonStyle.success, row=0)
        yenile.callback = self._yenile
        self.add_item(yenile)

    def _boya(self):
        for b in self.children:
            if isinstance(b, discord.ui.Button) and b.label in ARALIKLAR:
                b.style = discord.ButtonStyle.primary if b.label == self.aralik else discord.ButtonStyle.secondary

    async def _guncelle(self, inter: discord.Interaction, yeniden_cek: bool):
        await inter.response.defer()
        for b in self.children:
            b.disabled = True
        await inter.edit_original_response(view=self)
        try:
            if yeniden_cek:
                self.coin = await self.cog.coin_getir(self.sorgu)
            f = await self.cog.grafik(self.coin, self.aralik)
        except APIError as ex:
            f = None
            await inter.followup.send(f"❌ {ex}", ephemeral=True)
        for b in self.children:
            b.disabled = False
        self._boya()
        await inter.edit_original_response(
            embed=self.cog.kart(self.coin, self.aralik, f is not None), attachments=[f] if f else [], view=self
        )

    def _aralik_cb(self, etiket: str):
        async def cb(inter: discord.Interaction):
            self.aralik = etiket
            await self._guncelle(inter, yeniden_cek=False)
        return cb

    async def _yenile(self, inter: discord.Interaction):
        await self._guncelle(inter, yeniden_cek=True)

    async def on_timeout(self):
        for b in self.children:
            b.disabled = True
        if self.message:
            try:
                await self.message.edit(view=self)
            except discord.HTTPException:
                pass


class TopView(discord.ui.View):
    def __init__(self, cog: Kripto, liste: list[dict]):
        super().__init__(timeout=300)
        self.cog = cog
        self.message: discord.Message | None = None
        sec = discord.ui.Select(
            placeholder="📊 Grafiğini görmek istediğin coini seç...",
            options=[discord.SelectOption(label=f"{c['name']} ({c['symbol']})", value=c["symbol"].lower(), description=f"${price(c['usd'])} • 24s %{(c['ch'] or 0):+.2f}"[:100]) for c in liste[:25]],
        )
        sec.callback = self._sec
        self.sec = sec
        self.add_item(sec)

    async def _sec(self, inter: discord.Interaction):
        await inter.response.defer(thinking=True)
        try:
            c = await self.cog.coin_getir(self.sec.values[0])
            f = await self.cog.grafik(c, "7G")
        except APIError as ex:
            return await inter.followup.send(f"❌ {ex}", ephemeral=True)
        view = KriptoView(self.cog, c, self.sec.values[0], "7G")
        kw = {"embed": self.cog.kart(c, "7G", f is not None), "view": view}
        if f:
            kw["file"] = f
        view.message = await inter.followup.send(**kw, wait=True)

    async def on_timeout(self):
        self.sec.disabled = True
        if self.message:
            try:
                await self.message.edit(view=self)
            except discord.HTTPException:
                pass


async def setup(bot):
    await bot.add_cog(Kripto(bot))
