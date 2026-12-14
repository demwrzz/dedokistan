// Prosedürel animasyon: ayakta duruş, nefes, ağırlık aktarma, bakış, korku/acı/el-belde pozları,
// vuruş tepkileri (yaylar) ve yerden kalkış. Kollar ve bacaklar iki kemikli IK ile çözülür,
// ayaklar yere basılı kalır. Çıktı: her kemiğin dünya matrisi.
import * as THREE from "three";

const V = (x = 0, y = 0, z = 0) => new THREE.Vector3(x, y, z);
const _q = new THREE.Quaternion(), _q2 = new THREE.Quaternion(), _e = new THREE.Euler();
const _m = new THREE.Matrix4(), _m2 = new THREE.Matrix4(), _p = V(), _p2 = V(), _s = V(), _bir = V(1, 1, 1);

function eulerQ(v, hedef = new THREE.Quaternion()) { return hedef.setFromEuler(_e.set(v.x, v.y, v.z, "YXZ")); }
// matrisi dünya noktası h etrafında q kadar döndür
function etrafinda(M, h, q) {
  _m.makeTranslation(-h.x, -h.y, -h.z); M.premultiply(_m);
  _m.makeRotationFromQuaternion(q); M.premultiply(_m);
  _m.makeTranslation(h.x, h.y, h.z); M.premultiply(_m);
  return M;
}

// sönümlü yay (3 eksen)
class Yay {
  constructor(k, c) { this.k = k; this.c = c; this.x = V(); this.v = V(); }
  it(d) { this.v.add(d); }
  adim(dt) {
    const n = Math.max(1, Math.ceil(dt / .008)), h = dt / n;
    for (let i = 0; i < n; i++) {
      this.v.addScaledVector(this.x, -this.k * h).multiplyScalar(Math.max(0, 1 - this.c * h));
      this.x.addScaledVector(this.v, h);
    }
    this.x.clampScalar(-1.2, 1.2);
  }
}

function poz() {
  return { kalcaOff: V(), kalcaE: V(), karinE: V(), gogusE: V(), boyunE: V(), kafaE: V(),
    elL: V(), elR: V(), polL: V(), polR: V(), elLkok: 0, elRkok: 0 }; // elXkok: 0 = göğüse bağlı, 1 = köke (yere) bağlı
}
function karistir(a, b, w) {
  if (w <= 0) return a;
  for (const k in a) { if (typeof a[k] === "number") a[k] += (b[k] - a[k]) * w; else a[k].lerp(b[k], w); }
  return a;
}

export class Animasyon {
  constructor(insan) {
    this.i = insan;
    const R = insan.dinlenme, K = insan.kemik;
    this.R = R;
    // kemik sırası (ebeveyn önce)
    this.sira = []; this.eb = {};
    const gez = (b, e) => { this.sira.push(b.name); this.eb[b.name] = e; for (const c of b.children) if (c.isBone) gez(c, b.name); };
    gez(K.kalca, null);
    this.kokEb = K.kalca.parent.matrixWorld.clone();
    this.rp = {}; for (const ad of this.sira) this.rp[ad] = V().setFromMatrixPosition(R[ad].dunya);
    this.rq = {}; for (const ad of this.sira) this.rq[ad] = new THREE.Quaternion().setFromRotationMatrix(R[ad].dunya);
    const rp = this.rp;
    this.boy = { kol: rp.onkol_L.distanceTo(rp.kol_L), onkol: rp.el_L.distanceTo(rp.onkol_L), uyluk: rp.baldir_L.distanceTo(rp.uyluk_L), baldir: rp.ayak_L.distanceTo(rp.baldir_L) };
    this.W = {}; this.Wk = {}; for (const ad of this.sira) { this.W[ad] = new THREE.Matrix4(); this.Wk[ad] = new THREE.Matrix4(); }
    this.kokM = new THREE.Matrix4(); this.kokTers = new THREE.Matrix4();
    this.kok = { x: 0, z: 0, yaw: 0 };
    this.t = Math.random() * 10;
    // yaylar: gövde (eğilme), kafa, kalça (kayma), kollar
    this.yGovde = new Yay(70, 9); this.yKafa = new Yay(110, 10); this.yKalca = new Yay(60, 10); this.yKolL = new Yay(50, 8); this.yKolR = new Yay(50, 8);
    // poz ağırlıkları (yumuşak geçiş)
    this.w = { korku: 0, aci: 0, belde: 0, panik: 0, comel: 0, eller: 0 };
    this.hedefW = { ...this.w };
    this.bakis = V(); this.bakisW = 1;
    this.titreme = 0;
    this.kalk = null; // {t, sure, anlik: {ad: Matrix4 (kök uzayı)}}
    this._pz = { taban: poz(), korku: poz(), aci: poz(), belde: poz(), panik: poz(), comel: poz(), eller: poz() };
    this.p = poz();
  }

  kokAyarla(x, z, yaw) { this.kok.x = x; this.kok.z = z; this.kok.yaw = yaw; }
  _kokGuncelle() {
    this.kokM.makeRotationY(this.kok.yaw).setPosition(this.kok.x, 0, this.kok.z);
    this.kokTers.copy(this.kokM).invert();
  }
  // dünya yönünü karakter uzayına
  yerel(v) { return v.clone().applyQuaternion(_q.setFromAxisAngle(V(0, 1, 0), -this.kok.yaw)); }

  // vuruş tepkisi: yon (dünya), guc (0..~3), bolge: "kafa" | "govde" | "kol_L" | "kol_R" | "bacak"
  tepki(yonD, guc, bolge) {
    const d = this.yerel(yonD).normalize();
    const g = Math.min(3, guc);
    if (bolge === "kafa") {
      this.yKafa.it(V(-d.z * 1.4 + d.y * .5, d.x * 2.2, -d.x * 1.0).multiplyScalar(g * 3.5));
      this.yGovde.it(V(-d.z * .4, d.x * .5, -d.x * .3).multiplyScalar(g * 2));
    } else if (bolge === "kol_L" || bolge === "kol_R") {
      (bolge === "kol_L" ? this.yKolL : this.yKolR).it(d.clone().multiplyScalar(g * 1.6));
      this.yGovde.it(V(0, (bolge === "kol_L" ? -1 : 1) * g * .9, 0));
    } else {
      this.yGovde.it(V(-d.z * 1.1 + .25, d.x * .6, -d.x * .9).multiplyScalar(g * 2.4));
      this.yKafa.it(V(d.z * .5, 0, d.x * .4).multiplyScalar(g * 2));
    }
    this.yKalca.it(V(d.x, 0, d.z).multiplyScalar(g * .25));
  }

  // yerden kalkış: o anki (ragdoll) kemik dünyalarından başla
  kalkBasla(dunyaMatrisleri, sure = 1.5) {
    this._kokGuncelle();
    const anlik = {};
    for (const ad of this.sira) anlik[ad] = this.kokTers.clone().multiply(dunyaMatrisleri[ad]);
    this.kalk = { t: 0, sure, anlik };
    this.w.comel = this.hedefW.comel = 1;
  }

  _pozlar(dt) {
    const rp = this.rp, t = this.t, B = this.boy;
    const omY = rp.kol_L.y, omX = rp.kol_L.x, kafaY = rp.kafa.y, kafaZ = rp.kafa.z, kalcaY = rp.kalca.y;
    const sarkik = (B.kol + B.onkol) * .965;
    // taban: ayakta rahat duruş, nefes, ağırlık aktarma
    const tb = this._pz.taban;
    const nefes = Math.sin(t * 2 * Math.PI / 4.3), sal = Math.sin(t * 2 * Math.PI / 9.5), kipir = Math.sin(t * 1.7) * Math.sin(t * .63);
    tb.kalcaOff.set(sal * .022, -.012 + nefes * .003, 0);
    tb.kalcaE.set(.02, sal * .05 + kipir * .02, -sal * .035);
    tb.karinE.set(.015 + nefes * .008, -sal * .02, sal * .015);
    tb.gogusE.set(-.03 - nefes * .018, -sal * .02 + kipir * .015, sal * .02);
    tb.boyunE.set(.04, 0, 0); tb.kafaE.set(.02 + kipir * .02, kipir * .05, 0);
    tb.elL.set(omX + .07, omY - sarkik, rp.kol_L.z + .03 + nefes * .006); tb.elR.set(-omX - .07, omY - sarkik, rp.kol_R.z + .03 + nefes * .006);
    tb.polL.set(.35, 0, -1); tb.polR.set(-.35, 0, -1); tb.elLkok = tb.elRkok = 0;
    // korku: eller yüzü korur, hafif çömelir, kafa içeri
    const kr = this._pz.korku; kr.kalcaOff.set(sal * .01, -.06, -.04); kr.kalcaE.set(.08, 0, 0); kr.karinE.set(.12, 0, 0); kr.gogusE.set(.16, Math.sin(t * 3.1) * .05, 0);
    kr.boyunE.set(.1, 0, 0); kr.kafaE.set(.12, Math.sin(t * 2.3) * .08, 0);
    kr.elL.set(.1, kafaY + .07, kafaZ + .2 + Math.sin(t * 5) * .01); kr.elR.set(-.1, kafaY + .08, kafaZ + .2 + Math.sin(t * 4.3) * .01);
    kr.polL.set(1, -1.2, -.2); kr.polR.set(-1, -1.2, -.2); kr.elLkok = kr.elRkok = 0;
    // acı: öne kapanır, bir eli karnında
    const ac = this._pz.aci; ac.kalcaOff.set(0, -.05, -.03); ac.kalcaE.set(.12, 0, .03); ac.karinE.set(.22, 0, 0); ac.gogusE.set(.18, .05, 0);
    ac.boyunE.set(.12, 0, 0); ac.kafaE.set(.1, 0, 0);
    ac.elL.set(.04, rp.karin.y + .02, rp.karin.z + .17); ac.elR.set(-omX - .02, omY - sarkik * .95, rp.kol_R.z + .1);
    ac.polL.set(1, -.4, -.5); ac.polR.set(-.4, 0, -1); ac.elLkok = ac.elRkok = 0;
    // eller belde: meydan okuma
    const bl = this._pz.belde; bl.kalcaOff.set(sal * .03, -.008, .01); bl.kalcaE.set(-.02, sal * .06, -sal * .05); bl.karinE.set(-.03, 0, 0); bl.gogusE.set(-.08, 0, 0);
    bl.boyunE.set(-.03, 0, 0); bl.kafaE.set(-.05, 0, 0);
    bl.elL.set(rp.uyluk_L.x + .13, kalcaY + .1, rp.kalca.z + .02); bl.elR.set(rp.uyluk_R.x - .13, kalcaY + .1, rp.kalca.z + .02);
    bl.polL.set(1, 0, -.6); bl.polR.set(-1, 0, -.6); bl.elLkok = bl.elRkok = 1;
    // panik (yanarken): kollar çırpınır
    const pn = this._pz.panik; const a1 = Math.sin(t * 13), a2 = Math.sin(t * 11.3 + 1);
    pn.kalcaOff.set(Math.sin(t * 7) * .03, -.03, 0); pn.kalcaE.set(.05, Math.sin(t * 6) * .2, 0); pn.karinE.set(.05, Math.sin(t * 6.5) * .15, 0); pn.gogusE.set(-.1 + a1 * .1, Math.sin(t * 7.3) * .25, a2 * .1);
    pn.boyunE.set(-.2, 0, 0); pn.kafaE.set(-.2 + a2 * .15, a1 * .3, 0);
    pn.elL.set(omX + .25 + a1 * .12, kafaY + .15 + a2 * .2, .15); pn.elR.set(-omX - .25 + a2 * .12, kafaY + .15 + a1 * .2, .15);
    pn.polL.set(1, -1, 0); pn.polR.set(-1, -1, 0); pn.elLkok = pn.elRkok = 0;
    // çömelme (kalkışın ara pozu): eller dizlerde
    const cm = this._pz.comel; cm.kalcaOff.set(0, -kalcaY * .42, -.1); cm.kalcaE.set(.45, 0, 0); cm.karinE.set(.25, 0, 0); cm.gogusE.set(.2, 0, 0);
    cm.boyunE.set(-.25, 0, 0); cm.kafaE.set(-.25, 0, 0);
    cm.elL.set(rp.uyluk_L.x + .03, kalcaY * .5, .22); cm.elR.set(rp.uyluk_R.x - .03, kalcaY * .5, .22);
    cm.polL.set(.6, 0, -1); cm.polR.set(-.6, 0, -1); cm.elLkok = cm.elRkok = 1;
    // eller yukarı (silah doğrultulunca teslim)
    const el = this._pz.eller; el.kalcaOff.set(0, -.01, -.02); el.kalcaE.set(0, 0, 0); el.karinE.set(-.02, 0, 0); el.gogusE.set(-.05, 0, 0);
    el.boyunE.set(.05, 0, 0); el.kafaE.set(.05, Math.sin(t * 1.9) * .1, 0);
    el.elL.set(omX + .12, kafaY + .22, kafaZ + .02); el.elR.set(-omX - .12, kafaY + .22, kafaZ + .02);
    el.polL.set(1, -.6, -.4); el.polR.set(-1, -.6, -.4); el.elLkok = el.elRkok = 0;

    // ağırlıklar
    for (const k in this.w) { const h = this.hedefW[k]; this.w[k] += (h - this.w[k]) * Math.min(1, dt * (k === "comel" ? 3 : 4)); }
    const p = this.p; karistir(p, tb, 1);
    karistir(p, this._pz.belde, this.w.belde);
    karistir(p, this._pz.eller, this.w.eller);
    karistir(p, this._pz.korku, this.w.korku);
    karistir(p, this._pz.aci, this.w.aci);
    karistir(p, this._pz.panik, this.w.panik);
    karistir(p, this._pz.comel, this.w.comel);
    // tepkiler
    const g = this.yGovde.x, k = this.yKafa.x;
    p.karinE.addScaledVector(g, .4); p.gogusE.addScaledVector(g, .6); p.kalcaE.addScaledVector(g, .15);
    p.kafaE.addScaledVector(k, .7); p.boyunE.addScaledVector(k, .3);
    p.kalcaOff.add(this.yKalca.x);
    // titreme (elektrik)
    if (this.titreme > 0) {
      const s = this.titreme, r = () => (Math.random() - .5) * s;
      p.karinE.add(V(r() * .2, r() * .2, r() * .2)); p.gogusE.add(V(r() * .3, r() * .3, r() * .3)); p.kafaE.add(V(r() * .5, r() * .5, r() * .3));
      p.elL.add(V(r() * .15, r() * .15, r() * .15)); p.elR.add(V(r() * .15, r() * .15, r() * .15)); p.kalcaOff.add(V(r() * .02, r() * .02, r() * .02));
    }
    // bakış: kafa ve boyun kameraya döner
    const b = this.bakisW;
    p.boyunE.x += this.bakis.x * .35 * b; p.boyunE.y += this.bakis.y * .4 * b;
    p.kafaE.x += this.bakis.x * .65 * b; p.kafaE.y += this.bakis.y * .6 * b;
  }

  // dt: saniye, bakHedef: dünya noktası (kamera) ya da null, ozelYerel: yüz kemikleri için yerel matrisler
  hesapla(dt, bakHedef, ozelYerel) {
    this.t += dt;
    for (const y of [this.yGovde, this.yKafa, this.yKalca, this.yKolL, this.yKolR]) y.adim(dt);
    this._kokGuncelle();
    // bakış açıları (karakter uzayında)
    if (bakHedef) {
      const kp = bakHedef.clone().applyMatrix4(this.kokTers).sub(this.rp.kafa);
      const yaw = Math.atan2(kp.x, kp.z), pitch = -Math.atan2(kp.y - .05, Math.hypot(kp.x, kp.z));
      const ys = Math.max(-.85, Math.min(.85, yaw)), ps = Math.max(-.35, Math.min(.4, pitch));
      this.bakis.lerp(V(ps, ys, 0), Math.min(1, dt * 4));
      this.bakisSapma = yaw;
    } else this.bakis.multiplyScalar(Math.max(0, 1 - dt * 3));
    this._pozlar(dt);
    const p = this.p, R = this.R, W = this.W, rp = this.rp;
    // kalça
    _q.copy(this.rq.kalca).premultiply(eulerQ(p.kalcaE, _q2));
    W.kalca.compose(_p.copy(rp.kalca).add(p.kalcaOff), _q, _bir);
    const E = { karin: p.karinE, gogus: p.gogusE, boyun: p.boyunE, kafa: p.kafaE };
    const yapilan = new Set(["kalca"]);
    for (const ad of this.sira) {
      if (yapilan.has(ad)) continue;
      const eb = this.eb[ad];
      if (ad === "kol_L" || ad === "kol_R") { this._kol(ad.slice(-1)); yapilan.add("kol_" + ad.slice(-1)); yapilan.add("onkol_" + ad.slice(-1)); yapilan.add("el_" + ad.slice(-1)); continue; }
      if (ad === "uyluk_L" || ad === "uyluk_R") { this._bacak(ad.slice(-1)); yapilan.add("uyluk_" + ad.slice(-1)); yapilan.add("baldir_" + ad.slice(-1)); yapilan.add("ayak_" + ad.slice(-1)); continue; }
      W[ad].multiplyMatrices(W[eb], (ozelYerel && ozelYerel[ad]) || R[ad].yerel);
      if (E[ad]) etrafinda(W[ad], _p.setFromMatrixPosition(W[ad]), eulerQ(E[ad], _q));
      yapilan.add(ad);
    }
    // yerden kalkış karışımı (yerel uzayda)
    if (this.kalk) this._kalkKaristir(dt);
    // köke taşı
    for (const ad of this.sira) this.Wk[ad].multiplyMatrices(this.kokM, W[ad]);
    return this.Wk;
  }

  _kalkKaristir(dt) {
    const k = this.kalk; k.t += dt;
    const s = Math.min(1, k.t / (k.sure * .55));
    const yumusak = s * s * (3 - 2 * s);
    // ikinci yarı: çömelmeden ayağa
    if (k.t > k.sure * .55) this.hedefW.comel = 0;
    if (k.t >= k.sure) { this.kalk = null; return; }
    if (yumusak >= 1) return;
    const W = this.W, A = k.anlik, sonuc = {};
    for (const ad of this.sira) {
      const eb = this.eb[ad];
      // yerel dönüşümler
      const la = eb ? _m2.copy(A[eb]).invert().multiply(A[ad]) : _m2.copy(A[ad]);
      const pa = V(), qa = new THREE.Quaternion(); la.decompose(pa, qa, _s);
      const lb = eb ? new THREE.Matrix4().copy(this._ebOnce(eb)).invert().multiply(W[ad]) : W[ad].clone();
      const pb = V(), qb = new THREE.Quaternion(); lb.decompose(pb, qb, _s);
      qa.slerp(qb, yumusak); pa.lerp(pb, yumusak);
      const yer = new THREE.Matrix4().compose(pa, qa, _bir);
      sonuc[ad] = eb ? sonuc[eb].clone().multiply(yer) : yer;
    }
    this._once = null;
    for (const ad of this.sira) W[ad].copy(sonuc[ad]);
  }
  _ebOnce(ad) { return this.W[ad]; }

  _kol(yan) {
    const R = this.R, W = this.W, p = this.p;
    const ust = "kol_" + yan, alt = "onkol_" + yan, uc = "el_" + yan, eb = this.eb[ust];
    const tabanU = new THREE.Matrix4().multiplyMatrices(W[eb], R[ust].yerel);
    // hedef: göğüse bağlıysa göğsün o anki dönüşümüyle taşınır
    const hedefH = (yan === "L" ? p.elL : p.elR).clone();
    const kokW = yan === "L" ? p.elLkok : p.elRkok;
    const gogusT = new THREE.Matrix4().multiplyMatrices(W.gogus, new THREE.Matrix4().compose(this.rp.gogus, this.rq.gogus, _bir).invert());
    const govdeH = hedefH.clone().applyMatrix4(gogusT);
    const hedef = govdeH.lerp(hedefH, kokW).add((yan === "L" ? this.yKolL : this.yKolR).x.clone().multiplyScalar(.25));
    const pol = (yan === "L" ? p.polL : p.polR).clone().normalize();
    this._ik(tabanU, ust, alt, uc, hedef, pol, this.boy.kol, this.boy.onkol, null);
  }
  _bacak(yan) {
    const R = this.R, W = this.W;
    const ust = "uyluk_" + yan, alt = "baldir_" + yan, uc = "ayak_" + yan, eb = this.eb[ust];
    const tabanU = new THREE.Matrix4().multiplyMatrices(W[eb], R[ust].yerel);
    // ayaklar dinlenme (A) pozundan biraz daha içeride: doğal duruş
    const hedef = this.rp[uc].clone(); hedef.x *= .74; hedef.z += .015;
    const pol = V(yan === "L" ? .12 : -.12, 0, 1).normalize();
    this._ik(tabanU, ust, alt, uc, hedef, pol, this.boy.uyluk, this.boy.baldir, this.rq[uc]);
  }
  // iki kemikli IK: ust kemiğin başı A, hedef C, dirsek/diz kutup yönüne
  _ik(tabanU, ust, alt, uc, C, pol, L1, L2, ucQ) {
    const R = this.R, W = this.W;
    const A = V().setFromMatrixPosition(tabanU);
    const AC = C.clone().sub(A); let d = AC.length();
    d = Math.max(Math.abs(L1 - L2) + .01, Math.min(L1 + L2 - .002, d));
    const u = AC.normalize();
    const pp = pol.clone().addScaledVector(u, -pol.dot(u)); if (pp.lengthSq() < 1e-6) pp.set(0, 0, 1); pp.normalize();
    const a = (L1 * L1 - L2 * L2 + d * d) / (2 * d), h = Math.sqrt(Math.max(0, L1 * L1 - a * a));
    const B = A.clone().addScaledVector(u, a).addScaledVector(pp, h);
    const Cc = A.clone().addScaledVector(u, d);
    // üst kemik
    const altBas = V().setFromMatrixPosition(_m2.multiplyMatrices(tabanU, R[alt].yerel));
    W[ust].copy(tabanU);
    etrafinda(W[ust], A, _q.setFromUnitVectors(altBas.sub(A).normalize(), B.clone().sub(A).normalize()));
    // alt kemik
    W[alt].multiplyMatrices(W[ust], R[alt].yerel);
    const Bg = V().setFromMatrixPosition(W[alt]);
    const ucBas = V().setFromMatrixPosition(_m2.multiplyMatrices(W[alt], R[uc].yerel));
    etrafinda(W[alt], Bg, _q.setFromUnitVectors(ucBas.sub(Bg).normalize(), Cc.clone().sub(Bg).normalize()));
    // uç (el/ayak)
    W[uc].multiplyMatrices(W[alt], R[uc].yerel);
    if (ucQ) { W[uc].decompose(_p2, _q2, _s); W[uc].compose(_p2, ucQ, _bir); }
    // uç kemiğin çocukları (varsa) ebeveyni izler
    const cocuk = (ad) => { for (const c of this.sira) if (this.eb[c] === ad) { W[c].multiplyMatrices(W[ad], R[c].yerel); cocuk(c); } };
    cocuk(uc);
  }
}
