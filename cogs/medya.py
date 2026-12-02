from __future__ import annotations

import html
import random
import re
from urllib.parse import quote

import discord
from discord.ext import commands

from utils import COLOR, APIError, cut, num


def strip_html(s: str | None) -> str:
    return html.unescape(re.sub(r"<[^>]+>", "", s or "")).strip()


class Medya(commands.Cog, name="Film, Müzik & Oyun"):
    """Film, dizi, anime, müzik, oyun, kitap, yemek tarifi..."""

    emoji = "🎬"
    sira = 6

    def __init__(self, bot):
        self.bot = bot

    @commands.command(name="film", aliases=["movie"], brief="Film bilgisi")
    async def film(self, ctx: commands.Context, *, isim: str):
        """Bir filmin konusu, türü, yılı, yönetmeni ve afişi."""
        async with ctx.typing():
            d = await self.bot.get("https://itunes.apple.com/search", params={"term": isim, "entity": "movie", "limit": 1})
        if not d.get("results"):
            raise APIError("Film bulunamadı.")
        m = d["results"][0]
        e = discord.Embed(title=f"🎬 {m.get('trackName')}", url=m.get("trackViewUrl"), description=cut(m.get("longDescription"), 1200), color=COLOR)
        e.add_field(name="🎭 Tür", value=m.get("primaryGenreName") or "-")
        e.add_field(name="📅 Yıl", value=(m.get("releaseDate") or "?")[:4])
        e.add_field(name="🎥 Yönetmen", value=m.get("artistName") or "-")
        if m.get("trackTimeMillis"):
            dk = m["trackTimeMillis"] // 60000
            e.add_field(name="⏱️ Süre", value=f"{dk // 60} sa {dk % 60} dk")
        if m.get("contentAdvisoryRating"):
            e.add_field(name="🔞 Yaş sınırı", value=m["contentAdvisoryRating"])
        if m.get("artworkUrl100"):
            e.set_image(url=m["artworkUrl100"].replace("100x100", "600x900"))
        await ctx.send(embed=e)

    @commands.command(name="dizi", aliases=["tv", "series"], brief="Dizi bilgisi")
    async def dizi(self, ctx: commands.Context, *, isim: str):
        """Bir dizinin konusu, puanı, kanalı ve durumu."""
        async with ctx.typing():
            s = await self.bot.get("https://api.tvmaze.com/singlesearch/shows", params={"q": isim})
        e = discord.Embed(title=f"📺 {s['name']}", url=s.get("url"), description=cut(strip_html(s.get("summary")), 1200), color=COLOR)
        e.add_field(name="⭐ Puan", value=str((s.get("rating") or {}).get("average") or "-"))
        e.add_field(name="🎭 Tür", value=", ".join(s.get("genres") or []) or "-")
        e.add_field(name="📅 Başlangıç", value=s.get("premiered") or "-")
        e.add_field(name="📡 Kanal", value=((s.get("network") or s.get("webChannel") or {}).get("name")) or "-")
        e.add_field(name="📌 Durum", value={"Running": "Devam ediyor", "Ended": "Bitti"}.get(s.get("status"), s.get("status") or "-"))
        e.add_field(name="🗣️ Dil", value=s.get("language") or "-")
        if (s.get("image") or {}).get("original"):
            e.set_image(url=s["image"]["original"])
        await ctx.send(embed=e)

    async def _jikan(self, ctx, tur: str, isim: str):
        async with ctx.typing():
            d = await self.bot.get(f"https://api.jikan.moe/v4/{tur}", params={"q": isim, "limit": 1, "sfw": "true"})
        if not d.get("data"):
            raise APIError("Bulunamadı.")
        a = d["data"][0]
        e = discord.Embed(title=a.get("title"), url=a.get("url"), description=cut(a.get("synopsis"), 1000), color=COLOR)
        if a.get("title_english") and a["title_english"] != a.get("title"):
            e.set_author(name=a["title_english"])
        e.add_field(name="⭐ Puan", value=str(a.get("score") or "-"))
        e.add_field(name="🏆 Sıra", value=f"#{a.get('rank') or '?'}")
        if tur == "anime":
            e.add_field(name="🎞️ Bölüm", value=str(a.get("episodes") or "?"))
        else:
            e.add_field(name="📖 Bölüm", value=str(a.get("chapters") or "?"))
        e.add_field(name="📌 Durum", value=a.get("status") or "-")
        e.add_field(name="🎭 Tür", value=", ".join(g["name"] for g in a.get("genres", [])) or "-")
        e.add_field(name="📅 Yıl", value=str(a.get("year") or ((a.get("published") or a.get("aired") or {}).get("from") or "?")[:4]))
        img = ((a.get("images") or {}).get("jpg") or {}).get("large_image_url")
        if img:
            e.set_thumbnail(url=img)
        await ctx.send(embed=e)

    @commands.command(name="anime", brief="Anime bilgisi")
    async def anime(self, ctx: commands.Context, *, isim: str):
        """MyAnimeList'ten anime bilgisi."""
        await self._jikan(ctx, "anime", isim)

    @commands.command(name="manga", brief="Manga bilgisi")
    async def manga(self, ctx: commands.Context, *, isim: str):
        """MyAnimeList'ten manga bilgisi."""
        await self._jikan(ctx, "manga", isim)

    @commands.command(name="muzik", aliases=["müzik", "sarki", "şarkı", "song"], brief="Şarkı bilgisi + önizleme")
    async def muzik(self, ctx: commands.Context, *, isim: str):
        """Şarkı ara: sanatçı, albüm, süre ve 30 sn önizleme linki."""
        async with ctx.typing():
            d = await self.bot.get("https://api.deezer.com/search", params={"q": isim, "limit": 1})
        if not d.get("data"):
            raise APIError("Şarkı bulunamadı.")
        t = d["data"][0]
        e = discord.Embed(title=f"🎵 {t['title']}", url=t.get("link"), color=COLOR)
        e.add_field(name="🎤 Sanatçı", value=t["artist"]["name"])
        e.add_field(name="💿 Albüm", value=t["album"]["title"])
        e.add_field(name="⏱️ Süre", value=f"{t['duration'] // 60}:{t['duration'] % 60:02d}")
        if t.get("preview"):
            e.add_field(name="▶️ Önizleme", value=f"[30 saniye dinle]({t['preview']})")
        e.set_thumbnail(url=t["album"].get("cover_xl") or t["album"].get("cover_big"))
        await ctx.send(embed=e)

    @commands.command(name="sozler", aliases=["sözler", "lyrics", "sarkisozu"], brief="Şarkı sözleri")
    async def sozler(self, ctx: commands.Context, *, sarki: str):
        """`.sozler sanatçı - şarkı` şeklinde şarkı sözlerini getirir."""
        if " - " in sarki:
            sanatci, ad = [x.strip() for x in sarki.split(" - ", 1)]
        else:
            async with ctx.typing():
                d = await self.bot.get("https://api.deezer.com/search", params={"q": sarki, "limit": 1})
            if not d.get("data"):
                raise APIError("Şarkı bulunamadı. `sanatçı - şarkı` şeklinde yaz.")
            sanatci, ad = d["data"][0]["artist"]["name"], d["data"][0]["title"]
        async with ctx.typing():
            d = await self.bot.get(f"https://api.lyrics.ovh/v1/{quote(sanatci)}/{quote(ad)}", timeout=25)
        lyr = (d.get("lyrics") or "").strip()
        if not lyr:
            raise APIError("Sözler bulunamadı.")
        await ctx.send(embed=discord.Embed(title=f"🎤 {sanatci} - {ad}", description=cut(lyr, 4000), color=COLOR))

    @commands.command(name="steam", brief="Steam oyunu (fiyat, oyuncu)")
    async def steam(self, ctx: commands.Context, *, oyun: str):
        """Steam'deki bir oyunun fiyatı, açıklaması ve anlık oyuncu sayısı."""
        async with ctx.typing():
            s = await self.bot.get("https://store.steampowered.com/api/storesearch/", params={"term": oyun, "l": "turkish", "cc": "tr"})
            if not s.get("items"):
                raise APIError("Steam'de bulunamadı.")
            appid = s["items"][0]["id"]
            d = await self.bot.get("https://store.steampowered.com/api/appdetails", params={"appids": appid, "cc": "tr", "l": "turkish"})
            g = (d.get(str(appid)) or {}).get("data") or {}
            oyuncu = None
            try:
                p = await self.bot.get("https://api.steampowered.com/ISteamUserStats/GetNumberOfCurrentPlayers/v1/", params={"appid": appid})
                oyuncu = (p.get("response") or {}).get("player_count")
            except APIError:
                pass
        e = discord.Embed(title=f"🎮 {g.get('name', s['items'][0]['name'])}", url=f"https://store.steampowered.com/app/{appid}", description=cut(strip_html(g.get("short_description")), 600), color=COLOR)
        fiyat = "Ücretsiz" if g.get("is_free") else (g.get("price_overview") or {}).get("final_formatted", "-")
        indirim = (g.get("price_overview") or {}).get("discount_percent")
        e.add_field(name="💰 Fiyat", value=fiyat + (f" (🔻%{indirim})" if indirim else ""))
        e.add_field(name="👥 Şu an oynayan", value=num(oyuncu) if oyuncu is not None else "-")
        e.add_field(name="📅 Çıkış", value=(g.get("release_date") or {}).get("date") or "-")
        e.add_field(name="🛠️ Geliştirici", value=", ".join(g.get("developers") or ["-"]))
        e.add_field(name="🎭 Tür", value=", ".join(x["description"] for x in g.get("genres", [])[:4]) or "-")
        if g.get("metacritic"):
            e.add_field(name="📊 Metacritic", value=str(g["metacritic"]["score"]))
        if g.get("header_image"):
            e.set_image(url=g["header_image"])
        await ctx.send(embed=e)

    @commands.command(name="minecraft", aliases=["mc", "mcserver"], brief="Minecraft sunucu durumu")
    async def minecraft(self, ctx: commands.Context, adres: str):
        """Bir Minecraft sunucusunun açık mı, kaç kişi var, sürümü ne."""
        async with ctx.typing():
            d = await self.bot.get(f"https://api.mcsrvstat.us/3/{quote(adres)}")
        if not d.get("online"):
            return await ctx.send(embed=discord.Embed(title=f"🔴 {adres}", description="Sunucu kapalı veya bulunamadı.", color=discord.Color.red()))
        e = discord.Embed(title=f"🟢 {adres}", description=cut("\n".join((d.get("motd") or {}).get("clean") or []), 500), color=discord.Color.green())
        e.add_field(name="👥 Oyuncu", value=f"{(d.get('players') or {}).get('online', 0)}/{(d.get('players') or {}).get('max', 0)}")
        e.add_field(name="📦 Sürüm", value=d.get("version") or "-")
        e.add_field(name="🌐 IP", value=f"{d.get('ip')}:{d.get('port')}")
        e.set_thumbnail(url=f"https://api.mcsrvstat.us/icon/{quote(adres)}")
        await ctx.send(embed=e)

    @commands.command(name="pokemon", aliases=["poke"], brief="Pokémon bilgisi")
    async def pokemon(self, ctx: commands.Context, isim: str):
        """Pokémon'un türü, istatistikleri ve resmi."""
        async with ctx.typing():
            p = await self.bot.get(f"https://pokeapi.co/api/v2/pokemon/{quote(isim.lower())}")
        e = discord.Embed(title=f"#{p['id']} {p['name'].title()}", color=COLOR)
        e.add_field(name="Tür", value=", ".join(t["type"]["name"].title() for t in p["types"]))
        e.add_field(name="Boy / Kilo", value=f"{p['height'] / 10} m / {p['weight'] / 10} kg")
        e.add_field(name="Yetenekler", value=", ".join(a["ability"]["name"] for a in p["abilities"]))
        e.add_field(name="İstatistikler", value="\n".join(f"`{s['stat']['name']:<16}` {s['base_stat']}" for s in p["stats"]), inline=False)
        art = ((p.get("sprites") or {}).get("other") or {}).get("official-artwork", {}).get("front_default")
        if art:
            e.set_image(url=art)
        await ctx.send(embed=e)

    @commands.command(name="kitap", aliases=["book"], brief="Kitap bilgisi")
    async def kitap(self, ctx: commands.Context, *, isim: str):
        """Kitabın yazarı, yayın yılı, sayfa sayısı ve kapağı."""
        async with ctx.typing():
            d = await self.bot.get("https://openlibrary.org/search.json", params={"q": isim, "limit": 1})
        if not d.get("docs"):
            raise APIError("Kitap bulunamadı.")
        b = d["docs"][0]
        e = discord.Embed(title=f"📚 {b.get('title')}", url=f"https://openlibrary.org{b.get('key', '')}", color=COLOR)
        e.add_field(name="✍️ Yazar", value=", ".join(b.get("author_name") or ["-"]))
        e.add_field(name="📅 İlk yayın", value=str(b.get("first_publish_year") or "-"))
        e.add_field(name="📄 Sayfa", value=str(b.get("number_of_pages_median") or "-"))
        e.add_field(name="🗂️ Baskı sayısı", value=str(b.get("edition_count") or "-"))
        if b.get("ratings_average"):
            e.add_field(name="⭐ Puan", value=f"{b['ratings_average']:.1f}/5")
        if b.get("cover_i"):
            e.set_thumbnail(url=f"https://covers.openlibrary.org/b/id/{b['cover_i']}-L.jpg")
        await ctx.send(embed=e)

    @commands.command(name="tarif", aliases=["yemek", "recipe"], brief="Yemek tarifi (rastgele veya ara)")
    async def tarif(self, ctx: commands.Context, *, yemek: str = None):
        """Yemek tarifi. İsim yazmazsan rastgele bir tarif gelir (İngilizce)."""
        async with ctx.typing():
            if yemek:
                d = await self.bot.get("https://www.themealdb.com/api/json/v1/1/search.php", params={"s": yemek})
            else:
                d = await self.bot.get("https://www.themealdb.com/api/json/v1/1/random.php")
        if not d.get("meals"):
            raise APIError("Tarif bulunamadı. (İngilizce yazmayı dene: chicken, pasta, soup...)")
        m = random.choice(d["meals"][:5]) if yemek else d["meals"][0]
        malz = [f"• {m.get(f'strMeasure{i}', '').strip()} {m[f'strIngredient{i}'].strip()}" for i in range(1, 21) if (m.get(f"strIngredient{i}") or "").strip()]
        e = discord.Embed(title=f"🍽️ {m['strMeal']}", url=m.get("strSource") or m.get("strYoutube") or None, color=COLOR)
        e.add_field(name="Kategori", value=f"{m.get('strCategory')} • {m.get('strArea')}")
        e.add_field(name="Malzemeler", value=cut("\n".join(malz), 1000), inline=False)
        e.add_field(name="Yapılışı", value=cut(m.get("strInstructions"), 1000), inline=False)
        e.set_thumbnail(url=m.get("strMealThumb"))
        await ctx.send(embed=e)

    @commands.command(name="kokteyl", aliases=["icecek", "içecek", "cocktail"], brief="Kokteyl / içecek tarifi")
    async def kokteyl(self, ctx: commands.Context, *, isim: str = None):
        """İçecek tarifi. İsim yazmazsan rastgele."""
        async with ctx.typing():
            if isim:
                d = await self.bot.get("https://www.thecocktaildb.com/api/json/v1/1/search.php", params={"s": isim})
            else:
                d = await self.bot.get("https://www.thecocktaildb.com/api/json/v1/1/random.php")
        if not d.get("drinks") or not isinstance(d["drinks"], list):
            raise APIError("İçecek bulunamadı.")
        c = d["drinks"][0]
        malz = [f"• {(c.get(f'strMeasure{i}') or '').strip()} {c[f'strIngredient{i}']}" for i in range(1, 16) if c.get(f"strIngredient{i}")]
        e = discord.Embed(title=f"🍹 {c['strDrink']}", color=COLOR)
        e.add_field(name="Tür", value=f"{c.get('strCategory')} • {c.get('strAlcoholic')}")
        e.add_field(name="Malzemeler", value=cut("\n".join(malz), 1000), inline=False)
        e.add_field(name="Yapılışı", value=cut(c.get("strInstructions"), 1000), inline=False)
        e.set_thumbnail(url=c.get("strDrinkThumb"))
        await ctx.send(embed=e)


async def setup(bot):
    await bot.add_cog(Medya(bot))
