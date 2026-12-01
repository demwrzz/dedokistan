from __future__ import annotations

import ast
import asyncio
import base64
import math
import operator
import re
import secrets
import string
from datetime import timedelta
from urllib.parse import quote

import discord
from discord.ext import commands

from utils import COLOR, APIError, cut

# ----------------------------- güvenli hesap makinesi ----------------------- #
_OPS = {
    ast.Add: operator.add, ast.Sub: operator.sub, ast.Mult: operator.mul, ast.Div: operator.truediv,
    ast.FloorDiv: operator.floordiv, ast.Mod: operator.mod, ast.Pow: operator.pow,
    ast.USub: operator.neg, ast.UAdd: operator.pos,
}
_FUNCS = {
    "sqrt": math.sqrt, "karekok": math.sqrt, "sin": lambda x: math.sin(math.radians(x)),
    "cos": lambda x: math.cos(math.radians(x)), "tan": lambda x: math.tan(math.radians(x)),
    "log": math.log10, "ln": math.log, "abs": abs, "round": round, "floor": math.floor,
    "ceil": math.ceil, "fact": math.factorial, "faktoriyel": math.factorial,
}
_CONSTS = {"pi": math.pi, "e": math.e}


def _eval(node):
    if isinstance(node, ast.Expression):
        return _eval(node.body)
    if isinstance(node, ast.Constant) and isinstance(node.value, (int, float)):
        return node.value
    if isinstance(node, ast.Name) and node.id in _CONSTS:
        return _CONSTS[node.id]
    if isinstance(node, ast.BinOp) and type(node.op) in _OPS:
        l, r = _eval(node.left), _eval(node.right)
        if isinstance(node.op, ast.Pow) and (abs(r) > 1000 or abs(l) > 1e6):
            raise ValueError("Sayı çok büyük")
        return _OPS[type(node.op)](l, r)
    if isinstance(node, ast.UnaryOp) and type(node.op) in _OPS:
        return _OPS[type(node.op)](_eval(node.operand))
    if isinstance(node, ast.Call) and isinstance(node.func, ast.Name) and node.func.id in _FUNCS:
        args = [_eval(a) for a in node.args]
        if node.func.id in ("fact", "faktoriyel") and args and args[0] > 500:
            raise ValueError("Sayı çok büyük")
        return _FUNCS[node.func.id](*args)
    raise ValueError("Geçersiz ifade")


# ----------------------------------- birimler ------------------------------ #
BIRIMLER = {
    # uzunluk (metre)
    "mm": ("uzunluk", 0.001), "cm": ("uzunluk", 0.01), "m": ("uzunluk", 1), "km": ("uzunluk", 1000),
    "inch": ("uzunluk", 0.0254), "in": ("uzunluk", 0.0254), "ft": ("uzunluk", 0.3048), "feet": ("uzunluk", 0.3048),
    "yd": ("uzunluk", 0.9144), "mil": ("uzunluk", 1609.344), "mi": ("uzunluk", 1609.344), "deniz-mili": ("uzunluk", 1852),
    # ağırlık (kg)
    "mg": ("agirlik", 1e-6), "g": ("agirlik", 0.001), "kg": ("agirlik", 1), "ton": ("agirlik", 1000),
    "lb": ("agirlik", 0.45359237), "pound": ("agirlik", 0.45359237), "oz": ("agirlik", 0.028349523),
    # hacim (litre)
    "ml": ("hacim", 0.001), "l": ("hacim", 1), "litre": ("hacim", 1), "m3": ("hacim", 1000),
    "galon": ("hacim", 3.785411784), "gal": ("hacim", 3.785411784), "bardak": ("hacim", 0.2),
    # hız (m/s)
    "kmh": ("hiz", 1 / 3.6), "km/h": ("hiz", 1 / 3.6), "ms": ("hiz", 1), "m/s": ("hiz", 1), "mph": ("hiz", 0.44704), "knot": ("hiz", 0.514444),
    # veri (byte)
    "b": ("veri", 1), "kb": ("veri", 1024), "mb": ("veri", 1024**2), "gb": ("veri", 1024**3), "tb": ("veri", 1024**4),
    # zaman (saniye)
    "sn": ("zaman", 1), "s": ("zaman", 1), "dk": ("zaman", 60), "min": ("zaman", 60), "sa": ("zaman", 3600), "h": ("zaman", 3600),
    "gun": ("zaman", 86400), "gün": ("zaman", 86400), "hafta": ("zaman", 604800), "yil": ("zaman", 31536000), "yıl": ("zaman", 31536000),
}
SICAKLIK = {"c", "f", "k"}

SURE_RE = re.compile(r"(\d+)\s*(sn|s|dk|m|sa|h|g|d)", re.I)
SURE_CARPAN = {"sn": 1, "s": 1, "dk": 60, "m": 60, "sa": 3600, "h": 3600, "g": 86400, "d": 86400}


class Araclar(commands.Cog, name="Araçlar"):
    """Hesap makinesi, birim çevirici, QR, link kısaltma, şifre, anket, hatırlatıcı..."""

    emoji = "🛠️"
    sira = 7

    def __init__(self, bot):
        self.bot = bot

    @commands.command(name="hesapla", aliases=["hesap", "calc", "math"], brief="Hesap makinesi")
    async def hesapla(self, ctx: commands.Context, *, ifade: str):
        """Matematik işlemi yapar. `+ - * / ** % sqrt() sin() cos() log() pi` destekler.
        Örn: `.hesapla (5+3)*2^3`, `.hesapla sqrt(144)`"""
        temiz = ifade.replace("^", "**").replace("x", "*").replace("×", "*").replace("÷", "/")
        temiz = re.sub(r"(\d),(\d)", r"\1.\2", temiz)
        try:
            sonuc = _eval(ast.parse(temiz, mode="eval"))
        except ZeroDivisionError:
            raise APIError("Sıfıra bölünemez! 🤯") from None
        except (ValueError, SyntaxError, TypeError, OverflowError) as ex:
            raise APIError(f"Hesaplanamadı: {ex}") from None
        if isinstance(sonuc, float) and sonuc.is_integer() and abs(sonuc) < 1e15:
            sonuc = int(sonuc)
        await ctx.send(embed=discord.Embed(description=f"🧮 `{ifade}`\n= **{cut(str(sonuc), 1000)}**", color=COLOR))

    @commands.command(name="birim", aliases=["donustur", "dönüştür", "convert"], brief="Birim çevirici (.birim 10 km mil)")
    async def birim(self, ctx: commands.Context, miktar: float, kaynak: str, hedef: str):
        """Uzunluk, ağırlık, hacim, hız, veri, zaman ve sıcaklık çevirir.
        Örn: `.birim 10 km mil`, `.birim 100 f c`, `.birim 5 gb mb`"""
        k, h = kaynak.lower(), hedef.lower()
        if k in SICAKLIK and h in SICAKLIK:
            c = {"c": miktar, "f": (miktar - 32) * 5 / 9, "k": miktar - 273.15}[k]
            sonuc = {"c": c, "f": c * 9 / 5 + 32, "k": c + 273.15}[h]
        elif k in BIRIMLER and h in BIRIMLER and BIRIMLER[k][0] == BIRIMLER[h][0]:
            sonuc = miktar * BIRIMLER[k][1] / BIRIMLER[h][1]
        else:
            raise APIError("Bu birimleri çeviremiyorum. Desteklenenler: " + ", ".join(sorted(set(BIRIMLER) | SICAKLIK)))
        await ctx.send(embed=discord.Embed(description=f"📏 **{miktar:g} {kaynak}** = **{sonuc:,.6g} {hedef}**", color=COLOR))

    @commands.command(name="qr", aliases=["karekod"], brief="QR kod oluştur")
    async def qr(self, ctx: commands.Context, *, metin: str):
        """Yazdığın metin veya link için QR kod oluşturur."""
        url = f"https://api.qrserver.com/v1/create-qr-code/?size=500x500&margin=10&data={quote(metin)}"
        await ctx.send(embed=discord.Embed(title="📱 QR Kod", description=cut(metin, 200), color=COLOR).set_image(url=url))

    @commands.command(name="kisalt", aliases=["kısalt", "shorten", "link"], brief="Link kısalt")
    async def kisalt(self, ctx: commands.Context, url: str):
        """Uzun bir linki kısaltır."""
        if not url.startswith(("http://", "https://")):
            url = "https://" + url
        async with ctx.typing():
            t = await self.bot.get("https://is.gd/create.php", params={"format": "simple", "url": url}, text=True)
        if not t.startswith("http"):
            raise APIError(f"Kısaltılamadı: {cut(t, 200)}")
        await ctx.send(f"🔗 {t.strip()}")

    @commands.command(name="sifre", aliases=["şifre", "password", "parola"], brief="Güçlü şifre üret")
    async def sifre(self, ctx: commands.Context, uzunluk: int = 16):
        """Güçlü rastgele şifre üretir ve DM'den gönderir."""
        uzunluk = max(6, min(uzunluk, 64))
        chars = string.ascii_letters + string.digits + "!@#$%^&*()-_=+?"
        while True:
            pw = "".join(secrets.choice(chars) for _ in range(uzunluk))
            if any(c.islower() for c in pw) and any(c.isupper() for c in pw) and any(c.isdigit() for c in pw):
                break
        try:
            await ctx.author.send(f"🔐 Yeni şifren: ||`{pw}`||")
            if ctx.guild:
                await ctx.send("📬 Şifreni DM'den gönderdim!")
        except discord.Forbidden:
            await ctx.send(f"🔐 DM'lerin kapalı, işte şifren: ||`{pw}`||")

    @commands.command(name="anket", aliases=["poll", "oylama"], brief="Anket başlat")
    async def anket(self, ctx: commands.Context, *, icerik: str):
        """`.anket Soru` → 👍/👎 anketi
        `.anket Soru | Seçenek 1 | Seçenek 2 | ...` → çoktan seçmeli (en fazla 10)"""
        parts = [p.strip() for p in icerik.split("|") if p.strip()]
        soru, ops = parts[0], parts[1:11]
        e = discord.Embed(title=f"📊 {soru}", color=COLOR)
        e.set_footer(text=f"Anketi başlatan: {ctx.author.display_name}")
        if ops:
            nums = ["1️⃣", "2️⃣", "3️⃣", "4️⃣", "5️⃣", "6️⃣", "7️⃣", "8️⃣", "9️⃣", "🔟"]
            e.description = "\n".join(f"{nums[i]} {o}" for i, o in enumerate(ops))
            msg = await ctx.send(embed=e)
            for i in range(len(ops)):
                await msg.add_reaction(nums[i])
        else:
            msg = await ctx.send(embed=e)
            for r in ("👍", "👎", "🤷"):
                await msg.add_reaction(r)
        try:
            await ctx.message.delete()
        except discord.HTTPException:
            pass

    @commands.command(name="hatirlat", aliases=["hatırlat", "remind", "alarm"], brief="Hatırlatıcı (.hatirlat 10dk çay)")
    async def hatirlat(self, ctx: commands.Context, sure: str, *, mesaj: str = "Hatırlatma!"):
        """Belirli süre sonra seni etiketleyip hatırlatır.
        Süre: `30sn`, `10dk`, `2sa`, `1g` veya birleşik `1sa30dk`. (En fazla 7 gün, bot yeniden başlarsa iptal olur.)"""
        toplam = sum(int(n) * SURE_CARPAN[b.lower()] for n, b in SURE_RE.findall(sure))
        if toplam <= 0:
            raise APIError("Süreyi anlayamadım. Örn: `10dk`, `2sa`, `1sa30dk`")
        if toplam > 7 * 86400:
            raise APIError("En fazla 7 gün sonrasına hatırlatıcı kurabilirsin.")
        zaman = discord.utils.utcnow() + timedelta(seconds=toplam)
        await ctx.send(f"⏰ Tamam! {discord.utils.format_dt(zaman, 'R')} hatırlatacağım: **{cut(mesaj, 200)}**")
        await asyncio.sleep(toplam)
        await ctx.send(f"⏰ {ctx.author.mention} hatırlatma: **{cut(mesaj, 1500)}**", allowed_mentions=discord.AllowedMentions(users=True))

    @commands.command(name="base64", aliases=["b64"], brief="Base64 kodla/çöz")
    async def b64(self, ctx: commands.Context, islem: str, *, metin: str):
        """`.base64 kodla merhaba` / `.base64 coz bWVyaGFiYQ==`"""
        if islem.lower() in ("kodla", "encode", "e", "k"):
            out = base64.b64encode(metin.encode()).decode()
        elif islem.lower() in ("coz", "çöz", "decode", "d", "c"):
            try:
                out = base64.b64decode(metin.encode(), validate=True).decode("utf-8", "replace")
            except ValueError:
                raise APIError("Geçerli bir base64 değil.") from None
        else:
            raise APIError("İşlem `kodla` ya da `coz` olmalı.")
        await ctx.send(f"```\n{cut(out, 1900)}\n```")

    @commands.command(name="ters", aliases=["reverse", "tersyaz"], brief="Yazıyı ters çevir")
    async def ters(self, ctx: commands.Context, *, metin: str):
        """Yazdığın metni tersine çevirir."""
        await ctx.send(discord.utils.escape_mentions(metin[::-1])[:2000])

    @commands.command(name="say", aliases=["karakter", "kelime"], brief="Karakter/kelime say")
    async def say(self, ctx: commands.Context, *, metin: str):
        """Metindeki karakter, kelime ve satır sayısı."""
        await ctx.send(f"🔤 **{len(metin)}** karakter • **{len(metin.split())}** kelime • **{metin.count(chr(10)) + 1}** satır")

    @commands.command(name="renk", aliases=["color", "hex"], brief="Renk bilgisi (.renk #ff0000)")
    async def renk(self, ctx: commands.Context, hex_kod: str = None):
        """Renk kodu bilgisi. Kod yazmazsan rastgele renk."""
        h = (hex_kod or f"{secrets.randbelow(0xFFFFFF):06x}").lstrip("#").lower()
        if not re.fullmatch(r"[0-9a-f]{6}", h):
            raise APIError("Geçerli bir HEX kodu yaz. Örn: `#ff8800`")
        r, g, b = int(h[:2], 16), int(h[2:4], 16), int(h[4:], 16)
        ad = None
        try:
            d = await self.bot.get("https://www.thecolorapi.com/id", params={"hex": h})
            ad = (d.get("name") or {}).get("value")
        except APIError:
            pass
        e = discord.Embed(title=f"🎨 #{h.upper()}" + (f" — {ad}" if ad else ""), color=int(h, 16))
        e.add_field(name="RGB", value=f"`rgb({r}, {g}, {b})`")
        e.add_field(name="Dec", value=f"`{int(h, 16)}`")
        e.set_image(url=f"https://singlecolorimage.com/get/{h}/400x100")
        await ctx.send(embed=e)

    @commands.command(name="ekran", aliases=["screenshot", "ss", "site"], brief="Web sitesinin ekran görüntüsü")
    async def ekran(self, ctx: commands.Context, url: str):
        """Bir web sitesinin ekran görüntüsünü gösterir."""
        if not url.startswith(("http://", "https://")):
            url = "https://" + url
        img = f"https://image.thum.io/get/width/1200/crop/800/{url}"
        await ctx.send(embed=discord.Embed(title=f"🖥️ {cut(url, 200)}", url=url, color=COLOR).set_image(url=img))

    @commands.command(name="google", aliases=["ara", "search", "g"], brief="Google'da ara (link)")
    async def google(self, ctx: commands.Context, *, sorgu: str):
        """Sorgun için Google, YouTube ve diğer arama linklerini verir."""
        q = quote(sorgu)
        e = discord.Embed(title=f"🔎 {cut(sorgu, 200)}", color=COLOR, description=(
            f"[Google](https://www.google.com/search?q={q}) • [YouTube](https://www.youtube.com/results?search_query={q}) • "
            f"[Vikipedi](https://tr.wikipedia.org/w/index.php?search={q}) • [Ekşi Sözlük](https://eksisozluk.com/?q={q}) • "
            f"[Görseller](https://www.google.com/search?tbm=isch&q={q}) • [Haritalar](https://www.google.com/maps/search/{q})"
        ))
        await ctx.send(embed=e)


async def setup(bot):
    await bot.add_cog(Araclar(bot))
