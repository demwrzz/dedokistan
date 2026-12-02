"""Etkileşimli .help menüsü: kategori seçme menüsü + sayfa butonları."""
from __future__ import annotations

import discord
from discord.ext import commands

from utils import COLOR, RED, cut

SAYFA_BASINA = 7
RENKLER = [0x5865F2, 0xFEE75C, 0x00B0F4, 0xF1C40F, 0x2ECC71, 0x9B59B6, 0xE91E63, 0xE67E22, 0x1ABC9C, 0xED4245]
ORNEKLER = [
    (".roblox", "Roblox'ta en çok oynanan 10 oyun"),
    (".kripto btc", "Bitcoin fiyatı + canlı grafik"),
    (".hava ankara", "Hava durumu ve 4 günlük tahmin"),
    (".doviz 100 usd try", "Döviz çevirme"),
    (".wiki atatürk", "Herhangi bir konuda bilgi"),
    (".ceviri en merhaba", "Herhangi bir dile çeviri"),
    (".film inception", "Film bilgisi ve afişi"),
    (".quiz", "Butonlu bilgi yarışması"),
]


def _norm(s: str) -> str:
    return s.translate(str.maketrans("çğıöşüÇĞİÖŞÜI", "cgiosucgiosui")).lower()


def _ilk_paragraf(c: commands.Command) -> str:
    return (c.help or c.brief or "-").split("\n")[0]


class YardimView(discord.ui.View):
    def __init__(self, ctx: commands.Context, kategoriler: list[tuple[commands.Cog | None, list[commands.Command]]]):
        super().__init__(timeout=180)
        self.ctx = ctx
        self.p = ctx.clean_prefix
        self.message: discord.Message | None = None
        self.kategoriler = kategoriler
        self.toplam = sum(len(c) for _, c in kategoriler)

        # Sayfa listesi: 0 = ana sayfa, sonra her kategori için 1+ sayfa
        self.sayfalar: list[tuple[int, int, int] | None] = [None]  # (kategori idx, parça idx, parça sayısı)
        self.kat_baslangic: dict[int, int] = {}
        for ki, (_, cmds) in enumerate(kategoriler):
            parca = max(1, -(-len(cmds) // SAYFA_BASINA))
            self.kat_baslangic[ki] = len(self.sayfalar)
            for pi in range(parca):
                self.sayfalar.append((ki, pi, parca))
        self.i = 0

        secenekler = [discord.SelectOption(label="Ana Sayfa", value="-1", emoji="🏠", description="Genel bakış ve örnekler")]
        for ki, (cog, cmds) in enumerate(kategoriler):
            secenekler.append(
                discord.SelectOption(
                    label=self._ad(cog), value=str(ki), emoji=getattr(cog, "emoji", "📦"),
                    description=cut(f"{len(cmds)} komut • {(cog.description if cog else 'Diğer komutlar')}", 100),
                )
            )
        self.menu = discord.ui.Select(placeholder="📂 Bir kategori seç...", options=secenekler[:25], row=0)
        self.menu.callback = self._menu_cb
        self.add_item(self.menu)

    # ------------------------------------------------------------------ #
    @staticmethod
    def _ad(cog) -> str:
        return cog.qualified_name if cog else "Diğer"

    def ana_sayfa(self) -> discord.Embed:
        p = self.p
        bot = self.ctx.bot
        e = discord.Embed(
            title="📚 Dedokistan • Yardım Menüsü",
            description=(
                f"Merhaba **{self.ctx.author.display_name}**! 👋 Ben her şey için her şeyi bilen botum.\n"
                f"Ön ek: **`{p}`**  •  Toplam **{self.toplam}** komut  •  **{len(self.kategoriler)}** kategori\n\n"
                "⬇️ **Aşağıdaki menüden kategori seç** ya da ◀ ▶ butonlarıyla sayfalar arasında gez."
            ),
            color=COLOR,
        )
        for cog, cmds in self.kategoriler:
            ornek = " ".join(f"`{p}{c.name}`" for c in cmds[:4])
            e.add_field(
                name=f"{getattr(cog, 'emoji', '📦')} {self._ad(cog)} ({len(cmds)})",
                value=f"{cut(cog.description if cog else '-', 60)}\n{ornek}" + (" …" if len(cmds) > 4 else ""),
                inline=True,
            )
        e.add_field(name="​", value="​", inline=False)
        e.add_field(
            name="⚡ Hemen dene",
            value="\n".join(f"`{p}{k[1:]}` — {v}" for k, v in ORNEKLER),
            inline=False,
        )
        e.add_field(
            name="💡 İpuçları",
            value=(
                f"• Bir komutun detayı: `{p}help kripto`\n"
                f"• Bir kategorinin tamamı: `{p}help Eğlence`\n"
                "• Komutlar büyük/küçük harf duyarsızdır, çoğunun kısa adı vardır (`.c btc`, `.yt`)."
            ),
            inline=False,
        )
        if bot.user:
            e.set_thumbnail(url=bot.user.display_avatar.url)
        e.set_footer(text=f"Sayfa 1/{len(self.sayfalar)} • Menü 3 dakika açık kalır")
        return e

    def kategori_sayfasi(self, ki: int, pi: int, parca: int) -> discord.Embed:
        cog, cmds = self.kategoriler[ki]
        p = self.p
        dilim = cmds[pi * SAYFA_BASINA : (pi + 1) * SAYFA_BASINA]
        e = discord.Embed(
            title=f"{getattr(cog, 'emoji', '📦')} {self._ad(cog)}" + (f" ({pi + 1}/{parca})" if parca > 1 else ""),
            description=f"*{cog.description if cog else 'Diğer komutlar'}*\n​",
            color=RENKLER[ki % len(RENKLER)],
        )
        for c in dilim:
            imza = f" {c.signature}" if c.signature else ""
            deger = f"{cut(_ilk_paragraf(c), 180)}"
            if c.aliases:
                deger += "\n↪️ " + " ".join(f"`{p}{a}`" for a in c.aliases[:5])
            e.add_field(name=f"▸ {p}{c.name}{imza}", value=deger, inline=False)
        e.set_footer(text=f"Sayfa {self.i + 1}/{len(self.sayfalar)} • <> zorunlu, [] isteğe bağlı • Detay: {p}help <komut>")
        return e

    def embed(self) -> discord.Embed:
        s = self.sayfalar[self.i]
        return self.ana_sayfa() if s is None else self.kategori_sayfasi(*s)

    def _butonlari_guncelle(self):
        self.ilk.disabled = self.geri.disabled = self.i == 0
        self.ileri.disabled = self.i >= len(self.sayfalar) - 1
        self.sayac.label = f"{self.i + 1} / {len(self.sayfalar)}"
        s = self.sayfalar[self.i]
        aktif = "-1" if s is None else str(s[0])
        for o in self.menu.options:
            o.default = o.value == aktif

    async def interaction_check(self, inter: discord.Interaction) -> bool:
        if inter.user.id != self.ctx.author.id:
            await inter.response.send_message(f"Bu menü {self.ctx.author.mention} için. Kendininkini aç: `{self.p}help` 😊", ephemeral=True)
            return False
        return True

    async def _goster(self, inter: discord.Interaction):
        self._butonlari_guncelle()
        await inter.response.edit_message(embed=self.embed(), view=self)

    async def _menu_cb(self, inter: discord.Interaction):
        v = int(self.menu.values[0])
        self.i = 0 if v < 0 else self.kat_baslangic[v]
        await self._goster(inter)

    @discord.ui.button(emoji="⏮️", style=discord.ButtonStyle.secondary, row=1)
    async def ilk(self, inter: discord.Interaction, _):
        self.i = 0
        await self._goster(inter)

    @discord.ui.button(emoji="◀️", style=discord.ButtonStyle.primary, row=1)
    async def geri(self, inter: discord.Interaction, _):
        self.i = max(0, self.i - 1)
        await self._goster(inter)

    @discord.ui.button(label="1 / 1", style=discord.ButtonStyle.secondary, disabled=True, row=1)
    async def sayac(self, inter: discord.Interaction, _):
        pass

    @discord.ui.button(emoji="▶️", style=discord.ButtonStyle.primary, row=1)
    async def ileri(self, inter: discord.Interaction, _):
        self.i = min(len(self.sayfalar) - 1, self.i + 1)
        await self._goster(inter)

    @discord.ui.button(emoji="🗑️", style=discord.ButtonStyle.danger, row=1)
    async def kapat(self, inter: discord.Interaction, _):
        await inter.response.defer()
        await inter.delete_original_response()
        self.stop()

    async def on_timeout(self):
        for item in self.children:
            item.disabled = True
        if self.message:
            try:
                await self.message.edit(view=self)
            except discord.HTTPException:
                pass


class YardimKomutu(commands.HelpCommand):
    def __init__(self) -> None:
        super().__init__(
            command_attrs={
                "aliases": ["yardim", "yardım", "komutlar", "h"],
                "brief": "Bu menü",
                "help": "Tüm komutları kategorilere ayrılmış etkileşimli menüde gösterir. `.help <komut>` ile tek bir komutun detayını görürsün.",
            }
        )

    async def _kategoriler(self) -> list:
        bot = self.context.bot
        out = []
        for cog in sorted(bot.cogs.values(), key=lambda c: getattr(c, "sira", 99)):
            cmds = await self.filter_commands(cog.get_commands(), sort=False)
            if cmds:
                out.append((cog, cmds))
        return out

    async def _ac(self, kategori: commands.Cog | None = None):
        view = YardimView(self.context, await self._kategoriler())
        if kategori is not None:
            for ki, (cog, _) in enumerate(view.kategoriler):
                if cog is kategori:
                    view.i = view.kat_baslangic[ki]
        view._butonlari_guncelle()
        view.message = await self.get_destination().send(embed=view.embed(), view=view)

    async def send_bot_help(self, mapping) -> None:
        await self._ac()

    async def send_cog_help(self, cog: commands.Cog) -> None:
        await self._ac(cog)

    async def send_command_help(self, command: commands.Command) -> None:
        p = self.context.clean_prefix
        cog = command.cog
        e = discord.Embed(
            title=f"{getattr(cog, 'emoji', 'ℹ️')} {p}{command.qualified_name}",
            description=command.help or command.brief or "-",
            color=COLOR,
        )
        e.add_field(name="📝 Kullanım", value=f"`{p}{command.qualified_name}{(' ' + command.signature) if command.signature else ''}`", inline=False)
        if command.aliases:
            e.add_field(name="🔁 Diğer isimleri", value=" ".join(f"`{p}{a}`" for a in command.aliases), inline=False)
        if cog:
            e.add_field(name="📂 Kategori", value=f"{cog.qualified_name} — `{p}help {cog.qualified_name}`", inline=False)
        e.set_footer(text="<> zorunlu, [] isteğe bağlı")
        await self.get_destination().send(embed=e)

    async def send_group_help(self, group: commands.Group) -> None:
        await self.send_command_help(group)

    async def command_not_found(self, string: str) -> str:
        # Kategori adı küçük harf/aksansız yazılmışsa da bul
        for cog in self.context.bot.cogs.values():
            if _norm(cog.qualified_name).startswith(_norm(string)):
                await self._ac(cog)
                return ""
        return f"`{string}` diye bir komut yok."

    async def send_error_message(self, error: str) -> None:
        if not error:
            return
        await self.get_destination().send(
            embed=discord.Embed(description=f"❌ {error} Tüm komutlar için `{self.context.clean_prefix}help` yaz.", color=RED)
        )
