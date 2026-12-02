from __future__ import annotations

import html
import random

import discord
from discord.ext import commands

from utils import COLOR, APIError

SEKIZ_TOP = [
    "Kesinlikle evet. ✅", "Hiç şüphesiz. 💯", "Bence evet. 👍", "Büyük ihtimalle. 🙂",
    "İşaretler evet diyor. ✨", "Şimdi söyleyemem, sonra sor. 🤔", "Tekrar dene. 🔄",
    "Pek sanmıyorum. 😬", "Hayır. ❌", "Kaynaklarım hayır diyor. 🙅", "Asla! 🚫", "Belki... 🤷",
]
ESPRILER = [
    "Adamın biri gülmüş, saksıya koymuşlar.",
    "Su içtim, kana kana. Kan içsem su su mu derdim?",
    "Röntgen filmi çektirdik, yakında sinemalarda.",
    "Kalbim seni sevdi, karaciğerim ise rakıyı.",
    "Bu kar burada yağmaz, çünkü kar yağar.",
    "Ben yürüyorum, sen yürüyorsun... Kim koşuyor o zaman?",
    "Matematikçiler neden denize girmez? Çünkü sinüsleri var.",
    "Elektrikçiye kızdım, prize taktım.",
    "Kimya öğretmeni neden ağlamış? Çünkü bağları kopmuş.",
    "Sinemada on dakika ara verildi, ben de on dakika aradım bulamadım.",
    "Doktor 'günde üç kez' dedi, ben de üç kez doktora gittim.",
    "Yengeç neden yan yürür? Çünkü önü kapalı.",
    "Dişçi neden mutlu? Çünkü her gün dolgun kazanıyor.",
    "Bilgisayarım üşümüş, Windows'u açık unutmuşum.",
    "Arkadaşım tavuk yemeye gitti, tavuk onu yemeden döndü.",
]


class TriviaView(discord.ui.View):
    def __init__(self, yazar: discord.abc.User, secenekler: list[str], dogru: str):
        super().__init__(timeout=30)
        self.yazar, self.dogru = yazar, dogru
        self.message: discord.Message | None = None
        for s in secenekler:
            btn = discord.ui.Button(label=s[:80], style=discord.ButtonStyle.secondary)
            btn.callback = self._cevap(btn, s)
            self.add_item(btn)

    def _cevap(self, btn: discord.ui.Button, secim: str):
        async def callback(inter: discord.Interaction):
            if inter.user.id != self.yazar.id:
                return await inter.response.send_message("Bu soru sana sorulmadı! 😄", ephemeral=True)
            for b in self.children:
                b.disabled = True
                if b.label == self.dogru[:80]:
                    b.style = discord.ButtonStyle.success
            if secim != self.dogru:
                btn.style = discord.ButtonStyle.danger
            sonuc = "🎉 **Doğru!**" if secim == self.dogru else f"❌ **Yanlış!** Doğru cevap: **{self.dogru}**"
            await inter.response.edit_message(content=sonuc, view=self)
            self.stop()

        return callback

    async def on_timeout(self):
        for b in self.children:
            b.disabled = True
        if self.message:
            try:
                await self.message.edit(content=f"⌛ Süre doldu! Doğru cevap: **{self.dogru}**", view=self)
            except discord.HTTPException:
                pass


class Eglence(commands.Cog, name="Eğlence"):
    """Oyunlar, şakalar, rastgele şeyler, hayvan fotoğrafları."""

    emoji = "🎉"
    sira = 7

    def __init__(self, bot):
        self.bot = bot

    @commands.command(name="zar", aliases=["dice", "roll"], brief="Zar at (.zar 2d6)")
    async def zar(self, ctx: commands.Context, zar: str = "1d6"):
        """Zar atar. `.zar` → 1 zar, `.zar 3d20` → 3 tane 20 yüzlü zar."""
        try:
            adet, yuz = (zar.lower().split("d") + ["6"])[:2]
            adet, yuz = int(adet or 1), int(yuz or 6)
        except ValueError:
            adet, yuz = 1, 6
        adet, yuz = max(1, min(adet, 20)), max(2, min(yuz, 1000))
        sonuc = [random.randint(1, yuz) for _ in range(adet)]
        await ctx.send(f"🎲 **{adet}d{yuz}** → {', '.join(map(str, sonuc))}" + (f"  (Toplam: **{sum(sonuc)}**)" if adet > 1 else ""))

    @commands.command(name="yazitura", aliases=["yazıtura", "yt", "coinflip"], brief="Yazı tura at")
    async def yazitura(self, ctx: commands.Context):
        """Yazı mı tura mı?"""
        await ctx.send(f"🪙 **{random.choice(['Yazı', 'Tura'])}!**")

    @commands.command(name="8ball", aliases=["sor", "kahin"], brief="Sihirli 8 top")
    async def sekiz(self, ctx: commands.Context, *, soru: str):
        """Sihirli 8 topa evet/hayır sorusu sor."""
        await ctx.send(embed=discord.Embed(description=f"❓ {soru}\n🎱 **{random.choice(SEKIZ_TOP)}**", color=COLOR))

    @commands.command(name="sec", aliases=["seç", "choose"], brief="Seçenekler arasından seç")
    async def sec(self, ctx: commands.Context, *, secenekler: str):
        """`.sec pizza, burger, döner` — virgülle ayır."""
        ops = [s.strip() for s in secenekler.replace("|", ",").split(",") if s.strip()]
        if len(ops) < 2:
            ops = secenekler.split()
        await ctx.send(f"🤔 Benim seçimim: **{random.choice(ops)}**")

    @commands.command(name="rastgele", aliases=["random", "rnd"], brief="Rastgele sayı")
    async def rastgele(self, ctx: commands.Context, en_az: int = 1, en_cok: int = 100):
        """İki sayı arasında rastgele sayı. `.rastgele 1 1000`"""
        if en_az > en_cok:
            en_az, en_cok = en_cok, en_az
        await ctx.send(f"🎰 **{random.randint(en_az, en_cok)}**")

    @commands.command(name="ask", aliases=["aşk", "love", "ship"], brief="Aşk ölçer")
    async def ask(self, ctx: commands.Context, kisi1: discord.Member, kisi2: discord.Member = None):
        """İki kişi arasındaki aşkı ölçer 💘"""
        kisi2 = kisi2 or ctx.author
        a, b = sorted([kisi1.id, kisi2.id])
        oran = random.Random(a ^ b).randint(0, 100)
        bar = "❤️" * (oran // 10) + "🖤" * (10 - oran // 10)
        yorum = "Ruh eşi! 💍" if oran > 85 else "Harika uyum! 😍" if oran > 65 else "Olabilir... 😊" if oran > 40 else "Pek değil 😅" if oran > 20 else "Hiç olmaz 💔"
        await ctx.send(embed=discord.Embed(title="💘 Aşk Ölçer", description=f"**{kisi1.display_name}** ❤️ **{kisi2.display_name}**\n\n{bar}\n**%{oran}** — {yorum}", color=discord.Color.pink()))

    @commands.command(name="espri", aliases=["soguk", "soğuk"], brief="Türkçe soğuk espri")
    async def espri(self, ctx: commands.Context):
        """Soğuk bir espri yapar 🥶"""
        await ctx.send(f"🥶 {random.choice(ESPRILER)}")

    @commands.command(name="saka", aliases=["şaka", "joke"], brief="Rastgele şaka (İngilizce)")
    async def saka(self, ctx: commands.Context):
        """JokeAPI'den rastgele güvenli şaka."""
        async with ctx.typing():
            d = await self.bot.get("https://v2.jokeapi.dev/joke/Any", params={"safe-mode": "", "blacklistFlags": "nsfw,religious,political,racist,sexist,explicit"})
        text = d.get("joke") or f"{d.get('setup')}\n\n||{d.get('delivery')}||"
        await ctx.send(embed=discord.Embed(description=f"😂 {text}", color=COLOR))

    @commands.command(name="tavsiye", aliases=["advice", "ogut", "öğüt"], brief="Rastgele hayat tavsiyesi")
    async def tavsiye(self, ctx: commands.Context):
        """Rastgele bir tavsiye (İngilizce + Türkçe çeviri)."""
        async with ctx.typing():
            d = await self.bot.get("https://api.adviceslip.com/advice")
            en = d["slip"]["advice"]
            try:
                t = await self.bot.get("https://translate.googleapis.com/translate_a/single", params={"client": "gtx", "sl": "en", "tl": "tr", "dt": "t", "q": en})
                tr = "".join(x[0] for x in t[0] if x and x[0])
            except (APIError, TypeError, IndexError):
                tr = None
        await ctx.send(embed=discord.Embed(description=f"💡 **{tr or en}**" + (f"\n_{en}_" if tr else ""), color=COLOR))

    @commands.command(name="bilgi", aliases=["fact", "ilginc", "ilginç"], brief="Rastgele ilginç bilgi")
    async def bilgi(self, ctx: commands.Context):
        """Rastgele ilginç bilgi (Türkçe çevirisiyle)."""
        async with ctx.typing():
            d = await self.bot.get("https://uselessfacts.jsph.pl/api/v2/facts/random", params={"language": "en"})
            en = d["text"]
            try:
                t = await self.bot.get("https://translate.googleapis.com/translate_a/single", params={"client": "gtx", "sl": "en", "tl": "tr", "dt": "t", "q": en})
                tr = "".join(x[0] for x in t[0] if x and x[0])
            except (APIError, TypeError, IndexError):
                tr = None
        await ctx.send(embed=discord.Embed(title="🤓 Biliyor muydun?", description=tr or en, color=COLOR))

    @commands.command(name="bilgiyarismasi", aliases=["quiz", "trivia", "soru"], brief="Bilgi yarışması sorusu")
    async def quiz(self, ctx: commands.Context):
        """Butonlarla cevaplanan bilgi yarışması sorusu. 30 saniyen var!"""
        async with ctx.typing():
            d = await self.bot.get("https://opentdb.com/api.php", params={"amount": 1, "type": "multiple"})
        if not d.get("results"):
            raise APIError("Soru alınamadı, tekrar dene.")
        q = d["results"][0]
        dogru = html.unescape(q["correct_answer"])
        ops = [html.unescape(x) for x in q["incorrect_answers"]] + [dogru]
        random.shuffle(ops)
        e = discord.Embed(title="🧠 Bilgi Yarışması", description=f"**{html.unescape(q['question'])}**", color=COLOR)
        e.set_footer(text=f"Kategori: {html.unescape(q['category'])} • Zorluk: {q['difficulty']} • 30 sn")
        view = TriviaView(ctx.author, ops, dogru)
        view.message = await ctx.send(embed=e, view=view)

    @commands.command(name="kedi", aliases=["cat", "pisi"], brief="Rastgele kedi fotoğrafı")
    async def kedi(self, ctx: commands.Context):
        """Rastgele sevimli kedi 🐱"""
        d = await self.bot.get("https://api.thecatapi.com/v1/images/search")
        await ctx.send(embed=discord.Embed(title="🐱 Miyav!", color=COLOR).set_image(url=d[0]["url"]))

    @commands.command(name="kopek", aliases=["köpek", "dog", "kuçu"], brief="Rastgele köpek fotoğrafı")
    async def kopek(self, ctx: commands.Context):
        """Rastgele sevimli köpek 🐶"""
        d = await self.bot.get("https://dog.ceo/api/breeds/image/random")
        await ctx.send(embed=discord.Embed(title="🐶 Hav hav!", color=COLOR).set_image(url=d["message"]))

    @commands.command(name="tilki", aliases=["fox"], brief="Rastgele tilki fotoğrafı")
    async def tilki(self, ctx: commands.Context):
        """Rastgele tilki 🦊"""
        d = await self.bot.get("https://randomfox.ca/floof/")
        await ctx.send(embed=discord.Embed(title="🦊", color=COLOR).set_image(url=d["image"]))

    @commands.command(name="meme", aliases=["caps", "mim"], brief="Rastgele meme")
    async def meme(self, ctx: commands.Context, subreddit: str = None):
        """Reddit'ten rastgele meme. İstersen subreddit yaz: `.meme dankmemes`"""
        async with ctx.typing():
            d = await self.bot.get(f"https://meme-api.com/gimme/{subreddit}" if subreddit else "https://meme-api.com/gimme")
        if d.get("nsfw") and not (isinstance(ctx.channel, discord.TextChannel) and ctx.channel.is_nsfw()):
            raise APIError("Bu meme NSFW çıktı, tekrar dene.")
        e = discord.Embed(title=cut_title(d.get("title")), url=d.get("postLink"), color=COLOR)
        e.set_image(url=d.get("url"))
        e.set_footer(text=f"r/{d.get('subreddit')} • 👍 {d.get('ups', 0)}")
        await ctx.send(embed=e)


def cut_title(t: str | None) -> str:
    t = t or "Meme"
    return t if len(t) <= 250 else t[:249] + "…"


async def setup(bot):
    await bot.add_cog(Eglence(bot))
