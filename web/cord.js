// DedokCord: sunucular, kanallar, mesajlar (yanıt, tepki, düzenleme, bahsetme, sabitleme),
// roller, üye listesi, varlık durumu ve sesli sohbet.
// index.html'deki yardımcıları ($, esc, api, ikon, avatar, depo, saat, once…) kullanır; ondan sonra yüklenir.
"use strict";

const uyku = ms => new Promise(r => setTimeout(r, ms));

// ---------------------------------------------------------------- yetkiler, roller, varlık
const Y = {YONETICI: 1, SUNUCU: 2, KANAL: 4, ROL: 8, AT: 16, MESAJ: 32, HERKES: 64};
const YETKILER = [
  [Y.YONETICI, "Yönetici", "Her şeyi yapabilir. Yalnızca çok güvendiğin kişilere ver."],
  [Y.SUNUCU, "Sunucuyu yönet", "Sunucunun adını, simgesini ve davet bağlantısını değiştirir."],
  [Y.KANAL, "Kanalları yönet", "Kanal açar, siler, adlandırır, konusunu yazar, sıralar."],
  [Y.ROL, "Rolleri yönet", "Kendi rolünün altındaki rolleri düzenler, üyelere verir."],
  [Y.AT, "Üye at", "Kendinden düşük roldeki üyeleri sunucudan çıkarır."],
  [Y.MESAJ, "Mesajları yönet", "Başkalarının mesajlarını siler, mesaj sabitler."],
  [Y.HERKES, "@herkes", "@herkes yazınca bütün üyelere bildirim gider."],
];
const yetkiVar = (s, b) => !!s && (s.yetki & b) !== 0;
const ROL_RENKLERI = ["#FF6A3D", "#FF5C5C", "#F472B6", "#C084FC", "#8B93FF", "#5AA9FF", "#2DD4BF", "#3DD68C", "#A3E635", "#FFC53D", "#F59E0B", "#A1A1AA"];
const VARLIK = {
  cevrimici: ["Çevrimiçi", "Herkes seni çevrimiçi görür."],
  bosta: ["Boşta", "Uzaktasın ama yine de ulaşılabilirsin."],
  rahatsiz: ["Rahatsız Etmeyin", "Telefonda ve bilgisayarda bildirim gelmez."],
  gorunmez: ["Görünmez", "Çevrimdışı görünürsün, her şeyi kullanmaya devam edersin."],
  cevrimdisi: ["Çevrimdışı", ""],
};
const varlikAdi = v => (VARLIK[v] || VARLIK.cevrimdisi)[0];
const varlikRenk = v => ({cevrimici: "var(--yesil)", bosta: "var(--sari)", rahatsiz: "var(--kirmizi)"})[v] || "var(--soluk2)";
const benimVarlik = () => ben?.varlik_secim || "cevrimici";
function avatarN(a, v, b = 40) {
  const ic = avatar(a).replace('class="av"', `class="av" style="width:${b}px;height:${b}px;font-size:${Math.round(b * .52)}px"`);
  return `<span class="avN">${ic}${v ? `<i class="vNokta v-${esc(v)}" style="--d:${Math.max(10, Math.round(b * .36))}px"></i>` : ""}</span>`;
}

// ---------------------------------------------------------------- simgeler
const IK_MESAJ = ikon('<path d="M21 12a8 8 0 0 1-11.6 7.1L4 20.5l1.4-4.6A8 8 0 1 1 21 12z"/>');
const IK_SESSIZ = ikon('<path d="M12 3a3 3 0 0 0-3 3v5a3 3 0 0 0 5.1 2.1M15 9.3V6a3 3 0 0 0-5.7-1.3M19 11a7 7 0 0 1-1.1 3.8M5 11a7 7 0 0 0 11.4 5.4M12 18v3M3 3l18 18"/>');
const IK_SAGIR = ikon('<path d="M3 14v-2a9 9 0 0 1 14.5-7.1M21 12v2M3 14h3v6H4a1 1 0 0 1-1-1zM21 14h-3v6h2a1 1 0 0 0 1-1zM3 3l18 18"/>');
const IK_RAPTIYE = ikon('<path d="M9 3h6l-1 6 4 4H6l4-4z"/><path d="M12 13v8"/>');
const IK_UYELER = ikon('<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0"/><path d="M16 4.6a3.5 3.5 0 0 1 0 6.8M21.5 20a6.5 6.5 0 0 0-4-6"/>');
const IK_EMOJI = ikon('<circle cx="12" cy="12" r="9"/><path d="M8.5 14.5a4.5 4.5 0 0 0 7 0M9 9.5h.01M15 9.5h.01"/>');
const IK_TEPKI = ikon('<path d="M20.6 11.2A8.6 8.6 0 1 1 12.8 3.4"/><path d="M8.5 14.5a4.5 4.5 0 0 0 7 0M9 9.5h.01M15 9.5h.01M19 2.5v6M16 5.5h6"/>');
const IK_YANIT = ikon('<path d="M9 14 4 9l5-5"/><path d="M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5V19"/>');
const IK_KALEM = ikon('<path d="M4 20h4L19 9l-4-4L4 16z"/><path d="m13.5 6.5 4 4"/>');
const IK_DAHA = ikon('<circle cx="5" cy="12" r="1"/><circle cx="12" cy="12" r="1"/><circle cx="19" cy="12" r="1"/>');
const IK_GONDER = ikon('<path d="M5 12 20 4l-3.5 16-4.5-6.5z"/><path d="m12 13.5 8-9.5"/>');
const IK_DAVET = ikon('<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M19 8v6M16 11h6"/>');
const IK_ASAGI = ikon('<path d="M12 5v14M6 13l6 6 6-6"/>');
const IKONLAR = ["🏰", "🎮", "🔥", "🎧", "⚽", "🍕", "🐺", "🚀", "💀", "🌙", "🎨", "📚"];
const kanalIkon = k => k.tur === "ses" ? ikon('<path d="M11 5 6 9H3v6h3l5 4z"/><path d="M15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13"/>')
  : ikon('<path d="M5 9h14M5 15h14M10 4 8 20M16 4l-2 16"/>');

// ---------------------------------------------------------------- durum
let sohbetSekme = "sunucu";   // "sunucu" | "dm" | "arkadas"
const cord = {liste: null, seciliId: +depo.al("cord_secili") || 0, imza: "", kanalSecim: {}, uyeler: {}, taslak: {}, uyeGizli: depo.al("cord_uye_gizli") === "1"};
try { cord.kanalSecim = JSON.parse(depo.al("cord_kanal") || "{}") || {}; } catch {}
depo.koy("cord_gorulen", null);   // okundu bilgisi artık sunucuda tutuluyor

const okunmadi = k => k.tur === "metin" && k.son > (k.okunan ?? k.son);
const sunucuOkunmadi = s => s.kanallar.some(okunmadi);
const sunucuBahsetme = s => s.kanallar.reduce((t, k) => t + (k.bahsetme || 0), 0);
const toplamBahsetme = () => (cord.liste || []).reduce((t, s) => t + sunucuBahsetme(s), 0);
const sesteKimVar = s => s.kanallar.some(k => k.ses?.length);
const genisMi = () => matchMedia("(min-width: 900px)").matches;
const ince = () => matchMedia("(pointer: fine)").matches;
const seciliKanal = s => s.kanallar.find(k => k.id === cord.kanalSecim[s.id] && k.tur === "metin") || s.kanallar.find(k => k.tur === "metin");
const rozetSayi = n => n > 99 ? "99+" : n;
const seciliSunucu = () => cord.liste?.find(x => x.id === cord.seciliId);

async function cordYenile() {
  const d = await api("/api/sunucular", null, true);
  // açık kanalda okuduklarımız sunucuya henüz yazılmamış olabilir: yereldeki daha ileri bilgiyi koru
  const yerel = new Map();
  for (const s of cord.liste || []) for (const k of s.kanallar) if (k.okunan != null) yerel.set(k.id, k.okunan);
  for (const s of d.sunucular) for (const k of s.kanallar) {
    const y = yerel.get(k.id);
    if (y != null && k.okunan != null && y > k.okunan) { k.okunan = y; if (y >= k.son) k.bahsetme = 0; }
  }
  cord.liste = d.sunucular;
  sosyal.bahsetme = toplamBahsetme();
  if (!cord.liste.some(s => s.id === cord.seciliId)) cord.seciliId = cord.liste[0]?.id || 0;
  const imza = JSON.stringify(cord.liste);
  const degisti = imza !== cord.imza; cord.imza = imza;
  return degisti;
}

function sohbetSekmeleri() {
  return `<h1>Mesajlar</h1><div class="sekmeler">${[["dm", "✉️ Özel", sosyal.dm], ["arkadas", "👥 Arkadaşlar", sosyal.istek]].map(([k, a, n]) =>
    `<button class="cip${k === sohbetSekme ? " secili" : ""}" data-ss="${k}">${a}${n ? `<b class="sayiRozet">${n}</b>` : ""}</button>`).join("")}</div>`;
}
function sohbetSekmeBagla() { document.querySelectorAll("[data-ss]").forEach(b => b.onclick = () => { sohbetSekme = b.dataset.ss; ciz(); scrollTo(0, 0); }); }

// ---------------------------------------------------------------- sol şerit (sunucu simgeleri)
function rayHtml() {
  const l = cord.liste || [], dm = sohbetSekme !== "sunucu", rz = sosyal.dm + sosyal.istek;
  return `<button class="rayO${dm ? " secili" : ""}" data-ray="dm" aria-label="Mesajlar" title="Mesajlar" style="background:${dm ? "var(--pembe)" : ""}">${IK_MESAJ}${rz ? `<b class="sayiRozet">${rozetSayi(rz)}</b>` : ""}</button>
    <div class="rayCizgi"></div>
    ${l.map(s => { const b = sunucuBahsetme(s); return `<button class="rayO${!dm && s.id === cord.seciliId ? " secili" : ""}${sunucuOkunmadi(s) ? " yeni" : ""}" data-ray="${s.id}" aria-label="${esc(s.ad)}" title="${esc(s.ad)}" style="background:${esc(s.renk)}33">${esc(s.ikon)}${b ? `<b class="sayiRozet">${rozetSayi(b)}</b>` : sesteKimVar(s) ? '<i class="raySes"></i>' : ""}</button>`; }).join("")}
    <button class="rayO rayEkle" data-ray="ekle" aria-label="Sunucu ekle" title="Sunucu ekle">+</button>`;
}
function rayBagla() {
  $("#ray").onclick = e => {
    const b = e.target.closest("[data-ray]"); if (!b) return;
    const r = b.dataset.ray;
    if (r === "ekle") return sunucuEkleMenu();
    if (r === "dm") { if (sohbetSekme === "sunucu") sohbetSekme = "dm"; }
    else { sohbetSekme = "sunucu"; cord.seciliId = +r; depo.koy("cord_secili", r); }
    ciz(); scrollTo(0, 0);
  };
}
// şerit + tek sütunluk sayfa (özel mesajlar, arkadaşlar)
function cordKabuk(icerik) {
  $("#kok").innerHTML = `<div class="ray" id="ray">${rayHtml()}</div><div class="cordPanel"><div class="sayfa">${icerik}</div></div>`;
  rayBagla();
}

async function sohbetEkrani() {
  if (!cord.liste) {
    $("#kok").innerHTML = `<div class="ray"></div><div class="cordPanel"><div class="sayfa">${iskelet(5)}</div></div>`;
    try { await cordYenile(); } catch (e) { $("#kok").innerHTML = `<div class="sayfa">${hataKutusu(e.message, "ciz()")}</div>`; return; }
    if (sekme !== "sohbet") return;
  }
  if (sohbetSekme === "dm") return dmListesi();
  if (sohbetSekme === "arkadas") return arkadaslarEkrani();
  sunucuPanel();
  // kanal listesi canlı: kim seste, okunmamış mesaj, bahsetme
  const bu = ++sohbetDongu;
  while (true) {
    await uyku(4000);
    if (bu !== sohbetDongu || sekme !== "sohbet" || sohbetSekme !== "sunucu") return;
    if (document.hidden || $("#altP")) continue;
    try { if (await cordYenile() && bu === sohbetDongu && $("#ust").hidden) { const y = scrollY; sunucuPanel(); scrollTo(0, y); } } catch {}
  }
}

// ---------------------------------------------------------------- sunucu görünümü (dar: kanal listesi, geniş: liste + sohbet + üyeler)
function sunucuPanel() {
  const s = seciliSunucu();
  if (!s) {
    if (aktifKanal && aktifKanal.el !== $("#ust")) kanalKapat();
    cordKabuk(`<div class="kart" style="text-align:center;margin-top:30px"><div style="font-size:42px">🏰</div><div class="kalin">Henüz sunucun yok</div><p class="soluk">Soldaki + ile kur ya da davetle katıl.</p></div>`);
    return;
  }
  const genis = genisMi(), mod = genis ? "g" : "d";
  let d = $("#cordDuzen");
  if (!d || d.dataset.mod !== mod || +d.dataset.sid !== s.id) {
    if (aktifKanal && aktifKanal.el !== $("#ust")) kanalKapat();
    $("#kok").innerHTML = `<div class="ray" id="ray"></div><div id="cordDuzen" class="${genis ? "genis" : ""}${cord.uyeGizli ? " uyeKapali" : ""}" data-mod="${mod}" data-sid="${s.id}">
      <div class="cordPanel" id="cordPanel"><div class="sayfa" id="kanalListe"></div></div>${genis ? '<div class="cordAna kanalKutu" id="cordAna"></div><div class="cordUye" id="cordUye"></div>' : ""}</div>`;
    rayBagla();
    $("#cordPanel").onclick = kanalListeTik;
  }
  $("#ray").innerHTML = rayHtml();
  $("#kanalListe").innerHTML = kanalListeHtml(s, genis);
  if (!genis) return;
  const k = seciliKanal(s), ana = $("#cordAna");
  if (!k) { if (aktifKanal?.el === ana) kanalKapat(); ana.innerHTML = '<div class="kanalBos" style="margin:auto;text-align:center"><div class="kalin">Bu sunucuda metin kanalı yok</div></div>'; }
  else if (!aktifKanal || aktifKanal.kid !== k.id || aktifKanal.el !== ana) kanalEkrani(ana, {kid: k.id, ad: k.ad, sunucu: s.ad, sid: s.id, global: k.global, gomulu: true});
  else aktifKanal.baslik?.();
  uyeSutunu(s);
}

function kanalListeHtml(s, genis) {
  const acik = genis ? seciliKanal(s)?.id : 0, yk = yetkiVar(s, Y.KANAL);
  const satir = k => {
    const b = k.bahsetme || 0;
    return `<div class="kanal${okunmadi(k) ? " okunmadi" : ""}${ses.kid === k.id ? " benim" : ""}${k.id === acik ? " secili" : ""}" data-kanal="${k.id}"><span class="ki">${kanalIkon(k)}</span><span class="esnek tek">${esc(k.ad)}</span>${k.tur === "ses" && k.ses.length ? `<span class="soluk kucuk">${k.ses.length}</span>` : ""}${b ? `<b class="sayiRozet">${rozetSayi(b)}</b>` : ""}${yk ? `<button class="kMenu" data-kmenu="${k.id}" aria-label="Kanal ayarları">⋯</button>` : ""}</div>
      ${k.tur === "ses" ? k.ses.map(p => `<div class="sesKisi" data-profil="${esc(p.ad)}">${avatar(p.avatar)}<span class="esnek tek">${esc(p.ad)}</span>${p.ekran ? '<span class="canli">CANLI</span>' : ""}${p.kamera ? "📷" : ""}${p.sagir ? '<span class="sesI">' + IK_SAGIR + "</span>" : p.sessiz ? '<span class="sesI">' + IK_SESSIZ + "</span>" : ""}</div>`).join("") : ""}`;
  };
  const tur = t => s.kanallar.filter(k => k.tur === t).map(satir).join("");
  return `<div class="sBas" style="background:radial-gradient(120% 120% at 0% 0%,${esc(s.renk)}40,transparent 70%),var(--yuzey)">
      <span class="sIkon" style="background:${esc(s.renk)}40">${esc(s.ikon)}</span>
      <div class="esnek" data-smenu style="cursor:pointer;min-width:0"><div class="tek" style="font-size:18px;font-weight:700;letter-spacing:-.3px">${esc(s.ad)}</div>
        <div class="soluk kucuk tek">${s.uye_sayisi} üye${s.ana ? " · Discord'a bağlı" : ""}${s.bildirim === "hic" ? " · 🔕" : ""}</div></div>
      <button class="sBtn" id="sDavet" aria-label="Davet et" title="Davet et">${IK_DAVET}</button><button class="sBtn" id="sMenu" aria-label="Sunucu menüsü" title="Sunucu menüsü">${IK_DAHA}</button>
    </div>
    <div class="kBaslik">Metin kanalları${yk ? '<button data-yeni="metin" aria-label="Metin kanalı ekle">+</button>' : ""}</div>${tur("metin")}
    <div class="kBaslik">Ses kanalları${yk ? '<button data-yeni="ses" aria-label="Ses kanalı ekle">+</button>' : ""}</div>${tur("ses")}
    <p class="soluk kucuk" style="margin:18px 8px">Sesli kanala dokun: sesli sohbet, kamera ve ekran paylaşımı.</p>
    ${benSeritHtml()}`;
}

function benSeritHtml() {
  const v = benimVarlik();
  return `<div class="benSerit" id="benSerit" role="button" tabindex="0" aria-label="Durumunu değiştir">${avatarN(ben?.avatar, v, 34)}<div class="esnek"><div class="kalin tek" style="font-size:14px">${esc(ben?.ad || "")}</div><div class="soluk kucuk tek">${esc(ben?.durum || varlikAdi(v))}</div></div><span class="soluk" aria-hidden="true">⌄</span></div>`;
}

function kanalListeTik(ev) {
  const s = seciliSunucu(); if (!s) return;
  const t = ev.target;
  if (t.closest("#sDavet")) return davetPaylas(s);
  if (t.closest("#sMenu") || t.closest("[data-smenu]")) return sunucuMenu(s);
  if (t.closest("#benSerit")) return varlikMenu();
  const km = t.closest("[data-kmenu]");
  if (km) { ev.stopPropagation(); const k = s.kanallar.find(x => x.id === +km.dataset.kmenu); return k && kanalMenu(s, k); }
  const yeni = t.closest("[data-yeni]");
  if (yeni) return kanalEkleMenu(s, yeni.dataset.yeni);
  const pr = t.closest("[data-profil]");
  if (pr) return kisiKarti(s.id, pr.dataset.profil);
  const kn = t.closest("[data-kanal]");
  const k = kn && s.kanallar.find(x => x.id === +kn.dataset.kanal);
  if (!k) return;
  if (k.tur === "ses") return sesKatil(k);
  if ($("#cordAna")) { cord.kanalSecim[s.id] = k.id; depo.koy("cord_kanal", JSON.stringify(cord.kanalSecim)); sunucuPanel(); }
  else ustAc({tur: "kanal", kid: k.id, ad: k.ad, sunucu: s.ad, sid: s.id, global: k.global});
}

// okundu bilgisi yerelde değişince rozetleri tazele
function cordTazele() {
  sosyal.bahsetme = toplamBahsetme();
  const s = seciliSunucu();
  if (sekme === "sohbet" && sohbetSekme === "sunucu" && s && $("#cordDuzen")) {
    $("#ray").innerHTML = rayHtml(); $("#kanalListe").innerHTML = kanalListeHtml(s, !!$("#cordAna"));
  }
}

// ---------------------------------------------------------------- alttan açılan panel
// basılı tutarak açılan menüde, parmak kalkarken gelen tıklama yok sayılır
let dokunKilit = 0;
addEventListener("contextmenu", e => { if (Date.now() < dokunKilit + 800) e.preventDefault(); });
function altPanel(html, bagla, odak = true) {
  $("#altP")?.remove();
  const d = document.createElement("div");
  d.id = "altP";
  d.innerHTML = `<div class="altPerde"></div><div class="altKutu" role="dialog" aria-modal="true"><div class="altTutamac"></div>${html}</div>`;
  d.addEventListener("click", e => { if (Date.now() < dokunKilit) { e.stopPropagation(); e.preventDefault(); } }, true);
  document.body.appendChild(d);
  let kapandi = false;
  const kapat = () => {
    if (kapandi) return; kapandi = true;
    d.classList.add("kapan"); setTimeout(() => d.remove(), 200);
    removeEventListener("keydown", tus);
    d.dispatchEvent(new Event("kapandi"));
  };
  const tus = e => { if (e.key === "Escape") { e.stopPropagation(); kapat(); } };
  addEventListener("keydown", tus);
  d.querySelector(".altPerde").onclick = kapat;
  bagla?.(d, kapat);
  if (odak && ince()) setTimeout(() => d.querySelector("input:not([type=checkbox])")?.focus(), 250);
  return kapat;
}
const secenek = (id, e, a, renk = "") => `<button class="oge dokun altSec" id="${id}" style="${renk ? `color:${renk}` : ""}"><span style="font-size:20px;width:26px;text-align:center">${e}</span><span class="kalin">${a}</span></button>`;
function kisaBildir(m) {
  const t = document.createElement("div");
  t.className = "toast"; t.style.borderColor = "var(--cizgi)"; t.textContent = m;
  document.body.appendChild(t); setTimeout(() => t.remove(), 2600);
}
async function islemYap(f, kapat, hataEl) {
  try { const r = await f(); kapat?.(); return r; }
  catch (e) { if (hataEl) { hataEl.textContent = "⚠️ " + e.message; hataEl.hidden = false; } else kisaBildir("⚠️ " + e.message); }
}
function sunucuGuncelle(yeni) {
  const i = cord.liste.findIndex(x => x.id === yeni.id);
  if (i >= 0) cord.liste[i] = yeni; else cord.liste.push(yeni);
  cord.imza = "";
  aktifKanal?.baslik?.();
  if (sekme === "sohbet" && sohbetSekme === "sunucu" && $("#cordDuzen")) sunucuPanel(); else ciz();
}
const sunucudanCikti = id => { cord.liste = cord.liste.filter(x => x.id !== id); cord.imza = ""; if (aktifKanal && aktifKanal.el !== $("#ust")) kanalKapat(); ciz(); };

// ---------------------------------------------------------------- sunucu: kur, katıl, davet, menü
function sunucuEkleMenu() {
  let ikonSec = IKONLAR[0];
  altPanel(`<h2 style="margin-top:4px">Sunucu kur</h2>
    <div class="ikonSec">${IKONLAR.map((e, i) => `<button data-ik="${e}" class="${i ? "" : "secili"}">${e}</button>`).join("")}</div>
    <form id="fKur" style="display:flex;gap:8px;margin-top:10px"><input class="giris" id="kAd" maxlength="40" placeholder="Sunucu adı" autocomplete="off"><button class="dugme" style="width:auto;padding:0 18px">Kur</button></form>
    <h2>Davetle katıl</h2>
    <form id="fKatil" style="display:flex;gap:8px"><input class="giris" id="kDavet" maxlength="120" placeholder="Davet kodu ya da bağlantısı" autocomplete="off" autocapitalize="off"><button class="dugme ikincil" style="width:auto;padding:0 18px">Katıl</button></form>
    <div class="hata" id="kHata" hidden></div>`, (d, kapat) => {
    d.querySelector(".ikonSec").onclick = e => { const b = e.target.closest("[data-ik]"); if (!b) return; ikonSec = b.dataset.ik; d.querySelectorAll("[data-ik]").forEach(x => x.classList.toggle("secili", x === b)); };
    $("#fKur").onsubmit = async e => {
      e.preventDefault();
      const s = await islemYap(() => api("/api/sunucular", {ad: $("#kAd").value.trim(), ikon: ikonSec}), kapat, $("#kHata"));
      if (s) { sohbetSekme = "sunucu"; cord.seciliId = s.id; depo.koy("cord_secili", s.id); sunucuGuncelle(s); kisaBildir(`🎉 ${s.ad} kuruldu. Arkadaşlarını davet et!`); }
    };
    $("#fKatil").onsubmit = async e => {
      e.preventDefault();
      const s = await islemYap(() => api("/api/sunucular/katil", {davet: $("#kDavet").value.trim()}), kapat, $("#kHata"));
      if (s) { sohbetSekme = "sunucu"; cord.seciliId = s.id; depo.koy("cord_secili", s.id); sunucuGuncelle(s); }
    };
  });
}

const davetLinki = s => `${location.origin}/davet/${s.davet}`;
function davetPaylas(s) {
  altPanel(`<h2 style="margin-top:4px">${esc(s.ikon)} ${esc(s.ad)} sunucusuna davet et</h2>
    <p class="soluk kucuk" style="margin:0 4px 10px">Bu bağlantıyı alan herkes sunucuya katılabilir.</p>
    <div class="satir"><input class="giris" readonly value="${esc(davetLinki(s))}" id="dLink"><button class="dugme" style="width:auto;padding:0 18px" id="dKop">Kopyala</button></div>
    <p class="soluk kucuk" style="margin:10px 4px">Davet kodu: <b style="color:var(--yazi);letter-spacing:1px">${esc(s.davet)}</b></p>
    ${navigator.share ? '<button class="dugme ikincil" id="dPay">Paylaş…</button>' : ""}`, () => {
    $("#dKop").onclick = async () => {
      try { await navigator.clipboard.writeText(davetLinki(s)); } catch { $("#dLink").select(); document.execCommand("copy"); }
      $("#dKop").textContent = "Kopyalandı ✓";
    };
    $("#dLink").onfocus = e => e.target.select();
    if (navigator.share) $("#dPay").onclick = () => navigator.share({title: "DedokCord", text: `${s.ad} sunucuma gel!`, url: davetLinki(s)}).catch(() => {});
  }, false);
}

function sunucuMenu(s) {
  const y = b => yetkiVar(s, b);
  altPanel(`<div class="satir" style="margin:2px 4px 12px"><span class="sIkon" style="background:${esc(s.renk)}40">${esc(s.ikon)}</span><div class="esnek"><div class="kalin tek">${esc(s.ad)}</div><div class="soluk kucuk">${s.uye_sayisi} üye</div></div></div>
    <div class="liste">${secenek("mDavet", "🔗", "Davet et")}${secenek("mOkundu", "✅", "Okundu olarak işaretle")}${secenek("mBildirim", "🔔", "Bildirim ayarları")}${secenek("mUye", "👥", "Üyeler")}
    ${!s.ana && y(Y.ROL) ? secenek("mRol", "🛡️", "Roller") : ""}${y(Y.KANAL) ? secenek("mKanal", "➕", "Kanal oluştur") : ""}
    ${!s.ana && y(Y.SUNUCU) ? secenek("mDuz", "✏️", "Sunucuyu düzenle") + secenek("mYenile", "🔄", "Davet bağlantısını yenile") : ""}
    ${s.ana ? "" : s.sahip ? secenek("mSil", "🗑️", "Sunucuyu sil", "var(--kirmizi)") : secenek("mAyril", "🚪", "Sunucudan ayrıl", "var(--kirmizi)")}</div>`, (d, kapat) => {
    const b = (id, f) => { const el = d.querySelector("#" + id); if (el) el.onclick = f; };
    b("mDavet", () => { kapat(); davetPaylas(s); });
    b("mUye", () => { kapat(); uyelerMenu(s); });
    b("mRol", () => { kapat(); rollerMenu(s.id); });
    b("mKanal", () => { kapat(); kanalEkleMenu(s, "metin"); });
    b("mDuz", () => { kapat(); sunucuDuzenle(s); });
    b("mBildirim", () => { kapat(); bildirimMenu(s); });
    b("mOkundu", async () => {
      const y2 = await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "okundu"}), kapat);
      if (y2) { sunucuGuncelle(y2); kisaBildir("✅ Hepsi okundu"); }
    });
    b("mYenile", async () => { const y2 = await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "davet_yenile"}), kapat); if (y2) { sunucuGuncelle(y2); kisaBildir("Eski bağlantı artık çalışmaz."); } });
    b("mSil", async () => {
      if (!confirm(`${s.ad} ve tüm mesajları kalıcı olarak silinsin mi?`)) return;
      if (await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "sil"}), kapat)) sunucudanCikti(s.id);
    });
    b("mAyril", async () => {
      if (!confirm(`${s.ad} sunucusundan ayrılınsın mı?`)) return;
      if (await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "ayril"}), kapat)) sunucudanCikti(s.id);
    });
  }, false);
}

function bildirimMenu(s) {
  const secim = [["tum", "Tüm mesajlar", "Her yeni mesajda bildirim"], ["bahsetme", "Yalnızca @bahsetmeler", "Sana yazılınca ya da yanıt verilince"], ["hic", "Hiçbiri", "Bu sunucudan bildirim gelmez"]];
  altPanel(`<h2 style="margin-top:4px">🔔 Bildirim ayarları</h2><p class="soluk kucuk" style="margin:0 4px 12px">${esc(s.ad)} için telefonda ve bilgisayarda ne zaman bildirim gelsin?</p>
    <div class="liste">${secim.map(([v, a, x]) => `<button class="oge dokun altSec" data-bl="${v}"><div class="esnek"><div class="kalin">${a}</div><div class="soluk kucuk">${x}</div></div>${s.bildirim === v ? '<span style="color:var(--pembe);font-size:20px">✓</span>' : ""}</button>`).join("")}</div>`, (d, kapat) => {
    d.querySelectorAll("[data-bl]").forEach(b => b.onclick = async () => {
      const y = await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "bildirim", seviye: b.dataset.bl}), kapat);
      if (y) sunucuGuncelle(y);
    });
  }, false);
}

function sunucuDuzenle(s) {
  let ikonSec = s.ikon;
  altPanel(`<h2 style="margin-top:4px">Sunucuyu düzenle</h2>
    <div class="ikonSec">${[...new Set([s.ikon, ...IKONLAR])].map(e => `<button data-ik="${esc(e)}" class="${e === s.ikon ? "secili" : ""}">${esc(e)}</button>`).join("")}</div>
    <form id="fDuz" style="display:flex;gap:8px;margin-top:10px"><input class="giris" id="dAd" maxlength="40" value="${esc(s.ad)}"><button class="dugme" style="width:auto;padding:0 18px">Kaydet</button></form><div class="hata" id="dHata" hidden></div>`, (d, kapat) => {
    d.querySelector(".ikonSec").onclick = e => { const b = e.target.closest("[data-ik]"); if (!b) return; ikonSec = b.dataset.ik; d.querySelectorAll("[data-ik]").forEach(x => x.classList.toggle("secili", x === b)); };
    $("#fDuz").onsubmit = async e => { e.preventDefault(); const y = await islemYap(() => api(`/api/sunucu/${s.id}`, {islem: "duzenle", ad: $("#dAd").value.trim(), ikon: ikonSec}), kapat, $("#dHata")); if (y) sunucuGuncelle(y); };
  });
}

function kanalEkleMenu(s, tur) {
  altPanel(`<h2 style="margin-top:4px">Kanal oluştur</h2>
    <div class="sekmeler"><button class="cip" data-tur="metin"># Metin</button><button class="cip" data-tur="ses">🔊 Ses</button></div>
    <form id="fKanal" style="display:flex;flex-direction:column;gap:8px"><input class="giris" id="kaAd" maxlength="30" placeholder="kanal-adi" autocomplete="off" autocapitalize="off">
      <input class="giris" id="kaKonu" maxlength="120" placeholder="Konu (isteğe bağlı)" autocomplete="off"><button class="dugme">Oluştur</button></form><div class="hata" id="kaHata" hidden></div>`, (d, kapat) => {
    const sec = t => { tur = t; d.querySelectorAll("[data-tur]").forEach(b => b.classList.toggle("secili", b.dataset.tur === t)); $("#kaAd").placeholder = t === "ses" ? "Oyun Odası" : "kanal-adi"; $("#kaKonu").hidden = t === "ses"; };
    d.querySelectorAll("[data-tur]").forEach(b => b.onclick = () => sec(b.dataset.tur)); sec(tur);
    $("#fKanal").onsubmit = async e => {
      e.preventDefault();
      const y = await islemYap(() => api(`/api/sunucu/${s.id}/kanallar`, {ad: $("#kaAd").value.trim(), tur, konu: tur === "metin" ? $("#kaKonu").value.trim() : ""}), kapat, $("#kaHata"));
      if (y) sunucuGuncelle(y);
    };
  });
}

function kanalMenu(s, k) {
  altPanel(`<h2 style="margin-top:4px">${k.tur === "ses" ? "🔊" : "#"} ${esc(k.ad)}</h2>
    <form id="fAd" style="display:flex;gap:8px"><input class="giris" id="yAd" maxlength="30" value="${esc(k.ad)}" aria-label="Kanal adı"><button class="dugme" style="width:auto;padding:0 18px">Kaydet</button></form>
    ${k.tur === "metin" ? `<form id="fKonu" style="display:flex;gap:8px;margin-top:8px"><input class="giris" id="yKonu" maxlength="120" value="${esc(k.konu || "")}" placeholder="Kanal konusu" aria-label="Kanal konusu"><button class="dugme ikincil" style="width:auto;padding:0 18px">Kaydet</button></form>` : ""}
    <div class="hata" id="yHata" hidden></div>
    <div class="satir" style="gap:8px;margin-top:12px"><button class="dugme ikincil" id="kYuk">⬆ Yukarı taşı</button><button class="dugme ikincil" id="kAsa">⬇ Aşağı taşı</button></div>
    ${k.global ? "" : `<div class="liste" style="margin-top:12px">${secenek("kSil", "🗑️", "Kanalı sil", "var(--kirmizi)")}</div>`}`, (d, kapat) => {
    const yap = (govde, kpt = kapat) => islemYap(() => api(`/api/kanal/${k.id}`, govde), kpt, $("#yHata")).then(y => { if (y) sunucuGuncelle(y); return y; });
    $("#fAd").onsubmit = e => { e.preventDefault(); yap({islem: "adlandir", ad: $("#yAd").value.trim()}); };
    d.querySelector("#fKonu")?.addEventListener("submit", e => { e.preventDefault(); yap({islem: "konu", konu: $("#yKonu").value.trim()}); });
    $("#kYuk").onclick = () => yap({islem: "tasi", yon: -1}, null);
    $("#kAsa").onclick = () => yap({islem: "tasi", yon: 1}, null);
    const sil = d.querySelector("#kSil");
    if (sil) sil.onclick = async () => { if (!confirm(`${k.ad} kanalı ve mesajları silinsin mi?`)) return; yap({islem: "sil"}); };
  }, false);
}

function kanalBilgi(s, k) {
  altPanel(`<div class="satir" style="gap:10px;margin:4px 4px 6px"><span class="ki" style="width:26px;color:var(--soluk)">${kanalIkon(k)}</span><div class="kalin" style="font-size:20px">${esc(k.ad)}</div></div>
    <div class="soluk kucuk" style="margin:0 4px 10px">${esc(s.ad)}${k.global ? " · Discord'daki #uygulama-sohbet ile aynı oda" : ""}</div>
    ${k.konu ? `<div class="kart mMetin" style="font-size:15px">${md(k.konu)}</div>` : '<p class="soluk" style="margin:0 4px">Bu kanalın konusu yok.</p>'}
    ${yetkiVar(s, Y.KANAL) ? `<div class="liste" style="margin-top:12px">${secenek("kbDuz", "✏️", "Kanalı düzenle")}</div>` : ""}`, (d, kapat) => {
    d.querySelector("#kbDuz")?.addEventListener("click", () => { kapat(); kanalMenu(s, k); });
  }, false);
}

async function davetGoster(kod) {
  let s;
  try { s = await api("/api/davet/" + encodeURIComponent(kod)); } catch (e) { kisaBildir("⚠️ " + e.message); return; }
  altPanel(`<div style="text-align:center;padding:6px 0 4px"><div class="sIkon" style="margin:0 auto;width:72px;height:72px;font-size:38px;border-radius:24px;background:${esc(s.renk)}40">${esc(s.ikon)}</div>
    <div class="soluk kucuk" style="margin-top:12px">Bir sunucuya davet edildin</div><div style="font-size:22px;font-weight:700;margin:2px 0 4px">${esc(s.ad)}</div><div class="soluk kucuk">${s.uye_sayisi} üye</div></div>
    <button class="dugme" id="dvKatil" style="margin-top:16px">Sunucuya katıl</button><div class="hata" id="dvHata" hidden></div>`, (d, kapat) => {
    $("#dvKatil").onclick = async () => {
      const y = await islemYap(() => api("/api/sunucular/katil", {davet: kod}), kapat, $("#dvHata"));
      if (y) { cord.liste ||= []; sekme = "sohbet"; sohbetSekme = "sunucu"; cord.seciliId = y.id; depo.koy("cord_secili", y.id); sunucuGuncelle(y); }
    };
  }, false);
}

// ---------------------------------------------------------------- üyeler, kişi kartı, roller
async function uyeleriAl(s, zorla) {
  if (!s) return [];
  const c = cord.uyeler[s.id];
  if (c && !zorla && Date.now() - c.zaman < 60000) return c.liste;
  const d = await api(`/api/sunucu/${s.id}/uyeler`, null, true);
  cord.uyeler[s.id] = {zaman: Date.now(), liste: d.uyeler};
  return d.uyeler;
}
const uyeSatir = u => `<div class="uye${u.online ? "" : " off"}" data-kisi="${esc(u.ad)}">${avatarN(u.avatar, u.varlik, 34)}<div class="esnek"><div class="tek kalin" style="font-size:14px;${u.renk ? `color:${esc(u.renk)}` : ""}">${esc(u.ad)}${u.sahip ? ' <span title="Sunucu sahibi">👑</span>' : ""}</div>${u.durum ? `<div class="soluk kucuk tek">${esc(u.durum)}</div>` : ""}</div></div>`;
function uyeGrupHtml(s, uyeler) {
  const ayri = (s.roller || []).filter(r => r.ayri), cevrim = uyeler.filter(u => u.online), off = uyeler.filter(u => !u.online);
  const gruplar = [];
  for (const r of ayri) { const l = cevrim.filter(u => u.ayri_rol === r.id); if (l.length) gruplar.push([r.ad, l]); }
  const kalan = cevrim.filter(u => !ayri.some(r => r.id === u.ayri_rol));
  if (kalan.length) gruplar.push(["Çevrimiçi", kalan]);
  if (off.length) gruplar.push(["Çevrimdışı", off]);
  return gruplar.map(([a, l]) => `<div class="uBaslik">${esc(a)} — ${l.length}</div>${l.map(uyeSatir).join("")}`).join("") || '<p class="soluk" style="margin:16px">Kimse yok.</p>';
}
async function uyelerMenu(s) {
  const kapat = altPanel(`<h2 style="margin-top:4px">Üyeler · ${s.uye_sayisi}</h2><div id="uL">${iskelet(3)}</div>`, null, false);
  let l;
  try { l = await uyeleriAl(s, true); } catch (e) { const x = $("#uL"); if (x) x.innerHTML = hataKutusu(e.message); return; }
  const el = $("#uL"); if (!el) return;
  el.innerHTML = uyeGrupHtml(s, l);
  el.onclick = e => { const u = e.target.closest("[data-kisi]"); if (u) { kapat(); kisiKarti(s.id, u.dataset.kisi, aktifKanal?.bahset); } };
}
async function uyeSutunu(s) {
  const el = $("#cordUye");
  if (!el || getComputedStyle(el).display === "none") return;
  if (+el.dataset.sid !== s.id) { el.dataset.sid = s.id; el.innerHTML = `<div style="padding:12px">${iskelet(4)}</div>`; el._html = ""; }
  el.onclick = e => { const u = e.target.closest("[data-kisi]"); if (u) kisiKarti(s.id, u.dataset.kisi, aktifKanal?.bahset); };
  try {
    const l = await uyeleriAl(s);
    const h = uyeGrupHtml(seciliSunucu() || s, l);
    if (+el.dataset.sid === s.id && el._html !== h) { el.innerHTML = h; el._html = h; }
  } catch {}
}

async function kisiKarti(sid, ad, bahset) {
  const kapat = altPanel(`<div id="kk">${iskelet(2)}</div>`, null, false);
  const s0 = cord.liste?.find(x => x.id === sid);
  let p, uyeler;
  try { [p, uyeler] = await Promise.all([api("/api/kullanici/" + encodeURIComponent(ad)), uyeleriAl(s0).catch(() => [])]); }
  catch (e) { const x = $("#kk"); if (x) x.innerHTML = hataKutusu(e.message); return; }
  const kutu = $("#kk"); if (!kutu) return;
  let rolSecimi = false;
  const cizK = () => {
    const s = cord.liste?.find(x => x.id === sid), u = uyeler.find(x => x.ad === p.ad);
    const benSira = s?.ust_sira || 0, roluVar = s && !s.ana;
    const rolYonet = roluVar && u && yetkiVar(s, Y.ROL) && (p.ben || u.ust_sira < benSira);
    const atar = roluVar && u && !p.ben && yetkiVar(s, Y.AT) && u.ust_sira < benSira;
    const roller = (u?.roller || []).map(id => s.roller.find(r => r.id === id)).filter(Boolean);
    const verilebilir = rolYonet ? s.roller.filter(r => r.sira < benSira && !u.roller.includes(r.id)) : [];
    const v = p.ben ? benimVarlik() : p.varlik;
    kutu.innerHTML = `<div class="kkKapak">${kapakSvg(p.kapak)}</div>
      <div class="kkAv">${avatarN(p.avatar, v, 80)}</div>
      <div style="font-size:21px;font-weight:700;margin-top:8px;${u?.renk ? `color:${esc(u.renk)}` : ""}">${esc(p.ad)}${u?.sahip ? ' <span title="Sunucu sahibi">👑</span>' : ""}</div>
      <div class="kucuk" style="color:${varlikRenk(v)};margin-top:2px">${p.online || p.ben ? varlikAdi(v) : "Son görülme: " + once(p.son_gorulme)}</div>
      ${p.durum ? `<div class="cip" style="margin-top:8px;cursor:default;color:var(--yazi)">${esc(p.durum)}</div>` : ""}
      ${p.bio ? `<p style="margin:10px 0 0;white-space:pre-wrap;font-size:14px">${esc(p.bio)}</p>` : ""}
      ${roluVar && u ? `<div class="kBaslik" style="margin:16px 2px 8px">Roller</div><div class="rolListe">${roller.map(r => `<span class="rolCip" style="--r:${esc(r.renk || "#8C8C96")}"><i></i>${esc(r.ad)}${rolYonet && r.sira < benSira ? `<button data-rolal="${r.id}" aria-label="${esc(r.ad)} rolünü al">✕</button>` : ""}</span>`).join("")}${verilebilir.length ? `<button class="rolCip ekle" data-rolver>${rolSecimi ? "Kapat" : "+ Rol ver"}</button>` : ""}${!roller.length && !verilebilir.length ? '<span class="soluk kucuk">Rolü yok</span>' : ""}</div>
        ${rolSecimi ? `<div class="rolListe" style="margin-top:8px">${verilebilir.map(r => `<button class="rolCip secim" data-rolekle="${r.id}" style="--r:${esc(r.renk || "#8C8C96")}"><i></i>${esc(r.ad)}</button>`).join("")}</div>` : ""}` : ""}
      <div class="satir" style="gap:8px;margin-top:16px">${p.ben ? '<button class="dugme ikincil" id="kkDuz">✎ Profili düzenle</button>' : '<button class="dugme" id="kkDm">💬 Mesaj</button>'}<button class="dugme ikincil" id="kkProfil">Profil</button></div>
      ${bahset && !p.ben ? '<button class="dugme ikincil" id="kkBahset" style="margin-top:8px">@ Bahset</button>' : ""}
      ${atar ? '<button class="dugme ikincil" id="kkAt" style="margin-top:8px;color:var(--kirmizi)">Sunucudan çıkar</button>' : ""}`;
  };
  const rolDegis = async (rid, ver) => {
    const r = await islemYap(() => api(`/api/sunucu/${sid}/uye`, {kullanici: p.ad, rol: rid, ver}));
    if (!r?.uye) return;
    const i = uyeler.findIndex(x => x.ad === p.ad);
    if (i >= 0) uyeler[i] = r.uye; else uyeler.push(r.uye);
    delete cord.uyeler[sid];
    rolSecimi = false; cizK();
    const s = seciliSunucu(); if (s && s.id === sid) uyeSutunu(s);
  };
  cizK();
  kutu.onclick = async e => {
    const t = e.target;
    if (t.closest("#kkDm")) { kapat(); dmAc(p.ad); }
    else if (t.closest("#kkProfil")) { kapat(); profilAc(p.ad); }
    else if (t.closest("#kkDuz")) { kapat(); ustAc({tur: "duzenle"}); }
    else if (t.closest("#kkBahset")) { kapat(); bahset(p.ad); }
    else if (t.closest("[data-rolver]")) { rolSecimi = !rolSecimi; cizK(); }
    else if (t.closest("[data-rolekle]")) rolDegis(+t.closest("[data-rolekle]").dataset.rolekle, true);
    else if (t.closest("[data-rolal]")) rolDegis(+t.closest("[data-rolal]").dataset.rolal, false);
    else if (t.closest("#kkAt")) {
      if (!confirm(`${p.ad} sunucudan çıkarılsın mı?`)) return;
      const y = await islemYap(() => api(`/api/sunucu/${sid}`, {islem: "at", kullanici: p.ad}), kapat);
      if (y) { delete cord.uyeler[sid]; sunucuGuncelle(y); kisaBildir(`${p.ad} sunucudan çıkarıldı.`); }
    }
  };
}

function rollerMenu(sid) {
  const s = cord.liste?.find(x => x.id === sid); if (!s) return;
  altPanel(`<h2 style="margin-top:4px">🛡️ Roller</h2>
    <p class="soluk kucuk" style="margin:0 4px 12px">Üstteki rol alttakilerden güçlüdür. Kendi en yüksek rolünün altındakileri düzenleyebilirsin. Rolün rengi üyenin adına verilir.</p>
    <div class="liste">${s.roller.map(r => `<button class="oge dokun altSec" data-rol="${r.id}"><i class="rolNokta" style="background:${esc(r.renk || "var(--soluk2)")}"></i><span class="esnek kalin tek" style="${r.renk ? `color:${esc(r.renk)}` : ""}">${esc(r.ad)}</span><span class="soluk">${r.sira >= s.ust_sira ? "🔒" : "›"}</span></button>`).join("") || '<p class="soluk" style="margin:4px">Henüz rol yok.</p>'}</div>
    <button class="dugme" id="rYeni" style="margin-top:12px">➕ Rol oluştur</button>`, (d, kapat) => {
    d.querySelectorAll("[data-rol]").forEach(b => b.onclick = () => {
      const r = s.roller.find(x => x.id === +b.dataset.rol);
      if (r.sira >= s.ust_sira) return kisaBildir("🔒 Bu rol senin en yüksek rolünden yüksek ya da aynı.");
      kapat(); rolDuzenle(sid, r.id);
    });
    $("#rYeni").onclick = async () => {
      const y = await islemYap(() => api(`/api/sunucu/${sid}/roller`, {islem: "ekle", ad: "yeni rol", ayri: true}), kapat);
      if (!y) return;
      sunucuGuncelle(y);
      const yeni = y.roller.reduce((a, r) => !a || r.id > a.id ? r : a, null);
      if (yeni) rolDuzenle(sid, yeni.id);
    };
  }, false);
}

function rolDuzenle(sid, rid) {
  const s = cord.liste?.find(x => x.id === sid), r = s?.roller.find(x => x.id === rid);
  if (!r) return;
  const st = {ad: r.ad, renk: r.renk || "", yetki: r.yetki, ayri: r.ayri};
  altPanel(`<h2 style="margin-top:4px">Rolü düzenle</h2>
    <input class="giris" id="rAd" maxlength="24" value="${esc(st.ad)}" aria-label="Rol adı">
    <div class="kBaslik" style="margin:16px 4px 8px">Renk</div>
    <div class="renkSec">${["", ...ROL_RENKLERI].map(c => `<button data-renk="${c}" aria-label="${c || "Renksiz"}" style="background:${c || "var(--yuzey3)"}" class="${c === st.renk ? "secili" : ""}">${c ? "" : "∅"}</button>`).join("")}</div>
    <label class="anahtar" style="margin-top:12px"><span><b>Üyeleri ayrı göster</b><br><span class="soluk kucuk">Üye listesinde bu rol için ayrı başlık açılır.</span></span><input type="checkbox" id="rAyri"${st.ayri ? " checked" : ""}></label>
    <div class="kBaslik" style="margin:18px 4px 4px">Yetkiler</div>
    ${YETKILER.map(([b, a, x]) => `<label class="anahtar${yetkiVar(s, b) ? "" : " kilitli"}"><span><b>${a}</b><br><span class="soluk kucuk">${x}</span></span><input type="checkbox" data-yetki="${b}"${st.yetki & b ? " checked" : ""}${yetkiVar(s, b) ? "" : " disabled"}></label>`).join("")}
    <div class="satir" style="gap:8px;margin-top:14px"><button class="dugme ikincil" id="rYukari">⬆ Yukarı</button><button class="dugme ikincil" id="rAsagi">⬇ Aşağı</button></div>
    <button class="dugme" id="rKaydet" style="margin-top:10px">Kaydet</button>
    <button class="dugme ikincil" id="rSil" style="margin-top:8px;color:var(--kirmizi)">Rolü sil</button>
    <div class="hata" id="rHata" hidden></div>`, (d, kapat) => {
    d.querySelector(".renkSec").onclick = e => { const b = e.target.closest("[data-renk]"); if (!b) return; st.renk = b.dataset.renk; d.querySelectorAll("[data-renk]").forEach(x => x.classList.toggle("secili", x === b)); };
    const govde = () => {
      let yetki = 0;
      d.querySelectorAll("[data-yetki]").forEach(c => { if (c.checked) yetki |= +c.dataset.yetki; });
      return {rol: rid, ad: $("#rAd").value.trim(), renk: st.renk, ayri: $("#rAyri").checked, yetki};
    };
    const yap = async (g, kapansin) => {
      const y = await islemYap(() => api(`/api/sunucu/${sid}/roller`, g), kapansin ? kapat : null, $("#rHata"));
      if (y) { sunucuGuncelle(y); delete cord.uyeler[sid]; }
      return y;
    };
    $("#rKaydet").onclick = async () => { if (await yap({islem: "duzenle", ...govde()}, true)) kisaBildir("✅ Rol kaydedildi"); };
    const tasi = async yon => { const y = await yap({islem: "tasi", rol: rid, yon}); if (y) { const r2 = y.roller.find(x => x.id === rid); kisaBildir(`Sıra: ${y.roller.length - y.roller.indexOf(r2)}. sıradan ${y.roller.indexOf(r2) + 1}.`); } };
    $("#rYukari").onclick = () => tasi(1);
    $("#rAsagi").onclick = () => tasi(-1);
    $("#rSil").onclick = async () => { if (confirm(`${r.ad} rolü silinsin mi? Üyelerden de alınır.`)) await yap({islem: "sil", rol: rid}, true); };
  }, false);
}

// ---------------------------------------------------------------- varlık (çevrimiçi / boşta / rahatsız etmeyin / görünmez)
function varlikMenu() {
  const su = benimVarlik();
  altPanel(`<h2 style="margin-top:4px">Durumun</h2><div class="liste">
    ${["cevrimici", "bosta", "rahatsiz", "gorunmez"].map(v => `<button class="oge dokun altSec" data-v="${v}"><i class="vNokta v-${v} tek" style="--d:16px"></i><div class="esnek"><div class="kalin">${VARLIK[v][0]}</div><div class="soluk kucuk">${VARLIK[v][1]}</div></div>${v === su ? '<span style="color:var(--pembe);font-size:20px">✓</span>' : ""}</button>`).join("")}
    </div>
    <div class="kBaslik" style="margin:18px 4px 8px">Özel durum</div>
    <form id="vDur" style="display:flex;gap:8px"><input class="giris" id="vDurG" maxlength="40" value="${esc(ben?.durum || "")}" placeholder="Ne yapıyorsun?"><button class="dugme" style="width:auto;padding:0 18px">Kaydet</button></form>
    <div style="display:flex;gap:6px;overflow-x:auto;margin-top:8px;scrollbar-width:none">${HAZIR_DURUM.map(h => `<button class="cip" data-hd="${esc(h)}">${esc(h)}</button>`).join("")}${ben?.durum ? '<button class="cip" data-hd="">✕ Temizle</button>' : ""}</div>`, (d, kapat) => {
    const kaydet = async g => { const r = await islemYap(() => api("/api/ben", g), kapat); if (r) { ben = r; benGuncellendi(); } };
    d.querySelectorAll("[data-v]").forEach(b => b.onclick = () => kaydet({varlik: b.dataset.v}));
    d.querySelectorAll("[data-hd]").forEach(b => b.onclick = () => kaydet({durum: b.dataset.hd}));
    $("#vDur").onsubmit = e => { e.preventDefault(); kaydet({durum: $("#vDurG").value.trim()}); };
  }, false);
}
function benGuncellendi() {
  if (sekme === "sohbet" && sohbetSekme === "sunucu" && $("#cordDuzen")) { const s = seciliSunucu(); if (s) $("#kanalListe").innerHTML = kanalListeHtml(s, !!$("#cordAna")); }
  else if (sekme === "profil" && $("#ust").hidden) ciz();
  for (const id in cord.uyeler) delete cord.uyeler[id];
}

// ---------------------------------------------------------------- yazı biçimi (kod, kalın, italik, alıntı, spoiler, bağlantı, @bahsetme)
const HERKES_ADLAR = ["herkes", "everyone"];
const BAHSET_JS = /(^|[^\p{L}\p{N}_@])@([A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{2,20})/gu;
const URL_JS = /https?:\/\/[^\s<>"'`]+/g;
function mdSatir(s, adlar) {
  const yer = [];
  const tut = h => "\uE000" + (yer.push(h) - 1) + "\uE001";
  s = s.replace(URL_JS, u => {
    let son = "";
    const m = u.match(/[.,:;!?)\]]+$/);
    if (m && !(m[0].startsWith(")") && u.includes("("))) { son = m[0]; u = u.slice(0, -son.length); }
    return tut(`<a href="${esc(u)}" target="_blank" rel="noopener noreferrer">${esc(u)}</a>`) + son;
  });
  s = s.replace(BAHSET_JS, (t, on, ad) => {
    const bul = x => HERKES_ADLAR.includes(x.toLowerCase()) ? x : adlar.find(a => a.toLowerCase() === x.toLowerCase());
    let g = bul(ad), kuyruk = "";
    if (!g && ad.endsWith(".")) { const c = ad.replace(/\.+$/, ""); if (c.length >= 2) { g = bul(c); kuyruk = ad.slice(c.length); ad = c; } }
    if (!g) return t;
    const herkes = HERKES_ADLAR.includes(g.toLowerCase());
    return on + tut(`<span class="etiket"${herkes ? "" : ` data-kisi="${esc(g)}"`}>@${esc(ad)}</span>`) + kuyruk;
  });
  s = esc(s)
    .replace(/\|\|([\s\S]+?)\|\|/g, '<span class="spoiler"><span>$1</span></span>')
    .replace(/\*\*([\s\S]+?)\*\*/g, "<b>$1</b>")
    .replace(/__([\s\S]+?)__/g, "<u>$1</u>")
    .replace(/~~([\s\S]+?)~~/g, "<s>$1</s>")
    .replace(/(^|[^\p{L}\p{N}*])\*([^\s*](?:[^*\n]*[^\s*])?)\*(?!\*)/gu, "$1<i>$2</i>")
    .replace(/(^|[^\p{L}\p{N}_])_([^\s_](?:[^_\n]*[^\s_])?)_(?![\p{L}\p{N}_])/gu, "$1<i>$2</i>");
  return s.replace(/\uE000(\d+)\uE001/g, (_, i) => yer[+i]);
}
const satirIci = (s, adlar) => s.split(/(`[^`\n]+`)/).map((p, i) => i % 2 ? `<code>${esc(p.slice(1, -1))}</code>` : mdSatir(p, adlar)).join("");
function mdBlok(metin, adlar) {
  const parca = [];   // [html, blok mu]
  let alinti = [];
  const bitir = () => { if (alinti.length) { parca.push([`<span class="alinti">${alinti.join("\n")}</span>`, true]); alinti = []; } };
  for (const l of metin.split("\n")) {
    let m;
    if ((m = l.match(/^>\s(.*)$/)) || l === ">") { alinti.push(satirIci(m ? m[1] : "", adlar)); continue; }
    bitir();
    if ((m = l.match(/^(#{1,3})\s+(.+)$/))) parca.push([`<span class="bas${m[1].length}">${satirIci(m[2], adlar)}</span>`, true]);
    else if ((m = l.match(/^\s*[-*]\s+(.+)$/))) parca.push([`<span class="madde">${satirIci(m[1], adlar)}</span>`, true]);
    else parca.push([satirIci(l, adlar), false]);
  }
  bitir();
  let html = "";
  parca.forEach(([h, blok], i) => { if (i && !blok && !parca[i - 1][1]) html += "\n"; html += h; });
  return html;
}
function md(metin, adlar = []) {
  const p = String(metin || "").replace(/[\uE000\uE001]/g, "").split("```");
  const kapali = i => i % 2 === 1 && i < p.length - 1;   // kapanmış kod bloğu
  let html = "";
  for (let i = 0; i < p.length; i++) {
    if (kapali(i)) { html += `<pre><code>${esc(p[i].replace(/^[A-Za-z0-9+#-]{1,15}\n/, "").replace(/^\n+|\n+$/g, ""))}</code></pre>`; continue; }
    let t = i % 2 ? "```" + p[i] : p[i];   // kapanmamış ``` düz yazı
    if (kapali(i - 1)) t = t.replace(/^\n/, "");
    if (kapali(i + 1)) t = t.replace(/\n$/, "");
    html += mdBlok(t, adlar);
  }
  return html;
}
// önizleme için biçimsiz metin (spoiler gizli kalır)
const duzMetin = s => String(s || "").replace(/```[A-Za-z0-9+#-]*\n?/g, "").replace(/\|\|[\s\S]+?\|\|/g, "▒▒▒▒")
  .replace(/^>\s?|^#{1,3}\s+|^\s*[-*]\s+/gm, "").replace(/\*\*|__|~~|`/g, "")
  .replace(/(^|[^\p{L}\p{N}*])\*([^\s*](?:[^*\n]*[^\s*])?)\*/gu, "$1$2").replace(/\s+/g, " ").trim();
let JUMBO_RE = null, PIKTO_RE = null;
try { JUMBO_RE = /^(?:\p{Extended_Pictographic}|\p{Emoji_Modifier}|\p{Regional_Indicator}|[\u200d\ufe0f\u20e3\s#*0-9])+$/u; PIKTO_RE = /\p{Extended_Pictographic}|\p{Regional_Indicator}/u; } catch {}
function jumboMu(metin) {
  if (!JUMBO_RE || !metin || metin.length > 80 || !JUMBO_RE.test(metin) || !PIKTO_RE.test(metin)) return false;
  if (/[0-9#*]/.test(metin) && !metin.includes("\u20e3")) return false;
  return typeof Intl.Segmenter !== "function" || [...new Intl.Segmenter().segment(metin.replace(/\s/g, ""))].length <= 27;
}
// yalnızca bilinen görsel sitelerinden önizleme (rastgele sunuculara IP adresin gitmesin)
const RESIM_SITE = /^(cdn\.discordapp\.com|media\.discordapp\.net|i\.imgur\.com|media\.tenor\.com|media\d?\.giphy\.com|i\.giphy\.com|i\.redd\.it|pbs\.twimg\.com|upload\.wikimedia\.org|images\.unsplash\.com)$/;
function resimlerHtml(metin) {
  const l = [];
  for (const u of String(metin || "").match(URL_JS) || []) {
    try { const x = new URL(u.replace(/[.,:;!?)\]]+$/, "")); if (RESIM_SITE.test(x.hostname) && /\.(png|jpe?g|gif|webp)$/i.test(x.pathname) && !l.includes(x.href)) l.push(x.href); } catch {}
    if (l.length >= 4) break;
  }
  return l.length ? `<div class="mResimler">${l.map(u => `<a href="${esc(u)}" target="_blank" rel="noopener noreferrer"><img src="${esc(u)}" alt="" loading="lazy" referrerpolicy="no-referrer"></a>`).join("")}</div>` : "";
}

// ---------------------------------------------------------------- tarih
const gunAnahtari = z => { const d = new Date(z * 1000); return d.getFullYear() * 10000 + d.getMonth() * 100 + d.getDate(); };
const gunYazi = z => new Date(z * 1000).toLocaleDateString("tr-TR", {day: "numeric", month: "long", year: "numeric"});
const tamTarih = z => new Date(z * 1000).toLocaleString("tr-TR", {dateStyle: "full", timeStyle: "short"});
function zamanYazi(z) {
  const d = new Date(z * 1000), b = new Date();
  const fark = Math.round((new Date(b.getFullYear(), b.getMonth(), b.getDate()) - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 864e5);
  return fark === 0 ? `Bugün ${saat(z)}` : fark === 1 ? `Dün ${saat(z)}` : `${d.toLocaleDateString("tr-TR")} ${saat(z)}`;
}

// ---------------------------------------------------------------- emoji seçici
const EMOJI_GRUP = [
  ["😀", "Yüzler", "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 🤥 😌 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓 🧐 😕 😟 🙁 😮 😯 😲 😳 🥺 😦 😧 😨 😰 😥 😢 😭 😱 😖 😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 ☠️ 💩 🤡 👹 👺 👻 👽 👾 🤖 😺 😸 😹 😻 😼 😽 🙀 😿 😾"],
  ["👍", "İnsanlar", "👋 🤚 ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 💪 🦾 🧠 👀 👁️ 👅 👄 💅 🤳 🙋 🙆 🙅 🤷 🤦 🙇 💃 🕺 🧑‍💻 🧑‍🎓 🧑‍🍳 👮 🥷 🎅 🤶 👶 🧒 👦 👧 🧑 👨 👩 🧓 👴 👵"],
  ["❤️", "Kalpler", "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❤️‍🔥 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ 💯 💢 💥 💫 💦 💨 💬 💭 💤"],
  ["🐶", "Doğa", "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐢 🐍 🦎 🐙 🦑 🦀 🐡 🐠 🐟 🐬 🐳 🦈 🐊 🐅 🐘 🦒 🐪 🐄 🐑 🐐 🦌 🐕 🐈 🐓 🦃 🕊️ 🐇 🐿️ 🌵 🌲 🌳 🌴 🌱 🌿 🍀 🍁 🍂 🌷 🌹 🌺 🌸 🌼 🌻 🌞 🌝 🌚 🌙 ⭐ 🌟 ✨ ⚡ 🔥 🌈 ☀️ ⛅ ☁️ 🌧️ ⛈️ ❄️ ☃️ ⛄ 🌊"],
  ["🍕", "Yiyecek", "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🍆 🥑 🥦 🌽 🥕 🧄 🧅 🥔 🥐 🍞 🥖 🧀 🥚 🍳 🥞 🥓 🥩 🍗 🍖 🌭 🍔 🍟 🍕 🥪 🌮 🌯 🥙 🧆 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍚 🍙 🍘 🍥 🍢 🍡 🍧 🍨 🍦 🥧 🧁 🍰 🎂 🍮 🍭 🍬 🍫 🍿 🍩 🍪 🥜 🍯 🥛 ☕ 🍵 🧃 🥤 🧋 🍺 🍻 🥂 🍷 🧉 🧊"],
  ["⚽", "Etkinlik", "⚽ 🏀 🏈 ⚾ 🎾 🏐 🏉 🎱 🏓 🏸 🥅 🏒 🏏 ⛳ 🏹 🎣 🥊 🥋 🛹 ⛸️ 🎿 🏂 🏋️ 🤸 🚴 🏆 🥇 🥈 🥉 🏅 🎖️ 🎗️ 🎫 🎟️ 🎪 🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 ♟️ 🎯 🎳 🎮 🕹️ 🧩 🎰 🎉 🎊 🎈 🎁 🎀 🎄 🎃 🎆 🎇 🧨"],
  ["🚀", "Yerler", "🚗 🚕 🚙 🚌 🏎️ 🚓 🚑 🚒 🚚 🚜 🏍️ 🛵 🚲 🛴 🚨 🚔 ✈️ 🛫 🛬 🚀 🛸 🚁 ⛵ 🚤 🚢 ⚓ 🗺️ 🗽 🗼 🏰 🏯 🏟️ 🎡 🎢 🎠 ⛲ 🏖️ 🏝️ 🏜️ 🌋 ⛰️ 🏔️ 🏕️ 🏠 🏡 🏢 🏥 🏦 🏫 🏪 🕌 ⛪ 🕍 🌃 🌆 🌇 🌉 🌌 🇹🇷"],
  ["💡", "Nesneler", "⌚ 📱 💻 ⌨️ 🖥️ 🖱️ 💾 💿 📷 📸 📹 🎥 📺 📻 🎙️ ⏰ ⌛ ⏳ 📡 🔋 🔌 💡 🔦 🕯️ 💸 💵 💰 💳 💎 ⚖️ 🔧 🔨 🛠️ ⛏️ 🔩 ⚙️ 🧲 💣 🔪 🗡️ ⚔️ 🛡️ ⚰️ 🔮 💊 💉 🧬 🦠 🧪 🌡️ 🧹 🧻 🛁 🔑 🗝️ 🚪 🛏️ 🧸 🖼️ 🛍️ 🛒 ✉️ 📦 📝 📁 📅 📌 📍 ✂️ 🖊️ ✏️ 🔍 🔒 🔓"],
  ["✅", "Semboller", "✅ ☑️ ✔️ ❌ ❎ ➕ ➖ ➗ ✖️ ♾️ ❓ ❔ ❕ ❗ ⚠️ 🚫 ⛔ 📛 🔞 ♻️ 🔰 ⭕ 🛑 🆗 🆒 🆕 🆓 🆙 🆘 🔝 🔙 🔜 ▶️ ⏸️ ⏹️ ⏺️ ⏭️ ⏮️ 🔀 🔁 🔂 🔄 🔃 🎵 🎶 ➡️ ⬅️ ⬆️ ⬇️ ↗️ ↘️ ↙️ ↖️ 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟥 🟧 🟨 🟩 🟦 🟪 ⬛ ⬜ 🔶 🔷 🔺 🔻 💠 🔘 🏁 🚩 🏳️ 🏴 🏳️‍🌈 0️⃣ 1️⃣ 2️⃣ 3️⃣ 4️⃣ 5️⃣ 6️⃣ 7️⃣ 8️⃣ 9️⃣ 🔟"],
];
const HIZLI_TEPKI = ["👍", "❤️", "😂", "😮", "😢", "🔥"];
function sonEmojiler() { try { return (JSON.parse(depo.al("cord_emoji") || "[]") || []).filter(x => typeof x === "string").slice(0, 24); } catch { return []; } }
function emojiKaydet(x) { depo.koy("cord_emoji", JSON.stringify([x, ...sonEmojiler().filter(y => y !== x)].slice(0, 24))); }
const hizliTepkiler = () => [...new Set([...sonEmojiler(), ...HIZLI_TEPKI])].slice(0, 6);
function emojiSec(cb, baslik = "Emoji") {
  const son = sonEmojiler();
  const gruplar = [["🕘", "Son kullanılanlar", son.length ? son : HIZLI_TEPKI], ...EMOJI_GRUP.map(([e, a, l]) => [e, a, l.split(" ")])];
  altPanel(`<div class="kalin" style="margin:0 4px 6px">${esc(baslik)}</div>
    <div class="emojiSekme">${gruplar.map(([e, a], i) => `<button data-eg="${i}" aria-label="${esc(a)}" title="${esc(a)}"${i ? "" : ' class="secili"'}>${e}</button>`).join("")}</div>
    <div class="emojiIzgara">${gruplar.map(([, a, l], i) => `<h4 id="eg${i}">${esc(a)}</h4>${l.map(x => `<button data-e="${esc(x)}">${esc(x)}</button>`).join("")}`).join("")}</div>`, (d, kapat) => {
    d.querySelector(".emojiSekme").onclick = ev => {
      const b = ev.target.closest("[data-eg]"); if (!b) return;
      d.querySelectorAll("[data-eg]").forEach(x => x.classList.toggle("secili", x === b));
      d.querySelector("#eg" + b.dataset.eg).scrollIntoView({block: "start"});
    };
    d.querySelector(".emojiIzgara").onclick = ev => { const b = ev.target.closest("[data-e]"); if (!b) return; emojiKaydet(b.dataset.e); kapat(); cb(b.dataset.e); };
  }, false);
}

// ---------------------------------------------------------------- metin kanalı
let aktifKanal = null;
function kanalKapat() { const o = aktifKanal; aktifKanal = null; o?.dur(); }
const GRUP_SN = 420;   // aynı kişinin 7 dakika içindeki mesajları tek grupta

function kanalEkrani(el, e) {
  kanalKapat();
  const {sid, kid} = e, yol = `/api/kanal/${kid}`, sinir = e.global ? 1000 : 2000;
  const sv = () => cord.liste?.find(x => x.id === sid);
  const kv = () => sv()?.kanallar.find(x => x.id === kid);
  const zam = new Set();
  const o = {kid, el, acik: true};
  const sure = (f, ms) => { const t = setTimeout(() => { zam.delete(t); if (o.acik) f(); }, ms); zam.add(t); return t; };
  aktifKanal = o;

  el.innerHTML = `<div class="kUst">
      ${e.gomulu ? "" : '<button class="geri" id="kGeri" aria-label="Geri">←</button>'}
      <span class="ki">${kanalIkon({tur: "metin"})}</span>
      <div class="esnek kUstAd" id="kBilgi" role="button" tabindex="0"><div class="kalin tek" id="kAd"></div><div class="kucuk soluk tek" id="kKonu"></div></div>
      <span id="kSes"></span>
      <button class="sBtn" id="kSabitler" aria-label="Sabitlenmiş mesajlar" title="Sabitlenmiş mesajlar">${IK_RAPTIYE}</button>
      <button class="sBtn" id="kUyeler" aria-label="Üyeler" title="Üyeler">${IK_UYELER}</button>
    </div>
    <div class="mListe" id="mListe" role="log" aria-live="polite"><div class="mIc" id="mIc">${iskelet(4)}</div></div>
    <div class="yazAlan">
      <button class="simdiyeDon" id="kAsagi" hidden></button>
      <div class="yaziyor" id="kYazanlar" aria-live="polite"></div>
      <div class="oneri" id="kOneri" hidden></div>
      <div class="yanitBar" id="kBar" hidden></div>
      <form class="yazKutu" id="kForm" autocomplete="off">
        <button type="button" class="yzD" id="kEmoji" aria-label="Emoji ekle" title="Emoji">${IK_EMOJI}</button>
        <textarea id="kGiris" rows="1" maxlength="${sinir + 500}" aria-label="Mesaj" placeholder="#${esc(e.ad)} kanalına mesaj gönder"${ince() ? ' enterkeyhint="send"' : ""}></textarea>
        <span class="yzSayac" id="kSayac" hidden></span>
        <button class="yzD gonder" id="kGonder" aria-label="Gönder" title="Gönder" disabled>${IK_GONDER}</button>
      </form>
    </div>`;
  const q = s => el.querySelector(s);
  const liste = q("#mListe"), ic = q("#mIc"), g = q("#kGiris"), asagi = q("#kAsagi");
  q("#kGeri")?.addEventListener("click", ustGeri);

  o.baslik = () => {
    const k = kv();
    q("#kAd").textContent = k?.ad || e.ad;
    q("#kKonu").textContent = k?.konu || (e.global ? "Discord'daki #uygulama-sohbet ile aynı oda" : e.gomulu ? "" : sv()?.ad || e.sunucu || "");
    q("#kKonu").hidden = !q("#kKonu").textContent;
    g.placeholder = `#${k?.ad || e.ad} kanalına mesaj gönder`;
    q("#kSes").innerHTML = ses.cerceve ? '<button class="sesPil" id="kSesPil" title="Sesli sohbete dön">🔊 Seste</button>' : "";
  };
  o.baslik();

  // ---- durum
  let mesajlar = [], gidenler = [], dugum = new Map();
  const harita = new Map(), animYok = new Set(), govdeOnbellek = new WeakMap();
  let surum = 0, daha = false, yeniCizgi = 0, ilkCizim = true, bildirilen = 0, altta = true, yeniSayac = 0, yuklemeSozu = null;
  let yanit = null, duzen = null, taslak = "", geciciNo = 0, uyeler = [];

  // ---- mesaj satırı
  const kisiOzn = m => m.kaynak === "app" ? ` data-kisi="${esc(m.yazar)}"` : "";
  const yanitHtml = y => `<div class="mYanit" data-git="${y.id}">${y.silindi ? '<i class="soluk">Orijinal mesaj silindi</i>' : `${avatar(y.avatar)}<b>${esc(y.yazar)}</b><span class="tek">${esc(duzMetin(y.metin)) || "<i>ek</i>"}</span>`}</div>`;
  const tepkilerHtml = m => m.tepkiler?.length ? `<div class="mTepkiler">${m.tepkiler.map(t => `<button class="tk${t.ben ? " ben" : ""}" data-tepki="${esc(t.e)}" aria-pressed="${t.ben}" aria-label="${esc(t.e)} ${t.n}">${esc(t.e)}<b>${t.n}</b></button>`).join("")}<button class="tk tkEkle" data-tepkiekle aria-label="Tepki ekle" title="Tepki ekle">${IK_TEPKI}</button></div>` : "";
  function govdeHtml(m) {
    let h = govdeOnbellek.get(m);
    if (h == null) {
      h = `<div class="mMetin${jumboMu(m.metin) ? " jumbo" : ""}">${md(m.metin, m.bahsedilenler || [])}${m.duzenlendi ? `<span class="mDuz" title="${esc(tamTarih(m.duzenlendi))}">(düzenlendi)</span>` : ""}</div>${resimlerHtml(m.metin)}`;
      govdeOnbellek.set(m, h);
    }
    return h;
  }
  function mesajHtml(m, devam) {
    const sinif = "m" + (devam ? " devam" : "") + (m.bahsetti ? " bahis" : "") + (m.gecici ? " gidiyor" : "");
    const ust = devam ? "" : `<div class="mUst"><b class="mAd"${kisiOzn(m)}${m.renk ? ` style="color:${esc(m.renk)}"` : ""}>${esc(m.yazar)}</b>${m.kaynak === "discord" ? '<span class="rozet dc">Discord</span>' : ""}<span class="mZaman" title="${esc(tamTarih(m.zaman))}">${zamanYazi(m.zaman)}</span>${m.sabit ? '<span class="mSabit" title="Sabitlenmiş">📌</span>' : ""}</div>`;
    return `<div class="${sinif}" data-id="${m.id}">${m.yanit ? yanitHtml(m.yanit) : ""}<div class="mSatir">${devam ? `<span class="mSaat">${saat(m.zaman)}</span>` : `<span class="mAv"${kisiOzn(m)}>${avatar(m.avatar)}</span>`}<div class="mGovde">${ust}${govdeHtml(m)}${tepkilerHtml(m)}</div></div></div>`;
  }
  const girisHtml = () => {
    const ad = esc(kv()?.ad || e.ad);
    return `<div class="kanalBos"><div class="ki">#</div><div class="kalin" style="font-size:22px">#${ad} kanalına hoş geldin!</div><p class="soluk">${e.global ? "Bu oda Discord'daki #uygulama-sohbet kanalına bağlı: burada yazdığın orada da görünür." : `#${ad} kanalının en başı burası.`}</p></div>`;
  };
  function satirlar() {
    const out = [[daha ? "yukle" : "giris", daha ? '<div class="mYukle"><div class="yukleniyor"></div></div>' : girisHtml()]];
    let onceki = null;
    for (const m of gidenler.length ? mesajlar.concat(gidenler) : mesajlar) {
      let ayrac = false;
      const gun = gunAnahtari(m.zaman);
      if (!onceki || gunAnahtari(onceki.zaman) !== gun) { out.push(["g" + gun, `<div class="mGun" role="separator"><span>${gunYazi(m.zaman)}</span></div>`]); ayrac = true; }
      if (m.id === yeniCizgi) { out.push(["yeni", '<div class="mYeni" role="separator" aria-label="Yeni mesajlar"><span>YENİ</span></div>']); ayrac = true; }
      const devam = !ayrac && !!onceki && !m.yanit && !m.sabit && onceki.yazar === m.yazar && onceki.kaynak === m.kaynak && m.zaman - onceki.zaman < GRUP_SN;
      out.push(["m" + m.id, mesajHtml(m, devam)]);
      onceki = m;
    }
    return out;
  }

  // ---- ekrana yansıt: değişmeyen satırlar yerinde kalır (görsel, kaydırma, animasyon bozulmaz)
  const alttaMi = () => liste.scrollHeight - liste.scrollTop - liste.clientHeight < 80;
  function yenile(mod = "") {
    const enAlta = mod === "alt" || (mod !== "koru" && alttaMi());
    let capa = null;
    if (!enAlta) {
      const ust = liste.scrollTop;
      for (const [a, d] of dugum) if (d.el.offsetTop + d.el.offsetHeight > ust) { capa = [a, d.el.offsetTop - ust]; break; }
    }
    const yeni = new Map(), tut = new Set();
    let onceki = null;
    for (const [a, h] of satirlar()) {
      let d = dugum.get(a);
      if (!d || d.html !== h) {
        const t = document.createElement("template"); t.innerHTML = h;
        const x = t.content.firstElementChild;
        if (!d && !ilkCizim && mod !== "koru" && a[0] === "m" && !animYok.delete(a)) x.classList.add("gel");
        d = {html: h, el: x};
      }
      yeni.set(a, d); tut.add(d.el);
      const hedef = onceki ? onceki.nextSibling : ic.firstChild;
      if (hedef !== d.el) ic.insertBefore(d.el, hedef);
      onceki = d.el;
    }
    for (const c of [...ic.children]) if (!tut.has(c)) c.remove();
    dugum = yeni; ilkCizim = false;
    if (enAlta) liste.scrollTop = liste.scrollHeight;
    else if (capa) { const d = dugum.get(capa[0]); if (d) liste.scrollTop = d.el.offsetTop - capa[1]; }
    durumGuncelle();
  }
  function durumGuncelle() {
    altta = alttaMi();
    if (altta) yeniSayac = 0;
    const uzak = liste.scrollHeight - liste.scrollTop - liste.clientHeight > 700;
    asagi.hidden = altta || !(yeniSayac || uzak);
    asagi.innerHTML = `${IK_ASAGI}${yeniSayac ? `${yeniSayac} yeni mesaj` : "Şimdiye dön"}`;
    if (altta) okunduPlanla();
  }
  asagi.onclick = () => { liste.scrollTop = liste.scrollHeight; durumGuncelle(); };

  // ---- okundu
  let okunduZ = 0;
  function okunduPlanla() {
    if (okunduZ || document.hidden || (mesajlar.at(-1)?.id || 0) <= bildirilen) return;
    okunduZ = sure(async () => {
      okunduZ = 0;
      const son = mesajlar.at(-1)?.id || 0;
      if (son <= bildirilen || document.hidden || !alttaMi()) return;
      bildirilen = son;
      const k = kv();
      if (k) { k.okunan = Math.max(k.okunan || 0, son); k.bahsetme = 0; cordTazele(); }
      try { await api(`${yol}/okundu`, {son}, true); } catch {}
    }, 700);
  }
  const gorunurluk = () => { if (!document.hidden && alttaMi()) okunduPlanla(); };
  document.addEventListener("visibilitychange", gorunurluk);

  // ---- gelen değişiklikleri işle
  function degistir(m) {
    const eski = harita.get(m.id);
    harita.set(m.id, m);
    const i = eski ? mesajlar.indexOf(eski) : -1;
    if (i >= 0) mesajlar[i] = m;
  }
  function uygula(gelen) {
    let degisti = false, yeniBaskasi = 0;
    for (const m of gelen) {
      const eski = harita.get(m.id);
      if (m.silindi) {
        if (eski) { harita.delete(m.id); mesajlar.splice(mesajlar.indexOf(eski), 1); degisti = true; }
        for (const x of mesajlar) if (x.yanit_id === m.id && x.yanit && !x.yanit.silindi) { degistir({...x, yanit: {...x.yanit, silindi: true, metin: ""}}); degisti = true; }
        if (duzen?.id === m.id) duzenIptal();
        if (yanit?.id === m.id) yanitIptal();
        continue;
      }
      if (eski) {
        if ((eski.surum || 0) > (m.surum || 0)) continue;
        degistir(m); degisti = true;
        if (eski.metin !== m.metin) for (const x of mesajlar) if (x.yanit_id === m.id && x.yanit) degistir({...x, yanit: {...x.yanit, metin: m.metin.slice(0, 160)}});
        continue;
      }
      if (daha && mesajlar.length && m.id < mesajlar[0].id) continue;   // henüz yüklenmemiş eski kısım
      harita.set(m.id, m);
      if (!mesajlar.length || m.id > mesajlar.at(-1).id) { mesajlar.push(m); if (!m.ben) yeniBaskasi++; }
      else mesajlar.splice(mesajlar.findIndex(x => x.id > m.id), 0, m);
      degisti = true;
    }
    if (!degisti) return;
    if (!alttaMi()) yeniSayac += yeniBaskasi;
    const k = kv(), son = mesajlar.at(-1)?.id || 0;
    if (k && son > (k.son || 0)) k.son = son;
    yenile();
  }

  // ---- eski mesajlar (yukarı kaydırınca)
  function eskiYukle() {
    if (yuklemeSozu || !daha || !mesajlar.length) return yuklemeSozu || Promise.resolve();
    yuklemeSozu = (async () => {
      try {
        const d = await api(`${yol}/mesajlar?once=${mesajlar[0].id}`);
        if (!o.acik) return;
        const yeni = d.mesajlar.filter(m => !harita.has(m.id));
        for (const m of yeni) harita.set(m.id, m);
        mesajlar = yeni.concat(mesajlar);
        daha = !!d.daha;
        yenile("koru");
      } catch (err) { kisaBildir("⚠️ " + err.message); await uyku(1500); }
      finally { yuklemeSozu = null; }
    })();
    return yuklemeSozu;
  }
  async function git(id) {
    let d = dugum.get("m" + id);
    for (let i = 0; !d && daha && i < 15 && o.acik; i++) { await eskiYukle(); d = dugum.get("m" + id); }
    if (!d) return kisaBildir("Mesaj bulunamadı, silinmiş olabilir.");
    d.el.scrollIntoView({block: "center"});
    d.el.classList.remove("parla"); void d.el.offsetWidth; d.el.classList.add("parla");
    durumGuncelle();
  }
  let kaydirZ = 0;
  liste.addEventListener("scroll", () => {
    if (kaydirZ) return;
    kaydirZ = requestAnimationFrame(() => {
      kaydirZ = 0;
      if (!o.acik) return;
      if (liste.scrollTop < 600 && daha) eskiYukle();
      durumGuncelle();
    });
  }, {passive: true});
  liste.addEventListener("load", ev => { if (ev.target.tagName === "IMG" && altta) liste.scrollTop = liste.scrollHeight; }, true);
  if (window.ResizeObserver) { o.gozcu = new ResizeObserver(() => { if (altta) liste.scrollTop = liste.scrollHeight; }); o.gozcu.observe(liste); }

  // ---- yazanlar, konu
  function yazanlarGoster(adlar) {
    const n = adlar.length, b = x => `<b>${esc(x)}</b>`;
    q("#kYazanlar").innerHTML = !n ? "" : `<span class="noktalar"><i></i><i></i><i></i></span><span class="tek">${n === 1 ? `${b(adlar[0])} yazıyor…` : n === 2 ? `${b(adlar[0])} ve ${b(adlar[1])} yazıyor…` : n === 3 ? `${b(adlar[0])}, ${b(adlar[1])} ve ${b(adlar[2])} yazıyor…` : "Birkaç kişi yazıyor…"}</span>`;
    clearTimeout(o.yazanZ);
    if (n) o.yazanZ = setTimeout(() => { if (o.acik) q("#kYazanlar").innerHTML = ""; }, 10000);
  }
  function konuYaz(konu) { const k = kv(); if (k && konu != null && k.konu !== konu) { k.konu = konu; o.baslik(); } }

  // ---- uzun yoklama: eklenen, düzenlenen, silinen, tepki alan mesajlar
  async function dongu() {
    let bekleme = 1500;
    while (o.acik) {
      try {
        const d = await api(`${yol}/mesajlar?surum=${surum}&bekle=25`, null, document.hidden);
        if (!o.acik) return;
        surum = d.surum ?? surum;
        uygula(d.mesajlar || []);
        yazanlarGoster(d.yazanlar || []);
        konuYaz(d.konu);
        bekleme = 1500;
      } catch (err) {
        if (!o.acik) return;
        if (err.kod === 404 || err.kod === 403) { ic.innerHTML = hataKutusu(err.message); dugum = new Map(); return; }
        await uyku(bekleme); bekleme = Math.min(bekleme * 2, 30000);
      }
    }
  }

  // ---- yazı kutusu
  const benimRengim = () => uyeler.find(u => u.ad === ben?.ad)?.renk || "";
  function girisDegisti() {
    g.style.height = "auto";
    g.style.height = Math.min(g.scrollHeight + 2, (visualViewport?.height || innerHeight) * .35) + "px";
    const n = g.value.trim().length, sy = q("#kSayac");
    q("#kGonder").disabled = !n;
    sy.hidden = n < sinir - 200;
    sy.textContent = sinir - n; sy.classList.toggle("asim", n > sinir);
    if (!duzen) cord.taslak[kid] = g.value;
  }
  let sonYaziyor = 0;
  function yaziyorBildir() {
    if (!g.value.trim() || duzen) return;
    const t = Date.now();
    if (t - sonYaziyor < 5000) return;
    sonYaziyor = t;
    api(`${yol}/yaziyor`, {}).catch(() => {});
  }
  function barCiz() {
    const b = q("#kBar");
    b.hidden = !duzen && !yanit;
    b.innerHTML = duzen ? `<span class="tek">✏️ Mesajı düzenliyorsun${ince() ? ' <span class="soluk">· Esc iptal · Enter kaydet</span>' : ""}</span><button type="button" data-bar-iptal aria-label="Düzenlemeyi iptal et">✕</button>`
      : yanit ? `<span class="tek">↩ <b>${esc(yanit.yazar)}</b> kişisine yanıt veriyorsun</span><button type="button" data-bar-iptal aria-label="Yanıtı iptal et">✕</button>` : "";
    q("#kForm").classList.toggle("barli", !b.hidden);
  }
  q("#kBar").onclick = ev => { if (ev.target.closest("[data-bar-iptal]")) duzen ? duzenIptal() : yanitIptal(); };
  function yanitBaslat(m) {
    if (!m || m.gecici) return;
    if (duzen) duzenIptal();
    yanit = m; barCiz(); g.focus();
  }
  function yanitIptal() { yanit = null; barCiz(); }
  function duzenBaslat(m) {
    if (!m?.ben || m.gecici) return;
    if (!duzen) taslak = g.value;
    yanit = null; duzen = m;
    g.value = m.metin; girisDegisti(); barCiz();
    g.focus(); g.setSelectionRange(g.value.length, g.value.length);
  }
  function duzenIptal() { duzen = null; g.value = taslak; taslak = ""; girisDegisti(); barCiz(); }
  async function duzenKaydet(metin) {
    const m = harita.get(duzen.id) || duzen;
    duzen = null; g.value = taslak; taslak = ""; girisDegisti(); barCiz();
    if (metin === m.metin) return;
    const yeni = {...m, metin, duzenlendi: Math.floor(Date.now() / 1000)};
    degistir(yeni); yenile();
    try { const r = await api(`${yol}/mesaj/${m.id}`, {islem: "duzenle", metin}); if (o.acik) uygula([r]); }
    catch (err) { if (harita.get(m.id) === yeni) { degistir(m); yenile(); } kisaBildir("⚠️ " + err.message); }
  }
  async function gonder() {
    const metin = g.value.trim();
    if (!metin) return;
    if (metin.length > sinir) return kisaBildir(`Mesaj en fazla ${sinir} karakter olabilir.`);
    oneriKapat();
    if (duzen) return duzenKaydet(metin);
    const y = yanit;
    g.value = ""; girisDegisti(); yanitIptal();
    const t = {id: "g" + ++geciciNo, gecici: true, yazar: ben?.ad || "", avatar: ben?.avatar || "🙂", metin, zaman: Math.floor(Date.now() / 1000), kaynak: "app", ben: true,
      renk: benimRengim(), yanit_id: y?.id || 0, yanit: y ? {id: y.id, yazar: y.yazar, avatar: y.avatar, metin: y.metin.slice(0, 160), silindi: false} : null,
      duzenlendi: 0, silindi: false, sabit: false, tepkiler: [], bahsetti: false, bahsedilenler: [], surum: 0};
    gidenler.push(t); yenile("alt");
    sonYaziyor = 0;
    try {
      const m = await api(`${yol}/mesajlar`, {metin, yanit: y?.id || 0});
      gidenler = gidenler.filter(x => x !== t);
      if (!o.acik) return;
      animYok.add("m" + m.id);
      uygula([m]);
      yenile("alt");
      bildirilen = Math.max(bildirilen, m.id);
      const k = kv(); if (k) k.okunan = Math.max(k.okunan || 0, m.id);
    } catch (err) {
      gidenler = gidenler.filter(x => x !== t);
      if (!o.acik) return;
      yenile();
      if (!g.value.trim()) { g.value = metin; girisDegisti(); }
      if (y && !yanit && !duzen) yanitBaslat(y);
      kisaBildir("⚠️ " + err.message);
    }
  }
  function metinEkle(x) {
    const a = g.selectionStart ?? g.value.length, b = g.selectionEnd ?? a;
    g.value = g.value.slice(0, a) + x + g.value.slice(b);
    girisDegisti();
    const p = a + x.length;
    if (ince()) { g.focus(); g.setSelectionRange(p, p); }
    else g.setSelectionRange?.(p, p);
  }
  function bahset(ad) {
    const a = g.selectionStart ?? g.value.length, bas = g.value.slice(0, a);
    metinEkle((bas && !/\s$/.test(bas) ? " " : "") + "@" + ad + " ");
    g.focus();
  }
  o.bahset = bahset;

  // ---- @bahsetme önerileri
  let oneriler = [], oneriSecili = 0;
  const ONERI_RE = /(^|\s)@([A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{0,20})$/;
  function oneriGuncelle() {
    const m = g.value.slice(0, g.selectionStart).match(ONERI_RE);
    if (!m) return oneriKapat();
    const ara = m[2].toLowerCase(), s = sv();
    let l = uyeler.filter(u => u.ad.toLowerCase().startsWith(ara));
    l = l.concat(uyeler.filter(u => !l.includes(u) && u.ad.toLowerCase().includes(ara))).slice(0, 8)
      .map(u => ({ad: u.ad, avatar: u.avatar, renk: u.renk, v: u.varlik, alt: u.durum || varlikAdi(u.varlik)}));
    if (s && !s.ana && yetkiVar(s, Y.HERKES) && "herkes".startsWith(ara)) l.push({ad: "herkes", avatar: "📣", alt: "Bu sunucudaki herkese bildirim gider"});
    if (!l.length) return oneriKapat();
    oneriler = l; oneriSecili = Math.min(oneriSecili, l.length - 1); oneriCiz();
  }
  function oneriCiz() {
    const k = q("#kOneri");
    k.hidden = false;
    k.innerHTML = `<div class="uBaslik" style="margin:4px 8px 6px">Üyeler</div>${oneriler.map((x, i) => `<div class="oS${i === oneriSecili ? " secili" : ""}" data-oi="${i}">${avatarN(x.avatar, x.v, 26)}<b class="tek" style="${x.renk ? `color:${esc(x.renk)}` : ""}">${esc(x.ad)}</b><span class="soluk kucuk tek">${esc(x.alt || "")}</span></div>`).join("")}`;
  }
  function oneriKapat() { if (!oneriler.length && q("#kOneri").hidden) return; oneriler = []; oneriSecili = 0; const k = q("#kOneri"); k.hidden = true; k.innerHTML = ""; }
  function oneriSec(i) {
    const x = oneriler[i]; if (!x) return;
    const a = g.selectionStart, bas = g.value.slice(0, a).replace(/@([A-Za-z0-9_.çğıöşüÇĞİÖŞÜ]{0,20})$/, "@" + x.ad + " ");
    g.value = bas + g.value.slice(a); g.setSelectionRange(bas.length, bas.length);
    oneriKapat(); girisDegisti(); g.focus();
  }
  q("#kOneri").addEventListener("mousedown", ev => ev.preventDefault());
  q("#kOneri").onclick = ev => { const x = ev.target.closest("[data-oi]"); if (x) oneriSec(+x.dataset.oi); };

  g.addEventListener("input", () => { girisDegisti(); yaziyorBildir(); oneriGuncelle(); });
  g.addEventListener("click", oneriGuncelle);
  g.addEventListener("keydown", ev => {
    if (ev.isComposing) return;
    if (oneriler.length) {
      if (ev.key === "ArrowDown" || ev.key === "ArrowUp") { ev.preventDefault(); oneriSecili = (oneriSecili + (ev.key === "ArrowDown" ? 1 : -1) + oneriler.length) % oneriler.length; return oneriCiz(); }
      if (ev.key === "Enter" || ev.key === "Tab") { ev.preventDefault(); return oneriSec(oneriSecili); }
      if (ev.key === "Escape") { ev.preventDefault(); ev.stopPropagation(); return oneriKapat(); }
    }
    if (ev.key === "Enter" && !ev.shiftKey && (ince() || ev.ctrlKey || ev.metaKey)) { ev.preventDefault(); gonder(); }
    else if (ev.key === "Escape" && (duzen || yanit)) { ev.preventDefault(); ev.stopPropagation(); duzen ? duzenIptal() : yanitIptal(); }
    else if (ev.key === "ArrowUp" && !g.value && !duzen) {
      const m = [...mesajlar].reverse().find(x => x.ben);
      if (m) { ev.preventDefault(); duzenBaslat(m); }
    }
  });
  q("#kForm").onsubmit = ev => { ev.preventDefault(); gonder(); };
  // gönder düğmesine basınca klavye kapanmasın
  const gb = q("#kGonder");
  gb.addEventListener("mousedown", ev => ev.preventDefault());
  gb.addEventListener("touchend", ev => { if (!gb.disabled) { ev.preventDefault(); gonder(); } });
  q("#kEmoji").onclick = () => emojiSec(metinEkle, "Emoji ekle");

  // ---- mesaj eylemleri
  async function tepki(m, emoji, ekle) {
    m = m && harita.get(m.id);
    if (!m) return;
    const var_ = m.tepkiler.find(t => t.e === emoji);
    if (ekle === undefined) ekle = !var_?.ben;
    if (ekle === !!var_?.ben) return;
    let l = m.tepkiler.map(t => t.e !== emoji ? t : {...t, n: t.n + (ekle ? 1 : -1), ben: ekle}).filter(t => t.n > 0);
    if (ekle && !var_) l = [...l, {e: emoji, n: 1, ben: true}];
    const yeni = {...m, tepkiler: l};
    degistir(yeni); yenile();
    if (ekle) emojiKaydet(emoji);
    try { const r = await api(`${yol}/mesaj/${m.id}`, {islem: "tepki", emoji, ekle}); if (o.acik) uygula([r]); }
    catch (err) { if (harita.get(m.id) === yeni) { degistir(m); yenile(); } kisaBildir("⚠️ " + err.message); }
  }
  async function sil(m) {
    if (!confirm(m.ben ? "Mesajın silinsin mi?" : `${m.yazar} kişisinin mesajı silinsin mi?`)) return;
    try { await api(`${yol}/mesaj/${m.id}`, {islem: "sil"}); if (o.acik) uygula([{...m, silindi: true}]); }
    catch (err) { kisaBildir("⚠️ " + err.message); }
  }
  async function sabitle(m) {
    try { const r = await api(`${yol}/mesaj/${m.id}`, {islem: m.sabit ? "birak" : "sabitle"}); if (o.acik) uygula([r]); kisaBildir(r.sabit ? "📌 Mesaj sabitlendi" : "Sabitleme kaldırıldı"); }
    catch (err) { kisaBildir("⚠️ " + err.message); }
  }
  async function kopyala(m) {
    try { await navigator.clipboard.writeText(m.metin); kisaBildir("📋 Kopyalandı"); }
    catch { kisaBildir("Kopyalanamadı"); }
  }
  function eylemMenu(m, satirEl) {
    if (!m) return;
    const s = sv(), yonet = yetkiVar(s, Y.MESAJ);
    satirEl?.classList.add("basili");
    altPanel(`<div class="mOnizle"><b style="${m.renk ? `color:${esc(m.renk)}` : ""}">${esc(m.yazar)}</b><span class="tek soluk">${esc(duzMetin(m.metin))}</span></div>
      <div class="hizliTepki">${hizliTepkiler().map(x => `<button data-ht="${esc(x)}" aria-label="${esc(x)} tepkisi">${esc(x)}</button>`).join("")}<button data-ht="+" aria-label="Diğer tepkiler">${IK_TEPKI}</button></div>
      <div class="liste">${secenek("eYanit", "↩️", "Yanıtla")}${m.ben ? secenek("eDuz", "✏️", "Düzenle") : ""}${m.metin ? secenek("eKop", "📋", "Metni kopyala") : ""}
        ${m.kaynak === "app" && !m.ben ? secenek("eBahset", "@", "Bahset") : ""}${yonet ? secenek("eSabit", "📌", m.sabit ? "Sabitlemeyi kaldır" : "Sabitle") : ""}
        ${m.kaynak === "app" ? secenek("eProfil", "👤", "Profil") : ""}${m.ben || yonet ? secenek("eSil", "🗑️", "Mesajı sil", "var(--kirmizi)") : ""}</div>`, (d, kapat) => {
      d.addEventListener("kapandi", () => satirEl?.classList.remove("basili"));
      d.querySelector(".hizliTepki").onclick = ev => {
        const b = ev.target.closest("[data-ht]"); if (!b) return;
        kapat();
        if (b.dataset.ht === "+") emojiSec(x => tepki(m, x, true), "Tepki ekle"); else tepki(m, b.dataset.ht, true);
      };
      const b = (id, f) => d.querySelector("#" + id)?.addEventListener("click", () => { kapat(); f(); });
      b("eYanit", () => yanitBaslat(m)); b("eDuz", () => duzenBaslat(m)); b("eKop", () => kopyala(m));
      b("eBahset", () => bahset(m.yazar)); b("eSabit", () => sabitle(m)); b("eProfil", () => kisiKarti(sid, m.yazar, bahset)); b("eSil", () => sil(m));
    }, false);
  }

  // masaüstü: üzerine gelince araç çubuğu
  const arac = document.createElement("div");
  arac.className = "mArac";
  let aracSatir = null;
  liste.addEventListener("mouseover", ev => {
    if (!matchMedia("(hover: hover)").matches) return;
    const r = ev.target.closest(".m[data-id]");
    if (!r || r === aracSatir) return;
    const m = harita.get(+r.dataset.id);
    if (!m) { arac.remove(); aracSatir = null; return; }
    aracSatir = r;
    arac.innerHTML = `<button data-a="tepki" title="Tepki ekle" aria-label="Tepki ekle">${IK_TEPKI}</button><button data-a="yanit" title="Yanıtla" aria-label="Yanıtla">${IK_YANIT}</button>${m.ben ? `<button data-a="duzenle" title="Düzenle" aria-label="Düzenle">${IK_KALEM}</button>` : ""}<button data-a="daha" title="Diğer" aria-label="Diğer">${IK_DAHA}</button>`;
    r.appendChild(arac);
  });
  liste.addEventListener("mouseleave", () => { arac.remove(); aracSatir = null; });

  liste.addEventListener("click", ev => {
    const t = ev.target, satir = t.closest(".m[data-id]"), m = satir ? harita.get(+satir.dataset.id) : null;
    const a = t.closest("[data-a]");
    if (a && m) {
      const x = a.dataset.a;
      if (x === "tepki") emojiSec(y => tepki(m, y, true), "Tepki ekle");
      else if (x === "yanit") yanitBaslat(m);
      else if (x === "duzenle") duzenBaslat(m);
      else eylemMenu(m, satir);
      return;
    }
    const sp = t.closest(".spoiler");
    if (sp && !sp.classList.contains("acik")) { ev.preventDefault(); sp.classList.add("acik"); return; }
    const tk = t.closest("[data-tepki]");
    if (tk && m) return tepki(m, tk.dataset.tepki);
    if (t.closest("[data-tepkiekle]") && m) return emojiSec(y => tepki(m, y, true), "Tepki ekle");
    const gt = t.closest("[data-git]");
    if (gt) return git(+gt.dataset.git);
    const kisi = t.closest("[data-kisi]");
    if (kisi) return kisiKarti(sid, kisi.dataset.kisi, bahset);
  });
  // dokunmatik: basılı tut → eylemler
  let basZ = 0, basX = 0, basY = 0, sonBasma = 0, basildi = false;
  liste.addEventListener("touchstart", ev => {
    basildi = false;
    const r = ev.target.closest(".m[data-id]");
    if (!r || ev.touches.length > 1 || ev.target.closest("a,button,.spoiler")) return;
    basX = ev.touches[0].clientX; basY = ev.touches[0].clientY;
    clearTimeout(basZ);
    basZ = setTimeout(() => { basZ = 0; basildi = true; sonBasma = Date.now(); dokunKilit = Date.now() + 700; navigator.vibrate?.(8); eylemMenu(harita.get(+r.dataset.id), r); }, 420);
  }, {passive: true});
  liste.addEventListener("touchmove", ev => { if (basZ && (Math.abs(ev.touches[0].clientX - basX) > 10 || Math.abs(ev.touches[0].clientY - basY) > 10)) { clearTimeout(basZ); basZ = 0; } }, {passive: true});
  // parmak kalkınca tarayıcı bir "tıklama" üretir; açılan menüde altındaki seçeneğe basılmasın
  liste.addEventListener("touchend", ev => { clearTimeout(basZ); basZ = 0; if (basildi) { basildi = false; if (ev.cancelable) ev.preventDefault(); } });
  liste.addEventListener("touchcancel", () => { clearTimeout(basZ); basZ = 0; basildi = false; });
  liste.addEventListener("contextmenu", ev => {
    const r = ev.target.closest(".m[data-id]");
    if (!r || ev.target.closest("a,img")) return;
    ev.preventDefault();
    if (Date.now() - sonBasma > 1200) eylemMenu(harita.get(+r.dataset.id), r);
  });

  // ---- başlık düğmeleri
  q("#kBilgi").onclick = () => { const s = sv(), k = kv(); if (s && k) kanalBilgi(s, k); };
  q("#kSes").onclick = ev => { if (ev.target.closest("#kSesPil")) sesAc(); };
  q("#kSabitler").onclick = async () => {
    const kapat = altPanel(`<h2 style="margin-top:4px">📌 Sabitlenmiş mesajlar</h2><div id="sbL">${iskelet(2)}</div>`, null, false);
    let d;
    try { d = await api(`${yol}/mesajlar?sabit=1`); } catch (err) { const x = $("#sbL"); if (x) x.innerHTML = hataKutusu(err.message); return; }
    const x = $("#sbL"); if (!x) return;
    const yonet = yetkiVar(sv(), Y.MESAJ);
    x.innerHTML = d.mesajlar.length ? `<div class="liste">${d.mesajlar.map(m => `<div class="oge sbM" style="align-items:flex-start">${avatar(m.avatar)}<div class="esnek"><div class="satir" style="gap:8px"><b style="${m.renk ? `color:${esc(m.renk)}` : ""}">${esc(m.yazar)}</b><span class="soluk kucuk">${zamanYazi(m.zaman)}</span></div>
        <div class="mMetin" style="font-size:14px">${md(m.metin.length > 400 ? m.metin.slice(0, 400) + "…" : m.metin, m.bahsedilenler || [])}</div>
        <div class="satir" style="gap:6px;margin-top:8px"><button class="cip" data-sgit="${m.id}">Mesaja git</button>${yonet ? `<button class="cip" data-sbirak="${m.id}">Kaldır</button>` : ""}</div></div></div>`).join("")}</div>`
      : `<p class="soluk" style="text-align:center;margin:24px 0">Bu kanalda sabitlenmiş mesaj yok.${yonet ? `<br>Bir mesaja ${ince() ? "sağ tıkla" : "basılı tut"} → 📌 Sabitle.` : ""}</p>`;
    x.onclick = async ev => {
      const gt = ev.target.closest("[data-sgit]"), br = ev.target.closest("[data-sbirak]");
      if (gt) { kapat(); git(+gt.dataset.sgit); }
      else if (br) {
        try { const r = await api(`${yol}/mesaj/${br.dataset.sbirak}`, {islem: "birak"}); uygula([r]); br.closest(".sbM").remove(); }
        catch (err) { kisaBildir("⚠️ " + err.message); }
      }
    };
  };
  q("#kUyeler").onclick = () => {
    const s = sv(); if (!s) return;
    if (e.gomulu && matchMedia("(min-width: 1240px)").matches) {
      cord.uyeGizli = !cord.uyeGizli; depo.koy("cord_uye_gizli", cord.uyeGizli ? "1" : null);
      $("#cordDuzen")?.classList.toggle("uyeKapali", cord.uyeGizli); uyeSutunu(s);
    } else uyelerMenu(s);
  };

  o.dur = () => {
    o.acik = false;
    zam.forEach(clearTimeout); zam.clear(); clearTimeout(o.yazanZ); clearTimeout(basZ);
    o.gozcu?.disconnect();
    document.removeEventListener("visibilitychange", gorunurluk);
  };

  // ---- ilk yükleme
  (async () => {
    let d;
    try { d = await api(`${yol}/mesajlar`); } catch (err) { if (o.acik) ic.innerHTML = hataKutusu(err.message); return; }
    if (!o.acik) return;
    surum = d.surum || 0; daha = !!d.daha; bildirilen = d.okunan || 0;
    mesajlar = d.mesajlar.slice();
    for (const m of mesajlar) harita.set(m.id, m);
    yeniCizgi = mesajlar.find(m => m.id > bildirilen && !m.ben)?.id || 0;
    konuYaz(d.konu);
    yazanlarGoster(d.yazanlar || []);
    yenile("alt");
    // ilk okunmamış mesaj yukarıda kaldıysa oradan başla
    const y = dugum.get("yeni");
    if (y && y.el.offsetTop < liste.scrollHeight - liste.clientHeight) { liste.scrollTop = Math.max(0, y.el.offsetTop - 60); durumGuncelle(); }
    const tas = cord.taslak[kid];
    if (tas && !g.value) { g.value = tas; girisDegisti(); }
    if (ince() && !("ontouchstart" in window)) g.focus({preventScroll: true});
    uyeleriAl(sv()).then(l => { uyeler = l; }).catch(() => {});
    dongu();
  })();
}

// ---------------------------------------------------------------- sesli kanal (ses.html çerçevede)
const ses = {cerceve: null, kid: 0, kanal: "", sunucu: "", kisi: 0, sessiz: false, konusan: false};
async function sesKatil(k) {
  if (ses.cerceve && ses.kid === k.id) return sesAc();
  if (ses.cerceve && !confirm(`Şu an ${ses.kanal} kanalındasın. ${k.ad} kanalına geçilsin mi?`)) return;
  sesKapat(true);
  let b;
  try { b = await api("/api/ses/bilet", {kanal: k.id}); } catch (e) { kisaBildir("⚠️ " + e.message); return; }
  const f = document.createElement("iframe");
  f.id = "sesCerceve";
  f.allow = "autoplay; microphone; camera; display-capture; fullscreen";
  f.src = b.yol;
  document.body.appendChild(f);
  Object.assign(ses, {cerceve: f, kid: k.id, kanal: b.kanal, sunucu: b.sunucu, kisi: 1, sessiz: false});
  sesBarCiz();
}
function sesAc() { ses.cerceve?.classList.remove("kucuk"); sesBarCiz(); }
function sesKucult() { ses.cerceve?.classList.add("kucuk"); sesBarCiz(); cord.imza = ""; if (sekme === "sohbet" && $("#ust").hidden) cordYenile().then(() => sohbetSekme === "sunucu" && $("#cordDuzen") ? sunucuPanel() : ciz()).catch(() => {}); }
function sesKomut(k) { ses.cerceve?.contentWindow.postMessage({dedokSesKomut: k}, location.origin); }
function sesKapat(sessiz) {
  ses.cerceve?.remove();
  Object.assign(ses, {cerceve: null, kid: 0, kanal: "", kisi: 0});
  sesBarCiz();
  if (!sessiz && sekme === "sohbet" && $("#ust").hidden) cordYenile().then(() => sohbetSekme === "sunucu" && $("#cordDuzen") ? sunucuPanel() : ciz()).catch(() => {});
}
function sesBarCiz() {
  aktifKanal?.baslik?.();
  let b = $("#sesBar");
  const goster = ses.cerceve && ses.cerceve.classList.contains("kucuk");
  if (!goster) { b?.remove(); return; }
  if (!b) {
    b = document.createElement("div"); b.id = "sesBar";
    document.body.appendChild(b);
    b.onclick = e => {
      const d = e.target.closest("[data-sb]")?.dataset.sb;
      if (d === "mik") sesKomut("mikrofon"); else if (d === "ayril") sesKomut("ayril"); else sesAc();
    };
  }
  b.classList.toggle("konusuyor", ses.konusan);
  b.innerHTML = `<span class="sbNokta"></span><div class="esnek" style="min-width:0"><div class="kalin tek" style="color:var(--yesil);font-size:14px">Seste · ${esc(ses.kanal)}</div><div class="soluk kucuk tek">${esc(ses.sunucu)} · ${ses.kisi} kişi</div></div>
    <button data-sb="mik" class="sbD${ses.sessiz ? " kapali" : ""}" aria-label="Mikrofon">${ses.sessiz ? "🔇" : "🎙️"}</button><button data-sb="ayril" class="sbD kirmiziD" aria-label="Ayrıl">📞</button>`;
}
addEventListener("message", e => {
  if (e.origin !== location.origin || !e.data?.dedokSes || !ses.cerceve || e.source !== ses.cerceve.contentWindow) return;
  const m = e.data.dedokSes;
  if (m.olay === "kucult") sesKucult();
  else if (m.olay === "baglandi") { ses.kisi = m.kisi; ses.kanal = m.kanal || ses.kanal; ses.sunucu = m.sunucu || ses.sunucu; sesBarCiz(); }
  else if (m.olay === "kisiler") { ses.kisi = m.kisi; sesBarCiz(); }
  else if (m.olay === "durum") { ses.sessiz = m.sessiz; sesBarCiz(); }
  else if (m.olay === "konusan") { const k = m.idler.length > 0; if (k !== ses.konusan) { ses.konusan = k; $("#sesBar")?.classList.toggle("konusuyor", k); } }
  else if (m.olay === "ayrildi") { if (m.neden) sesAc(); else sesKapat(); }
  else if (m.olay === "kapat") sesKapat();
});

// geniş/dar ekran geçişinde düzeni yeniden kur
matchMedia("(min-width: 900px)").addEventListener?.("change", () => { if (token && sekme === "sohbet" && sohbetSekme === "sunucu" && cord.liste && $("#ust").hidden) sunucuPanel(); });
matchMedia("(min-width: 1240px)").addEventListener?.("change", () => { const s = seciliSunucu(); if (s && $("#cordUye")) uyeSutunu(s); });
