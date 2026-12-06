"""Argo sözlük: `.yeni sözlük` → rastgele 10 normal kelime ve küfürlü/argo karşılığı (şaka amaçlı)."""
from __future__ import annotations

import random

import discord
from discord.ext import commands

# normal kelime → argo/küfürlü karşılığı
SOZLUK: list[tuple[str, str]] = [
    ("Selam", "Oç"),
    ("Merhaba", "Naber lan piç"),
    ("Günaydın", "Kalkmışsın amk"),
    ("İyi geceler", "Siktir git yat"),
    ("Nasılsın", "Ne var lan"),
    ("Teşekkürler", "Eyvallah amk"),
    ("Rica ederim", "Siktir et"),
    ("Arkadaş", "Yarram"),
    ("Kanka", "Piç kurusu"),
    ("Evet", "Aynen amk"),
    ("Hayır", "Siktir lan"),
    ("Tamam", "Tamam amk"),
    ("Özür dilerim", "Kusura bakma lan yavşak"),
    ("Hoşça kal", "Siktir git"),
    ("Görüşürüz", "Defol"),
    ("Lütfen", "Hadi lan"),
    ("Bilmiyorum", "Bilmem amk"),
    ("Sessiz ol", "Kapa çeneni lan"),
    ("Harika", "Amına koyim süper"),
    ("Kötü", "Bok gibi"),
    ("Akıllı", "Ukala piç"),
    ("Aptal", "Dangalak"),
    ("Yemek yemek", "Tıkınmak"),
    ("Uyumak", "Leş gibi yatmak"),
    ("Çalışmak", "Götünü yırtmak"),
    ("Para", "Mangır amk"),
    ("Öğretmen", "Kafa ütüleyen yavşak"),
    ("Patron", "Kan emici şerefsiz"),
    ("Okul", "Hapishane amk"),
    ("Sınav", "Siktiğimin sınavı"),
    ("Pazartesi", "Siktiğimin pazartesisi"),
    ("Yağmur", "Sikik hava"),
    ("Trafik", "Amına koyduğumun trafiği"),
    ("Valorant", "Toksik çöplük"),
    ("Roblox", "Velet cenneti"),
    ("Takım arkadaşı", "Yük amk"),
    ("Kaybettik", "Siktir et bu oyunu"),
    ("Kazandık", "Ezdik amk"),
    ("Lag", "Siktiğimin interneti"),
    ("Zor", "Amına koyim ya"),
    ("Kolay", "Çocuk oyuncağı lan"),
    ("Komik", "Gülmekten sıçtım"),
    ("Yorgunum", "Leş gibiyim amk"),
    ("Açım", "Midem kazınıyor amk"),
    ("Sıkıldım", "Patlıyorum amk"),
    ("Bekle", "Dur lan"),
    ("Acele et", "Kıçını kaldır"),
    ("Sus", "Kes lan sesini"),
    ("Efendim?", "Ha amk?"),
    ("Neden", "Niye lan"),
    ("Tebrikler", "Helal lan piç"),
    ("Doğum günün kutlu olsun", "İyi ki doğdun yavşak"),
    ("Hediye", "Bedava mal"),
    ("Telefon", "Sikik alet"),
    ("Bilgisayar", "Hurda amk"),
    ("Wi-Fi", "Siktiğimin modemi"),
    ("Komşu", "Dedikoducu yavşak"),
    ("Uzman", "Ukala dümbeleği"),
    ("Spor salonu", "Ter kokan cehennem"),
    ("Diyet", "Kendine işkence amk"),
    ("Kahve", "Kara zehir"),
    ("Çay", "Tavşan kanı amk"),
    ("Hafta sonu", "Her şeyi siktir et günü"),
    ("Tatil", "Kafa izni amk"),
    ("Plan", "Hayal amk"),
    ("Toplantı", "Mail olabilecek saçmalık"),
    ("Ders", "Uyku seansı"),
    ("Ödev", "Siktiğimin ödevi"),
    ("Fikir", "Saçma sapan bok"),
    ("Sorun yok", "Sikimde değil"),
    ("Önemli değil", "Kimin umrunda amk"),
    ("Şaka yapıyorum", "Ciddiye alma lan dangalak"),
    ("Haklısın", "Tamam lan sen bilirsin"),
    ("Yalan", "Palavra amk"),
    ("Doğru", "Aynen öyle amk"),
    ("Kesinlikle", "Amına koyim kesin"),
    ("Belki", "Bilmem lan"),
    ("Asla", "Siktir ordan"),
    ("Şanslı", "Şanslı piç"),
    ("Kıskanç", "Gözü dönmüş yavşak"),
    ("Cimri", "Pinti amk"),
    ("Tembel", "Üşengeç hıyar"),
    ("Zengin", "Paradan kokan şerefsiz"),
    ("Ünlü", "Havalı yavşak"),
    ("Bebek", "Ağlayan velet"),
    ("Kedi", "Tüy döken piç"),
    ("Köpek", "Havlayan it"),
    ("Futbol", "22 dangalak bir top"),
    ("Hakem", "Satılmış şerefsiz"),
    ("Discord", "Kafa ütüleme sunucusu"),
    ("Bot", "Dedo'nun kölesi"),
    ("Sabah", "Siktiğimin erken saati"),
    ("Alarm", "Hayat düşmanı amk"),
    ("Kardeş", "Baş belası velet"),
    ("Sevgili", "Kafa yakan bela"),
    ("Hasta", "Leş amk"),
    ("Pizza", "Kurtarıcı amk"),
    ("Şarj bitti", "Siktir, öldü amk"),
    ("Güncelleme", "Her şeyi bozan bok"),
    ("Şifre", "Unuttuğum siktiğimin şeyi"),
]

RENKLER = [0xE74C3C, 0x9B59B6, 0xE67E22, 0x1ABC9C, 0xF1C40F]


def sozluk_embed(kisi: discord.abc.User) -> discord.Embed:
    secilen = random.sample(SOZLUK, 10)
    uzun = max(len(a) for a, _ in secilen)
    satirlar = "\n".join(f"{a.ljust(uzun)} : {b}" for a, b in secilen)
    e = discord.Embed(
        title="📖 Dedokistan Argo Sözlüğü",
        description=f"```yaml\n{satirlar}\n```",
        color=random.choice(RENKLER),
    )
    e.set_footer(text=f"{kisi.display_name} için • 🔄 ile yeni 10 kelime • Şaka amaçlıdır 😄 • Toplam {len(SOZLUK)} kelime")
    return e


class SozlukView(discord.ui.View):
    def __init__(self, sahip: int):
        super().__init__(timeout=300)
        self.sahip = sahip
        self.message: discord.Message | None = None

    @discord.ui.button(label="Yeni 10 kelime", emoji="🔄", style=discord.ButtonStyle.primary)
    async def yenile(self, inter: discord.Interaction, _):
        await inter.response.edit_message(embed=sozluk_embed(inter.user), view=self)

    async def on_timeout(self):
        if self.message:
            try:
                await self.message.edit(view=None)
            except discord.HTTPException:
                pass


class Sozluk(commands.Cog, name="Argo Sözlük"):
    """Normal kelimelerin küfürlü karşılıkları (şaka)."""

    emoji = "📖"
    sira = 7.2

    def __init__(self, bot):
        self.bot = bot

    @commands.group(name="yeni", invoke_without_command=True, brief="Yeni şeyler: .yeni sözlük")
    async def yeni(self, ctx: commands.Context):
        await ctx.send("📖 Şunu dene: **`.yeni sözlük`** → rastgele 10 kelime ve küfürlü karşılığı")

    @yeni.command(name="sözlük", aliases=["sozluk", "sözluk", "sozlük"], brief="Rastgele 10 kelime ve küfürlü karşılığı")
    async def sozluk(self, ctx: commands.Context):
        """Rastgele 10 normal kelime ve argo/küfürlü karşılığını yazar. Örn: `Selam : Oç`"""
        v = SozlukView(ctx.author.id)
        v.message = await ctx.send(embed=sozluk_embed(ctx.author), view=v)

    @commands.command(name="argosözlük", aliases=["argosozluk", "küfürsözlük", "kufursozluk"], brief="Rastgele 10 kelimenin küfürlü karşılığı")
    async def kisayol(self, ctx: commands.Context):
        """`.yeni sözlük` ile aynı."""
        await ctx.invoke(self.sozluk)


async def setup(bot):
    await bot.add_cog(Sozluk(bot))
