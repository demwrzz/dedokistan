"""Müzik + seslendirme (TTS).

- Her sunucuda "🎧 Spotify Takılmaca" ses kanalı açılır, bot orada çalar.
- .play <şarkı / YouTube / SoundCloud / Spotify linki>
- .soyle <cümle>  → bot sesli söyler (çalan şarkı varsa durdurur, söyleyip kaldığı yerden devam eder)

Gerekenler: ffmpeg (Dockerfile kurar), PyNaCl + davey (discord.py[voice]), yt-dlp, gTTS.
Opsiyonel: YTDLP_COOKIES ortam değişkenine cookies.txt içeriği (YouTube "bot değilim" engeline karşı).
"""
from __future__ import annotations

import asyncio
import html
import logging
import os
import random
import re
import shutil
import tempfile
import time
from collections import deque
from dataclasses import dataclass, field

import discord
from discord.ext import commands

from utils import BROWSER_UA, COLOR, GREEN, RED, APIError, cut, yukleniyor_embed

log = logging.getLogger("dedokistan.muzik")

KANAL_ADI = os.getenv("MUZIK_KANAL", "🎧 Spotify Takılmaca")
FFMPEG = shutil.which("ffmpeg") or "ffmpeg"
BOSTA_SURE = 300  # kuyruk bitince / kanal boşalınca kaç sn sonra çıksın

try:
    import yt_dlp
except ImportError:  # pragma: no cover
    yt_dlp = None
try:
    from gtts import gTTS
except ImportError:  # pragma: no cover
    gTTS = None
try:
    import edge_tts
except ImportError:  # pragma: no cover
    edge_tts = None


def opus_yukle() -> bool:
    """Discord'a ses göndermek için libopus gerekir; bulunamazsa bot sessiz kalır."""
    if discord.opus.is_loaded():
        return True
    for ad in ("libopus.so.0", "libopus.so", "opus", "libopus-0.dll", "/opt/homebrew/lib/libopus.dylib"):
        try:
            discord.opus.load_opus(ad)
            log.info("Opus yüklendi: %s", ad)
            return True
        except OSError:
            continue
    try:
        return discord.opus._load_default()
    except Exception:  # noqa: BLE001
        return False


OPUS_VAR = opus_yukle()
if not OPUS_VAR:
    log.error("libopus bulunamadı! Bot ses kanalında konuşamaz. (Dockerfile'da libopus0 kurulmalı)")

# Dil → Microsoft Edge sesi (erkek, kadın)
EDGE_SESLER = {
    "tr": ("tr-TR-AhmetNeural", "tr-TR-EmelNeural"), "en": ("en-US-GuyNeural", "en-US-JennyNeural"),
    "de": ("de-DE-ConradNeural", "de-DE-KatjaNeural"), "fr": ("fr-FR-HenriNeural", "fr-FR-DeniseNeural"),
    "es": ("es-ES-AlvaroNeural", "es-ES-ElviraNeural"), "it": ("it-IT-DiegoNeural", "it-IT-ElsaNeural"),
    "ru": ("ru-RU-DmitryNeural", "ru-RU-SvetlanaNeural"), "ar": ("ar-SA-HamedNeural", "ar-SA-ZariyahNeural"),
    "ja": ("ja-JP-KeitaNeural", "ja-JP-NanamiNeural"), "ko": ("ko-KR-InJoonNeural", "ko-KR-SunHiNeural"),
    "az": ("az-AZ-BabekNeural", "az-AZ-BanuNeural"), "pt": ("pt-BR-AntonioNeural", "pt-BR-FranciscaNeural"),
    "nl": ("nl-NL-MaartenNeural", "nl-NL-ColetteNeural"),
}


async def tts_uret(metin: str, dil: str = "tr", kadin: bool = False) -> str:
    """Metni mp3'e çevirir. Önce Microsoft Edge sesi, olmazsa Google TTS."""
    fd, yol = tempfile.mkstemp(suffix=".mp3")
    os.close(fd)
    hatalar = []
    if edge_tts is not None:
        try:
            ses = EDGE_SESLER.get(dil, EDGE_SESLER["tr"])[1 if kadin else 0]
            await asyncio.wait_for(edge_tts.Communicate(metin, ses).save(yol), timeout=20)
            if os.path.getsize(yol) > 500:
                return yol
            hatalar.append("edge-tts boş ses döndürdü")
        except Exception as ex:  # noqa: BLE001
            hatalar.append(f"edge-tts: {ex}")
            log.warning("edge-tts başarısız: %s", ex)
    if gTTS is not None:
        try:
            await asyncio.get_running_loop().run_in_executor(None, lambda: gTTS(metin, lang=dil).save(yol))
            if os.path.getsize(yol) > 500:
                return yol
            hatalar.append("gTTS boş ses döndürdü")
        except Exception as ex:  # noqa: BLE001
            hatalar.append(f"gTTS: {ex}")
            log.warning("gTTS başarısız: %s", ex)
    try:
        os.remove(yol)
    except OSError:
        pass
    raise APIError("Ses oluşturulamadı. " + cut(" | ".join(hatalar) or "TTS paketi kurulu değil.", 300))

_COOKIE_YOLU = None
if os.getenv("YTDLP_COOKIES"):
    _COOKIE_YOLU = os.path.join(tempfile.gettempdir(), "yt_cookies.txt")
    with open(_COOKIE_YOLU, "w", encoding="utf-8") as f:
        f.write(os.getenv("YTDLP_COOKIES", ""))

YTDL_TEMEL = {
    "format": "bestaudio[acodec=opus]/bestaudio/best",
    "quiet": True,
    "no_warnings": True,
    "noplaylist": True,
    "skip_download": True,
    "source_address": "0.0.0.0",
    "socket_timeout": 15,
    "extractor_retries": 2,
}
if _COOKIE_YOLU:
    YTDL_TEMEL["cookiefile"] = _COOKIE_YOLU

DILLER = {"tr", "en", "de", "fr", "es", "it", "ru", "ar", "ja", "ko", "az", "pt", "nl"}


def _norm(s: str) -> str:
    s = (s or "").translate(str.maketrans("çğıöşüÇĞİÖŞÜI", "cgiosucgiosui")).lower()
    return re.sub(r"[^a-z0-9 ]", "", s).strip()


def sure_yaz(sn: float | None) -> str:
    if not sn:
        return "canlı" if sn == 0 else "?"
    sn = int(sn)
    s, sn = divmod(sn, 3600)
    d, sn = divmod(sn, 60)
    return f"{s}:{d:02d}:{sn:02d}" if s else f"{d}:{sn:02d}"


def muzik_kanali_mi(ch) -> bool:
    return isinstance(ch, discord.VoiceChannel) and "spotify takilmaca" in _norm(ch.name)


@dataclass
class Parca:
    baslik: str
    sayfa: str | None = None
    sure: float | None = None
    resim: str | None = None
    isteyen: discord.abc.User | None = None
    kaynak: str = "YouTube"
    stream: str | None = None
    stream_zaman: float = 0
    headers: dict = field(default_factory=dict)
    tts_yol: str | None = None
    ofset: float = 0.0
    devam: bool = False  # TTS sonrası kaldığı yerden devam ediyor mu
    tekrarlama: bool = True  # bittiğinde tekrar modu uygulansın mı

    @property
    def tts(self) -> bool:
        return self.tts_yol is not None


# ---------------------------------------------------------------------- #
#                               yt-dlp                                    #
# ---------------------------------------------------------------------- #
def _bilgiden_parca(info: dict, isteyen) -> Parca:
    kaynak = info.get("extractor_key") or info.get("ie_key") or "?"
    kaynak = {"Youtube": "YouTube", "Soundcloud": "SoundCloud"}.get(kaynak, kaynak)
    return Parca(
        baslik=info.get("title") or "Bilinmeyen",
        sayfa=info.get("webpage_url") or info.get("original_url") or info.get("url"),
        sure=info.get("duration"),
        resim=info.get("thumbnail") or ((info.get("thumbnails") or [{}])[-1].get("url")),
        isteyen=isteyen,
        kaynak=kaynak,
        stream=info.get("url") if info.get("acodec") != "none" or info.get("format_id") else None,
        stream_zaman=time.time(),
        headers=info.get("http_headers") or {},
    )


def _cikar(sorgu: str, playlist: bool = False) -> dict:
    opts = dict(YTDL_TEMEL)
    if playlist:
        opts.update(noplaylist=False, extract_flat="in_playlist", playlistend=50)
    with yt_dlp.YoutubeDL(opts) as y:
        return y.extract_info(sorgu, download=False)


def _ara(sorgu: str) -> tuple[list[dict], bool]:
    """(bilgiler, playlist_mi) döndürür. YouTube olmazsa SoundCloud dener."""
    if re.match(r"https?://", sorgu):
        liste = "list=" in sorgu or "/sets/" in sorgu or "/playlist" in sorgu
        info = _cikar(sorgu, playlist=liste)
        if info.get("entries"):
            return [e for e in info["entries"] if e], True
        return [info], False
    son_hata = None
    for onek in ("ytsearch1:", "scsearch1:"):
        try:
            info = _cikar(onek + sorgu)
            ents = [e for e in (info.get("entries") or []) if e]
            if ents:
                return ents[:1], False
        except Exception as ex:  # noqa: BLE001 - yt-dlp çok çeşitli hata atar
            son_hata = ex
            log.warning("%s araması başarısız: %s", onek, ex)
    if son_hata:
        raise APIError("Şarkıya ulaşılamadı (YouTube/SoundCloud engelledi). Biraz sonra tekrar dene veya link ver.")
    raise APIError("Şarkı bulunamadı. 🔍")


def _stream_yenile(p: Parca) -> None:
    info = _cikar(p.sayfa)
    if info.get("entries"):
        info = info["entries"][0]
    p.stream = info.get("url")
    p.headers = info.get("http_headers") or {}
    p.stream_zaman = time.time()
    p.sure = p.sure or info.get("duration")
    p.resim = p.resim or info.get("thumbnail")
    if p.baslik in ("Bilinmeyen", None) and info.get("title"):
        p.baslik = info["title"]


# ---------------------------------------------------------------------- #
#                              oynatıcı                                   #
# ---------------------------------------------------------------------- #
class Oynatici:
    TEKRAR_MODLARI = ["kapalı", "şarkı", "kuyruk"]

    def __init__(self, cog: "Muzik", guild: discord.Guild):
        self.cog, self.guild = cog, guild
        self.kuyruk: deque[Parca] = deque()
        self.simdiki: Parca | None = None
        self.metin: discord.abc.Messageable | None = None
        self.ses = 0.6
        self.tekrar = "kapalı"
        self.baslama = 0.0
        self.duraklama: float | None = None
        self.np_mesaj: discord.Message | None = None
        self.token = 0
        self.bosta_gorevi: asyncio.Task | None = None
        self.kilit = asyncio.Lock()
        self.son_hata: str | None = None

    @property
    def vc(self) -> discord.VoiceClient | None:
        return self.guild.voice_client  # type: ignore[return-value]

    def gecen(self) -> float:
        if not self.simdiki:
            return 0
        bit = self.duraklama or time.monotonic()
        return max(0.0, bit - self.baslama)

    async def baglan(self, hedef: discord.VoiceChannel | None = None) -> discord.VoiceClient:
        if not OPUS_VAR and not opus_yukle():
            raise APIError("Ses kodlayıcı (libopus) sunucuda kurulu değil, bu yüzden konuşamıyorum. Railway'in **Dockerfile** ile build aldığından emin ol.")
        kanal = hedef or await self.cog.kanal_kur(self.guild)
        if not kanal:
            raise APIError("Müzik kanalını bulamadım/açamadım. Bana **Kanalları Yönet** ve **Bağlan / Konuş** izni ver.")
        vc = self.vc
        if vc and vc.is_connected():
            if vc.channel != kanal:
                await vc.move_to(kanal)
            return vc
        try:
            vc = await kanal.connect(self_deaf=True, timeout=30)
        except (asyncio.TimeoutError, discord.ClientException) as ex:
            raise APIError(f"Ses kanalına bağlanamadım: {ex or 'zaman aşımı'}") from None
        except RuntimeError as ex:
            raise APIError(f"Ses desteği eksik ({ex}). Sunucuya PyNaCl/davey kurulmalı.") from None
        try:
            if self.guild.me.voice and self.guild.me.voice.suppress:
                await self.guild.me.edit(suppress=False)  # sahne kanalıysa konuşmacı yap
        except discord.HTTPException:
            pass
        return vc

    def _bosta_iptal(self):
        if self.bosta_gorevi and not self.bosta_gorevi.done():
            self.bosta_gorevi.cancel()
        self.bosta_gorevi = None

    def bosta_baslat(self, sure: int = BOSTA_SURE):
        self._bosta_iptal()

        async def bekle():
            await asyncio.sleep(sure)
            vc = self.vc
            if vc and not vc.is_playing() and not vc.is_paused():
                await self.kapat(mesaj="💤 Bir süredir bir şey çalmıyor, kanaldan çıktım.")
            elif vc and not [m for m in vc.channel.members if not m.bot]:
                await self.kapat(mesaj="👋 Kanalda kimse kalmadı, çıktım.")

        self.bosta_gorevi = asyncio.create_task(bekle())

    async def ekle(self, parcalar: list[Parca], basa: bool = False):
        if basa:
            for p in reversed(parcalar):
                self.kuyruk.appendleft(p)
        else:
            self.kuyruk.extend(parcalar)
        vc = await self.baglan()
        if not vc.is_playing() and not vc.is_paused():
            await self.sonraki()

    async def sonraki(self, tok: int | None = None):
        """tok verilirse sadece o oynatma bittiyse ilerler (eski callback'leri yok sayar)."""
        async with self.kilit:
            vc = self.vc
            if tok is not None and tok != self.token:
                return
            if tok is None and vc and (vc.is_playing() or vc.is_paused()):
                return
            onceki = self.simdiki
            if onceki and not onceki.tts and onceki.tekrarlama:
                if self.tekrar == "şarkı":
                    onceki.ofset, onceki.devam = 0, False
                    self.kuyruk.appendleft(onceki)
                elif self.tekrar == "kuyruk":
                    onceki.ofset, onceki.devam = 0, False
                    self.kuyruk.append(onceki)
            if onceki and onceki.tts_yol:
                try:
                    os.remove(onceki.tts_yol)
                except OSError:
                    pass
            self.simdiki = None
            if not vc or not vc.is_connected():
                return
            while self.kuyruk:
                p = self.kuyruk.popleft()
                try:
                    await self._cal(p)
                    return
                except Exception as ex:  # noqa: BLE001
                    log.warning("Çalınamadı %s: %s", p.baslik, ex)
                    self.son_hata = f"{type(ex).__name__}: {ex}"
                    if self.metin:
                        await self.metin.send(embed=discord.Embed(description=f"⚠️ **{cut(p.baslik, 80)}** çalınamadı: `{cut(self.son_hata, 200)}`", color=RED))
            await self._np_kapat()
            if self.metin:
                await self.metin.send(embed=discord.Embed(description="✅ Kuyruk bitti. `.play` ile yeni şarkı ekleyebilirsin.", color=COLOR), delete_after=60)
            self.bosta_baslat()

    async def _cal(self, p: Parca):
        loop = asyncio.get_running_loop()
        if p.tts:
            kaynak = discord.FFmpegPCMAudio(p.tts_yol, executable=FFMPEG)
        else:
            if not p.stream or time.time() - p.stream_zaman > 1800:
                await loop.run_in_executor(None, _stream_yenile, p)
            once = "-reconnect 1 -reconnect_streamed 1 -reconnect_delay_max 5 -nostdin"
            if p.headers.get("User-Agent"):
                once += f' -user_agent "{p.headers["User-Agent"]}"'
            if p.ofset > 1:
                once += f" -ss {p.ofset:.1f}"
            kaynak = discord.FFmpegPCMAudio(p.stream, executable=FFMPEG, before_options=once, options="-vn")
        kaynak = discord.PCMVolumeTransformer(kaynak, volume=1.0 if p.tts else self.ses)

        self.token += 1
        tok = self.token

        def bitti(err):
            if err:
                log.warning("Oynatma hatası: %s", err)
                self.son_hata = f"{type(err).__name__}: {err}"
            asyncio.run_coroutine_threadsafe(self._bitti(tok), loop)

        self._bosta_iptal()
        self.simdiki = p
        self.baslama = time.monotonic() - p.ofset
        self.duraklama = None
        self.vc.play(kaynak, after=bitti)
        if not p.tts and not p.devam:
            await self.np_gonder()

    async def _bitti(self, tok: int):
        await self.sonraki(tok)

    # -------------------------- kontroller --------------------------- #
    def duraklat_devam(self) -> str:
        vc = self.vc
        if not vc:
            return "yok"
        if vc.is_paused():
            vc.resume()
            if self.duraklama:
                self.baslama += time.monotonic() - self.duraklama
            self.duraklama = None
            return "devam"
        if vc.is_playing():
            vc.pause()
            self.duraklama = time.monotonic()
            return "durdu"
        return "yok"

    def atla(self) -> bool:
        vc = self.vc
        if vc and (vc.is_playing() or vc.is_paused()):
            if self.simdiki and self.tekrar == "şarkı":
                self.simdiki.tekrarlama = False  # geçince aynı şarkı tekrar başlamasın
            vc.stop()
            return True
        return False

    def sesi_ayarla(self, yuzde: int):
        self.ses = max(0.01, min(yuzde, 150) / 100)
        vc = self.vc
        if vc and isinstance(vc.source, discord.PCMVolumeTransformer) and self.simdiki and not self.simdiki.tts:
            vc.source.volume = self.ses

    async def kapat(self, mesaj: str | None = None):
        self._bosta_iptal()
        self.kuyruk.clear()
        self.token += 1
        p = self.simdiki
        self.simdiki = None
        vc = self.vc
        if vc:
            vc.stop()
            try:
                await vc.disconnect(force=True)
            except Exception:  # noqa: BLE001
                pass
        if p and p.tts_yol:
            try:
                os.remove(p.tts_yol)
            except OSError:
                pass
        await self._np_kapat()
        if mesaj and self.metin:
            try:
                await self.metin.send(embed=discord.Embed(description=mesaj, color=COLOR), delete_after=120)
            except discord.HTTPException:
                pass
        self.cog.oynaticilar.pop(self.guild.id, None)

    async def soyle(self, yol: str, isteyen, hedef: discord.VoiceChannel | None = None):
        """Çalan şarkıyı kesip TTS'i söyler, sonra şarkıya kaldığı yerden devam eder."""
        tts = Parca(baslik="Seslendirme", isteyen=isteyen, kaynak="TTS", tts_yol=yol)
        vc = self.vc
        if vc and vc.is_connected() and (vc.is_playing() or vc.is_paused()):
            hedef = None  # müzik çalıyorsa kanal değiştirme, oradan söyle
        vc = await self.baglan(hedef or (vc.channel if vc and vc.is_connected() else None))
        p = self.simdiki
        if p and (vc.is_playing() or vc.is_paused()):
            if p.tts:
                self.kuyruk.appendleft(tts)
                return
            devam = Parca(**{**p.__dict__})
            devam.ofset, devam.devam, devam.tekrarlama = self.gecen(), True, True
            self.kuyruk.appendleft(devam)
            self.kuyruk.appendleft(tts)
            p.tekrarlama = False
            self.token += 1  # eski after-callback'i yok say
            vc.stop()
            await self.sonraki(self.token)
        else:
            self.kuyruk.appendleft(tts)
            await self.sonraki()

    # ---------------------------- arayüz ------------------------------ #
    def np_embed(self) -> discord.Embed:
        p = self.simdiki
        if not p:
            return discord.Embed(description="⏹️ Şu an bir şey çalmıyor.", color=COLOR)
        gecen = self.gecen()
        if p.sure:
            oran = min(1.0, gecen / p.sure)
            konum = int(oran * 16)
            bar = "▬" * konum + "🔘" + "▬" * (16 - konum)
            zaman = f"`{sure_yaz(gecen)}` {bar} `{sure_yaz(p.sure)}`"
        else:
            zaman = f"`{sure_yaz(gecen)}` 🔴 canlı / süre bilinmiyor"
        durum = "⏸️ Duraklatıldı" if self.vc and self.vc.is_paused() else "▶️ Çalıyor"
        e = discord.Embed(
            title=f"🎶 {cut(p.baslik, 200)}",
            url=p.sayfa if p.sayfa and p.sayfa.startswith("http") else None,
            description=f"{durum}\n{zaman}",
            color=0x1DB954,
        )
        e.add_field(name="🙋 İsteyen", value=p.isteyen.mention if p.isteyen else "-")
        e.add_field(name="🔊 Ses", value=f"%{int(self.ses * 100)}")
        e.add_field(name="🔁 Tekrar", value=self.tekrar.capitalize())
        if self.kuyruk:
            sirada = [x for x in self.kuyruk if not x.tts and not x.devam]
            if sirada:
                e.add_field(name=f"⏭️ Sıradaki ({len(sirada)} şarkı)", value=cut(sirada[0].baslik, 100), inline=False)
        if p.resim:
            e.set_thumbnail(url=p.resim)
        e.set_footer(text=f"{p.kaynak} • 🎧 {KANAL_ADI}")
        return e

    async def np_gonder(self):
        if not self.metin:
            return
        await self._np_kapat()
        try:
            self.np_mesaj = await self.metin.send(embed=self.np_embed(), view=KontrolView(self))
        except discord.HTTPException:
            self.np_mesaj = None

    async def np_guncelle(self, inter: discord.Interaction | None = None):
        view = KontrolView(self)
        if inter is not None:
            await inter.response.edit_message(embed=self.np_embed(), view=view)
        elif self.np_mesaj:
            try:
                await self.np_mesaj.edit(embed=self.np_embed(), view=view)
            except discord.HTTPException:
                pass

    async def _np_kapat(self):
        if self.np_mesaj:
            try:
                await self.np_mesaj.edit(view=None)
            except discord.HTTPException:
                pass
        self.np_mesaj = None


class KontrolView(discord.ui.View):
    def __init__(self, o: Oynatici):
        super().__init__(timeout=None)
        self.o = o
        vc = o.vc
        self.dur_dev.emoji = "▶️" if vc and vc.is_paused() else "⏸️"
        self.tekrar.style = discord.ButtonStyle.secondary if o.tekrar == "kapalı" else discord.ButtonStyle.success
        self.tekrar.emoji = "🔂" if o.tekrar == "şarkı" else "🔁"

    async def interaction_check(self, inter: discord.Interaction) -> bool:
        vc = self.o.vc
        uye = inter.user
        if not vc or not isinstance(uye, discord.Member) or not uye.voice or uye.voice.channel != vc.channel:
            await inter.response.send_message(f"🎧 Kontrol için **{KANAL_ADI}** kanalında olman lazım.", ephemeral=True)
            return False
        return True

    @discord.ui.button(emoji="⏸️", style=discord.ButtonStyle.primary, row=0)
    async def dur_dev(self, inter: discord.Interaction, _):
        self.o.duraklat_devam()
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="⏭️", style=discord.ButtonStyle.primary, row=0)
    async def gec(self, inter: discord.Interaction, _):
        await inter.response.defer()
        self.o.atla()

    @discord.ui.button(emoji="⏹️", style=discord.ButtonStyle.danger, row=0)
    async def durdur(self, inter: discord.Interaction, _):
        await inter.response.defer()
        await self.o.kapat(mesaj=f"⏹️ {inter.user.mention} müziği durdurdu.")

    @discord.ui.button(emoji="🔁", style=discord.ButtonStyle.secondary, row=0)
    async def tekrar(self, inter: discord.Interaction, _):
        m = Oynatici.TEKRAR_MODLARI
        self.o.tekrar = m[(m.index(self.o.tekrar) + 1) % len(m)]
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="🔀", style=discord.ButtonStyle.secondary, row=0)
    async def karistir(self, inter: discord.Interaction, _):
        k = list(self.o.kuyruk)
        random.shuffle(k)
        self.o.kuyruk = deque(k)
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="🔉", style=discord.ButtonStyle.secondary, row=1)
    async def kis(self, inter: discord.Interaction, _):
        self.o.sesi_ayarla(int(self.o.ses * 100) - 10)
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="🔊", style=discord.ButtonStyle.secondary, row=1)
    async def ac(self, inter: discord.Interaction, _):
        self.o.sesi_ayarla(int(self.o.ses * 100) + 10)
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="🔄", label="Güncelle", style=discord.ButtonStyle.secondary, row=1)
    async def yenile(self, inter: discord.Interaction, _):
        await self.o.np_guncelle(inter)

    @discord.ui.button(emoji="📜", label="Kuyruk", style=discord.ButtonStyle.secondary, row=1)
    async def liste(self, inter: discord.Interaction, _):
        await inter.response.send_message(embed=self.o.cog.kuyruk_embed(self.o), ephemeral=True)


# ---------------------------------------------------------------------- #
#                                 cog                                     #
# ---------------------------------------------------------------------- #
class Muzik(commands.Cog, name="Müzik"):
    """Ses kanalında müzik çalma ve seslendirme."""

    emoji = "🎧"
    sira = 2.2

    def __init__(self, bot):
        self.bot = bot
        self.oynaticilar: dict[int, Oynatici] = {}

    def oynatici(self, ctx: commands.Context) -> Oynatici:
        o = self.oynaticilar.get(ctx.guild.id)
        if not o:
            o = self.oynaticilar[ctx.guild.id] = Oynatici(self, ctx.guild)
        o.metin = ctx.channel
        return o

    async def cog_check(self, ctx: commands.Context) -> bool:
        if ctx.guild is None:
            raise commands.NoPrivateMessage()
        return True

    async def cog_unload(self):
        for o in list(self.oynaticilar.values()):
            await o.kapat()

    # ----------------------------- kanal ------------------------------ #
    async def kanal_kur(self, guild: discord.Guild) -> discord.VoiceChannel | None:
        for ch in guild.voice_channels:
            if muzik_kanali_mi(ch):
                return ch
        if not guild.me.guild_permissions.manage_channels:
            return None
        try:
            return await guild.create_voice_channel(KANAL_ADI, bitrate=int(min(96000, guild.bitrate_limit)), reason="Müzik kanalı")
        except discord.HTTPException as ex:
            log.warning("Müzik kanalı açılamadı (%s): %s", guild.name, ex)
            return None

    @commands.Cog.listener()
    async def on_ready(self):
        for g in self.bot.guilds:
            await self.kanal_kur(g)

    @commands.Cog.listener()
    async def on_guild_join(self, guild: discord.Guild):
        await self.kanal_kur(guild)

    @commands.Cog.listener()
    async def on_voice_state_update(self, member: discord.Member, before, after):
        o = self.oynaticilar.get(member.guild.id)
        if not o or not o.vc or not o.vc.channel:
            return
        if member.id == self.bot.user.id and after.channel is None:
            # bot kanaldan atıldı
            await o.kapat()
            return
        insanlar = [m for m in o.vc.channel.members if not m.bot]
        if not insanlar:
            o.bosta_baslat(120)
        elif o.vc.is_playing() or o.vc.is_paused():
            o._bosta_iptal()

    # --------------------------- yardımcı ----------------------------- #
    async def _spotify(self, url: str) -> str:
        try:
            sayfa = await self.bot.get(url.split("?")[0], text=True, headers={"User-Agent": BROWSER_UA})
        except APIError:
            raise APIError("Spotify linki okunamadı.") from None
        bas = re.search(r'<meta property="og:title" content="([^"]+)"', sayfa)
        acik = re.search(r'<meta property="og:description" content="([^"]+)"', sayfa)
        if not bas:
            raise APIError("Spotify linkinden şarkı adı alınamadı.")
        baslik = html.unescape(bas.group(1))
        sanatci = html.unescape(acik.group(1)).split("·")[0].strip() if acik else ""
        return f"{sanatci} - {baslik}" if sanatci else baslik

    def kuyruk_embed(self, o: Oynatici) -> discord.Embed:
        e = discord.Embed(title="📜 Kuyruk", color=0x1DB954)
        if o.simdiki and not o.simdiki.tts:
            e.add_field(name="🎶 Şu an", value=f"[{cut(o.simdiki.baslik, 80)}]({o.simdiki.sayfa}) `{sure_yaz(o.simdiki.sure)}`", inline=False)
        sirada = [p for p in o.kuyruk if not p.tts and not p.devam]
        if sirada:
            satir = [f"`{i}.` {cut(p.baslik, 70)} `{sure_yaz(p.sure)}` — {p.isteyen.display_name if p.isteyen else '?'}" for i, p in enumerate(sirada[:15], 1)]
            if len(sirada) > 15:
                satir.append(f"… ve {len(sirada) - 15} şarkı daha")
            e.description = "\n".join(satir)
            toplam = sum(p.sure or 0 for p in sirada)
            e.set_footer(text=f"{len(sirada)} şarkı • toplam {sure_yaz(toplam)} • tekrar: {o.tekrar}")
        else:
            e.description = "Kuyruk boş. `.play <şarkı>` ile ekle!"
        return e

    # ---------------------------- komutlar ---------------------------- #
    @commands.command(name="play", aliases=["p", "cal", "çal", "oynat"], brief="Şarkı çal (.play şarkı adı / link)")
    @commands.cooldown(3, 10, commands.BucketType.user)
    async def play(self, ctx: commands.Context, *, sarki: str):
        """Şarkıyı **🎧 Spotify Takılmaca** ses kanalında çalar.
        Şarkı adı, YouTube / SoundCloud linki, YouTube oynatma listesi veya Spotify şarkı linki yazabilirsin."""
        if yt_dlp is None:
            raise APIError("Müzik modülü kurulu değil (yt-dlp).")
        o = self.oynatici(ctx)
        msg = await ctx.send(embed=yukleniyor_embed(f"🔎 **{cut(sarki, 80)}** aranıyor..."))
        try:
            sorgu = sarki.strip("<>")
            if "open.spotify.com" in sorgu:
                if "/track/" not in sorgu:
                    raise APIError("Spotify'dan şimdilik sadece **şarkı** linki destekleniyor (playlist/albüm değil).")
                sorgu = await self._spotify(sorgu)
            bilgiler, liste = await asyncio.get_running_loop().run_in_executor(None, _ara, sorgu)
            parcalar = [_bilgiden_parca(b, ctx.author) for b in bilgiler]
            if liste:
                for p in parcalar:
                    p.stream = None
            if not parcalar:
                raise APIError("Şarkı bulunamadı.")
            calan_var = bool(o.vc and (o.vc.is_playing() or o.vc.is_paused()))
            await o.ekle(parcalar)
        except APIError as ex:
            return await msg.edit(embed=discord.Embed(description=f"❌ {ex}", color=RED))
        except Exception as ex:  # noqa: BLE001
            log.exception("play hatası")
            return await msg.edit(embed=discord.Embed(description=f"❌ Çalınamadı: {cut(str(ex), 300)}", color=RED))

        if liste:
            e = discord.Embed(description=f"📃 Oynatma listesinden **{len(parcalar)}** şarkı kuyruğa eklendi.", color=GREEN)
        elif calan_var:
            p = parcalar[0]
            sira = sum(1 for x in o.kuyruk if not x.tts and not x.devam)
            e = discord.Embed(description=f"➕ **[{cut(p.baslik, 100)}]({p.sayfa})** kuyruğa eklendi • `#{sira}` • `{sure_yaz(p.sure)}`", color=GREEN)
            if p.resim:
                e.set_thumbnail(url=p.resim)
        else:
            await msg.delete()
            return
        await msg.edit(embed=e, delete_after=30)

    @commands.command(name="soyle", aliases=["söyle", "tts", "konus", "konuş", "say-tts"], brief="Seste cümle söyle (.soyle merhaba)")
    @commands.cooldown(2, 8, commands.BucketType.user)
    async def soyle(self, ctx: commands.Context, *, cumle: commands.clean_content):
        """Bot, yazdığın cümleyi ses kanalında sesli söyler.
        Sen bir ses kanalındaysan **senin kanalına** gelir; değilsen **🎧 Spotify Takılmaca**'da söyler.
        Şarkı çalıyorsa araya girer, sonra şarkıya kaldığı yerden devam eder.
        Kadın sesi için: `.soyle kadın merhaba` • Başka dil: `.soyle en hello everyone`"""
        dil, kadin = "tr", False
        for _ in range(2):
            parca = cumle.split(maxsplit=1)
            if len(parca) == 2 and parca[0].lower() in DILLER:
                dil, cumle = parca[0].lower(), parca[1]
            elif len(parca) == 2 and parca[0].lower() in ("kadın", "kadin", "kiz", "kız", "female"):
                kadin, cumle = True, parca[1]
            elif len(parca) == 2 and parca[0].lower() in ("erkek", "male"):
                cumle = parca[1]
        cumle = discord.utils.remove_markdown(cumle)
        cumle = re.sub(r"<a?:(\w+):\d+>", r"\1", cumle)[:300]
        if not cumle.strip():
            raise APIError("Söyleyecek bir şey yazmadın.")

        o = self.oynatici(ctx)
        hedef = ctx.author.voice.channel if isinstance(ctx.author, discord.Member) and ctx.author.voice else None
        if hedef and not hedef.permissions_for(ctx.guild.me).connect:
            hedef = None
        await ctx.message.add_reaction("⏳")
        try:
            yol = await tts_uret(cumle, dil, kadin)
            await o.soyle(yol, ctx.author, hedef)
        except APIError:
            try:
                await ctx.message.remove_reaction("⏳", ctx.guild.me)
            except discord.HTTPException:
                pass
            raise
        try:
            await ctx.message.remove_reaction("⏳", ctx.guild.me)
        except discord.HTTPException:
            pass

        # Gerçekten çalıyor mu kontrol et
        await asyncio.sleep(1.5)
        vc = o.vc
        if vc and vc.is_connected() and (vc.is_playing() or o.kuyruk):
            await ctx.message.add_reaction("🗣️")
            uye_kanalda = isinstance(ctx.author, discord.Member) and ctx.author.voice and ctx.author.voice.channel == vc.channel
            if not uye_kanalda:
                await ctx.reply(f"🗣️ {vc.channel.mention} kanalında söylüyorum, duymak için oraya gel!", mention_author=False, delete_after=20)
        else:
            sebep = o.son_hata or "ses kanalına bağlanılamadı"
            await ctx.reply(embed=discord.Embed(description=f"❌ Konuşamadım: `{cut(sebep, 300)}`\nSorunu görmek için `.sestest` yaz.", color=RED), mention_author=False)

    @commands.command(name="sestest", aliases=["sesdurum", "voicetest"], brief="Ses sistemini test et")
    async def sestest(self, ctx: commands.Context):
        """Botun konuşabilmesi için gereken her şeyi kontrol eder ve sorunu söyler."""
        import importlib.util as iu

        satir = []
        ok = lambda b: "✅" if b else "❌"  # noqa: E731
        ff = shutil.which("ffmpeg")
        satir.append(f"{ok(ff)} **ffmpeg**: `{ff or 'bulunamadı'}`")
        satir.append(f"{ok(opus_yukle())} **libopus** (ses kodlayıcı)")
        satir.append(f"{ok(iu.find_spec('nacl'))} **PyNaCl**")
        satir.append(f"{ok(iu.find_spec('davey'))} **davey** (Discord ses şifrelemesi)")
        satir.append(f"{ok(edge_tts)} **edge-tts** • {ok(gTTS)} **gTTS**")
        izin = None
        hedef = await self.kanal_kur(ctx.guild)
        if hedef:
            pm = hedef.permissions_for(ctx.guild.me)
            izin = pm.connect and pm.speak
            satir.append(f"{ok(izin)} {hedef.mention} için **Bağlan/Konuş** izni")
        else:
            satir.append("❌ Müzik kanalı yok / açılamadı (Kanalları Yönet izni gerekli)")
        try:
            yol = await tts_uret("Ses testi, bir iki üç.", "tr")
            satir.append(f"✅ **Seslendirme üretildi** ({os.path.getsize(yol) // 1024} KB)")
            os.remove(yol)
        except APIError as ex:
            satir.append(f"❌ **Seslendirme**: {cut(str(ex), 200)}")
        o = self.oynaticilar.get(ctx.guild.id)
        vc = ctx.guild.voice_client
        satir.append(f"{ok(vc and vc.is_connected())} **Ses bağlantısı**: " + (f"{vc.channel.mention}" if vc and vc.is_connected() else "bağlı değil"))
        if o and o.son_hata:
            satir.append(f"⚠️ **Son hata**: `{cut(o.son_hata, 200)}`")
        await ctx.send(embed=discord.Embed(title="🔧 Ses sistemi testi", description="\n".join(satir), color=COLOR))

    @commands.command(name="skip", aliases=["gec", "geç", "s", "atla", "next"], brief="Şarkıyı geç")
    async def skip(self, ctx: commands.Context):
        """Çalan şarkıyı geçer."""
        o = self.oynatici(ctx)
        await ctx.message.add_reaction("⏭️" if o.atla() else "❓")

    @commands.command(name="durdur", aliases=["stop", "dc", "leave", "ayril", "ayrıl", "cik", "çık"], brief="Müziği durdur ve çık")
    async def durdur(self, ctx: commands.Context):
        """Müziği durdurur, kuyruğu temizler ve ses kanalından çıkar."""
        await self.oynatici(ctx).kapat()
        await ctx.message.add_reaction("⏹️")

    @commands.command(name="pause", aliases=["duraklat", "resume", "devam"], brief="Duraklat / devam et")
    async def pause(self, ctx: commands.Context):
        """Şarkıyı duraklatır; tekrar yazınca devam ettirir."""
        o = self.oynatici(ctx)
        r = o.duraklat_devam()
        await ctx.message.add_reaction({"durdu": "⏸️", "devam": "▶️"}.get(r, "❓"))
        await o.np_guncelle()

    @commands.command(name="kuyruk", aliases=["queue", "q", "liste"], brief="Şarkı kuyruğu")
    async def kuyruk(self, ctx: commands.Context):
        """Sıradaki şarkıları gösterir."""
        await ctx.send(embed=self.kuyruk_embed(self.oynatici(ctx)))

    @commands.command(name="caliyor", aliases=["çalıyor", "np", "nowplaying"], brief="Şu an çalan şarkı")
    async def caliyor(self, ctx: commands.Context):
        """Çalan şarkıyı kontrol butonlarıyla gösterir."""
        o = self.oynatici(ctx)
        if not o.simdiki:
            raise APIError("Şu an bir şey çalmıyor.")
        await o.np_gonder()

    @commands.command(name="ses", aliases=["volume", "vol"], brief="Ses seviyesi (.ses 50)")
    async def ses(self, ctx: commands.Context, yuzde: int):
        """Müziğin ses seviyesini ayarlar (1-150)."""
        o = self.oynatici(ctx)
        o.sesi_ayarla(yuzde)
        await ctx.send(f"🔊 Ses: **%{int(o.ses * 100)}**", delete_after=15)
        await o.np_guncelle()

    @commands.command(name="tekrar", aliases=["loop", "repeat"], brief="Tekrar modu (şarkı/kuyruk/kapalı)")
    async def tekrar(self, ctx: commands.Context, mod: str = None):
        """`.tekrar şarkı`, `.tekrar kuyruk`, `.tekrar kapalı` — boş yazarsan sıradaki moda geçer."""
        o = self.oynatici(ctx)
        m = Oynatici.TEKRAR_MODLARI
        esles = {"sarki": "şarkı", "şarkı": "şarkı", "song": "şarkı", "kuyruk": "kuyruk", "queue": "kuyruk", "kapali": "kapalı", "kapalı": "kapalı", "off": "kapalı"}
        o.tekrar = esles.get((mod or "").lower()) or m[(m.index(o.tekrar) + 1) % len(m)]
        await ctx.send(f"🔁 Tekrar modu: **{o.tekrar}**", delete_after=15)
        await o.np_guncelle()

    @commands.command(name="karistir", aliases=["karıştır", "shuffle"], brief="Kuyruğu karıştır")
    async def karistir(self, ctx: commands.Context):
        """Kuyruktaki şarkıları karıştırır."""
        o = self.oynatici(ctx)
        k = list(o.kuyruk)
        random.shuffle(k)
        o.kuyruk = deque(k)
        await ctx.message.add_reaction("🔀")

    @commands.command(name="cikar", aliases=["çıkar", "remove", "sil-sarki"], brief="Kuyruktan şarkı çıkar (.cikar 3)")
    async def cikar(self, ctx: commands.Context, sira: int):
        """Kuyruktaki belirtilen sıradaki şarkıyı çıkarır."""
        o = self.oynatici(ctx)
        sirada = [p for p in o.kuyruk if not p.tts and not p.devam]
        if not 1 <= sira <= len(sirada):
            raise APIError(f"Kuyrukta {len(sirada)} şarkı var.")
        p = sirada[sira - 1]
        o.kuyruk.remove(p)
        await ctx.send(f"🗑️ **{cut(p.baslik, 100)}** kuyruktan çıkarıldı.", delete_after=20)

    @commands.command(name="temizle-kuyruk", aliases=["kuyruktemizle", "clearqueue"], brief="Kuyruğu temizle")
    async def kuyruk_temizle(self, ctx: commands.Context):
        """Kuyruktaki tüm şarkıları siler (çalan şarkı devam eder)."""
        self.oynatici(ctx).kuyruk.clear()
        await ctx.message.add_reaction("🧹")

    @commands.command(name="muzikkanal", aliases=["müzikkanal"], brief="Müzik kanalını kur")
    @commands.has_permissions(manage_channels=True)
    async def muzikkanal(self, ctx: commands.Context):
        """🎧 Spotify Takılmaca ses kanalını oluşturur (varsa gösterir)."""
        ch = await self.kanal_kur(ctx.guild)
        if not ch:
            raise APIError("Kanalı oluşturamadım, bana **Kanalları Yönet** izni ver.")
        await ctx.send(f"✅ Müzik kanalı: {ch.mention}")


async def setup(bot):
    await bot.add_cog(Muzik(bot))
