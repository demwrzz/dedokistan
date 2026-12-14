// Stres Kuklası 3D — ana oyun
import * as THREE from "three";
import * as C from "cannon-es";
import { odaKur } from "./oda.js";
import { Insan, SURULEN, PARCA_ESLE } from "./insan.js";
import { Isabet, kureGiris } from "./isabet.js";
import { Animasyon } from "./anim.js";
import { Ragdoll, GRUP_DUNYA, GRUP_PARCA, GRUP_KUKLA } from "./fizik.js";
import { Zemin, KanSistemi, Parcacik, Ark, Ses } from "./efekt.js";
import { Organlar, ORGAN_ADI, IYELIK, organMalzemeleri } from "./organ.js";
import { SOZ, SOZ_U, Hafiza, depo, rs } from "./metin.js";

const $ = s => document.querySelector(s);
const URLP = new URLSearchParams(location.search);
const KOK = "v/";
const GOMULU = URLP.has("gomulu");
const MOBIL = /Android|iPhone|iPad|Mobile/i.test(navigator.userAgent);

// ---------------------------------------------------------------- ayarlar (kalıcı)
const ayar = {
  kansiz: URLP.has("kansiz") ? URLP.get("kansiz") === "1" : depo.al("kukla_kansiz") === "1",
  olumsuz: depo.al("k3d_olumsuz") === "1",
  ses: depo.al("kukla_ses") !== "0",
  serbest: depo.al("k3d_serbest") === "1",
  ulti: false,
  agir: false,
  yercekimsiz: false,
  isim: depo.al("kukla_isim") || "",
};
if (URLP.has("kansiz")) depo.koy("kukla_kansiz", ayar.kansiz ? "1" : "0");
const GOR_VARSAYILAN = { cins: "erkek", ten: 0, sac: "sac_kisa", sacRenk: "#3b2a20", kiyafet: "kiyafet_gunluk", goz: "brown", kask: false, zirh: false };
let gor = { ...GOR_VARSAYILAN };
try { Object.assign(gor, JSON.parse(depo.al("k3d_gorunum") || "{}")); } catch {}
if (URLP.get("cins") === "k") gor.cins = "kadin";
const gorKaydet = () => { const { yuzTuval, ...g } = gor; depo.koy("k3d_gorunum", JSON.stringify(g)); };

// ---------------------------------------------------------------- render
const kap = $("#sahne");
const r = new THREE.WebGLRenderer({ antialias: true, powerPreference: "high-performance", preserveDrawingBuffer: URLP.has("test") });
// çözünürlük kare hızına göre ayarlanır (yavaş telefonda düşer, hızlıda yükselir)
const DPR_UST = Math.min(devicePixelRatio || 1, MOBIL ? 1.75 : 2);
let dpr = Math.min(DPR_UST, MOBIL ? 1.25 : 2);
r.setPixelRatio(dpr);
r.setSize(innerWidth, innerHeight);
r.outputColorSpace = THREE.SRGBColorSpace;
r.toneMapping = THREE.ACESFilmicToneMapping; r.toneMappingExposure = 1;
r.shadowMap.enabled = true; r.shadowMap.type = THREE.PCFShadowMap;
kap.appendChild(r.domElement);
// grafik sürücüsü bağlamı kaybederse (arka plan, bellek) sayfayı temiz yeniden aç
r.domElement.addEventListener("webglcontextlost", e => { e.preventDefault(); const y = $("#yukleme"); if (y) { y.style.display = "flex"; const sm = y.querySelector("small"); if (sm) sm.textContent = "Grafik yeniden başlatılıyor…"; } setTimeout(() => location.reload(), 600); });
const sahne = new THREE.Scene();
const kamera = new THREE.PerspectiveCamera(38, innerWidth / innerHeight, .05, 40);
const patlamaIsigi = new THREE.PointLight(0xffa040, 0, 8, 2); sahne.add(patlamaIsigi);
// ULTİ ameliyat masası
const masa = new THREE.Group();
{
  const celik = new THREE.MeshStandardMaterial({ color: 0xb9c0c8, metalness: .9, roughness: .28 });
  const ust = new THREE.Mesh(new THREE.BoxGeometry(.75, .06, 2.1), celik); ust.position.y = .82; ust.castShadow = ust.receiveShadow = true; masa.add(ust);
  for (const [x, z] of [[-.3, -.9], [.3, -.9], [-.3, .9], [.3, .9]]) { const a = new THREE.Mesh(new THREE.CylinderGeometry(.025, .025, .8), celik); a.position.set(x, .4, z); a.castShadow = true; masa.add(a); }
  const lamba = new THREE.SpotLight(0xffffff, 0, 6, .5, .5, 1); lamba.position.set(0, 3, 0); lamba.target.position.set(0, .8, 0); lamba.castShadow = true; masa.add(lamba, lamba.target); masa.userData.lamba = lamba;
  masa.visible = false; sahne.add(masa);
}

// ---------------------------------------------------------------- fizik
const dunya = new C.World({ gravity: new C.Vec3(0, -9.82, 0) });
dunya.solver.iterations = 18; dunya.allowSleep = false;
dunya.defaultContactMaterial.friction = .55; dunya.defaultContactMaterial.restitution = .05;
const zeminG = new C.Body({ mass: 0, collisionFilterGroup: GRUP_DUNYA, collisionFilterMask: GRUP_KUKLA | GRUP_PARCA });
zeminG.addShape(new C.Plane()); zeminG.quaternion.setFromEuler(-Math.PI / 2, 0, 0); dunya.addBody(zeminG);
for (const [x, z, ry] of [[0, -5, 0], [-5, 0, Math.PI / 2], [5, 0, -Math.PI / 2], [0, 5, Math.PI]]) {
  const d = new C.Body({ mass: 0, collisionFilterGroup: GRUP_DUNYA }); d.addShape(new C.Plane()); d.position.set(x, 0, z); d.quaternion.setFromEuler(0, ry, 0); dunya.addBody(d);
}
const masaG = new C.Body({ mass: 0, collisionFilterGroup: GRUP_DUNYA }); masaG.addShape(new C.Box(new C.Vec3(.375, .03, 1.05))); masaG.position.set(0, .82, 0);
// oda: beton, lamba, eşyalar, ortam ışığı
const oda = odaKur(sahne, dunya, r, MOBIL, GRUP_DUNYA);
const zemin = new Zemin(sahne, 10, oda.zeminDoku);
const fareG = new C.Body({ mass: 0, type: C.Body.KINEMATIC, collisionFilterGroup: 0, collisionFilterMask: 0 }); dunya.addBody(fareG);

// ---------------------------------------------------------------- efektler
const kan = new KanSistemi(sahne, zemin);
const pc = new Parcacik(sahne, kamera);
const ark = new Ark(sahne);
const ses = new Ses(); ses.acik = ayar.ses;

// ---------------------------------------------------------------- durum
let varlik = null, insan = null, rag = null, organ = null, isabet = null, anim = null;
let mod = "anim"; // "anim": ayakta, animasyonla; "ragdoll": fizik (düşmüş, sürüklenen, ULTİ)
let animW = null, sakinT = 0;
let D = null; // oyun durumu
const parcalar = []; // kopan parça kopyaları {model, kok(ad)}
const bombalar = [];
let kaskParca = null;

function yeniDurum() {
  return {
    can: 100, olu: false, sersem: 0, puan: 0, kombo: 0, komboT: 0, kafaHasar: 0, kaskCan: 100, zirhCan: 100,
    kesik: {}, kanayan: [], yanma: 0, sok: 0, sokT: 0, ofke: 0, sozSon: {}, bosT: 0, cene: 0, kirp: 3, kirpT: 0, zaman: 0,
    karin: 0, kopanlar: new Set(), sarsinti: 0, nabiz: 72, kanKaybi: 0, organSay: 0,
  };
}

// ---------------------------------------------------------------- yükleme
const yuklemeCubuk = $("#yukleme .cubuk i");
THREE.DefaultLoadingManager.onProgress = (_, y, t) => { yuklemeCubuk.style.width = (y / t * 100) + "%"; };

async function kuklaKur() {
  if (insan) kuklaKaldir();
  D = yeniDurum();
  const yeni = new Insan(sahne, KOK, varlik, gor.cins, gor);
  await yeni.kur();
  insan = yeni;
  if (gor.yuzTuval) insan.giydir(gor);
  rag = new Ragdoll(dunya, insan);
  if (ayar.ulti) {
    const q = new THREE.Quaternion().setFromEuler(new THREE.Euler(-Math.PI / 2, 0, 0));
    rag.kur(new THREE.Vector3(0, .86 + .11, .82), q);
    rag.kas = .5; rag.destek = 0;
    kayislar();
  } else {
    rag.kur(new THREE.Vector3(0, 0, 0));
    rag.kas = .4; rag.destek = 0;
  }
  anim = new Animasyon(insan);
  mod = ayar.ulti || ayar.serbest ? "ragdoll" : "anim";
  if (mod === "anim") { animW = anim.hesapla(1 / 60, kamera.position, yerelOzel); kinematikSur(animW, 0); }
  organ = new Organlar(sahne, dunya, rag);
  isabet = new Isabet(ad => PARCA_ESLE[ad] || sa(ad));
  for (const m of [...Object.values(insan.mesh), insan.kask, insan.zirh]) isabet.bolum(m);
  insanSur();
  await isit();
  arayuzGuncelle();
}
// ilk kullanımda shader derlemesi (karın açma, kopma, bomba...) takılma yapmasın: hepsini baştan derle
async function isit() {
  const grup = new THREE.Group(); grup.position.set(0, -20, 0);
  const geo = new THREE.SphereGeometry(.01, 4, 3);
  for (const m of [gudukMalz, karinIcMalz, bombaMalz, fitilMalz, roketMalz, ...Object.values(okMalz), ...organMalzemeleri()]) grup.add(new THREE.Mesh(geo, m));
  sahne.add(grup);
  const eski = [insan.kask.visible, insan.zirh.visible, ark.l.visible];
  insan.kask.visible = insan.zirh.visible = ark.l.visible = true;
  try { await (r.compileAsync ? r.compileAsync(sahne, kamera) : r.compile(sahne, kamera)); } catch {}
  [insan.kask.visible, insan.zirh.visible, ark.l.visible] = eski;
  sahne.remove(grup);
}
let kayisListe = [];
function kayislar() {
  for (const k of kayisListe) dunya.removeConstraint(k);
  kayisListe = [];
  for (const ad of ["el_L", "el_R", "ayak_L", "ayak_R", "kalca"]) {
    const g = rag.p[ad].govde;
    const sabit = new C.Body({ mass: 0, collisionFilterGroup: 0 }); sabit.position.copy(g.position); dunya.addBody(sabit);
    const k = new C.PointToPointConstraint(g, new C.Vec3(0, 0, 0), sabit, new C.Vec3(0, 0, 0), ad === "kalca" ? 300 : 120);
    dunya.addConstraint(k); kayisListe.push(k);
  }
}
function kuklaKaldir() {
  for (const k of kayisListe) dunya.removeConstraint(k); kayisListe = [];
  organ?.kaldir(); rag?.kaldir(); insan?.yokEt();
  organ = null; rag = null; insan = null;
  for (const k in ataOnbellek) delete ataOnbellek[k];
  parcalar.length = 0;
  if (kaskParca) { sahne.remove(kaskParca.m); dunya.removeBody(kaskParca.g); kaskParca = null; }
  for (const b of bombalar) { sahne.remove(b.m); dunya.removeBody(b.g); } bombalar.length = 0;
  birak();
  kan.temizle(); pc.temizle(); zemin.temizle();
  okTemizle(); roketTemizle();
  gudukTemizle();
}

// ---------------------------------------------------------------- iskelet sürme
const yerelOzel = {}; // yüz kemikleri için anlık yerel matrisler
function yuzKemikleri(dt) {
  const R = insan.dinlenme, mk = (ad, rx, ry = 0, rz = 0) => {
    yerelOzel[ad] = R[ad].yerel.clone().multiply(new THREE.Matrix4().makeRotationFromEuler(new THREE.Euler(rx, ry, rz)));
  };
  // çene: acı/çığlıkta açılır, ölünce gevşer
  const ceneHedef = D.olu ? .22 : Math.min(.45, D.cene);
  D.ceneA = (D.ceneA || 0) + (ceneHedef - (D.ceneA || 0)) * Math.min(1, dt * 14);
  mk("cene", D.ceneA * .9);
  D.cene = Math.max(0, D.cene - dt * .9);
  // göz kırpma / ölünce kapanma
  D.kirpT -= dt; if (D.kirpT < 0) { D.kirpT = 2 + Math.random() * 4; D.kirp = .12; }
  D.kirp = Math.max(0, D.kirp - dt);
  const kapali = D.olu ? .85 : D.sersem > 0 ? .55 : D.kirp > 0 ? 1 : D.sok > 0 ? (Math.random() < .5 ? 1 : 0) : 0;
  D.kapakA = (D.kapakA || 0) + (kapali - (D.kapakA || 0)) * Math.min(1, dt * 25);
  mk("kapak_L", D.kapakA * .55); mk("kapak_R", D.kapakA * .55);
  mk("altkapak_L", -D.kapakA * .12); mk("altkapak_R", -D.kapakA * .12);
  // gözler kameraya bakar (yaşıyorsa)
  const kafaB = insan.kemik.kafa;
  if (!D.olu && D.sersem <= 0 && kafaB) {
    const ters = kafaB.matrixWorld.clone().invert();
    const hedef = kamera.position.clone().applyMatrix4(ters).normalize();
    const yaw = Math.max(-.45, Math.min(.45, Math.atan2(hedef.x, hedef.z))), pitch = Math.max(-.3, Math.min(.3, Math.atan2(hedef.y - .05, hedef.z)));
    D.gozY = (D.gozY || 0) + (yaw - (D.gozY || 0)) * Math.min(1, dt * 8); D.gozP = (D.gozP || 0) + (pitch - (D.gozP || 0)) * Math.min(1, dt * 8);
  } else if (D.olu) { D.gozY *= .95; D.gozP = (D.gozP || 0) * .95 + .2 * .05; }
  for (const ad of ["goz_L", "goz_R"]) {
    const dun = R.kafa.dunya.clone().invert().multiply(R[ad].dunya); // gözün kafa uzayındaki dinlenme yönelimi
    const qd = new THREE.Quaternion().setFromRotationMatrix(dun);
    const don = new THREE.Quaternion().setFromEuler(new THREE.Euler(-(D.gozP || 0), D.gozY || 0, 0, "YXZ"));
    const qh = don.multiply(qd); // kafa uzayında hedef
    const yerelQ = qd.clone().invert().multiply(qh);
    yerelOzel[ad] = R[ad].yerel.clone().multiply(new THREE.Matrix4().makeRotationFromQuaternion(yerelQ));
  }
}

function kokKopuk(ad) { // ad (sürülen) parçasının bağlı olduğu ilk kopuk ata (kendisi dahil)
  let p = rag.p[ad];
  while (p) { if (p.kopuk) return p.ad; p = rag.p[p.ebeveyn]; }
  return null;
}
function suruluAta(ad) { // kemiğin en yakın sürülen atası (kendisi dahil)
  let b = insan.kemik[ad];
  while (b && !rag.p[b.name]) b = b.parent;
  return b ? b.name : "kalca";
}
const ataOnbellek = {};
const sa = ad => (ataOnbellek[ad] ??= suruluAta(ad));
function insanSur() {
  const kemikler = insan.kemik;
  const W = mod === "anim" ? animW : null;
  rag.sur(insan.model, kemikler, insan.dinlenme, {
    gizli: ad => !!kokKopuk(sa(ad)),
    gizliNokta: ad => rag.eklemNoktasi(kokKopuk(sa(ad))),
    yerel: ad => yerelOzel[ad],
    dunya: W ? (ad => W[ad]) : null,
  });
  for (const pr of parcalar) {
    const alt = new Set(rag.altAgac(pr.kok));
    const km = {}; pr.model.traverse(o => { if (o.isBone) km[o.name] = o; });
    rag.sur(pr.model, km, insan.dinlenme, {
      gizli: ad => !alt.has(sa(ad)) || (kokKopuk(sa(ad)) !== pr.kok),
      gizliNokta: () => rag.eklemNoktasi(pr.kok, true),
      yerel: ad => (pr.kok === "kafa" ? yerelOzel[ad] : null),
    });
  }
}

// ---------------------------------------------------------------- animasyon <-> fizik
// ayaktayken gövdeler animasyonu izler (kinematik); düşünce serbest kalır (ragdoll)
const _kp = new THREE.Vector3(), _kq = new THREE.Quaternion(), _ks = new THREE.Vector3(), _km = new THREE.Matrix4(), _kq2 = new THREE.Quaternion();
function kinematikSur(W, dt) {
  for (const ad in rag.p) {
    const p = rag.p[ad]; if (kokKopuk(ad)) continue;
    const g = p.govde; if (g.type === C.Body.STATIC) continue;
    p.ofsetTers ||= p.ofset.clone().invert();
    _km.multiplyMatrices(W[ad], p.ofsetTers).decompose(_kp, _kq, _ks);
    if (g.type !== C.Body.KINEMATIC) { g.type = C.Body.KINEMATIC; g.velocity.set(0, 0, 0); g.angularVelocity.set(0, 0, 0); p.onceki = null; }
    if (dt > 0 && p.onceki) {
      const o = p.onceki;
      g.velocity.set((_kp.x - o.p.x) / dt, (_kp.y - o.p.y) / dt, (_kp.z - o.p.z) / dt);
      _kq2.copy(o.q).invert().premultiply(_kq); if (_kq2.w < 0) { _kq2.x = -_kq2.x; _kq2.y = -_kq2.y; _kq2.z = -_kq2.z; _kq2.w = -_kq2.w; }
      const aci = 2 * Math.acos(Math.min(1, _kq2.w)), sn = Math.sqrt(Math.max(1e-9, 1 - _kq2.w * _kq2.w));
      g.angularVelocity.set(_kq2.x / sn * aci / dt, _kq2.y / sn * aci / dt, _kq2.z / sn * aci / dt);
    }
    p.onceki ||= { p: new THREE.Vector3(), q: new THREE.Quaternion() };
    p.onceki.p.copy(_kp); p.onceki.q.copy(_kq);
    g.position.set(_kp.x, _kp.y, _kp.z); g.quaternion.set(_kq.x, _kq.y, _kq.z, _kq.w);
    g.aabbNeedsUpdate = true;
  }
}
// ayakta animasyondan fiziğe: kukla yere yığılır
function devril() {
  if (mod === "ragdoll" || !rag) return;
  mod = "ragdoll"; anim.kalk = null; sakinT = 0;
  for (const ad in rag.p) {
    const p = rag.p[ad], g = p.govde; if (g.type !== C.Body.KINEMATIC) continue;
    g.type = C.Body.DYNAMIC; g.velocity.scale(.6, g.velocity); g.angularVelocity.scale(.5, g.angularVelocity); g.wakeUp(); p.onceki = null;
  }
  // kaslar düştüğü andaki pozu tutmaya çalışır, gevşer
  for (const ad in rag.p) { const p = rag.p[ad]; if (!p.ebeveyn || !p.eklem) continue; rag.p[p.ebeveyn].govde.quaternion.conjugate().mult(p.govde.quaternion, p.gorelQ); }
  rag.kas = D.olu ? 0 : .32;
  D.sersem = Math.max(D.sersem, D.olu ? 0 : 1.2);
}
function kalkabilirMi() {
  return !D.olu && !ayar.ulti && !ayar.serbest && !ayar.yercekimsiz && !tut && D.sersem <= 0 &&
    !["kalca", "uyluk_L", "uyluk_R", "baldir_L", "baldir_R", "ayak_L", "ayak_R", "kafa"].some(a => kokKopuk(a)) && rag.p.kafa.govde.type !== C.Body.STATIC;
}
function kalkBaslat() {
  const kal = rag.p.kalca.govde, kaf = rag.p.kafa.govde;
  const on = kal.quaternion.vmult(new C.Vec3(0, 0, 1));
  const bas = new THREE.Vector3(kaf.position.x - kal.position.x, 0, kaf.position.z - kal.position.z);
  let f;
  if (bas.length() < .15) f = new THREE.Vector3(on.x, 0, on.z);
  else f = on.y > 0 ? bas.clone().negate() : bas.clone();
  if (f.lengthSq() < 1e-4) f.set(0, 0, 1);
  f.normalize();
  const x = Math.max(-3.4, Math.min(3.4, kal.position.x + f.x * .15)), z = Math.max(-3.4, Math.min(3.4, kal.position.z + f.z * .15));
  anim.kokAyarla(x, z, Math.atan2(f.x, f.z));
  const M = {}; for (const ad of anim.sira) M[ad] = insan.kemik[ad].matrixWorld.clone();
  anim.kalkBasla(M, 1.7);
  mod = "anim"; rag.kas = .4;
  for (const ad in rag.p) rag.p[ad].onceki = null;
  konus("kalk");
}
// ayaktayken vuruşa tepki; çok güçlüyse ya da denge biterse düşer
function tepkiVer(ad, yon, guc, dusur = false) {
  if (mod !== "anim") return false;
  D.denge = (D.denge || 0) + guc * .12;
  if (dusur || D.denge > 1.15) { devril(); return true; }
  const bolge = ad === "kafa" ? "kafa" : ad?.includes("kol") || ad?.includes("el_") ? (ad.endsWith("_L") ? "kol_L" : "kol_R") : "govde";
  anim.tepki(yon, guc, bolge);
  return false;
}

// ---------------------------------------------------------------- güdük (kopma yüzeyi) — et, yağ ve kemik kesiti
const gudukDoku = (() => {
  const c = document.createElement("canvas"); c.width = c.height = 256; const x = c.getContext("2d");
  const g = x.createRadialGradient(128, 128, 10, 128, 128, 128);
  g.addColorStop(0, "#4a0408"); g.addColorStop(.72, "#6a0a10"); g.addColorStop(.84, "#7a1016"); g.addColorStop(.88, "#d8b878"); g.addColorStop(.95, "#c9a060"); g.addColorStop(1, "#a86a58");
  x.fillStyle = g; x.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 500; i++) { x.fillStyle = `rgba(${150 + Math.random() * 60},${Math.random() * 30},${Math.random() * 30},${Math.random() * .3})`; x.beginPath(); x.arc(128 + (Math.random() - .5) * 170, 128 + (Math.random() - .5) * 170, Math.random() * 7, 0, 7); x.fill(); }
  x.fillStyle = "#efe6d4"; x.beginPath(); x.arc(128 + 8, 128 - 6, 26, 0, 7); x.fill();
  x.fillStyle = "#c9b9a0"; x.beginPath(); x.arc(128 + 8, 128 - 6, 13, 0, 7); x.fill();
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
})();
const gudukMalz = new THREE.MeshPhysicalMaterial({ map: gudukDoku, roughness: .3, clearcoat: .8, clearcoatRoughness: .2 });
const gudukler = [];
const karinIcGeo = new THREE.SphereGeometry(1, 24, 16, 0, Math.PI * 2, 0, Math.PI / 2);
const karinIcMalz = new THREE.MeshPhysicalMaterial({ color: 0x3a0306, roughness: .3, clearcoat: .8, side: THREE.BackSide });
function gudukEkle(ad, cocuktan) {
  const p = rag.p[ad], gov = cocuktan ? p.govde : rag.p[p.ebeveyn].govde, piv = cocuktan ? p.pivotB : p.pivotA;
  const rr = (p.govde.yaricap || .07) * (ad === "kafa" ? 1.1 : 1.05);
  const m = new THREE.Mesh(new THREE.CircleGeometry(rr * (ad === "kafa" ? .8 : 1), 20), gudukMalz);
  m.castShadow = true; sahne.add(m);
  // normal: çocuğun dinlenme yönü (ebeveyn yerelinde), çocuk tarafında ters
  const yon = new THREE.Vector3(0, 1, 0).applyQuaternion(p.dinlenmeQ);
  const yerelYon = cocuktan ? new THREE.Vector3(0, -1, 0) : (() => { const q = gov.quaternion; const ters = new THREE.Quaternion(q.x, q.y, q.z, q.w).invert(); return yon.clone().applyQuaternion(ters); })();
  gudukler.push({ m, gov, piv: new THREE.Vector3(piv.x, piv.y, piv.z), yerelYon, t: 0, ad });
}
function gudukSur(dt) {
  for (const g of gudukler) {
    const q = new THREE.Quaternion(g.gov.quaternion.x, g.gov.quaternion.y, g.gov.quaternion.z, g.gov.quaternion.w);
    const n = g.yerelYon.clone().applyQuaternion(q);
    g.m.position.copy(g.piv).applyQuaternion(q).add(new THREE.Vector3(g.gov.position.x, g.gov.position.y, g.gov.position.z)).addScaledVector(n, .004);
    g.m.quaternion.setFromUnitVectors(new THREE.Vector3(0, 0, 1), n);
    g.t += dt;
    // fışkıran kan (ilk saniyeler, nabızla)
    if (!ayar.kansiz && g.t < 7 && !D.olu || (!ayar.kansiz && g.t < 2.5)) {
      const nab = Math.sin(g.t * 8) > .3 ? 1 : .25;
      if (Math.random() < .9 * nab) kan.pus(g.m.position, n, 2, 1.6 * nab * Math.max(.2, 1 - g.t / 7), .007);
    }
  }
}
const takipciler = []; // fizik gövdesini izleyen süs nesneleri (karın boşluğu vb.)
function takipSur() {
  for (const t of takipciler) {
    const g = t.gov, q = new THREE.Quaternion(g.quaternion.x, g.quaternion.y, g.quaternion.z, g.quaternion.w);
    t.m.position.copy(t.poz).applyQuaternion(q).add(new THREE.Vector3(g.position.x, g.position.y, g.position.z));
    t.m.quaternion.copy(q).multiply(t.q); t.m.scale.copy(t.olcek);
  }
}
function gudukTemizle() {
  for (const t of takipciler) sahne.remove(t.m); takipciler.length = 0; for (const g of gudukler) sahne.remove(g.m); gudukler.length = 0; }

// ---------------------------------------------------------------- kopma
const KOPABILIR = new Set(["kafa", "kol_L", "onkol_L", "el_L", "kol_R", "onkol_R", "el_R", "uyluk_L", "baldir_L", "ayak_L", "uyluk_R", "baldir_R", "ayak_R"]);
function kopar(ad, sebep) {
  if (ayar.kansiz || !KOPABILIR.has(ad) || kokKopuk(ad)) return false;
  if (!rag.kop(ad)) return false;
  const model = insan.kopya();
  altGeometri(model, new Set(rag.altAgac(ad)));
  parcalar.push({ model, kok: ad });
  gudukEkle(ad, false); gudukEkle(ad, true);
  const n = rag.eklemNoktasi(ad, true);
  kan.pus(n, new THREE.Vector3(0, 1, 0), 60, 3);
  pc.et(n, 10, 2.5);
  zemin.leke(n.x, n.z, .18);
  ses.cal("kemik"); ses.cal("fiskir");
  D.kopanlar.add(ad);
  Hafiza.olay(ad === "kafa" ? "kafa" : "uzuv");
  puanEkle(ad === "kafa" ? 120 : 60, sebep);
  hasarVer(ad === "kafa" ? 999 : ad.startsWith("uyluk") || ad.startsWith("kol") ? 28 : 16, true);
  if (ad === "kafa") { olumIlan(true); }
  else if (!D.olu) konus(ad.includes("ayak") || ad.includes("baldir") || ad.includes("uyluk") ? "bacakKop" : "kolKop", 1);
  // bacak ya da kafa koptu: ayakta duramaz; kol koptuysa sendeler
  if (["uyluk", "baldir", "ayak", "kafa"].some(k => ad.startsWith(k))) { devril(); D.sersem = 999; }
  else tepkiVer(ad.replace("onkol", "kol").replace("el_", "kol_"), new THREE.Vector3(ad.endsWith("_L") ? 1 : -1, 0, 0), 2.2);
  return true;
}
// kopan parçanın kopyası yalnızca kendi üçgenlerini çizsin (bütün vücudu yeniden çizmek ağırdı)
function altGeometri(model, alt) {
  model.traverse(o => {
    if (!o.isSkinnedMesh) return;
    const b = isabet.bolum(o), g = o.geometry, I = g.index ? g.index.array : null;
    let n = 0; for (const k of alt) if (b[k]) n += b[k].length;
    if (!n || !I) { o.visible = !!n; return; }
    const idx = new (g.attributes.position.count > 65535 ? Uint32Array : Uint16Array)(n * 3); let j = 0;
    for (const k of alt) { const l = b[k]; if (!l) continue; for (let q = 0; q < l.length; q++) { const t = l[q] * 3; idx[j++] = I[t]; idx[j++] = I[t + 1]; idx[j++] = I[t + 2]; } }
    const g2 = new THREE.BufferGeometry();
    for (const k in g.attributes) g2.setAttribute(k, g.attributes[k]);
    g2.setIndex(new THREE.BufferAttribute(idx, 1));
    g2.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 100);
    o.geometry = g2;
  });
}
function kafaPatlat() {
  if (ayar.kansiz || kokKopuk("kafa")) return;
  const p = new THREE.Vector3().setFromMatrixPosition(insan.kemik.kafa.matrixWorld).add(new THREE.Vector3(0, .1, 0));
  kopar("kafa", "KAFA PATLADI");
  // kopan kafa parçası görünmez olur: yerine et parçaları ve beyin
  const pr = parcalar[parcalar.length - 1]; if (pr) { pr.model.visible = false; pr.gizli = true; }
  for (const g of gudukler) if (g.ad === "kafa" && g.gov === rag.p.kafa.govde) g.m.visible = false;
  rag.p.kafa.govde.collisionFilterMask = 0; rag.p.kafa.govde.position.y = -5; rag.p.kafa.govde.mass = 0; rag.p.kafa.govde.type = C.Body.STATIC;
  pc.et(p, 40, 5);
  kan.pus(p, new THREE.Vector3(0, 1, 0), 140, 4.5, .01);
  for (let i = 0; i < 8; i++) zemin.leke(p.x + (Math.random() - .5) * 1.6, p.z + (Math.random() - .5) * 1.6, .1 + Math.random() * .15);
  ses.cal("patlama", .5);
  D.sarsinti = .5; flas("#ff2020", .35); killCam();
}

// ---------------------------------------------------------------- can, ölüm, konuşma
function hasarVer(x, sessiz) {
  if (D.olu) return;
  D.can -= x;
  D.cene = Math.min(.5, D.cene + x / 40);
  if (D.can <= 0) {
    if (ayar.olumsuz && !kokKopuk("kafa")) { D.can = 1; if (!sessiz && Math.random() < .3) konus("kalk", 0); }
    else olumIlan(false);
  }
}
function olumIlan(ani) {
  if (D.olu) return;
  D.olu = true; D.can = 0; devril(); rag.kas = 0; rag.destek = 0; killCam();
  Hafiza.olay("olum");
  if (!ani && !kokKopuk("kafa")) konus("olum", 2);
  puanEkle(100, "ÖLDÜ");
}
let balonT = 0;
function konus(tur, onc = 0, ozel) {
  if (D.olu && tur !== "olum") return;
  if (ayar.ulti && tur === "bicak") tur = "nester";
  let liste = (ayar.ulti && SOZ_U[tur]) || SOZ[tur];
  if (liste && !Array.isArray(liste)) liste = liste[{ kalp: "kalp", ciger: "karaciger", mide: "mide", bobrek: "bobrek", bagirsak: "ince" }[D.organAd]] || SOZ[tur];
  if (!liste && !ozel) return;
  const z = D.zaman;
  if (!ozel && z - (D.sozSon[tur] ?? -99) < (onc ? 1.2 : 3.5)) return;
  if (!ozel && balonT > 0 && !onc) return;
  D.sozSon[tur] = z;
  let m = ozel || rs(liste);
  m = m.replace("{O}", D.organAd ? ORGAN_ADI[D.organAd][0] + ORGAN_ADI[D.organAd].slice(1).toLocaleLowerCase("tr") : "").replace("{o}", D.organAd ? IYELIK[D.organAd] : "");
  const b = $("#balon"); b.textContent = m; b.style.opacity = 1;
  balonT = 1.6 + m.length * .06; D.bosT = 0;
  if (ayar.ses && window.speechSynthesis) {
    try {
      speechSynthesis.cancel();
      const u = new SpeechSynthesisUtterance(m); u.lang = "tr-TR"; u.rate = 1.08; u.pitch = gor.cins === "kadin" ? 1.25 : .85;
      const v = speechSynthesis.getVoices().find(v => /^tr/i.test(v.lang)); if (v) u.voice = v;
      speechSynthesis.speak(u);
    } catch {}
  }
}
function puanEkle(n, yazi) {
  D.puan += n; D.kombo++; D.komboT = 1.6;
  if (yazi) durumYaz(yazi);
}
let durumT = 0;
function durumYaz(y) { $("#durum").textContent = y; durumT = 2; }
function flas(renk = "#fff", a = .6) { const f = $("#flas"); f.style.background = renk; f.style.transition = "none"; f.style.opacity = a; requestAnimationFrame(() => { f.style.transition = "opacity .35s"; f.style.opacity = 0; }); }

// ---------------------------------------------------------------- kanama
function kanamaEkle(ad, noktaD, normalD, siddet) {
  if (ayar.kansiz) return;
  const g = rag.p[ad]?.govde; if (!g) return;
  const yerel = g.pointToLocalFrame(new C.Vec3(noktaD.x, noktaD.y, noktaD.z));
  const n = g.vectorToLocalFrame(new C.Vec3(normalD.x, normalD.y, normalD.z));
  D.kanayan.push({ g, yerel, n, siddet, t: 0 });
  if (D.kanayan.length > 40) D.kanayan.shift();
}
function kanamaAdim(dt) {
  for (let i = D.kanayan.length - 1; i >= 0; i--) {
    const k = D.kanayan[i]; k.t += dt;
    const omur = 6 + k.siddet * 6; if (k.t > omur) { D.kanayan.splice(i, 1); continue; }
    const s = k.siddet * (1 - k.t / omur) * (D.olu ? .4 : 1);
    if (Math.random() < s * dt * 30) {
      const p = k.g.pointToWorldFrame(k.yerel), n = k.g.vectorToWorldFrame(k.n);
      kan.pus(new THREE.Vector3(p.x, p.y, p.z), new THREE.Vector3(n.x, n.y, n.z), 1, .25 + s * .6, .006);
    }
    if (!D.olu) { D.kanKaybi += s * dt; if (s > .3) hasarVer(s * dt * 1.2, true); }
  }
}

// ---------------------------------------------------------------- seçim (raycast)
const ray = new THREE.Raycaster();
const fare = new THREE.Vector2();
const ATLA = new Set(["gozler", "kirpik", "kaslar", "disler", "dil"]);
function anaMeshler() {
  const l = [];
  for (const ad in insan.mesh) { const m = insan.mesh[ad]; if (m.visible && !ATLA.has(ad)) l.push(m); }
  if (insan.kask.visible) l.push(insan.kask);
  if (insan.zirh.visible) l.push(insan.zirh);
  return l;
}
function parcaMeshler(pr) {
  if (!pr.meshler) { pr.meshler = []; pr.model.traverse(o => { if (o.isSkinnedMesh && o.visible && !ATLA.has(o.name)) pr.meshler.push(o); }); }
  return pr.meshler;
}
// insana (ve kopan parçalarına) hızlı ışın: yalnızca ışının geçtiği parçaların üçgenleri
const _gp = new THREE.Vector3();
function insanaAt(r_, enUzak = Infinity, filtre = null) {
  const adaylar = [];
  for (const ad in rag.p) {
    const g = rag.p[ad].govde; if (g.type === C.Body.STATIC) continue;
    const t = kureGiris(r_, _gp.set(g.position.x, g.position.y, g.position.z), g.boundingRadius + (ad === "kafa" ? .14 : .1));
    if (t !== null && t < enUzak) adaylar.push({ t, ad });
  }
  adaylar.sort((a, b) => a.t - b.t);
  let en = null;
  for (const { t, ad } of adaylar) {
    const sinir = en ? en.distance : enUzak;
    if (t > sinir) break;
    const kk = kokKopuk(ad);
    let ml;
    if (!kk) ml = anaMeshler();
    else { const pr = parcalar.find(p => p.kok === kk && !p.gizli); if (!pr) continue; ml = parcaMeshler(pr); }
    if (filtre) ml = ml.filter(filtre);
    const h = isabet.at(r_, ml.map(mesh => ({ mesh, parcalar: [ad] })), sinir);
    if (h) en = h;
  }
  return en;
}
function vur(x, y) {
  const b = r.domElement.getBoundingClientRect();
  fare.set((x - b.left) / b.width * 2 - 1, -((y - b.top) / b.height) * 2 + 1);
  ray.setFromCamera(fare, kamera);
  // organlar ve düşen kask: basit (iskeletsiz) nesneler
  const diger = [];
  if (organ) diger.push(...organ.meshler());
  if (kaskParca) diger.push(kaskParca.m);
  const ho = diger.length ? ray.intersectObjects(diger, false)[0] : null;
  const hi = insanaAt(ray.ray, ho ? ho.distance : Infinity);
  if (ho && (!hi || ho.distance <= hi.distance)) {
    ho.normal = ho.face ? ho.face.normal.clone().transformDirection(ho.object.matrixWorld) : new THREE.Vector3(0, 0, 1);
    if (ho.object.userData.organ) return { tur: "organ", hit: ho, organ: ho.object.userData.organ };
    return { tur: "kask", hit: ho };
  }
  if (!hi) return null;
  const o = hi.object;
  if (o === insan.kask) return { tur: "kaskU", hit: hi, ad: "kafa" };
  if (o === insan.zirh) return { tur: "zirh", hit: hi, ad: hi.ad };
  return { tur: "insan", hit: hi, ad: hi.ad, deri: o.name === "govde", kiyafet: o.name.startsWith("kiyafet") || o.name === "ayakkabi", sac: o.name.startsWith("sac") };
}
const zeminDuzlem = new THREE.Plane(new THREE.Vector3(0, 1, 0), 0);
function zemineVur() { const p = new THREE.Vector3(); return ray.ray.intersectPlane(zeminDuzlem, p) ? p : null; }

// UV'ye boyama: deriye veya kıyafete
function boya(v, fn) {
  if (!v?.hit?.uv) return;
  const u = v.hit.uv;
  if (v.deri) fn(insan.hasar, u.x, u.y);
  else if (v.kiyafet) fn(insan.kiyafetHasar, u.x, u.y);
}
// kıyafet vurulduğunda alttaki deriyi de bul (kan için)
function deriUv(v) {
  if (v.deri) return v.hit.uv;
  const h = insanaAt(ray.ray, Infinity, m => m.name === "govde");
  return h ? h.uv : null;
}

// ---------------------------------------------------------------- aletler
const ALETLER = [
  ["el", "✋", "Tut", "Sürükle, fırlat. Dokun: tokat. Açık karından organ çek"],
  ["bicak", "🔪", "Bıçak", "Kaydır: kes, dokun: sapla"],
  ["testere", "🪚", "Testere", "Basılı tut ve gezdir: biç"],
  ["balyoz", "🔨", "Balyoz", "Dokun: ez, kır"],
  ["tabanca", "🔫", "Tabanca", "Dokun: ateş et"],
  ["bomba", "💣", "Bomba", "Dokun: bomba bırak"],
  ["alev", "🔥", "Alev", "Basılı tut: yak"],
  ["sok", "⚡", "Şok", "Basılı tut: elektrik ver"],
  ["sopa", "🏏", "Sopa", "Dokun: savur, yere ser"],
  ["pompali", "💥", "Pompalı", "Dokun: saçma at"],
  ["ok", "🏹", "Yay", "Dokun: ok at, saplanır"],
  ["roket", "🚀", "Roket", "Dokun: roket fırlat"],
];
let alet = "el";
function aletCiz() {
  $("#aletler").innerHTML = ALETLER.map(([k, e, a]) => `<button class="alet ${k === alet ? "secili" : ""}" data-a="${k}"><span>${e}</span>${a}</button>`).join("");
  $("#ipucu").textContent = ALETLER.find(a => a[0] === alet)[3];
  document.querySelectorAll("[data-a]").forEach(b => b.onclick = () => { alet = b.dataset.a; if (alet !== "el") Hafiza.alet(ALETLER.find(a => a[0] === alet)[2]); aletCiz(); });
}

// tutma
let tut = null; // {govde, kisit, mesafe, organ}
function tutBasla(v, x, y) {
  let govde, organO = null;
  const p = v.hit.point;
  if (v.tur === "organ") {
    organO = v.organ;
    if (organO.zincir) { let en = null, ed = 9; for (const z of organO.zincir) { const d = p.distanceTo(new THREE.Vector3(z.g.position.x, z.g.position.y, z.g.position.z)); if (d < ed) { ed = d; en = z.g; } } govde = en; }
    else govde = organO.g;
  } else if (v.tur === "kask") govde = kaskParca.g;
  else govde = rag.p[v.ad]?.govde;
  if (!govde) return;
  fareG.position.set(p.x, p.y, p.z);
  const yerel = govde.pointToLocalFrame(new C.Vec3(p.x, p.y, p.z));
  const kisit = new C.PointToPointConstraint(govde, yerel, fareG, new C.Vec3(0, 0, 0), organO ? 60 : 900);
  dunya.addConstraint(kisit);
  tut = { govde, kisit, mesafe: kamera.position.distanceTo(p), organ: organO, x0: x, y0: y, t: 0, ad: v.ad, hareket: 0 };
  tut.kukla = !organO && v.tur !== "kask";
}
function tutSur(x, y) {
  if (!tut) return;
  const b = r.domElement.getBoundingClientRect();
  fare.set((x - b.left) / b.width * 2 - 1, -((y - b.top) / b.height) * 2 + 1);
  ray.setFromCamera(fare, kamera);
  const p = ray.ray.at(tut.mesafe, new THREE.Vector3());
  p.y = Math.max(.03, p.y);
  fareG.position.set(p.x, p.y, p.z);
  tut.hareket += Math.hypot(x - tut.x0, y - tut.y0); tut.x0 = x; tut.y0 = y;
  if (tut.kukla && !tut.kaldirdi && (tut.hareket > 14 || tut.t > .25)) { tut.kaldirdi = true; if (!ayar.ulti) { devril(); D.sersem = Math.max(D.sersem, .6); } konus("tut"); }
  if (tut.organ && organ.cek(tut.organ)) {
    D.organAd = tut.organ.ad; D.organSay++;
    Hafiza.olay("organ"); puanEkle(80, ORGAN_ADI[tut.organ.ad] + " ALINDI");
    konus(tut.organ.ad === "bagirsak" ? "bagirsak" : "organKop", 1);
    hasarVer(tut.organ.ad === "kalp" ? 999 : 25);
    if (!ayar.kansiz) { const gp = tut.govde.position; kan.pus(new THREE.Vector3(gp.x, gp.y, gp.z), new THREE.Vector3(0, 1, 0), 30, 2); }
  } else if (tut.organ && Math.random() < .02) { D.organAd = tut.organ.ad; konus("organ"); }
}
function birak() {
  if (!tut) return;
  dunya.removeConstraint(tut.kisit);
  const t = tut; tut = null;
  if (t.organ || !rag) return;
  const v = t.govde.velocity.length();
  if (v > 4) { konus("firlat", 1); puanEkle(10, "FIRLATILDI"); D.sersem = Math.max(D.sersem, 2.2); }
}

// tokat / darbe
function darbe(v, guc, tur) {
  const p = v.hit.point, n = v.hit.normal.clone();
  const yon = ray.ray.direction.clone();
  const ad = v.ad || "gogus";
  // kask/zırh koruması
  if (v.tur === "kaskU" || (ad === "kafa" && insan.kask.visible && v.hit.point.y > insan.kemik.goz_L.getWorldPosition(new THREE.Vector3()).y + .02)) {
    ses.cal("metal"); pc.kivilcim(p, 12, 2);
    D.kaskCan -= tur === "tabanca" || tur === "ok" ? 34 : tur === "pompali" ? 12 : 26; itVur("kafa", yon, guc * .5, p, tur === "balyoz");
    if (D.kaskCan <= 0) kaskUcur(yon); else konus("kask");
    puanEkle(5); return "kask";
  }
  if (v.tur === "zirh" || (insan.zirh.visible && ["gogus", "karin"].includes(ad) && ["tabanca", "pompali", "ok"].includes(tur))) {
    ses.cal("metal"); pc.kivilcim(p, 14, 2.5);
    D.zirhCan -= tur === "tabanca" ? 20 : tur === "pompali" ? 6 : 14; itVur(ad, yon, guc * .6, p, tur === "balyoz");
    if (D.zirhCan <= 0) zirhKir(p); else konus("zirh");
    puanEkle(5); return "zirh";
  }
  itVur(ad, yon, guc, p, tur === "balyoz" || tur === "sopa" || tur === "pompali" || (tur === "tabanca" && /uyluk|baldir|ayak/.test(ad)));
  return n;
}
// ayaktaysa animasyon tepkisi (gerekirse düşer), yerdeyse fizik itkisi
function itVur(ad, yon, guc, p, dusur) {
  D.sonDarbe = 0;
  if (mod === "anim" && !tepkiVer(ad, yon, guc / 6, dusur)) return;
  rag.itki(ad, yon.clone().multiplyScalar(guc), p);
}
function kaskUcur(yon) {
  insan.kask.visible = false; gor.kask = false;
  const kafa = insan.kemik.kafa;
  const geo = insan.kask.geometry.clone();
  // bağlama pozundaki geometriyi kafanın anlık dünya dönüşümüne taşı
  const i = insan.iskelet.bones.indexOf(kafa);
  const M = kafa.matrixWorld.clone().multiply(insan.iskelet.boneInverses[i]);
  geo.deleteAttribute("skinIndex"); geo.deleteAttribute("skinWeight");
  const m = new THREE.Mesh(geo, insan.kask.material); m.castShadow = true; m.matrixAutoUpdate = false;
  sahne.add(m);
  const mp = new THREE.Vector3().setFromMatrixPosition(kafa.matrixWorld).add(new THREE.Vector3(0, .1, 0));
  const g = new C.Body({ mass: 1.2, collisionFilterGroup: GRUP_PARCA, collisionFilterMask: GRUP_DUNYA | GRUP_PARCA }); g.addShape(new C.Sphere(.11));
  g.position.set(mp.x, mp.y, mp.z); g.velocity.set(yon.x * 4, 3.5, yon.z * 4); g.angularVelocity.set(Math.random() * 10, Math.random() * 10, Math.random() * 10);
  dunya.addBody(g);
  const ofset = new THREE.Matrix4().makeTranslation(-mp.x, -mp.y, -mp.z).multiply(M);
  kaskParca = { m, g, ofset };
  Hafiza.olay("kask"); konus("kaskGitti", 1); puanEkle(40, "KASK UÇTU");
}
function zirhKir(p) {
  insan.zirh.visible = false; gor.zirh = false;
  for (let i = 0; i < 18; i++) pc.ekle("duman", p.clone(), new THREE.Vector3((Math.random() - .5) * 2, Math.random() * 2, (Math.random() - .5) * 2), .06, .8, 1.5, 3);
  pc.kivilcim(p, 25, 4);
  konus("zirhGitti", 1); puanEkle(40, "ZIRH PARÇALANDI");
}

// --- alet eylemleri
function eylemDokun(v) {
  const p = v.hit.point;
  switch (alet) {
    case "el": {
      const n = darbe(v, 9, "el"); if (typeof n === "string") return;
      ses.cal("tokat"); boya(v, (h, u, w) => h.morluk(u, w, .025, .35));
      hasarVer(3); D.tokat = (D.tokat || 0) + 1; D.ofke += 1;
      if (D.tokat >= 8) { D.tokat = 0; Hafiza.olay("tokat"); }
      konus(D.ofke > 6 ? "ofke" : "tokat"); puanEkle(3);
      break;
    }
    case "bicak": {
      const n = darbe(v, 6, "bicak"); if (typeof n === "string") return;
      ses.cal("sapla");
      if (ayar.kansiz) boya(v, (h, u, w) => h.morluk(u, w, .02, .4));
      else {
        boya(v, (h, u, w) => h.delik(u, w, .005));
        const du = deriUv(v); if (du && !v.deri) insan.hasar.delik(du.x, du.y, .005);
        kan.pus(p, n, 26, 2.2); kanamaEkle(v.ad, p, n, .7);
      }
      hasarVer(12); konus("sapla", 1); puanEkle(15);
      D.kesik[v.ad] = (D.kesik[v.ad] || 0) + .12;
      if (v.ad === "karin" && D.kesik.karin > .6) karinAc(p);
      break;
    }
    case "balyoz": {
      const n = darbe(v, 32, "balyoz"); if (typeof n === "string") return;
      ses.cal("darbe"); ses.cal("kemik"); D.sarsinti = .25;
      boya(v, (h, u, w) => h.morluk(u, w, .05, .7));
      if (!ayar.kansiz) { kan.pus(p, n, 10, 1.6); boya(v, (h, u, w) => h.kan(u, w, .012, .6)); }
      hasarVer(18); D.sersem = Math.max(D.sersem, 2.5); konus("balyoz", 1); puanEkle(20, "EZİLDİ");
      if (v.ad === "kafa") { D.kafaHasar++; if (D.kafaHasar >= 4 && !ayar.kansiz) kafaPatlat(); }
      break;
    }
    case "tabanca": {
      ses.cal("silah"); flas("#ffd9a0", .25);
      kursun(v, "tabanca", 9, 16, 55, .006);
      break;
    }
    case "sopa": {
      const n = darbe(v, 26, "sopa"); if (typeof n === "string") return;
      ses.cal("darbe", .9); ses.cal("tokat", .6); D.sarsinti = .18;
      boya(v, (h, u, w) => h.morluk(u, w, .045, .6));
      if (!ayar.kansiz && v.ad === "kafa") { kan.pus(p, n, 8, 1.4); boya(v, (h, u, w) => h.kan(u, w, .01, .5)); }
      hasarVer(v.ad === "kafa" ? 22 : 11); D.sersem = Math.max(D.sersem, 2); konus("balyoz", 1); puanEkle(15, v.ad === "kafa" ? "HOME RUN!" : "SAVRULDU");
      if (v.ad === "kafa") { D.kafaHasar++; if (D.kafaHasar >= 6 && !ayar.kansiz) kafaPatlat(); }
      break;
    }
    case "ok": okSapla(v); break;
  }
}
// mermi isabeti (tabanca ve pompalı saçması)
function kursun(v, tur, guc, hasar, kafaHasar, r) {
  const p = v.hit.point;
  const n = darbe(v, guc, tur); if (typeof n === "string") return false;
  if (ayar.kansiz) boya(v, (h, u, w) => h.morluk(u, w, r * 3, .5));
  else {
    boya(v, (h, u, w) => h.delik(u, w, r));
    const du = deriUv(v); if (du && !v.deri) insan.hasar.delik(du.x, du.y, r);
    kan.pus(p, n, tur === "pompali" ? 8 : 18, 2.6); kan.pus(p, ray.ray.direction.clone(), tur === "pompali" ? 8 : 22, 4);
    kanamaEkle(v.ad, p, n, tur === "pompali" ? .5 : .9);
  }
  const kafa = v.ad === "kafa";
  hasarVer(kafa ? kafaHasar : hasar); konus("ates", 1); puanEkle(kafa ? 50 : 15, kafa ? "KAFADAN!" : null);
  if (kafa) { D.kafaHasar += tur === "pompali" ? 1 : 2; if (D.kafaHasar >= 6 && !ayar.kansiz) kafaPatlat(); }
  D.sersem = Math.max(D.sersem, 1.2);
  return true;
}
// pompalı: dokunulan noktanın çevresine saçılan 8 saçma
function pompaliAtes(x, y) {
  ses.cal("silah", 1.4); ses.cal("darbe", .5); flas("#ffd9a0", .4); D.sarsinti = .3;
  const yay = 34 * Math.min(1.6, 2.9 / kam.uz);
  let isabet = 0;
  for (let i = 0; i < 8; i++) {
    const a = Math.random() * 6.283, rr = Math.sqrt(Math.random()) * yay;
    const v = vur(x + Math.cos(a) * rr, y + Math.sin(a) * rr);
    if (!v || v.tur === "organ") continue;
    if (kursun(v, "pompali", 5, 6, 18, .0045)) isabet++;
  }
  if (isabet >= 5) puanEkle(30, "TAM İSABET");
}
// yay: ok vücuda saplanır ve o parçayla birlikte hareket eder
const okGeo = (() => {
  const sap = new THREE.CylinderGeometry(.0045, .0045, .62, 6); sap.rotateX(Math.PI / 2); sap.translate(0, 0, -.31);
  const uc = new THREE.ConeGeometry(.011, .05, 8); uc.rotateX(Math.PI / 2); uc.translate(0, 0, .02);
  const tuy = new THREE.PlaneGeometry(.022, .09); tuy.translate(.011, 0, -.56);
  return { sap, uc, tuy };
})();
const okMalz = { sap: new THREE.MeshStandardMaterial({ color: 0x8a6a3a, roughness: .7 }), uc: new THREE.MeshStandardMaterial({ color: 0x777b80, metalness: .9, roughness: .3 }), tuy: new THREE.MeshStandardMaterial({ color: 0xc23b2b, roughness: .8, side: THREE.DoubleSide }) };
const oklar = [];
function okYap() {
  const m = new THREE.Group();
  const sap = new THREE.Mesh(okGeo.sap, okMalz.sap); sap.castShadow = true; m.add(sap);
  m.add(new THREE.Mesh(okGeo.uc, okMalz.uc));
  for (let i = 0; i < 3; i++) { const t = new THREE.Mesh(okGeo.tuy, okMalz.tuy); t.rotation.z = i * 2.094; m.add(t); }
  return m;
}
function okSapla(v) {
  const p = v.hit.point.clone(), yon = ray.ray.direction.clone();
  ses.cal("bicak", .8);
  const n = darbe(v, 5, "ok");
  if (typeof n === "string") return; // kask/zırhtan sekti
  ses.cal("sapla");
  const govde = rag.p[v.ad]?.govde; if (!govde) return;
  const m = okYap(); sahne.add(m);
  const uc = p.clone().addScaledVector(yon, .05 + Math.random() * .04);
  const q = new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 0, 1), yon);
  const gq = new THREE.Quaternion(govde.quaternion.x, govde.quaternion.y, govde.quaternion.z, govde.quaternion.w);
  const yerel = govde.pointToLocalFrame(new C.Vec3(uc.x, uc.y, uc.z));
  oklar.push({ m, govde, yerel, q: gq.invert().multiply(q) });
  if (oklar.length > 24) { const e = oklar.shift(); sahne.remove(e.m); }
  okSur();
  if (ayar.kansiz) boya(v, (h, u, w) => h.morluk(u, w, .015, .4));
  else {
    boya(v, (h, u, w) => h.delik(u, w, .004));
    const du = deriUv(v); if (du && !v.deri) insan.hasar.delik(du.x, du.y, .004);
    kan.pus(p, n, 12, 1.6); kanamaEkle(v.ad, p, n, .6);
  }
  const kafa = v.ad === "kafa";
  hasarVer(kafa ? 45 : 13); konus(kafa ? "ates" : "sapla", 1); puanEkle(kafa ? 45 : 15, kafa ? "ALNINDAN!" : null);
  D.sersem = Math.max(D.sersem, .8);
}
const _okP = new C.Vec3(), _okQ = new THREE.Quaternion();
function okSur() {
  for (const o of oklar) {
    o.govde.pointToWorldFrame(o.yerel, _okP);
    o.m.position.set(_okP.x, _okP.y, _okP.z);
    _okQ.set(o.govde.quaternion.x, o.govde.quaternion.y, o.govde.quaternion.z, o.govde.quaternion.w);
    o.m.quaternion.copy(_okQ).multiply(o.q);
  }
}
function okTemizle() { for (const o of oklar) sahne.remove(o.m); oklar.length = 0; }
// roket: kameranın yanından hedefe uçar, varınca patlar
const roketler = [];
const roketGeo = { g: new THREE.CylinderGeometry(.035, .035, .32, 12).rotateX(Math.PI / 2), b: new THREE.ConeGeometry(.035, .1, 12).rotateX(Math.PI / 2).translate(0, 0, .21) };
const roketMalz = new THREE.MeshStandardMaterial({ color: 0x4a5a3a, roughness: .5, metalness: .4 });
function roketAt(hedef) {
  const bas = kamera.position.clone().add(new THREE.Vector3(.25, -.25, 0).applyQuaternion(kamera.quaternion));
  const yon = hedef.clone().sub(bas); const uz = yon.length(); yon.normalize();
  const m = new THREE.Group(); m.add(new THREE.Mesh(roketGeo.g, roketMalz), new THREE.Mesh(roketGeo.b, roketMalz));
  m.position.copy(bas); m.quaternion.setFromUnitVectors(new THREE.Vector3(0, 0, 1), yon); sahne.add(m);
  roketler.push({ m, yon, kalan: uz, hiz: 9 });
  ses.cal("silah", .7); ses.cal("alev"); konus("bomba", 1);
}
function roketAdim(dt) {
  for (let i = roketler.length - 1; i >= 0; i--) {
    const k = roketler[i]; k.hiz = Math.min(26, k.hiz + dt * 60);
    const a = Math.min(k.kalan, k.hiz * dt); k.kalan -= a; k.m.position.addScaledVector(k.yon, a);
    const arka = k.m.position.clone().addScaledVector(k.yon, -.2);
    pc.ekle("ates", arka, k.yon.clone().multiplyScalar(-1.5), .08, .15, 1.5);
    if (Math.random() < .7) pc.ekle("duman", arka, new THREE.Vector3((Math.random() - .5) * .2, .2, (Math.random() - .5) * .2), .1, 1.2, 3.5);
    if (k.kalan <= 1e-3) { roketler.splice(i, 1); sahne.remove(k.m); patlamaYap(k.m.position.clone()); }
  }
}
function roketTemizle() { for (const k of roketler) sahne.remove(k.m); roketler.length = 0; }
const bombaGeo = new THREE.SphereGeometry(.07, 20, 16), fitilGeo = new THREE.CylinderGeometry(.008, .008, .05);
const bombaMalz = new THREE.MeshStandardMaterial({ color: 0x1b1d22, roughness: .4, metalness: .5 }), fitilMalz = new THREE.MeshStandardMaterial({ color: 0xc8b48a });
function bombaBirak(p) {
  const m = new THREE.Group();
  const govde = new THREE.Mesh(bombaGeo, bombaMalz);
  const fitil = new THREE.Mesh(fitilGeo, fitilMalz);
  fitil.position.y = .085; govde.castShadow = true; m.add(govde, fitil); sahne.add(m);
  const g = new C.Body({ mass: 2, collisionFilterGroup: GRUP_PARCA, collisionFilterMask: GRUP_DUNYA | GRUP_PARCA }); g.addShape(new C.Sphere(.07));
  g.position.set(p.x, Math.max(.1, p.y + .1), p.z); dunya.addBody(g);
  bombalar.push({ m, g, t: 2.4, bip: 0 });
  konus("bomba", 1);
}
function patlat(b) {
  const p = new THREE.Vector3(b.g.position.x, b.g.position.y, b.g.position.z);
  sahne.remove(b.m); dunya.removeBody(b.g);
  patlamaYap(p);
}
function patlamaYap(p) {
  ses.cal("patlama"); pc.patlama(p); flas("#ffcf80", .7); D.sarsinti = .7;
  patlamaIsigi.position.copy(p).add(new THREE.Vector3(0, .3, 0)); patlamaIsigi.intensity = 60;
  zemin.is(p.x, p.z, .9);
  Hafiza.olay("bomba");
  let yakin = [];
  if (Object.values(rag.p).some(q => new THREE.Vector3(q.govde.position.x, q.govde.position.y, q.govde.position.z).distanceTo(p) < 2.6)) devril();
  rag.hepsi((g, ad) => {
    const gp = new THREE.Vector3(g.position.x, g.position.y, g.position.z), d = gp.distanceTo(p);
    if (d > 2.6) return;
    const yon = gp.clone().sub(p).normalize(); yon.y = Math.abs(yon.y) + .6; yon.normalize();
    g.applyImpulse(new C.Vec3(...yon.multiplyScalar(g.mass * 9 / (d + .35)).toArray()), g.position);
    yakin.push([d, ad, gp]);
  });
  yakin.sort((a, b) => a[0] - b[0]);
  for (const [d, ad, gp] of yakin) {
    if (d > 1.3) continue;
    // yüzeye yanık/kan: patlama merkezinden parçaya ışın
    if (kokKopuk(ad)) continue;
    const h = insanaAt(new THREE.Ray(p, gp.clone().sub(p).normalize()), 2, m => m.name === "govde" || m.name.startsWith("kiyafet"));
    if (h?.uv) {
      const hs = h.object === insan.mesh.govde ? insan.hasar : insan.kiyafetHasar;
      hs.yanik(h.uv.x, h.uv.y, .07, .9);
      if (!ayar.kansiz && h.object === insan.mesh.govde) hs.kan(h.uv.x, h.uv.y, .03);
    }
  }
  const enYakin = yakin[0]?.[0] ?? 9;
  hasarVer(Math.max(0, 90 - enYakin * 60));
  D.sersem = Math.max(D.sersem, 4);
  if (!ayar.kansiz && enYakin < .9) {
    const adaylar = yakin.filter(([d, ad]) => d < .75 && KOPABILIR.has(ad) && ad !== "kafa").slice(0, 2);
    for (const [, ad] of adaylar) if (Math.random() < .75) kopar(ad, "PARAMPARÇA");
    if (yakin.some(([d, ad]) => ad === "karin" && d < .7)) karinAc();
    if (yakin.some(([d, ad]) => ad === "kafa" && d < .45) && !gor.kask) kafaPatlat();
  }
  puanEkle(60, "BOOM!");
}
function karinAc(p) {
  if (ayar.kansiz || organ.acik) return;
  if (insan.zirh.visible) zirhKir(new THREE.Vector3(rag.p.karin.govde.position.x, rag.p.karin.govde.position.y, rag.p.karin.govde.position.z));
  organ.ac();
  // karın derisine açık yara boya
  const kar = rag.p.karin.govde;
  const on = kar.pointToWorldFrame(new C.Vec3(0, .02, .3));
  const r2 = new THREE.Ray(new THREE.Vector3(on.x, on.y, on.z), new THREE.Vector3(...kar.vectorToWorldFrame(new C.Vec3(0, 0, -1)).toArray()));
  const h = insanaAt(r2, .5, m => m.name === "govde");
  if (h?.uv) insan.hasar.acikYara(h.uv.x, h.uv.y, .05);
  const hk = insanaAt(r2, .5, m => m.name.startsWith("kiyafet"));
  if (hk?.uv) insan.kiyafetHasar.acikYara(hk.uv.x, hk.uv.y, .08);
  // açık karın üstünde deri ve kıyafeti gizle: organlar görünsün
  delikAc();
  if (p) kan.pus(p, new THREE.Vector3(0, .5, 1), 50, 2.5);
  konus("karin", 1); puanEkle(70, "KARIN AÇILDI");
}
function delikAc() {
  // karın ön yüzünde, göbek çevresindeki deri/kıyafet köşelerini gizle
  const govde = insan.mesh.govde, P = govde.geometry.attributes.position;
  const merkez = new THREE.Vector3().setFromMatrixPosition(insan.dinlenme.karin.dunya).add(new THREE.Vector3(0, .02, .1));
  const gor_ = insan.gor.array;
  for (let i = 0; i < P.count; i++) {
    const dx = (P.getX(i) - merkez.x) / .11, dy = (P.getY(i) - merkez.y) / .12;
    if (P.getZ(i) > merkez.z - .06 && dx * dx + dy * dy < 1) gor_[i] = 0;
  }
  insan.gor.needsUpdate = true;
  // kıyafet: aynı bölge shader'da kesilir (önceden derlenmiş, yalnızca açılır)
  insan.kiyafetHasar.delikM.value.copy(merkez); insan.kiyafetHasar.delikA.value = 1;
  // karın boşluğu: koyu kırmızı iç yüzey (karın gövdesine bağlı, içe doğru çanak)
  const ic = new THREE.Mesh(karinIcGeo, karinIcMalz);
  sahne.add(ic);
  const kar = rag.p.karin.govde;
  const yerel = kar.pointToLocalFrame(new C.Vec3(...new THREE.Vector3().setFromMatrixPosition(insan.kemik.karin.matrixWorld).toArray()));
  takipciler.push({ m: ic, gov: kar, poz: new THREE.Vector3(0, .02, .085), q: new THREE.Quaternion().setFromUnitVectors(new THREE.Vector3(0, 1, 0), new THREE.Vector3(0, 0, -1)), olcek: new THREE.Vector3(.1, .08, .115) });
  void yerel;
}

// sürekli aletler (basılı tutma)
let basili = null; // {x,y,v,t,son}
function surekliAdim(dt) {
  if (!basili) return;
  basili.t += dt; basili.zaman = (basili.zaman || 0) + dt;
  if (basili.zaman < .06) return; const adimS = basili.zaman; basili.zaman = 0;
  const v = vur(basili.x, basili.y);
  const nokta = v ? v.hit.point : ray.ray.at(1.6, new THREE.Vector3());
  if (alet === "alev") {
    const agiz = kamera.position.clone().add(ray.ray.direction.clone().multiplyScalar(.6)).add(new THREE.Vector3(0, -.15, 0));
    for (let i = 0; i < 3; i++) {
      const t = Math.random(); const p = agiz.clone().lerp(nokta, t);
      pc.ekle("ates", p, ray.ray.direction.clone().multiplyScalar(1.5).add(new THREE.Vector3(0, .5, 0)), .05 + t * .12, .25, 2);
    }
    if (Math.random() < .5) ses.cal("alev");
    if (v && v.tur !== "organ" && v.tur !== "kask") {
      pc.ates(nokta, 2);
      boya(v, (h, u, w) => h.yanik(u, w, .03, .25));
      if (v.sac) { insan.hasar; }
      D.yanma = Math.max(D.yanma, 5);
      hasarVer(adimS * 9, true); D.cene = .4;
      if (!D.yandi) { D.yandi = true; Hafiza.olay("yanik"); }
      konus("alev"); D.puan += adimS * 20;
    }
  } else if (alet === "sok") {
    if (v && v.tur !== "organ") {
      const bas = kamera.position.clone().add(ray.ray.direction.clone().multiplyScalar(.5)).add(new THREE.Vector3(.08, -.12, 0));
      ark.ciz(bas, nokta); pc.sok(nokta);
      D.sok = .4; ses.cal("sok"); flas("#a0c8ff", .08);
      boya(v, (h, u, w) => h.is(u, w, .015));
      hasarVer(adimS * 6, true); konus("sok"); D.puan += adimS * 25;
    } else ark.gizle();
  } else if (alet === "testere") {
    if (v && v.tur === "insan") {
      ses.cal("testere");
      if (mod === "anim") { anim.titreme = Math.max(anim.titreme, .45); if (Math.random() < .3) tepkiVer(v.ad, ray.ray.direction, .35); D.sonDarbe = 0; }
      else {
        rag.hepsi((g) => g.applyImpulse(new C.Vec3((Math.random() - .5) * .4, (Math.random() - .5) * .4, (Math.random() - .5) * .4), g.position));
        rag.itki(v.ad, ray.ray.direction.clone().multiplyScalar(1.2), nokta);
      }
      if (ayar.kansiz) boya(v, (h, u, w) => h.morluk(u, w, .02, .2));
      else {
        const n = v.hit.normal.clone();
        if (basili.uv && basili.obj === v.hit.object) boya(v, (h, u, w) => h.kesik(basili.uv.x, basili.uv.y, u, w, .009));
        boya(v, (h, u, w) => h.kan(u, w, .01, .5));
        kan.pus(nokta, n, 8, 2.4); pc.et(nokta, 2, 2);
        if (Math.random() < .2) kanamaEkle(v.ad, nokta, n, .6);
      }
      basili.uv = v.hit.uv?.clone(); basili.obj = v.hit.object;
      D.kesik[v.ad] = (D.kesik[v.ad] || 0) + adimS;
      hasarVer(adimS * 10, true); D.cene = .5; konus("testere");
      D.puan += adimS * 30;
      const esik = v.ad === "kafa" ? 1.6 : v.ad.startsWith("uyluk") ? 1.3 : 1;
      if (KOPABILIR.has(v.ad) && D.kesik[v.ad] > esik) kopar(v.ad, "BİÇİLDİ");
      if (v.ad === "karin" && D.kesik.karin > .8) karinAc(nokta);
    }
  }
}
function bicakKaydir(x, y) {
  const v = vur(x, y);
  if (!v || v.tur !== "insan") { basili.uv = null; return; }
  const n = v.hit.normal.clone();
  if (basili.uv && basili.obj === v.hit.object) {
    const du = basili.p.distanceTo(v.hit.point);
    if (du > .012 && du < .25) {
      if (ayar.kansiz) boya(v, (h, u, w) => { h.x.strokeStyle = "rgba(120,40,60,.35)"; h.kesik(basili.uv.x, basili.uv.y, u, w, .003); });
      else {
        boya(v, (h, u, w) => h.kesik(basili.uv.x, basili.uv.y, u, w, .0045));
        if (Math.random() < .5) kan.pus(v.hit.point, n, 3, 1.2, .006);
        if (Math.random() < .12) kanamaEkle(v.ad, v.hit.point, n, .45);
      }
      ses.cal("bicak", .7);
      D.kesik[v.ad] = (D.kesik[v.ad] || 0) + du;
      hasarVer(du * 35, true); D.cene = .3; konus("bicak"); D.puan += du * 150;
      const esik = v.ad === "kafa" ? 1.1 : v.ad.startsWith("uyluk") ? 1 : .7;
      if (KOPABILIR.has(v.ad) && D.kesik[v.ad] > esik) kopar(v.ad, "KESİLDİ");
      if (v.ad === "karin" && D.kesik.karin > .9) karinAc(v.hit.point);
      basili.uv = v.hit.uv.clone(); basili.obj = v.hit.object; basili.p = v.hit.point.clone();
    } else if (du >= .25) { basili.uv = v.hit.uv.clone(); basili.p = v.hit.point.clone(); }
  } else { basili.uv = v.hit.uv?.clone(); basili.obj = v.hit.object; basili.p = v.hit.point.clone(); }
}

// ---------------------------------------------------------------- kamera
const kam = { aci: 0, yuk: .1, uz: 2.9, hedef: new THREE.Vector3(0, 1.05, 0) };
function kameraSifirla() { const dik = innerHeight > innerWidth * 1.1; Object.assign(kam, ayar.ulti ? { aci: .5, yuk: .75, uz: dik ? 3.2 : 2.4 } : { aci: .25, yuk: .06, uz: dik ? 3.9 : 3.2 }); }
let kameraHedefKafa = false;
function kameraSur(dt) {
  if (kameraHedefKafa && rag) { const k = rag.p.kafa.govde.position; kam.hedef.set(k.x, k.y, k.z); } else if (rag) {
    const g = rag.p.gogus.govde.position, k = rag.p.kalca.govde.position;
    const h = new THREE.Vector3((g.x + k.x) / 2, Math.max(.45, (g.y + k.y) / 2 - .22), (g.z + k.z) / 2);
    if (ayar.ulti) h.set(0, .95, .1);
    kam.hedef.lerp(h, Math.min(1, dt * 2.5));
  }
  const s = D?.sarsinti || 0;
  const yer = new THREE.Vector3(Math.sin(kam.aci) * Math.cos(kam.yuk), Math.sin(kam.yuk), Math.cos(kam.aci) * Math.cos(kam.yuk)).multiplyScalar(kam.uz).add(kam.hedef);
  yer.y = Math.max(.15, yer.y);
  kamera.position.copy(yer).add(new THREE.Vector3((Math.random() - .5) * s * .15, (Math.random() - .5) * s * .15, 0));
  kamera.lookAt(kam.hedef);
}

// ---------------------------------------------------------------- girdi
const isaretler = new Map();
let surukle = null, pinch = null;
r.domElement.addEventListener("pointerdown", e => {
  if (!insan) return;
  ses._c();
  r.domElement.setPointerCapture(e.pointerId);
  isaretler.set(e.pointerId, { x: e.clientX, y: e.clientY });
  if (isaretler.size === 2) {
    birak(); basili = null; surukle = null; ark.gizle();
    const [a, b] = [...isaretler.values()]; pinch = { d: Math.hypot(a.x - b.x, a.y - b.y), uz: kam.uz };
    return;
  }
  const v = vur(e.clientX, e.clientY);
  D.bosT = 0;
  if (alet === "bomba") {
    const p = v ? v.hit.point : zemineVur(); if (p) bombaBirak(p); return;
  }
  if (alet === "roket") {
    const p = v ? v.hit.point : zemineVur() || ray.ray.at(8, new THREE.Vector3()); roketAt(p); return;
  }
  if (!v) { surukle = { x: e.clientX, y: e.clientY }; return; }
  if (alet === "pompali") { pompaliAtes(e.clientX, e.clientY); return; }
  if (alet === "el") { tutBasla(v, e.clientX, e.clientY); return; }
  if (["alev", "sok", "testere"].includes(alet)) { basili = { x: e.clientX, y: e.clientY, t: 0 }; return; }
  if (alet === "bicak") { basili = { x: e.clientX, y: e.clientY, t: 0, x0: e.clientX, y0: e.clientY, v, yol: 0 }; bicakKaydir(e.clientX, e.clientY); return; }
  if (v.tur === "organ") return;
  eylemDokun(v);
});
r.domElement.addEventListener("pointermove", e => {
  if (!isaretler.has(e.pointerId)) return;
  const onc = isaretler.get(e.pointerId);
  isaretler.set(e.pointerId, { x: e.clientX, y: e.clientY });
  if (pinch && isaretler.size >= 2) { const [a, b] = [...isaretler.values()]; const d = Math.hypot(a.x - b.x, a.y - b.y); kam.uz = Math.max(1.1, Math.min(6, pinch.uz * pinch.d / d)); return; }
  if (surukle) { kam.aci -= (e.clientX - onc.x) * .008; kam.yuk = Math.max(-.2, Math.min(1.3, kam.yuk + (e.clientY - onc.y) * .006)); return; }
  if (tut) { tutSur(e.clientX, e.clientY); return; }
  if (basili) {
    basili.x = e.clientX; basili.y = e.clientY;
    if (alet === "bicak") { basili.yol += Math.hypot(e.clientX - onc.x, e.clientY - onc.y); bicakKaydir(e.clientX, e.clientY); }
  }
});
const birakE = e => {
  isaretler.delete(e.pointerId);
  if (isaretler.size < 2) pinch = null;
  if (tut) {
    // kısa dokunuş: tokat
    if (tut.t < .22 && tut.hareket < 12 && !tut.organ) { const t = tut; birak(); const v = vur(t.x0, t.y0); if (v && v.tur !== "organ") eylemDokun(v); }
    else birak();
  }
  if (basili && alet === "bicak" && basili.yol < 10 && basili.v) eylemDokun(basili.v);
  basili = null; surukle = null; ark.gizle();
};
r.domElement.addEventListener("pointerup", birakE);
r.domElement.addEventListener("pointercancel", birakE);
r.domElement.addEventListener("wheel", e => { kam.uz = Math.max(1.1, Math.min(6, kam.uz * (1 + Math.sign(e.deltaY) * .1))); e.preventDefault(); }, { passive: false });
addEventListener("resize", () => { r.setSize(innerWidth, innerHeight); kamera.aspect = innerWidth / innerHeight; kamera.updateProjectionMatrix(); });

// ---------------------------------------------------------------- menü ve paneller
function menuYaz() {
  const t = (ad, ac) => `<b class="${ac ? "ac" : ""}">${ac ? "Açık" : "Kapalı"}</b>`;
  $("#menu").innerHTML = `
    <button class="satir" data-m="ulti">☠️ ULTİ ameliyat modu ${t(0, ayar.ulti)}</button>
    <div class="ayrac"></div>
    <button class="satir" data-m="olumsuz">♾️ Ölümsüz ${t(0, ayar.olumsuz)}</button>
    <button class="satir" data-m="kan">🩸 Kan ve organlar ${t(0, !ayar.kansiz)}</button>
    <button class="satir" data-m="ses">🔊 Ses ${t(0, ayar.ses)}</button>
    <button class="satir" data-m="serbest">🧍 Ayakta dursun ${t(0, !ayar.serbest)}</button>
    <button class="satir" data-m="agir">🐢 Ağır çekim ${t(0, ayar.agir)}</button>
    <button class="satir" data-m="yercekim">🪐 Yerçekimsiz ${t(0, ayar.yercekimsiz)}</button>
    <div class="ayrac"></div>
    <button class="satir" data-m="gor">👕 Görünüş</button>
    <button class="satir" data-m="foto">📷 Yüzüne fotoğraf <b>${gor.yuzTuval ? "Var" : ""}</b></button>
    <button class="satir" data-m="haf">🧠 Hafıza</button>
    <button class="satir" data-m="kam">🎥 Kamerayı ortala</button>`;
  document.querySelectorAll("[data-m]").forEach(b => b.onclick = () => menuIslem(b.dataset.m));
}
function menuAc(ac) { $("#menu").style.display = $("#menuArka").style.display = ac ? "block" : "none"; if (ac) menuYaz(); }
$("#menuDg").onclick = () => menuAc($("#menu").style.display !== "block");
$("#menuArka").onclick = () => { menuAc(false); panelAc(null); };
async function menuIslem(m) {
  if (m === "ulti") { ayar.ulti = !ayar.ulti; menuAc(false); await yenidenKur(); if (ayar.ulti) { Hafiza.olay("ulti"); const s = Hafiza.ultiSelam(); if (s) konus("selam", 1, s); else konus("selam", 1); } }
  else if (m === "olumsuz") { ayar.olumsuz = !ayar.olumsuz; depo.koy("k3d_olumsuz", ayar.olumsuz ? "1" : "0"); menuYaz(); }
  else if (m === "kan") { ayar.kansiz = !ayar.kansiz; depo.koy("kukla_kansiz", ayar.kansiz ? "1" : "0"); menuYaz(); }
  else if (m === "ses") { ayar.ses = ses.acik = !ayar.ses; depo.koy("kukla_ses", ayar.ses ? "1" : "0"); if (!ayar.ses) try { speechSynthesis.cancel(); } catch {} menuYaz(); }
  else if (m === "serbest") { ayar.serbest = !ayar.serbest; depo.koy("k3d_serbest", ayar.serbest ? "1" : "0"); if (ayar.serbest) devril(); menuYaz(); }
  else if (m === "agir") { ayar.agir = !ayar.agir; menuYaz(); }
  else if (m === "yercekim") {
    ayar.yercekimsiz = !ayar.yercekimsiz; dunya.gravity.set(0, ayar.yercekimsiz ? 0 : -9.82, 0);
    if (ayar.yercekimsiz) { devril(); rag.hepsi(g => g.applyImpulse(new C.Vec3((Math.random() - .5) * g.mass * .6, g.mass * (1.2 + Math.random() * .6), (Math.random() - .5) * g.mass * .6), g.position)); konus("firlat", 1); }
    menuAc(false);
  }
  else if (m === "gor") { menuAc(false); panelAc("gor"); }
  else if (m === "foto") { menuAc(false); $("#dosya").click(); }
  else if (m === "haf") { menuAc(false); panelAc("haf"); }
  else if (m === "kam") { menuAc(false); kameraSifirla(); }
}
const TEN_ADI = ["Açık", "Esmer", "Asyalı", "Orta yaş", "Yaşlı"];
const SAC_RENK = ["#1c1512", "#3b2a20", "#6b4428", "#b07a45", "#d8b878", "#8a8a8a", "#a8322a", "#2e4fa8"];
function panelAc(tur) {
  const p = $("#panel");
  if (!tur) { p.style.display = "none"; return; }
  p.style.display = "block"; $("#menuArka").style.display = "block";
  if (tur === "haf") {
    p.innerHTML = `<h3>🧠 Kuklanın hafızası <button class="dg" id="pk">Kapat</button></h3>
      <div class="soluk" style="font-size:13px;color:var(--soluk);margin-bottom:8px">Ona yaptıklarını hatırlar, bir dahaki gelişinde yüzüne vurur.</div>
      ${Hafiza.ozet().map(([a, n]) => `<div class="stat"><span>${a}</span><b>${n}</b></div>`).join("")}
      <button class="dg" id="hsil" style="margin-top:12px;width:100%">Hafızayı sil</button>`;
    $("#hsil").onclick = () => { Hafiza.sifirla(); panelAc("haf"); };
  } else {
    const V = varlik.cinsler[gor.cins];
    const saclar = Object.keys(V.parcalar).filter(k => k.startsWith("sac"));
    const kiy = Object.keys(V.parcalar).filter(k => k.startsWith("kiyafet"));
    const AD = { sac_kisa: "Kısa", sac_dalgali: "Dalgalı", sac_afro: "Afro", sac_uzun: "Uzun", sac_atkuyrugu: "At kuyruğu", sac_orgu: "Örgü", kiyafet_gunluk: "Günlük", kiyafet_spor: "Spor", kiyafet_is: "İş", kiyafet_takim: "Takım elbise", brown: "Kahve", blue: "Mavi", green: "Yeşil", darkbrown: "Koyu" };
    const sec = (grup, deger, yazi, secili) => `<button class="sec ${secili ? "secili" : ""}" data-g="${grup}" data-d="${deger}">${yazi}</button>`;
    p.innerHTML = `<h3>👕 Görünüş <button class="dg" id="pk">Tamam</button></h3>
      <div class="bas">İsim</div><input type="text" id="isim" maxlength="24" placeholder="Örn: Patron" value="${(ayar.isim || "").replace(/[&<>"]/g, "")}">
      <div class="bas">Cinsiyet</div><div class="secenekler">${sec("cins", "erkek", "Erkek", gor.cins === "erkek")}${sec("cins", "kadin", "Kadın", gor.cins === "kadin")}</div>
      <div class="bas">Ten</div><div class="secenekler">${V.deriler.map((d, i) => sec("ten", i, TEN_ADI[i] || i + 1, gor.ten == i)).join("")}</div>
      <div class="bas">Saç</div><div class="secenekler">${saclar.map(s => sec("sac", s, AD[s] || s, gor.sac === s)).join("")}${sec("sac", "yok", "Kel", gor.sac === "yok")}</div>
      <div class="bas">Saç rengi</div><div class="secenekler">${SAC_RENK.map(c => `<div class="renk ${gor.sacRenk === c ? "secili" : ""}" data-g="sacRenk" data-d="${c}" style="background:${c}"></div>`).join("")}</div>
      <div class="bas">Kıyafet</div><div class="secenekler">${kiy.map(s => sec("kiyafet", s, AD[s] || s, gor.kiyafet === s)).join("")}</div>
      <div class="bas">Göz</div><div class="secenekler">${Object.keys(varlik.gozler).map(s => sec("goz", s, AD[s] || s, gor.goz === s)).join("")}</div>
      <div class="bas">Koruma (dayanıklılık artar)</div><div class="secenekler">${sec("kask", 1, "⛑️ Kask", gor.kask)}${sec("zirh", 1, "🦺 Çelik yelek", gor.zirh)}</div>
      ${gor.yuzTuval ? `<div class="bas">Fotoğraf yüz</div><button class="sec" id="fsil">Fotoğrafı kaldır</button>` : ""}`;
    $("#isim").oninput = e => { ayar.isim = e.target.value; depo.koy("kukla_isim", ayar.isim.trim() || null); arayuzGuncelle(); };
    document.querySelectorAll("#panel [data-g]").forEach(b => b.onclick = async () => {
      const g = b.dataset.g, d = b.dataset.d;
      if (g === "cins") { if (gor.cins !== d) { gor.cins = d; const V2 = varlik.cinsler[d]; const s = Object.keys(V2.parcalar).filter(k => k.startsWith("sac")); if (!s.includes(gor.sac)) gor.sac = s[0]; gor.yuzTuval = null; gorKaydet(); await yenidenKur(); } }
      else if (g === "kask" || g === "zirh") { gor[g] = !gor[g]; if (g === "kask") D.kaskCan = 100; else D.zirhCan = 100; insan.giydir(gor); }
      else { gor[g] = g === "ten" ? +d : d; insan.giydir(gor); if (g === "ten" && fotoKaynak) yuzUygula(); }
      gorKaydet(); panelAc("gor");
    });
    const fs = $("#fsil"); if (fs) fs.onclick = () => { gor.yuzTuval = null; fotoKaynak = null; depo.koy("k3d_yuz", null); insan.giydir(gor); panelAc("gor"); };
  }
  $("#pk").onclick = () => { panelAc(null); $("#menuArka").style.display = "none"; };
}
async function yenidenKur() {
  $("#yukleme").style.display = "flex";
  kuklaKaldir(); gudukTemizle();
  await kuklaKur(); kameraSifirla();
  masa.visible = ayar.ulti; masa.userData.lamba.intensity = ayar.ulti ? 25 : 0;
  if (ayar.ulti) { if (!dunya.bodies.includes(masaG)) dunya.addBody(masaG); } else if (dunya.bodies.includes(masaG)) dunya.removeBody(masaG);
  $("#kalp").style.display = ayar.ulti ? "block" : "none";
  if (fotoKaynak) await yuzUygula();
  $("#yukleme").style.display = "none";
}
$("#yenile").onclick = () => yenidenKur();
function arayuzGuncelle() {
  if (!D) return;
  $("#puan").textContent = "💥 " + Math.round(D.puan);
  $("#canbar i").style.width = Math.max(0, D.can) + "%";
}

// ---------------------------------------------------------------- fotoğraf yüz (yalnızca bu cihazda)
let fotoKaynak = null; // {img, zum, x, y}
let fotoEd = null;
$("#dosya").onchange = e => {
  const f = e.target.files[0]; e.target.value = ""; if (!f) return;
  const img = new Image();
  img.onload = () => { fotoEd = { img, zum: 1.4, x: 0, y: 0 }; $("#fotoZum").value = 1.4; $("#fotoEd").style.display = "flex"; fotoCiz(); };
  img.src = URL.createObjectURL(f);
};
function fotoCiz() {
  const c = $("#fotoCer canvas"), x = c.getContext("2d"), f = fotoEd;
  x.fillStyle = "#000"; x.fillRect(0, 0, 512, 512);
  const s = 512 / Math.min(f.img.width, f.img.height) * f.zum;
  x.drawImage(f.img, 256 - f.img.width * s / 2 + f.x, 256 - f.img.height * s / 2 + f.y, f.img.width * s, f.img.height * s);
}
$("#fotoZum").oninput = e => { fotoEd.zum = +e.target.value; fotoCiz(); };
{
  let son = null; const el = $("#fotoCer");
  el.onpointerdown = e => { son = { x: e.clientX, y: e.clientY }; el.setPointerCapture(e.pointerId); };
  el.onpointermove = e => { if (!son) return; const k = 512 / el.clientWidth; fotoEd.x += (e.clientX - son.x) * k; fotoEd.y += (e.clientY - son.y) * k; son = { x: e.clientX, y: e.clientY }; fotoCiz(); };
  el.onpointerup = () => son = null;
}
$("#fotoIptal").onclick = () => { $("#fotoEd").style.display = "none"; };
$("#fotoTamam").onclick = async () => {
  // yüzün ortadaki bölümünü kaydet (yalnızca yerel depoda)
  const c = document.createElement("canvas"); c.width = 320; c.height = 400;
  const src = $("#fotoCer canvas");
  c.getContext("2d").drawImage(src, 512 * .2, 512 * .08, 512 * .6, 512 * .84, 0, 0, 320, 400);
  const url = c.toDataURL("image/jpeg", .88);
  try { depo.koy("k3d_yuz", url); } catch {}
  fotoKaynak = await resimYukle(url);
  $("#fotoEd").style.display = "none";
  await yuzUygula();
  konus("selam", 1, rs(["Bu yüz de ne?!", "Hey, bu ben değilim!", "Yüzüme ne yaptın?!", ayar.isim ? `Ben ${ayar.isim} değilim!` : "Bu suratı nereden buldun?!"]));
};
const resimYukle = url => new Promise(ok => { const i = new Image(); i.onload = () => ok(i); i.onerror = () => ok(null); i.src = url; });
async function yuzUygula() {
  if (!fotoKaynak || !insan) return;
  const deri = insan.deriDoku.image;
  if (!deri || !deri.complete) await new Promise(ok => { const t = setInterval(() => { if (insan.deriDoku.image?.complete) { clearInterval(t); ok(); } }, 50); });
  const img = insan.deriDoku.image, B = 2048;
  const c = document.createElement("canvas"); c.width = c.height = B; const x = c.getContext("2d");
  x.drawImage(img, 0, 0, B, B);
  // fotoğrafı kenarları yumuşatılmış ovale kırp, ten rengine hafifçe uydur
  const f = document.createElement("canvas"); f.width = 320; f.height = 400; const fx = f.getContext("2d");
  fx.drawImage(fotoKaynak, 0, 0, 320, 400);
  fx.globalCompositeOperation = "destination-in";
  const gr = fx.createRadialGradient(160, 200, 90, 160, 200, 200); gr.addColorStop(0, "rgba(0,0,0,1)"); gr.addColorStop(.62, "rgba(0,0,0,1)"); gr.addColorStop(1, "rgba(0,0,0,0)");
  fx.save(); fx.scale(1, 1.25); fx.fillStyle = gr; fx.fillRect(0, 0, 320, 400 / 1.25 + 40); fx.restore();
  // ön yüz üçgenlerini fotoğraftan UV'ye kopyala
  const g = insan.mesh.govde.geometry, P = g.attributes.position, U = g.attributes.uv, I = g.index.array, J = g.attributes.skinIndex, Wt = g.attributes.skinWeight;
  const bones = insan.iskelet.bones.map(b => b.name), KAFA = new Set(["kafa", "cene", "goz_L", "goz_R", "kapak_L", "kapak_R", "altkapak_L", "altkapak_R"]);
  const gozL = new THREE.Vector3().setFromMatrixPosition(insan.dinlenme.goz_L.dunya), gozR = new THREE.Vector3().setFromMatrixPosition(insan.dinlenme.goz_R.dunya);
  const merkez = gozL.clone().add(gozR).multiplyScalar(.5); merkez.y -= .035;
  const gen = gozL.distanceTo(gozR) * 2.45, boy = gen * 1.32;
  const kafaV = i => { let w = 0; for (let k = 0; k < 4; k++) if (KAFA.has(bones[J.getComponent(i, k)])) w += Wt.getComponent(i, k); return w > .5; };
  const foto = i => [((P.getX(i) - merkez.x) / gen + .5) * 320, (.5 - (P.getY(i) - merkez.y) / boy) * 400];
  for (let t = 0; t < I.length; t += 3) {
    const a = I[t], b = I[t + 1], cI = I[t + 2];
    if (!(kafaV(a) && kafaV(b) && kafaV(cI))) continue;
    if (P.getZ(a) < merkez.z - .06) continue;
    const s = [foto(a), foto(b), foto(cI)];
    if (s.every(([px, py]) => px < 0 || px > 320 || py < 0 || py > 400)) continue;
    const d = [[U.getX(a) * B, U.getY(a) * B], [U.getX(b) * B, U.getY(b) * B], [U.getX(cI) * B, U.getY(cI) * B]];
    ucgenKopyala(x, f, s, d);
  }
  const tex = new THREE.CanvasTexture(c); tex.flipY = false; tex.colorSpace = THREE.SRGBColorSpace; tex.anisotropy = 4;
  gor.yuzTuval = tex; insan.giydir(gor);
}
function ucgenKopyala(x, img, s, d) {
  const [[x0, y0], [x1, y1], [x2, y2]] = s, [[u0, v0], [u1, v1], [u2, v2]] = d;
  const det = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0); if (Math.abs(det) < 1e-6) return;
  const a = ((u1 - u0) * (y2 - y0) - (u2 - u0) * (y1 - y0)) / det, b = ((v1 - v0) * (y2 - y0) - (v2 - v0) * (y1 - y0)) / det;
  const c2 = ((u2 - u0) * (x1 - x0) - (u1 - u0) * (x2 - x0)) / det, d2 = ((v2 - v0) * (x1 - x0) - (v1 - v0) * (x2 - x0)) / det;
  const e = u0 - a * x0 - c2 * y0, f = v0 - b * x0 - d2 * y0;
  const cx = (u0 + u1 + u2) / 3, cy = (v0 + v1 + v2) / 3, gen = p => [p[0] + (p[0] - cx) * .08, p[1] + (p[1] - cy) * .08];
  x.save(); x.beginPath(); const p0 = gen(d[0]), p1 = gen(d[1]), p2 = gen(d[2]); x.moveTo(...p0); x.lineTo(...p1); x.lineTo(...p2); x.closePath(); x.clip();
  x.setTransform(a, b, c2, d2, e, f); x.drawImage(img, 0, 0); x.restore();
}

// ---------------------------------------------------------------- ULTİ nabız monitörü
const kalpC = $("#kalp"), kalpX = kalpC.getContext("2d"); let kalpF = 0, kalpBip = 0;
function kalpCiz(dt) {
  if (!ayar.ulti) return;
  const bpm = D.olu ? 0 : Math.max(40, Math.min(170, 72 + (100 - D.can) * .9 + (D.sok > 0 ? 40 : 0)));
  kalpF += dt * bpm / 60;
  kalpX.drawImage(kalpC, -3, 0);
  kalpX.fillStyle = "#000"; kalpX.fillRect(257, 0, 3, 88);
  const faz = kalpF % 1, y = D.olu ? 44 : faz < .08 ? 44 - Math.sin(faz / .08 * Math.PI) * 34 : faz < .14 ? 44 + Math.sin((faz - .08) / .06 * Math.PI) * 12 : 44;
  kalpX.strokeStyle = D.olu ? "#ff4040" : "#40ff80"; kalpX.lineWidth = 3; kalpX.beginPath(); kalpX.moveTo(256, kalpY); kalpX.lineTo(259, y); kalpX.stroke(); kalpY = y;
  if (!D.olu && faz < kalpBip) ses.cal("bip"); kalpBip = faz;
  if (D.olu && (D.zaman % 1.2) < dt) ses.cal("bip");
}
let kalpY = 44;

// ---------------------------------------------------------------- ana döngü
let son = performance.now(), birikim = 0, dokuT = 0;
const yazilan = {};
function yaz(sec, metin) { if (yazilan[sec] !== metin) { yazilan[sec] = metin; $(sec).textContent = metin; } }
// kare süresi ortalaması ile çözünürlük ayarı
let kareOrt = 16, dprT = 0, dprDustu = -99;
function dprAyarla(dt, simdi) {
  kareOrt += (dt * 1000 - kareOrt) * .05;
  dprT += dt; if (dprT < 2) return; dprT = 0;
  let yeni = dpr;
  if (kareOrt > 26 && dpr > .75) { yeni = Math.max(.75, dpr - .25); dprDustu = simdi; }
  else if (kareOrt < 18.5 && dpr < DPR_UST && simdi - dprDustu > 15000) yeni = Math.min(DPR_UST, dpr + .25);
  if (yeni !== dpr) { dpr = yeni; r.setPixelRatio(dpr); r.setSize(innerWidth, innerHeight); }
}
const ADIM = 1 / 60;
let zamanO = 1, killCamT = 0;
function killCam() { if (killCamT > 0) return; killCamT = 1.6; document.body.classList.add("sinema"); }
function dongu(simdi) {
  requestAnimationFrame(dongu);
  const ham = (simdi - son) / 1000;
  const gdt = Math.min(.05, ham); son = simdi;
  // ağır çekim: ölüm/kafa patlaması anında kısa süre, ya da menüden sürekli
  killCamT = Math.max(0, killCamT - gdt);
  zamanO += ((killCamT > 0 ? .2 : ayar.agir ? .35 : 1) - zamanO) * Math.min(1, gdt * 10);
  if (killCamT <= 0 && document.body.classList.contains("sinema")) document.body.classList.remove("sinema");
  const dt = gdt * zamanO;
  if (ham < .5) dprAyarla(ham, simdi);
  if (!insan || !rag) { r.render(sahne, kamera); return; }
  D.zaman += dt;
  if (tut) tut.t += dt;
  // durum zamanlayıcıları
  if (D.sersem > 0) D.sersem -= dt;
  D.sonDarbe = (D.sonDarbe ?? 99) + dt;
  D.denge = Math.max(0, (D.denge || 0) - dt * .35);
  rag.destek = 0;
  if (mod === "ragdoll") {
    if (D.olu) rag.kas = 0;
    else if (ayar.ulti) rag.kas = .5;
    else rag.kas += ((D.sersem > 0 ? .12 : .3) - rag.kas) * Math.min(1, dt * 2);
    // sakinleşince kendi kendine kalkar
    let hiz = 0; for (const ad in rag.p) if (!kokKopuk(ad)) hiz = Math.max(hiz, rag.p[ad].govde.velocity.length());
    sakinT = hiz < .8 ? sakinT + dt : 0;
    if (sakinT > .6 && kalkabilirMi()) kalkBaslat();
  }
  // elektrik: kasılmalar (ayaktayken titrer, uzun sürerse yığılır)
  if (D.sok > 0) {
    D.sok -= dt; D.sokSure = (D.sokSure || 0) + dt; D.cene = .45 * Math.random();
    if (mod === "anim" && D.sokSure > 2.2) devril();
    if (mod === "ragdoll") rag.hepsi(g => g.applyImpulse(new C.Vec3((Math.random() - .5) * g.mass * .25, (Math.random() - .3) * g.mass * .25, (Math.random() - .5) * g.mass * .25), g.position));
  } else D.sokSure = Math.max(0, (D.sokSure || 0) - dt);
  if (mod === "anim") {
    pozAgirliklari(dt);
    animW = anim.hesapla(dt, kamera.position, yerelOzel);
    kinematikSur(animW, dt);
    yuzCevir(dt);
  }
  // yanma
  if (D.yanma > 0) {
    D.yanma -= dt;
    const adlar = Object.keys(rag.p).filter(a => !kokKopuk(a) || true);
    for (let i = 0; i < 2; i++) { const g = rag.p[adlar[Math.random() * adlar.length | 0]].govde; pc.ates(new THREE.Vector3(g.position.x, g.position.y, g.position.z), 1); }
    if (Math.random() < dt * 4) { const u = Math.random(), v = Math.random(); insan.hasar.yanik(u, v, .02, .15); }
    hasarVer(dt * 3, true);
    if (!D.olu && Math.random() < dt) konus("alev");
  }
  // bombalar
  for (let i = bombalar.length - 1; i >= 0; i--) {
    const b = bombalar[i]; b.t -= dt; b.m.position.copy(b.g.position); b.m.quaternion.copy(b.g.quaternion);
    b.bip -= dt; if (b.bip <= 0) { ses.cal("bip"); b.bip = Math.max(.08, b.t * .25); }
    pc.kivilcim(b.m.localToWorld(new THREE.Vector3(0, .11, 0)), 1, .8);
    if (b.t <= 0) { bombalar.splice(i, 1); patlat(b); }
  }
  patlamaIsigi.intensity *= Math.pow(.02, dt);
  // fizik
  surekliAdim(dt);
  birikim += dt;
  let n = 0;
  while (birikim >= ADIM && n < 3) { rag.adim(ADIM); dunya.step(ADIM); birikim -= ADIM; n++; }
  if (n === 3) birikim = 0;
  // ani darbe algılama: hızlı yere çarpma
  const kafaHiz = rag.p.kafa.govde.velocity.length();
  if (mod === "ragdoll" && !D.olu && kafaHiz > 6 && rag.p.kafa.govde.position.y < .3) { hasarVer(kafaHiz * 1.5); ses.cal("darbe", .7); D.sersem = Math.max(D.sersem, 2); if (!ayar.kansiz) { const k = rag.p.kafa.govde.position; zemin.leke(k.x, k.z, .08); } konus("dus"); }
  kanamaAdim(dt);
  yuzKemikleri(dt);
  insanSur();
  roketAdim(dt); okSur();
  isabet.yeniKare();
  gudukSur(dt); takipSur();
  organ.adim();
  if (kaskParca) { const g = kaskParca.g; kaskParca.m.matrix.compose(new THREE.Vector3(g.position.x, g.position.y, g.position.z), new THREE.Quaternion(g.quaternion.x, g.quaternion.y, g.quaternion.z, g.quaternion.w), new THREE.Vector3(1, 1, 1)).multiply(kaskParca.ofset); }
  if (URLP.has("fizgor")) fizikGoster();
  kan.adim(dt); pc.adim(dt, zemin);
  // doku yüklemeleri saniyede ~12 kez (her karede 1024'lük doku göndermek takılma yapıyordu)
  oda.guncelle(dt, rag.p.kalca.govde.position, rag.p.kafa.govde.position);
  dokuT += dt; if (dokuT > .085) { dokuT = 0; insan.hasar.guncelle(); insan.kiyafetHasar.guncelle(); zemin.guncelle(); }
  // konuşma balonu kafanın üstünde
  if (balonT > 0) {
    balonT -= dt;
    const kp = kokKopuk("kafa") ? null : new THREE.Vector3().setFromMatrixPosition(insan.kemik.kafa.matrixWorld).add(new THREE.Vector3(0, .32, 0)).project(kamera);
    const b = $("#balon");
    if (kp) { b.style.left = Math.max(120, Math.min(innerWidth - 120, (kp.x * .5 + .5) * innerWidth)) + "px"; b.style.top = Math.max(110, (-kp.y * .5 + .5) * innerHeight) + "px"; }
    if (balonT <= 0 || !kp) b.style.opacity = 0;
  }
  D.bosT += dt; if (D.bosT > 12 && !D.olu) { konus("bos"); D.bosT = 0; }
  if (D.can < 25 && !D.olu && Math.random() < dt * .2) konus("bitkin");
  D.ofke = Math.max(0, D.ofke - dt * .3);
  D.komboT -= dt; if (D.komboT <= 0) D.kombo = 0;
  yaz("#kombo", D.kombo > 2 ? `x${D.kombo} KOMBO` : "");
  if (durumT > 0) { durumT -= dt; if (durumT <= 0) $("#durum").textContent = durumSatiri(); }
  D.sarsinti = Math.max(0, D.sarsinti - dt * 1.5);
  if ((D.zaman % .25) < dt) { arayuzGuncelle(); if (durumT <= 0) $("#durum").textContent = durumSatiri(); }
  kalpCiz(dt);
  kameraSur(dt);
  r.render(sahne, kamera);
  if (D.puan > (D.kayitliPuan || 0) + 50) { Hafiza.ekle("puan", Math.round(D.puan - (D.kayitliPuan || 0))); D.kayitliPuan = D.puan; }
}
function pozAgirliklari(dt) {
  const H = anim.hedefW, rahat = D.bosT > 6;
  const silah = ["bicak", "testere", "balyoz", "alev", "bomba", "sok", "sopa", "ok"].includes(alet), tabanca = ["tabanca", "pompali", "roket"].includes(alet);
  H.eller = tabanca && !rahat && !D.olu ? 1 : 0;
  H.korku = silah ? (rahat ? .3 : .9) : (D.sonDarbe < 2.2 ? .9 : 0);
  H.belde = alet === "el" && D.bosT > 7 && D.can > 50 ? 1 : 0;
  H.aci = Math.max(0, Math.min(1, (50 - D.can) / 35)) * (D.kopanlar.size ? 1 : .9);
  H.panik = D.yanma > 0 ? 1 : 0;
  if (H.panik) { H.korku = 0; H.eller = 0; }
  anim.titreme = D.sok > 0 ? 1 : Math.max(0, anim.titreme - dt * 2.5);
  anim.bakisW = anim.kalk ? 0 : Math.min(1, (anim.bakisW ?? 1) + dt);
}
// kamera arkasına geçince kukla dönüp yüzünü sana çevirir
let donT = 0, donuyor = false;
function yuzCevir(dt) {
  const s = anim.bakisSapma || 0;
  if (anim.kalk) { donT = 0; donuyor = false; return; }
  if (Math.abs(s) > 1) donT += dt; else donT = 0;
  if (donT > .7) donuyor = true;
  if (donuyor) { anim.kok.yaw += Math.sign(s) * Math.min(Math.abs(s), dt * 2.2); if (Math.abs(s) < .12) donuyor = false; }
}
let fizMesh = null;
function fizikGoster() {
  if (!fizMesh) {
    fizMesh = [];
    const mat = new THREE.MeshBasicMaterial({ color: 0x00ff88, wireframe: true, depthTest: false, transparent: true, opacity: .6 });
    rag.hepsi(g => g.shapes.forEach((sh, i) => {
      const geo = sh.radius ? new THREE.SphereGeometry(sh.radius, 8, 6) : new THREE.BoxGeometry(sh.halfExtents.x * 2, sh.halfExtents.y * 2, sh.halfExtents.z * 2);
      const m = new THREE.Mesh(geo, mat); m.renderOrder = 9; sahne.add(m); fizMesh.push([m, g, i]);
    }));
  }
  for (const [m, g, i] of fizMesh) {
    const o = g.shapeOffsets[i], q = g.quaternion;
    const w = g.pointToWorldFrame(o);
    m.position.set(w.x, w.y, w.z); m.quaternion.set(q.x, q.y, q.z, q.w);
  }
}
function durumSatiri() {
  const ad = (ayar.isim || "").trim();
  const d = D.olu ? "💀 Öldü" : D.sersem > 0 ? "😵 Sersem" : D.yanma > 0 ? "🔥 Yanıyor" : D.can < 30 ? "🩸 Ağır yaralı" : "🙂 Ayakta";
  return (ad ? ad + " · " : "") + d + (ayar.olumsuz ? " · ♾️" : "") + (ayar.kansiz ? " · kansız" : "");
}

// ---------------------------------------------------------------- başlat
(async () => {
  try {
    if (GOMULU) { const g = $("#geri"); g.style.display = "block"; g.onclick = () => {
      if (window.DedoHost) { try { window.DedoHost.geri(); } catch {} return; }
      if (window.parent !== window) { window.parent.postMessage("k3d-geri", location.origin); return; }
      history.length > 1 ? history.back() : window.close();
    }; }
    aletCiz();
    varlik = await (await fetch(KOK + "varlik.json")).json();
    const yuz = depo.al("k3d_yuz"); if (yuz) fotoKaynak = await resimYukle(yuz);
    await kuklaKur();
    kameraSifirla();
    if (fotoKaynak) await yuzUygula();
    $("#yukleme").style.display = "none";
    requestAnimationFrame(dongu);
    setTimeout(() => konus("selam", 1, Hafiza.selam(ayar.isim, false)), 700);
    window.__k3d = { yuzBak: () => { kam.uz = 1.0; kam.aci = 0; kam.yuk = .05; kameraHedefKafa = true; }, ekran: ad => { const g = rag.p[ad].govde.position; const v = new THREE.Vector3(g.x, g.y, g.z).project(kamera); return [(v.x * .5 + .5) * innerWidth, (-v.y * .5 + .5) * innerHeight]; }, D: () => D, rag: () => rag, insan: () => insan, kopar, karinAc, kafaPatlat, eylemDokun, vur, alet: a => { alet = a; aletCiz(); }, patlat: p => { bombaBirak(p); }, kam, menuIslem, ayar, zemin, mod: () => mod, pompaliAtes, roketAt, okSayi: () => oklar.length, roketSayi: () => roketler.length, zamanO: () => zamanO, animKalk: () => !!anim?.kalk, anim: () => anim };
  } catch (e) {
    console.error(e);
    $("#yukleme small").textContent = "Yüklenemedi: " + (e?.message || e) + ". Cihaz 3D (WebGL) desteklemiyor olabilir.";
  }
})();
