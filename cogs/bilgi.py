from __future__ import annotations

import html
import os
import re
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone
from urllib.parse import quote
from zoneinfo import ZoneInfo

import discord
from discord.ext import commands

from utils import COLOR, APIError, cut, num

WMO = {
    0: "☀️ Açık", 1: "🌤️ Az bulutlu", 2: "⛅ Parçalı bulutlu", 3: "☁️ Kapalı",
    45: "🌫️ Sisli", 48: "🌫️ Kırağılı sis", 51: "🌦️ Hafif çisenti", 53: "🌦️ Çisenti",
    55: "🌧️ Yoğun çisenti", 56: "🌧️ Dondurucu çisenti", 57: "🌧️ Dondurucu çisenti",
    61: "🌦️ Hafif yağmur", 63: "🌧️ Yağmur", 65: "🌧️ Şiddetli yağmur",
    66: "🌧️ Dondurucu yağmur", 67: "🌧️ Dondurucu yağmur", 71: "🌨️ Hafif kar",
    73: "🌨️ Kar", 75: "❄️ Yoğun kar", 77: "🌨️ Kar taneleri", 80: "🌦️ Sağanak",
    81: "🌧️ Kuvvetli sağanak", 82: "⛈️ Şiddetli sağanak", 85: "🌨️ Kar sağanağı",
    86: "❄️ Yoğun kar sağanağı", 95: "⛈️ Gök gürültülü fırtına", 96: "⛈️ Dolu ile fırtına",
    99: "⛈️ Şiddetli dolu fırtınası",
}
GUNLER = ["Pzt", "Sal", "Çar", "Per", "Cum", "Cmt", "Paz"]


def strip_html(s: str | None) -> str:
    return html.unescape(re.sub(r"<[^>]+>", "", s or "")).strip()


class Bilgi(commands.Cog, name="Bilgi"):
    """Ansiklopedi, hava, sözlük, çeviri, haber, deprem ve daha fazlası."""

    emoji = "🧠"
    sira = 5

    def __init__(self, bot):
        self.bot = bot

    async def _konum(self, yer: str) -> dict:
        d = await self.bot.get(
            "https://geocoding-api.open-meteo.com/v1/search",
            params={"name": yer, "count": 1, "language": "tr", "format": "json"},
        )
        if not d.get("results"):
            raise APIError(f"`{yer}` diye bir yer bulamadım.")
        return d["results"][0]

    # ------------------------------------------------------------------ #
    @commands.command(name="wiki", aliases=["vikipedi", "wikipedia", "nedir", "kimdir"], brief="Vikipedi'de ara")
    async def wiki(self, ctx: commands.Context, *, konu: str):
        """Herhangi bir konu hakkında Vikipedi özeti (önce Türkçe, yoksa İngilizce)."""
        async with ctx.typing():
            for lang in ("tr", "en"):
                s = await self.bot.get(
                    f"https://{lang}.wikipedia.org/w/api.php",
                    params={"action": "query", "list": "search", "srsearch": konu, "format": "json", "srlimit": 1},
                )
                hits = (s.get("query") or {}).get("search") or []
                if hits:
                    title = hits[0]["title"]
                    d = await self.bot.get(f"https://{lang}.wikipedia.org/api/rest_v1/page/summary/{quote(title.replace(' ', '_'), safe='')}")
                    break
            else:
                raise APIError("Vikipedi'de bununla ilgili bir şey bulamadım.")
        e = discord.Embed(
            title=d.get("title"),
            url=((d.get("content_urls") or {}).get("desktop") or {}).get("page"),
            description=cut(d.get("extract"), 1500),
            color=COLOR,
        )
        if (d.get("thumbnail") or {}).get("source"):
            e.set_thumbnail(url=d["thumbnail"]["source"])
        e.set_footer(text=f"Vikipedi ({lang.upper()})")
        await ctx.send(embed=e)

    @commands.command(name="hava", aliases=["havadurumu", "weather"], brief="Hava durumu (.hava istanbul)")
    async def hava(self, ctx: commands.Context, *, sehir: str = "İstanbul"):
        """Bir şehrin anlık hava durumu ve 3 günlük tahmini."""
        async with ctx.typing():
            k = await self._konum(sehir)
            d = await self.bot.get(
                "https://api.open-meteo.com/v1/forecast",
                params={
                    "latitude": k["latitude"], "longitude": k["longitude"],
                    "current": "temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m,precipitation",
                    "daily": "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset",
                    "timezone": "auto", "forecast_days": 4,
                },
            )
        c, dl = d["current"], d["daily"]
        yer = ", ".join(x for x in (k.get("name"), k.get("admin1"), k.get("country")) if x)
        e = discord.Embed(title=f"🌍 {yer}", color=COLOR, description=f"## {WMO.get(c['weather_code'], '❔')}  {c['temperature_2m']}°C")
        e.add_field(name="🤒 Hissedilen", value=f"{c['apparent_temperature']}°C")
        e.add_field(name="💧 Nem", value=f"%{c['relative_humidity_2m']}")
        e.add_field(name="💨 Rüzgar", value=f"{c['wind_speed_10m']} km/s")
        e.add_field(name="🌅 Gün doğumu", value=dl["sunrise"][0][-5:])
        e.add_field(name="🌇 Gün batımı", value=dl["sunset"][0][-5:])
        e.add_field(name="🌧️ Yağış", value=f"{c['precipitation']} mm")
        tahmin = []
        for i in range(len(dl["time"])):
            gun = "Bugün" if i == 0 else GUNLER[datetime.fromisoformat(dl["time"][i]).weekday()]
            tahmin.append(
                f"**{gun}:** {WMO.get(dl['weather_code'][i], '❔')} {dl['temperature_2m_min'][i]:.0f}° / {dl['temperature_2m_max'][i]:.0f}° • ☔ %{dl['precipitation_probability_max'][i] or 0}"
            )
        e.add_field(name="📅 Tahmin", value="\n".join(tahmin), inline=False)
        e.set_footer(text="Veri: Open-Meteo")
        await ctx.send(embed=e)

    @commands.command(name="saat", aliases=["time", "saatkac"], brief="Bir şehirde saat kaç")
    async def saat(self, ctx: commands.Context, *, sehir: str = "İstanbul"):
        """Dünyanın herhangi bir şehrindeki yerel saat."""
        k = await self._konum(sehir)
        tz = k.get("timezone") or "UTC"
        now = datetime.now(ZoneInfo(tz))
        off = now.utcoffset() or timedelta()
        h = off.total_seconds() / 3600
        await ctx.send(
            embed=discord.Embed(
                title=f"🕐 {k['name']}, {k.get('country', '')}",
                description=f"## {now:%H:%M:%S}\n📅 {now:%d.%m.%Y} ({GUNLER[now.weekday()]})\n🌐 `{tz}` (UTC{'+' if h >= 0 else ''}{h:g})",
                color=COLOR,
            )
        )

    @commands.command(name="ulke", aliases=["ülke", "country"], brief="Ülke bilgisi")
    async def ulke(self, ctx: commands.Context, *, isim: str):
        """Ülkenin başkenti, nüfusu, para birimi, dili, bayrağı..."""
        fields = "name,capital,population,region,subregion,flags,currencies,languages,area,timezones,translations,cca2,borders,car,idd,maps"
        async with ctx.typing():
            d = None
            for path in (f"translation/{quote(isim)}", f"name/{quote(isim)}"):
                try:
                    d = await self.bot.get(f"https://restcountries.com/v3.1/{path}", params={"fields": fields})
                    if d:
                        break
                except APIError:
                    continue
            if not d:
                raise APIError("Ülke bulunamadı.")
            c = d[0]
        tr_ad = ((c.get("translations") or {}).get("tur") or {}).get("common") or c["name"]["common"]
        e = discord.Embed(title=f"{tr_ad} ({c['name']['official']})", url=(c.get("maps") or {}).get("googleMaps"), color=COLOR)
        e.add_field(name="🏛️ Başkent", value=", ".join(c.get("capital") or ["-"]))
        e.add_field(name="👥 Nüfus", value=num(c.get("population")))
        e.add_field(name="📐 Yüzölçümü", value=f"{num(c.get('area'))} km²")
        e.add_field(name="🌍 Bölge", value=f"{c.get('region')} / {c.get('subregion') or '-'}")
        e.add_field(name="💰 Para", value=", ".join(f"{v.get('name')} ({k}, {v.get('symbol', '')})" for k, v in (c.get("currencies") or {}).items()) or "-")
        e.add_field(name="🗣️ Dil", value=", ".join((c.get("languages") or {}).values()) or "-")
        idd = c.get("idd") or {}
        e.add_field(name="📞 Telefon kodu", value=(idd.get("root", "") + ((idd.get("suffixes") or [""])[0] if len(idd.get("suffixes") or []) == 1 else "")) or "-")
        e.add_field(name="🚗 Trafik yönü", value={"right": "Sağ", "left": "Sol"}.get((c.get("car") or {}).get("side"), "-"))
        e.add_field(name="🕐 Saat dilimi", value=", ".join((c.get("timezones") or [])[:3]))
        if (c.get("flags") or {}).get("png"):
            e.set_thumbnail(url=c["flags"]["png"])
        await ctx.send(embed=e)

    @commands.command(name="tdk", aliases=["anlam", "sozluk", "sözlük"], brief="Türkçe kelime anlamı (TDK)")
    async def tdk(self, ctx: commands.Context, *, kelime: str):
        """TDK Güncel Türkçe Sözlük'te kelimenin anlamları."""
        async with ctx.typing():
            d = await self.bot.get("https://sozluk.gov.tr/gts", params={"ara": kelime})
        if not isinstance(d, list) or not d:
            raise APIError("TDK sözlükte bulunamadı.")
        m = d[0]
        lines = []
        for i, a in enumerate(m.get("anlamlarListe", [])[:8], 1):
            tur = ", ".join(o.get("tam_adi", "") for o in a.get("ozelliklerListe") or [])
            ornek = ((a.get("orneklerListe") or [{}])[0]).get("ornek")
            lines.append(f"**{i}.** {f'*({tur})* ' if tur else ''}{a.get('anlam')}" + (f"\n> _{ornek}_" if ornek else ""))
        e = discord.Embed(title=f"📖 {m.get('madde')}", description=cut("\n".join(lines), 4000), color=COLOR)
        if m.get("lisan"):
            e.set_footer(text=f"Köken: {m['lisan']}")
        await ctx.send(embed=e)

    @commands.command(name="ingilizce", aliases=["dictionary", "dict", "eng"], brief="İngilizce kelime anlamı")
    async def ingilizce(self, ctx: commands.Context, kelime: str):
        """İngilizce kelimenin tanımı, okunuşu, eş anlamlıları."""
        async with ctx.typing():
            d = await self.bot.get(f"https://api.dictionaryapi.dev/api/v2/entries/en/{quote(kelime)}")
        w = d[0]
        e = discord.Embed(title=f"📘 {w['word']}  {w.get('phonetic', '')}", color=COLOR)
        for m in w.get("meanings", [])[:4]:
            defs = "\n".join(f"• {x['definition']}" + (f"\n  _e.g. {x['example']}_" if x.get("example") else "") for x in m["definitions"][:3])
            if m.get("synonyms"):
                defs += f"\n**Eş anlam:** {', '.join(m['synonyms'][:5])}"
            e.add_field(name=m["partOfSpeech"], value=cut(defs, 1000), inline=False)
        await ctx.send(embed=e)

    @commands.command(name="ceviri", aliases=["çeviri", "cevir", "çevir", "translate", "tr"], brief="Çeviri (.ceviri en hello)")
    async def ceviri(self, ctx: commands.Context, *, metin: str):
        """Metni çevirir. Varsayılan hedef Türkçe.
        `.ceviri hello world` → Türkçeye
        `.ceviri en merhaba dünya` → İngilizceye (ilk kelime 2 harfli dil kodu ise hedef dil olur)"""
        parts = metin.split(maxsplit=1)
        hedef = "tr"
        if len(parts) == 2 and len(parts[0]) in (2, 3) and parts[0].isalpha() and parts[0].islower() and parts[0] in DILLER:
            hedef, metin = parts
        async with ctx.typing():
            try:
                d = await self.bot.get(
                    "https://translate.googleapis.com/translate_a/single",
                    params={"client": "gtx", "sl": "auto", "tl": hedef, "dt": "t", "q": metin},
                )
                sonuc = "".join(x[0] for x in d[0] if x and x[0])
                kaynak = d[2] if len(d) > 2 and isinstance(d[2], str) else "auto"
            except (APIError, TypeError, IndexError):
                d = await self.bot.get(
                    "https://api.mymemory.translated.net/get", params={"q": metin, "langpair": f"autodetect|{hedef}"}
                )
                sonuc = d["responseData"]["translatedText"]
                kaynak = "auto"
        e = discord.Embed(color=COLOR)
        e.add_field(name=f"📥 {DILLER.get(kaynak, kaynak)}", value=cut(metin, 1000), inline=False)
        e.add_field(name=f"📤 {DILLER.get(hedef, hedef)}", value=cut(sonuc, 1000), inline=False)
        await ctx.send(embed=e)

    @commands.command(name="deprem", aliases=["depremler", "earthquake"], brief="Son depremler (.deprem dunya)")
    async def deprem(self, ctx: commands.Context, bolge: str = "tr"):
        """Türkiye'deki son depremler (AFAD/Kandilli). `.deprem dunya` → dünyadaki büyük depremler."""
        async with ctx.typing():
            lines = []
            if bolge.lower() in ("dunya", "dünya", "world"):
                d = await self.bot.get("https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson")
                for f in d.get("features", [])[:10]:
                    p = f["properties"]
                    t = datetime.fromtimestamp(p["time"] / 1000, ZoneInfo("Europe/Istanbul"))
                    lines.append(f"**{p['mag']:.1f}** • {p['place']} • `{t:%d.%m %H:%M}`")
                baslik, kaynak = "🌍 Dünyada son 24 saatin büyük depremleri (4.5+)", "USGS"
            else:
                try:
                    now = datetime.now(timezone.utc)
                    d = await self.bot.get(
                        "https://deprem.afad.gov.tr/apiv2/event/filter",
                        params={
                            "start": (now - timedelta(days=2)).strftime("%Y-%m-%dT%H:%M:%S"),
                            "end": now.strftime("%Y-%m-%dT%H:%M:%S"),
                            "orderby": "timedesc", "limit": 10, "format": "json",
                        },
                    )
                    for q in d[:10]:
                        t = datetime.fromisoformat(q["date"].replace("Z", "")).replace(tzinfo=timezone.utc).astimezone(ZoneInfo("Europe/Istanbul"))
                        lines.append(f"**{float(q['magnitude']):.1f}** • {q['location']} • {float(q['depth']):.1f} km • `{t:%d.%m %H:%M}`")
                    kaynak = "AFAD"
                except (APIError, KeyError, TypeError, ValueError):
                    d = await self.bot.get("https://api.orhanaydogdu.com.tr/deprem/kandilli/live")
                    for q in (d.get("result") or [])[:10]:
                        lines.append(f"**{q['mag']}** • {q['title']} • {q.get('depth', '?')} km • `{q.get('date_time', q.get('date', ''))[5:16]}`")
                    kaynak = "Kandilli"
                baslik = "🇹🇷 Türkiye'deki son depremler"
        if not lines:
            raise APIError("Deprem verisi alınamadı.")
        e = discord.Embed(title=baslik, description="\n".join(lines), color=discord.Color.orange())
        e.set_footer(text=f"Kaynak: {kaynak} • Büyüklük • Yer • Derinlik • Saat (TSİ)")
        await ctx.send(embed=e)

    @commands.command(name="namaz", aliases=["ezan", "vakit", "namazvakti"], brief="Namaz vakitleri")
    async def namaz(self, ctx: commands.Context, *, sehir: str = "İstanbul"):
        """Bir şehrin bugünkü namaz vakitleri (Diyanet hesaplaması)."""
        async with ctx.typing():
            d = await self.bot.get(
                "https://api.aladhan.com/v1/timingsByAddress", params={"address": sehir, "method": 13}
            )
        data = d["data"]
        t = data["timings"]
        isimler = [("Imsak", "🌌 İmsak"), ("Sunrise", "🌅 Güneş"), ("Dhuhr", "☀️ Öğle"), ("Asr", "🌤️ İkindi"), ("Maghrib", "🌇 Akşam"), ("Isha", "🌙 Yatsı")]
        e = discord.Embed(title=f"🕌 {sehir.title()} namaz vakitleri", color=COLOR)
        for k, ad in isimler:
            e.add_field(name=ad, value=f"**{t[k][:5]}**")
        h = data["date"]["hijri"]
        e.set_footer(text=f"{data['date']['readable']} • Hicri: {h['day']} {h['month']['en']} {h['year']}")
        await ctx.send(embed=e)

    @commands.command(name="tatil", aliases=["bayram", "resmitatil"], brief="Resmi tatiller")
    async def tatil(self, ctx: commands.Context, ulke_kodu: str = "TR"):
        """Yaklaşan resmi tatiller. Ülke kodu verebilirsin: `.tatil US`"""
        y = datetime.now().year
        async with ctx.typing():
            d = await self.bot.get(f"https://date.nager.at/api/v3/PublicHolidays/{y}/{ulke_kodu.upper()}")
            try:
                d += await self.bot.get(f"https://date.nager.at/api/v3/PublicHolidays/{y + 1}/{ulke_kodu.upper()}")
            except APIError:
                pass
        today = datetime.now().date().isoformat()
        up = [h for h in d if h["date"] >= today][:10]
        lines = []
        for h in up:
            dt = datetime.fromisoformat(h["date"])
            kalan = (dt.date() - datetime.now().date()).days
            lines.append(f"📅 **{dt:%d.%m.%Y}** ({GUNLER[dt.weekday()]}) — {h['localName']}  `{kalan} gün`")
        await ctx.send(embed=discord.Embed(title=f"🎉 Yaklaşan resmi tatiller ({ulke_kodu.upper()})", description="\n".join(lines) or "-", color=COLOR))

    @commands.command(name="haber", aliases=["haberler", "news", "gundem", "gündem"], brief="Son dakika haberler")
    async def haber(self, ctx: commands.Context, *, konu: str = None):
        """Google Haberler'den güncel haberler. Konu yazarsan o konuda arar."""
        url = "https://news.google.com/rss" + ("/search" if konu else "")
        params = {"hl": "tr", "gl": "TR", "ceid": "TR:tr"}
        if konu:
            params["q"] = konu
        async with ctx.typing():
            raw = await self.bot.get(url, params=params, text=True)
        try:
            root = ET.fromstring(raw)
        except ET.ParseError:
            raise APIError("Haberler okunamadı.") from None
        items = root.findall(".//item")[:8]
        if not items:
            raise APIError("Haber bulunamadı.")
        lines = []
        for it in items:
            title = it.findtext("title") or ""
            link = it.findtext("link") or ""
            src = it.findtext("source") or ""
            if src and title.endswith(f" - {src}"):
                title = title[: -len(src) - 3]
            lines.append(f"📰 [{cut(title, 120)}]({link})" + (f" — *{src}*" if src else ""))
        await ctx.send(
            embed=discord.Embed(
                title=f"🗞️ {'Haberler: ' + konu if konu else 'Gündem'}", description="\n".join(lines), color=COLOR
            ).set_footer(text="Kaynak: Google Haberler")
        )

    @commands.command(name="ip", aliases=["ipsorgu"], brief="IP adresi bilgisi")
    async def ip(self, ctx: commands.Context, adres: str):
        """Bir IP adresinin ülke, şehir, servis sağlayıcı bilgisi."""
        async with ctx.typing():
            d = await self.bot.get(f"https://ipwho.is/{quote(adres)}")
        if not d.get("success"):
            raise APIError(d.get("message") or "Geçersiz IP.")
        e = discord.Embed(title=f"🌐 {d['ip']} {(d.get('flag') or {}).get('emoji', '')}", color=COLOR)
        e.add_field(name="Ülke", value=d.get("country") or "-")
        e.add_field(name="Şehir", value=f"{d.get('city', '-')}, {d.get('region', '')}")
        e.add_field(name="ISP", value=(d.get("connection") or {}).get("isp") or "-")
        e.add_field(name="Organizasyon", value=(d.get("connection") or {}).get("org") or "-")
        e.add_field(name="Saat dilimi", value=(d.get("timezone") or {}).get("id") or "-")
        e.add_field(name="Tür", value=d.get("type") or "-")
        await ctx.send(embed=e)

    @commands.command(name="github", aliases=["gh"], brief="GitHub kullanıcı/repo")
    async def github(self, ctx: commands.Context, hedef: str):
        """`.github kullanici` veya `.github sahip/repo`"""
        async with ctx.typing():
            if "/" in hedef:
                r = await self.bot.get(f"https://api.github.com/repos/{hedef}")
                e = discord.Embed(title=r["full_name"], url=r["html_url"], description=r.get("description") or "-", color=COLOR)
                e.add_field(name="⭐ Yıldız", value=num(r["stargazers_count"]))
                e.add_field(name="🍴 Fork", value=num(r["forks_count"]))
                e.add_field(name="🐛 Açık issue", value=num(r["open_issues_count"]))
                e.add_field(name="💻 Dil", value=r.get("language") or "-")
                e.add_field(name="📜 Lisans", value=(r.get("license") or {}).get("spdx_id") or "-")
                e.add_field(name="🔄 Son push", value=r["pushed_at"][:10])
                e.set_thumbnail(url=r["owner"]["avatar_url"])
            else:
                u = await self.bot.get(f"https://api.github.com/users/{hedef}")
                e = discord.Embed(title=u.get("name") or u["login"], url=u["html_url"], description=u.get("bio") or None, color=COLOR)
                e.add_field(name="📦 Repo", value=num(u["public_repos"]))
                e.add_field(name="👥 Takipçi", value=num(u["followers"]))
                e.add_field(name="➡️ Takip", value=num(u["following"]))
                e.add_field(name="📍 Konum", value=u.get("location") or "-")
                e.add_field(name="🏢 Şirket", value=u.get("company") or "-")
                e.add_field(name="📅 Katılım", value=u["created_at"][:10])
                e.set_thumbnail(url=u["avatar_url"])
        await ctx.send(embed=e)

    @commands.command(name="paket", aliases=["npm", "pypi", "pip"], brief="npm / PyPI paket bilgisi")
    async def paket(self, ctx: commands.Context, isim: str):
        """Yazılım paketi bilgisi. `.npm react` → npm, `.pypi requests` → PyPI. `.paket` ikisine de bakar."""
        alias = ctx.invoked_with.lower()
        async with ctx.typing():
            if alias in ("pypi", "pip"):
                kaynaklar = ["pypi"]
            elif alias == "npm":
                kaynaklar = ["npm"]
            else:
                kaynaklar = ["npm", "pypi"]
            for k in kaynaklar:
                try:
                    if k == "npm":
                        d = await self.bot.get(f"https://registry.npmjs.org/{quote(isim, safe='@')}")
                        v = (d.get("dist-tags") or {}).get("latest")
                        e = discord.Embed(title=f"📦 {d['name']} (npm)", url=f"https://www.npmjs.com/package/{d['name']}", description=d.get("description"), color=COLOR)
                        e.add_field(name="Sürüm", value=v or "-")
                        e.add_field(name="Lisans", value=str(d.get("license") or "-"))
                        e.add_field(name="Ana sayfa", value=d.get("homepage") or "-", inline=False)
                    else:
                        d = (await self.bot.get(f"https://pypi.org/pypi/{isim}/json"))["info"]
                        e = discord.Embed(title=f"🐍 {d['name']} (PyPI)", url=d.get("package_url"), description=d.get("summary"), color=COLOR)
                        e.add_field(name="Sürüm", value=d.get("version") or "-")
                        e.add_field(name="Yazar", value=d.get("author") or "-")
                        e.add_field(name="Python", value=d.get("requires_python") or "-")
                        e.add_field(name="Kurulum", value=f"`pip install {d['name']}`", inline=False)
                    return await ctx.send(embed=e)
                except APIError:
                    continue
        raise APIError("Paket bulunamadı.")

    @commands.command(name="nasa", aliases=["apod", "uzayfoto"], brief="NASA günün uzay fotoğrafı")
    async def nasa(self, ctx: commands.Context):
        """NASA Astronomy Picture of the Day."""
        async with ctx.typing():
            d = await self.bot.get("https://api.nasa.gov/planetary/apod", params={"api_key": os.getenv("NASA_API_KEY", "DEMO_KEY")})
        e = discord.Embed(title=f"🔭 {d.get('title')}", description=cut(d.get("explanation"), 1500), color=COLOR, url=d.get("hdurl") or d.get("url"))
        if d.get("media_type") == "image":
            e.set_image(url=d.get("url"))
        else:
            e.add_field(name="Video", value=d.get("url"))
        e.set_footer(text=f"NASA APOD • {d.get('date')}")
        await ctx.send(embed=e)

    @commands.command(name="iss", aliases=["uzayistasyonu"], brief="ISS şu an nerede")
    async def iss(self, ctx: commands.Context):
        """Uluslararası Uzay İstasyonu'nun anlık konumu."""
        async with ctx.typing():
            d = await self.bot.get("https://api.wheretheiss.at/v1/satellites/25544")
        lat, lon = d["latitude"], d["longitude"]
        e = discord.Embed(title="🛰️ ISS şu an burada", color=COLOR, url=f"https://www.google.com/maps?q={lat},{lon}")
        e.add_field(name="Enlem", value=f"{lat:.4f}")
        e.add_field(name="Boylam", value=f"{lon:.4f}")
        e.add_field(name="İrtifa", value=f"{d['altitude']:.0f} km")
        e.add_field(name="Hız", value=f"{num(d['velocity'])} km/s")
        e.add_field(name="Görünürlük", value={"daylight": "☀️ Gündüz", "eclipsed": "🌑 Gölgede"}.get(d.get("visibility"), "-"))
        await ctx.send(embed=e)

    @commands.command(name="astronot", aliases=["uzaydakiler", "astronotlar"], brief="Şu an uzayda kimler var")
    async def astronot(self, ctx: commands.Context):
        """Şu anda uzayda bulunan insanlar."""
        async with ctx.typing():
            d = await self.bot.get("http://api.open-notify.org/astros.json")
        lines = [f"👨‍🚀 {p['name']} — *{p['craft']}*" for p in d.get("people", [])]
        await ctx.send(embed=discord.Embed(title=f"🚀 Şu an uzayda {d.get('number', len(lines))} kişi var", description="\n".join(lines) or "-", color=COLOR))

    @commands.command(name="urban", aliases=["ud", "argo"], brief="Urban Dictionary (argo)")
    async def urban(self, ctx: commands.Context, *, terim: str):
        """İngilizce argo kelimelerin Urban Dictionary tanımı."""
        async with ctx.typing():
            d = await self.bot.get("https://api.urbandictionary.com/v0/define", params={"term": terim})
        if not d.get("list"):
            raise APIError("Tanım bulunamadı.")
        x = max(d["list"][:5], key=lambda i: i.get("thumbs_up", 0))
        clean = lambda s: re.sub(r"\[([^\]]+)\]", r"\1", s or "")  # noqa: E731
        e = discord.Embed(title=x["word"], url=x.get("permalink"), description=cut(clean(x["definition"]), 1500), color=COLOR)
        if x.get("example"):
            e.add_field(name="Örnek", value=cut(clean(x["example"]), 1000), inline=False)
        e.set_footer(text=f"👍 {x.get('thumbs_up', 0)}  👎 {x.get('thumbs_down', 0)}")
        await ctx.send(embed=e)

    @commands.command(name="sayi", aliases=["sayı", "number"], brief="Bir sayı hakkında ilginç bilgi")
    async def sayi(self, ctx: commands.Context, sayi: int = None):
        """Bir sayı hakkında ilginç bilgi (İngilizce). Sayı yazmazsan rastgele."""
        async with ctx.typing():
            t = await self.bot.get(f"http://numbersapi.com/{sayi if sayi is not None else 'random'}/trivia", text=True)
        await ctx.send(embed=discord.Embed(title="🔢 Sayı bilgisi", description=t, color=COLOR))



DILLER = {
    "tr": "Türkçe", "en": "İngilizce", "de": "Almanca", "fr": "Fransızca", "es": "İspanyolca",
    "it": "İtalyanca", "ru": "Rusça", "ar": "Arapça", "ja": "Japonca", "ko": "Korece",
    "zh": "Çince", "pt": "Portekizce", "nl": "Felemenkçe", "az": "Azerbaycanca", "fa": "Farsça",
    "el": "Yunanca", "pl": "Lehçe", "uk": "Ukraynaca", "sv": "İsveççe", "hi": "Hintçe",
    "ku": "Kürtçe", "bg": "Bulgarca", "ro": "Romence", "kk": "Kazakça", "uz": "Özbekçe",
    "auto": "Otomatik",
}


async def setup(bot):
    await bot.add_cog(Bilgi(bot))
