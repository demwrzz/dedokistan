// İnsan modeli: yükleme, malzemeler, hasar dokusu (yara/morluk/kan boyama), iskelet sürme, kabuk (kask/zırh)
import * as THREE from "three";
import { GLTFLoader } from "three/examples/jsm/loaders/GLTFLoader.js";
import { clone as iskeletKopya } from "three/examples/jsm/utils/SkeletonUtils.js";

const yukleyici = new GLTFLoader();
const dokuY = new THREE.TextureLoader();
const dokuOnbellek = new Map();
export function doku(url, srgb = true) {
  const k = url + (srgb ? "|s" : "|l");
  if (dokuOnbellek.has(k)) return dokuOnbellek.get(k);
  const t = dokuY.load(url);
  t.flipY = false;
  t.colorSpace = srgb ? THREE.SRGBColorSpace : THREE.NoColorSpace;
  t.anisotropy = 4;
  dokuOnbellek.set(k, t);
  return t;
}

// ---------------------------------------------------------------- hasar tuvali
function gozenekDokusu() {
  const N = 256, h = new Float32Array(N * N);
  for (let k = 0; k < 2200; k++) {
    const cx = Math.random() * N, cy = Math.random() * N, r = .8 + Math.random() * 1.6, d = .5 + Math.random() * .5;
    for (let y = Math.floor(cy - r - 1); y <= cy + r + 1; y++) for (let x = Math.floor(cx - r - 1); x <= cx + r + 1; x++) {
      const q = Math.hypot(x - cx, y - cy) / r; if (q < 1) h[((y + N) % N) * N + ((x + N) % N)] -= d * (1 - q * q);
    }
  }
  for (let i = 0; i < h.length; i++) h[i] += (Math.random() - .5) * .12;
  const c = document.createElement("canvas"); c.width = c.height = N; const x = c.getContext("2d"), im = x.createImageData(N, N);
  const H = (i, j) => h[((j + N) % N) * N + ((i + N) % N)];
  for (let j = 0; j < N; j++) for (let i = 0; i < N; i++) {
    const dx = (H(i + 1, j) - H(i - 1, j)) * 1.5, dy = (H(i, j + 1) - H(i, j - 1)) * 1.5, l = Math.hypot(dx, dy, 1), o = (j * N + i) * 4;
    im.data[o] = (-dx / l * .5 + .5) * 255; im.data[o + 1] = (dy / l * .5 + .5) * 255; im.data[o + 2] = (1 / l * .5 + .5) * 255; im.data[o + 3] = 255;
  }
  x.putImageData(im, 0, 0);
  const t = new THREE.CanvasTexture(c); t.wrapS = t.wrapT = THREE.RepeatWrapping; t.anisotropy = 4;
  return t;
}

// Her hasar alabilen yüzey (deri, kıyafet) UV uzayında bir tuval taşır; yara, morluk, kan, yanık buraya boyanır.
export class Hasar {
  constructor(boyut) {
    this.c = document.createElement("canvas");
    this.c.width = this.c.height = boyut;
    this.x = this.c.getContext("2d");
    this.t = new THREE.CanvasTexture(this.c);
    this.t.flipY = false;
    this.t.colorSpace = THREE.SRGBColorSpace;
    this.b = boyut;
    this.kirli = false;
    // kıyafetlerde karın deliği (shader yeniden derlenmesin diye baştan var, kapalı)
    this.delikM = { value: new THREE.Vector3() }; this.delikA = { value: 0 };
  }
  temizle() { this.x.clearRect(0, 0, this.b, this.b); this.t.needsUpdate = true; }
  guncelle() { if (this.kirli) { this.t.needsUpdate = true; this.kirli = false; } }
  _leke(u, v, r, ic, dis, a = 1) {
    const x = this.x, X = u * this.b, Y = v * this.b, R = r * this.b;
    const g = x.createRadialGradient(X, Y, 0, X, Y, R);
    g.addColorStop(0, ic); g.addColorStop(.55, dis); g.addColorStop(1, "rgba(0,0,0,0)");
    x.globalAlpha = a; x.fillStyle = g; x.beginPath(); x.arc(X, Y, R, 0, 7); x.fill(); x.globalAlpha = 1;
    this.kirli = true;
  }
  morluk(u, v, r = .03, a = .5) {
    // kızarıklık -> mor morluk; üst üste bindikçe koyulaşır
    this._leke(u, v, r * 1.4, "rgba(190,40,50,.35)", "rgba(170,40,60,.12)", a);
    this._leke(u, v, r, "rgba(70,20,70,.7)", "rgba(110,30,70,.3)", a);
  }
  kan(u, v, r = .02, a = .9) {
    // düzensiz kan lekesi: merkezde koyu, kenara doğru incelen birkaç örtüşen damla
    this._leke(u, v, r * 1.25, "rgba(90,0,4,.55)", "rgba(100,0,5,.25)", a);
    this._leke(u, v, r * .8, "rgba(75,0,3,.95)", "rgba(95,0,4,.7)", a);
    for (let i = 0; i < 3; i++) {
      const aci = Math.random() * 6.28, m = r * Math.random() * .7;
      this._leke(u + Math.cos(aci) * m, v + Math.sin(aci) * m, r * (.35 + Math.random() * .35), "rgba(70,0,3,.9)", "rgba(90,0,4,.5)", a);
    }
  }
  kesik(u1, v1, u2, v2, kalin = .006) {
    const x = this.x, b = this.b;
    if (Math.hypot(u2 - u1, v2 - v1) > .08) return; // UV dikişinden atlama
    x.lineCap = "round"; x.lineJoin = "round";
    // dış: kanlı kenar, iç: açık yara (koyu kırmızı, ince)
    x.strokeStyle = "rgba(120,6,10,.35)"; x.lineWidth = kalin * b * 2.2;
    x.beginPath(); x.moveTo(u1 * b, v1 * b); x.lineTo(u2 * b, v2 * b); x.stroke();
    x.strokeStyle = "rgba(70,0,4,.9)"; x.lineWidth = kalin * b * .9;
    x.beginPath(); x.moveTo(u1 * b, v1 * b);
    for (let i = 1; i <= 3; i++) { const t = i / 3; x.lineTo((u1 + (u2 - u1) * t) * b + (Math.random() - .5) * kalin * b * .5, (v1 + (v2 - v1) * t) * b + (Math.random() - .5) * kalin * b * .5); }
    x.stroke();
    x.strokeStyle = "rgba(25,0,0,.95)"; x.lineWidth = Math.max(1, kalin * b * .35);
    x.beginPath(); x.moveTo(u1 * b, v1 * b); x.lineTo(u2 * b, v2 * b); x.stroke();
    this.kirli = true;
  }
  delik(u, v, r = .006) {
    this._leke(u, v, r * 4, "rgba(120,0,6,.9)", "rgba(110,0,6,.45)", 1);
    this._leke(u, v, r * 1.6, "rgba(60,0,0,1)", "rgba(80,0,0,.9)", 1);
    this._leke(u, v, r, "rgba(8,0,0,1)", "rgba(15,0,0,1)", 1);
  }
  yanik(u, v, r = .03, a = .6) {
    this._leke(u, v, r * 1.5, "rgba(120,40,20,.5)", "rgba(110,50,30,.2)", a);
    this._leke(u, v, r, "rgba(25,12,8,.9)", "rgba(50,22,12,.6)", a);
  }
  is(u, v, r = .03) { this._leke(u, v, r, "rgba(20,20,25,.45)", "rgba(20,20,25,.15)", .7); }
  acikYara(u, v, r = .05) {
    // karın açıldığında: kenarı kanlı, içi koyu kırmızı et
    this._leke(u, v, r * 1.5, "rgba(120,0,6,.95)", "rgba(120,0,6,.6)", 1);
    this._leke(u, v, r, "rgba(40,0,2,1)", "rgba(70,4,6,1)", 1);
  }
}

// Malzemeye hasar katmanı + (gövdede) görünürlük maskesi ekler
export function hasarli(mat, hasar, maskeli) {
  mat.onBeforeCompile = sh => {
    sh.uniforms.hasarDoku = { value: hasar.t };
    sh.uniforms.delikM = hasar.delikM; sh.uniforms.delikA = hasar.delikA;
    let vs = sh.vertexShader, fs = sh.fragmentShader;
    if (maskeli) {
      vs = vs.replace("#include <common>", "#include <common>\nattribute float gor;\nvarying float vGor;")
        .replace("#include <begin_vertex>", "#include <begin_vertex>\nvGor = gor;");
    } else {
      vs = vs.replace("#include <common>", "#include <common>\nvarying vec3 vBag;").replace("#include <begin_vertex>", "#include <begin_vertex>\nvBag = position;");
    }
    fs = fs.replace("#include <common>", "#include <common>\nuniform sampler2D hasarDoku;\nuniform vec3 delikM;\nuniform float delikA;\n" + (maskeli ? "varying float vGor;\n" : "varying vec3 vBag;\n"))
      .replace("#include <map_fragment>", `#include <map_fragment>
        ${maskeli ? "if (vGor < 0.5) discard;" : "if (delikA > 0.5) { vec2 dd = (vBag.xy - delikM.xy) / vec2(.13,.14); if (vBag.z > delikM.z - .07 && dot(dd,dd) < 1.0) discard; }"}
        vec4 hs = texture2D(hasarDoku, vMapUv);
        diffuseColor.rgb = mix(diffuseColor.rgb, hs.rgb, hs.a);
        float islak = hs.a * clamp((hs.r - hs.g) * 3.0, 0.0, 1.0);`)
      .replace("#include <roughnessmap_fragment>", "#include <roughnessmap_fragment>\nroughnessFactor = mix(roughnessFactor, 0.22, islak);");
    sh.vertexShader = vs; sh.fragmentShader = fs;
  };
  mat.customProgramCacheKey = () => (maskeli ? "hm" : "h");
  return mat;
}

// ---------------------------------------------------------------- model
export async function modelYukle(kok, varlik, cins) {
  const g = await yukleyici.loadAsync(kok + varlik.cinsler[cins].glb);
  return g.scene;
}

export const SURULEN = ["kalca", "karin", "gogus", "kafa", "kol_L", "onkol_L", "el_L", "kol_R", "onkol_R", "el_R", "uyluk_L", "baldir_L", "ayak_L", "uyluk_R", "baldir_R", "ayak_R"];
// sürülmeyen kemiklerin hangi parçaya ait sayılacağı (vuruş -> parça)
export const PARCA_ESLE = { omuz_L: "gogus", omuz_R: "gogus", boyun: "kafa", cene: "kafa", goz_L: "kafa", goz_R: "kafa", kapak_L: "kafa", kapak_R: "kafa", altkapak_L: "kafa", altkapak_R: "kafa" };

export class Insan {
  constructor(sahne, kok, varlik, cins, ayar) {
    this.sahne = sahne; this.kok = kok; this.varlik = varlik; this.cins = cins; this.ayar = ayar;
    this.kopyalar = [];
  }
  async kur() {
    const kok = this.kok, V = this.varlik.cinsler[this.cins];
    this.model = await modelYukle(kok, this.varlik, this.cins);
    this.sahne.add(this.model);
    this.mesh = {};
    this.model.traverse(o => {
      if (o.isSkinnedMesh) {
        this.mesh[o.name] = o; o.castShadow = true; o.receiveShadow = true; o.frustumCulled = false;
        o.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 100);
      }
    });
    const govde = this.mesh.govde;
    this.iskelet = govde.skeleton;
    this.kemik = {};
    for (const b of this.iskelet.bones) { this.kemik[b.name] = b; }
    this.model.updateMatrixWorld(true);
    // dinlenme (bağlama) durumu
    this.dinlenme = {};
    for (const b of this.iskelet.bones) {
      this.dinlenme[b.name] = { yerel: b.matrix.clone(), dunya: b.matrixWorld.clone() };
      b.matrixAutoUpdate = false;
    }
    // malzemeler
    this.hasar = new Hasar(1024);
    this.kiyafetHasar = new Hasar(512);
    this.deriMalz = hasarli(new THREE.MeshPhysicalMaterial({ roughness: .52, sheen: .2, sheenRoughness: .7, sheenColor: new THREE.Color(.9, .45, .4), clearcoat: .05, clearcoatRoughness: .6 }), this.hasar, true);
    govde.material = this.deriMalz;
    // gözenek ayrıntısı: döşenen ince normal haritası (yakından bakınca deri plastik görünmesin)
    this.deriMalz.normalMap = gozenekDokusu(); this.deriMalz.normalMap.repeat.set(28, 28); this.deriMalz.normalScale.set(.22, .22);
    // görünürlük özniteliği (kıyafet altında kalan deri gizlenir: iç içe geçme olmasın)
    const n = govde.geometry.attributes.position.count;
    this.gor = new THREE.BufferAttribute(new Float32Array(n).fill(1), 1);
    govde.geometry.setAttribute("gor", this.gor);
    this.mhid = govde.geometry.attributes._mhid.array;
    for (const [ad, p] of Object.entries(V.parcalar)) {
      const m = this.mesh[ad]; if (!m || ad === "gozler") continue;
      const mz = p.malz; if (!mz) continue;
      const kiyafet = ad.startsWith("kiyafet") || ad === "ayakkabi";
      const mat = new THREE.MeshStandardMaterial({
        map: mz.renk ? doku(kok + mz.renk) : null, normalMap: mz.normal ? doku(kok + mz.normal, false) : null,
        roughness: mz.puruz, metalness: 0, side: mz.ciftYuz ? THREE.DoubleSide : THREE.FrontSide,
        alphaTest: mz.alfa === "mask" ? .5 : 0, transparent: false,
      });
      if (ad.startsWith("sac")) { mat.alphaTest = .4; mat.roughness = .72; mat.alphaToCoverage = true; }
      if (ad === "kaslar" || ad === "kirpik") { mat.alphaTest = .3; m.castShadow = false; }
      if (kiyafet) hasarli(mat, this.kiyafetHasar, false);
      m.material = mat;
    }
    this.gozMalz = new THREE.MeshPhysicalMaterial({ roughness: .05, clearcoat: 1, clearcoatRoughness: .02 });
    this.mesh.gozler.material = this.gozMalz;
    this.mesh.gozler.castShadow = false;
    // kask ve zırh: vücudun kafa/gövde yüzeyinden türetilmiş, vücuda oturan kabuklar
    this.kask = this.kabuk(v => v.kafa && v.y > this.gozY + .035, .028, this.kaskMalz());
    this.zirh = this.kabuk(v => v.govde && v.y > this.belY && v.y < this.boyunY, .045, this.zirhMalz());
    this.kask.visible = this.zirh.visible = false;
    this.giydir(this.ayar);
  }

  get gozY() { return this._gozY ??= new THREE.Vector3().setFromMatrixPosition(this.dinlenme.goz_L.dunya).y; }
  get belY() { return this._belY ??= new THREE.Vector3().setFromMatrixPosition(this.dinlenme.karin.dunya).y - .06; }
  get boyunY() { return this._boyunY ??= new THREE.Vector3().setFromMatrixPosition(this.dinlenme.boyun.dunya).y - .02; }

  kaskMalz() {
    const c = document.createElement("canvas"); c.width = c.height = 256; const x = c.getContext("2d");
    x.fillStyle = "#3d4a33"; x.fillRect(0, 0, 256, 256);
    for (let i = 0; i < 2600; i++) { x.fillStyle = `rgba(${Math.random() < .5 ? "0,0,0" : "255,255,255"},${Math.random() * .06})`; x.fillRect(Math.random() * 256, Math.random() * 256, 2, 2); }
    const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace;
    return new THREE.MeshStandardMaterial({ map: t, roughness: .55, metalness: .25, side: THREE.DoubleSide });
  }
  zirhMalz() {
    const c = document.createElement("canvas"); c.width = c.height = 256; const x = c.getContext("2d");
    x.fillStyle = "#23262b"; x.fillRect(0, 0, 256, 256);
    x.strokeStyle = "rgba(255,255,255,.06)"; x.lineWidth = 2;
    for (let i = 0; i < 256; i += 16) { x.beginPath(); x.moveTo(0, i); x.lineTo(256, i); x.stroke(); }
    for (let i = 0; i < 3000; i++) { x.fillStyle = `rgba(0,0,0,${Math.random() * .1})`; x.fillRect(Math.random() * 256, Math.random() * 256, 2, 2); }
    const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(3, 3);
    return new THREE.MeshStandardMaterial({ map: t, roughness: .85, metalness: .05, side: THREE.DoubleSide });
  }

  // Vücut yüzeyinin bir bölümünü normal yönünde şişirip ayrı bir derili kabuk yapar
  kabuk(secici, kalinlik, mat) {
    const g = this.mesh.govde.geometry;
    const P = g.attributes.position, N = g.attributes.normal, J = g.attributes.skinIndex, Wt = g.attributes.skinWeight;
    const bones = this.iskelet.bones.map(b => b.name);
    const KAFA = new Set(["kafa", "cene", "goz_L", "goz_R", "kapak_L", "kapak_R", "altkapak_L", "altkapak_R"]);
    const GOVDE = new Set(["karin", "gogus", "omuz_L", "omuz_R", "kalca"]);
    const al = new Uint8Array(P.count);
    for (let i = 0; i < P.count; i++) {
      let kafa = 0, govde = 0;
      for (let k = 0; k < 4; k++) { const ad = bones[J.getComponent(i, k)], w = Wt.getComponent(i, k); if (KAFA.has(ad)) kafa += w; if (GOVDE.has(ad)) govde += w; }
      al[i] = secici({ y: P.getY(i), kafa: kafa > .6, govde: govde > .75 }) ? 1 : 0;
    }
    const idx = g.index.array, yeni = [];
    for (let i = 0; i < idx.length; i += 3) if (al[idx[i]] && al[idx[i + 1]] && al[idx[i + 2]]) yeni.push(idx[i], idx[i + 1], idx[i + 2]);
    const kg = g.clone();
    kg.setIndex(yeni);
    const p2 = kg.attributes.position;
    for (let i = 0; i < p2.count; i++) p2.setXYZ(i, P.getX(i) + N.getX(i) * kalinlik, P.getY(i) + N.getY(i) * kalinlik, P.getZ(i) + N.getZ(i) * kalinlik);
    kg.deleteAttribute("gor"); kg.deleteAttribute("_mhid");
    const m = new THREE.SkinnedMesh(kg, mat);
    m.bind(this.iskelet, this.mesh.govde.bindMatrix);
    m.castShadow = true; m.frustumCulled = false; m.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 100);
    this.mesh.govde.parent.add(m);
    return m;
  }

  // görünüş ayarlarını uygula
  giydir(a) {
    this.ayar = a;
    const V = this.varlik.cinsler[this.cins], kok = this.kok;
    const deri = V.deriler[Math.max(0, Math.min(V.deriler.length - 1, a.ten | 0))];
    this.deriDoku = doku(kok + deri.doku);
    this.deriMalz.map = a.yuzTuval ? a.yuzTuval : this.deriDoku;
    this.deriMalz.needsUpdate = true;
    for (const [ad, m] of Object.entries(this.mesh)) {
      if (ad.startsWith("sac")) { m.visible = ad === a.sac; m.material.color = new THREE.Color(a.sacRenk || "#3b2a20"); }
      if (ad.startsWith("kiyafet")) m.visible = ad === a.kiyafet;
    }
    if (this.mesh.kaslar) this.mesh.kaslar.material.color = new THREE.Color(a.sacRenk || "#3b2a20").lerp(new THREE.Color("#2a1d16"), .4);
    this.gozMalz.map = doku(kok + this.varlik.gozler[a.goz] || Object.values(this.varlik.gozler)[0]);
    this.gozMalz.needsUpdate = true;
    // kıyafetin örttüğü deriyi gizle
    const sil = new Set([...(V.parcalar[a.kiyafet]?.sil || []), ...(V.parcalar.ayakkabi?.sil || [])]);
    const arr = this.gor.array;
    for (let i = 0; i < arr.length; i++) arr[i] = sil.has(this.mhid[i]) ? 0 : 1;
    this.gor.needsUpdate = true;
    this.kask.visible = !!a.kask; this.zirh.visible = !!a.zirh;
  }

  // Vuruşun hangi parçaya geldiği: yüzün köşelerindeki en ağır kemik
  parcaBul(hit) {
    const m = hit.object, g = m.geometry; if (!g.attributes.skinIndex || !hit.face) return "gogus";
    const top = {};
    for (const i of [hit.face.a, hit.face.b, hit.face.c]) for (let k = 0; k < 4; k++) {
      const b = m.skeleton.bones[g.attributes.skinIndex.getComponent(i, k)].name, w = g.attributes.skinWeight.getComponent(i, k);
      top[b] = (top[b] || 0) + w;
    }
    let en = "gogus", ew = -1; for (const [b, w] of Object.entries(top)) if (w > ew) { ew = w; en = b; }
    return PARCA_ESLE[en] || en;
  }

  kopya() {
    const k = iskeletKopya(this.model);
    k.traverse(o => { if (o.isSkinnedMesh) { o.frustumCulled = false; o.castShadow = true; o.boundingSphere = new THREE.Sphere(new THREE.Vector3(), 100); } if (o.isBone) o.matrixAutoUpdate = false; });
    this.sahne.add(k);
    this.kopyalar.push(k);
    return k;
  }

  yokEt() {
    this.sahne.remove(this.model);
    for (const k of this.kopyalar) this.sahne.remove(k);
    this.hasar.t.dispose(); this.kiyafetHasar.t.dispose();
  }
}
