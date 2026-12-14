// Ragdoll: cannon-es gövdeleri, eklemler, kas (poz tutma), denge desteği ve kemik sürme
import * as THREE from "three";
import * as C from "cannon-es";

const v3 = (v) => new C.Vec3(v.x, v.y, v.z);
const t3 = (v) => new THREE.Vector3(v.x, v.y, v.z);
const GRUP_DUNYA = 1, GRUP_KUKLA = 2, GRUP_PARCA = 4;
export { GRUP_DUNYA, GRUP_KUKLA, GRUP_PARCA };

// parça: kemik, ebeveyn parça, şekil, kütle, eklem konisi, bükülme
const PARCALAR = [
  ["kalca", null, "kutu", 11, 0, 0],
  ["karin", "kalca", "kutu", 9, .45, .3],
  ["gogus", "karin", "kutu", 13, .45, .3],
  ["kafa", "gogus", "kure", 5, .75, .7],
  ["kol_L", "gogus", "kapsul", 2.4, 1.6, .9],
  ["onkol_L", "kol_L", "kapsul", 1.5, 1.3, .4],
  ["el_L", "onkol_L", "kutu", .6, .9, .3],
  ["kol_R", "gogus", "kapsul", 2.4, 1.6, .9],
  ["onkol_R", "kol_R", "kapsul", 1.5, 1.3, .4],
  ["el_R", "onkol_R", "kutu", .6, .9, .3],
  ["uyluk_L", "kalca", "kapsul", 8, 1.2, .4],
  ["baldir_L", "uyluk_L", "kapsul", 4, 1.2, .2],
  ["ayak_L", "baldir_L", "kutu", 1.2, .6, .2],
  ["uyluk_R", "kalca", "kapsul", 8, 1.2, .4],
  ["baldir_R", "uyluk_R", "kapsul", 4, 1.2, .2],
  ["ayak_R", "baldir_R", "kutu", 1.2, .6, .2],
];
const YARICAP = { kol: .05, onkol: .042, uyluk: .085, baldir: .058 };

export class Ragdoll {
  constructor(dunya, insan) {
    this.d = dunya; this.i = insan;
    this.p = {}; // ad -> {govde, ofset(Matrix4: gövde->kemik), ebeveyn, eklem, kopuk}
    this.kas = 1; this.destek = 1; this.capa = new THREE.Vector3(0, 0, 0);
  }
  kemikBas(ad) { return new THREE.Vector3().setFromMatrixPosition(this.i.dinlenme[ad].dunya); }
  kemikYon(ad) {
    const q = new THREE.Quaternion().setFromRotationMatrix(this.i.dinlenme[ad].dunya);
    return new THREE.Vector3(0, 1, 0).applyQuaternion(q).normalize();
  }
  kur(konum = new THREE.Vector3(), donus = new THREE.Quaternion()) {
    const T = new THREE.Matrix4().compose(konum, donus, new THREE.Vector3(1, 1, 1));
    const K = (a) => this.kemikBas(a);
    const ucNokta = {
      kalca: () => K("karin"), karin: () => K("gogus"), gogus: () => K("boyun"),
      kol_L: () => K("onkol_L"), onkol_L: () => K("el_L"), el_L: () => K("el_L").add(this.kemikYon("el_L").multiplyScalar(.17)),
      kol_R: () => K("onkol_R"), onkol_R: () => K("el_R"), el_R: () => K("el_R").add(this.kemikYon("el_R").multiplyScalar(.17)),
      uyluk_L: () => K("baldir_L"), baldir_L: () => K("ayak_L"), ayak_L: () => K("ayak_L").add(this.kemikYon("ayak_L").multiplyScalar(.2)),
      uyluk_R: () => K("baldir_R"), baldir_R: () => K("ayak_R"), ayak_R: () => K("ayak_R").add(this.kemikYon("ayak_R").multiplyScalar(.2)),
    };
    const kalcaGen = K("uyluk_L").distanceTo(K("uyluk_R"));
    for (const [ad, eb, sekil, kutle, koni, bukul] of PARCALAR) {
      let bas = K(ad), son, govde;
      const g = new C.Body({ mass: kutle, linearDamping: .05, angularDamping: .35, collisionFilterGroup: GRUP_KUKLA, collisionFilterMask: GRUP_DUNYA | GRUP_PARCA });
      const q = new THREE.Quaternion();
      let merkez;
      if (ad === "kafa") {
        merkez = bas.clone().add(new THREE.Vector3(0, .1, .01));
        g.addShape(new C.Sphere(.1));
        g.addShape(new C.Sphere(.07), new C.Vec3(0, -.06, .05));
      } else if (ad === "kalca") {
        son = ucNokta.kalca();
        merkez = K("uyluk_L").add(K("uyluk_R")).multiplyScalar(.5).lerp(son, .45);
        g.addShape(new C.Box(new C.Vec3(kalcaGen / 2 + .075, .085, .1)));
      } else {
        son = ucNokta[ad]();
        const yon = son.clone().sub(bas), uz = yon.length(); yon.normalize();
        q.setFromUnitVectors(new THREE.Vector3(0, 1, 0), yon);
        merkez = bas.clone().add(son).multiplyScalar(.5);
        if (sekil === "kapsul") {
          const r = YARICAP[ad.split("_")[0]];
          const h = Math.max(0, uz / 2 - r * .6);
          g.addShape(new C.Sphere(r), new C.Vec3(0, -h, 0));
          g.addShape(new C.Sphere(r * .95), new C.Vec3(0, 0, 0));
          g.addShape(new C.Sphere(r * .9), new C.Vec3(0, h, 0));
          g.yaricap = r; g.uzunluk = uz;
        } else if (ad.startsWith("el")) {
          g.addShape(new C.Box(new C.Vec3(.045, uz / 2, .02)));
          g.yaricap = .04; g.uzunluk = uz;
        } else if (ad.startsWith("ayak")) {
          g.addShape(new C.Box(new C.Vec3(.045, uz / 2, .035)));
          g.yaricap = .045; g.uzunluk = uz;
        } else {
          const gen = ad === "gogus" ? .17 : .145, der = ad === "gogus" ? .11 : .1;
          q.identity();
          g.addShape(new C.Box(new C.Vec3(gen, uz / 2 + .01, der)));
          g.uzunluk = uz;
        }
      }
      merkez.applyMatrix4(T);
      q.premultiply(donus);
      g.position.copy(v3(merkez));
      g.quaternion.set(q.x, q.y, q.z, q.w);
      g.ad = ad;
      this.d.addBody(g);
      // gövdeden kemiğe ofset (dinlenme)
      const gM = new THREE.Matrix4().compose(merkez, q, new THREE.Vector3(1, 1, 1));
      const kM = this.i.dinlenme[ad].dunya.clone().premultiply(T);
      const ofset = gM.clone().invert().multiply(kM);
      const p = { ad, govde: g, ofset, ebeveyn: eb, kopuk: false, dinlenmeQ: q.clone(), koni, bukul };
      this.p[ad] = p;
      if (eb) {
        const pa = this.p[eb].govde;
        const pivot = (ad === "kafa" ? K("kafa") : bas.clone()).applyMatrix4(T);
        const pivA = pa.pointToLocalFrame(v3(pivot)), pivB = g.pointToLocalFrame(v3(pivot));
        // koni ekseni: çocuğun dinlenme yönü
        const eksenD = new THREE.Vector3(0, 1, 0).applyQuaternion(q);
        const eksenA = pa.vectorToLocalFrame(v3(eksenD)), eksenB = g.vectorToLocalFrame(v3(eksenD));
        const e = new C.ConeTwistConstraint(pa, g, { pivotA: pivA, pivotB: pivB, axisA: eksenA, axisB: eksenB, angle: koni, twistAngle: Math.PI, maxForce: 1e6 });
        e.collideConnected = false;
        this.d.addConstraint(e);
        p.eklem = e; p.pivotA = pivA; p.pivotB = pivB;
        // dinlenme göreli yönelimi
        p.gorelQ = new C.Quaternion(); pa.quaternion.conjugate().mult(g.quaternion, p.gorelQ);
      }
    }
    // dinlenme pozu: A-pozundaki kollar gövdenin yanına insin
    for (const [ad, yan] of [["kol_L", 1], ["kol_R", -1]]) {
      const p = this.p[ad], A = this.p[p.ebeveyn].govde;
      const qa = new THREE.Quaternion(A.quaternion.x, A.quaternion.y, A.quaternion.z, A.quaternion.w);
      const qb = p.dinlenmeQ.clone();
      const yon = new THREE.Vector3(0, 1, 0).applyQuaternion(qb);
      const ist = new THREE.Vector3(yan * .2, -1, .06).normalize().applyQuaternion(donus);
      const R = new THREE.Quaternion().setFromUnitVectors(yon, ist);
      const hedef = qa.clone().invert().multiply(R.multiply(qb));
      p.gorelQ.set(hedef.x, hedef.y, hedef.z, hedef.w);
    }
    this.capa.copy(konum);
    this.kalcaY = this.p.kalca.govde.position.y - konum.y;
  }

  // ---------------------------------------------------------------- kaslar + denge
  adim(dt) {
    const kas = this.kas;
    const tmp = new C.Quaternion(), hedef = new C.Quaternion(), hata = new C.Quaternion();
    for (const ad in this.p) {
      const p = this.p[ad]; if (!p.ebeveyn || p.kopuk || !p.eklem || kas <= 0.01) continue;
      const A = this.p[p.ebeveyn].govde, B = p.govde;
      if (A.type === C.Body.KINEMATIC || B.type === C.Body.KINEMATIC) continue;
      A.quaternion.mult(p.gorelQ, hedef);
      B.quaternion.conjugate(tmp); hedef.mult(tmp, hata);
      if (hata.w < 0) { hata.x = -hata.x; hata.y = -hata.y; hata.z = -hata.z; hata.w = -hata.w; }
      const s = Math.sqrt(1 - Math.min(1, hata.w * hata.w)); if (s < 1e-4) continue;
      const aci = 2 * Math.acos(Math.min(1, hata.w));
      // hız düzeyinde PD: kararlı (kazanç ≤ 1), küçük eylemsizlikli parçalarda patlamaz
      const kz = kas * (ad.startsWith("el") || ad.startsWith("ayak") ? .12 : ad === "kafa" ? .3 : ad.startsWith("onkol") ? .2 : ad.startsWith("kol") ? .22 : ad.startsWith("baldir") ? .45 : ad.startsWith("uyluk") ? .5 : .55);
      const hz = ad === "karin" || ad === "gogus" || ad === "kafa" ? 18 : ad.startsWith("uyluk") || ad.startsWith("baldir") ? 16 : 10;
      const ex = hata.x / s * aci * hz, ey = hata.y / s * aci * hz, ez = hata.z / s * aci * hz;
      const dx = (ex - (B.angularVelocity.x - A.angularVelocity.x)) * kz, dy = (ey - (B.angularVelocity.y - A.angularVelocity.y)) * kz, dz = (ez - (B.angularVelocity.z - A.angularVelocity.z)) * kz;
      const ma = A.mass, mb = B.mass, pb = ma / (ma + mb), pa = mb / (ma + mb);
      B.angularVelocity.x += dx * pb; B.angularVelocity.y += dy * pb; B.angularVelocity.z += dz * pb;
      A.angularVelocity.x -= dx * pa; A.angularVelocity.y -= dy * pa; A.angularVelocity.z -= dz * pa;
    }
    // denge: kukla bir kum torbası gibi ayakta durur. Bağlı parçaların ağırlığı taşınır, kalça yerine
    // ve dikliğine yaylanır; darbe alınca sallanır, sersemleyince (destek=0) yığılır.
    const ds = this.destek;
    if (ds > .01 && !this.p.kalca.kopuk) {
      const ayakta = ["uyluk_L", "uyluk_R", "baldir_L", "baldir_R"].filter(a => !this.p[a].kopuk).length / 4;
      for (const ad in this.p) {
        if (!this.bagliMi(ad)) continue;
        const g = this.p[ad].govde;
        g.force.y += g.mass * 9.82 * ds;
      }
      for (const [ad, kz] of [["kalca", .25], ["karin", .12], ["gogus", .2]]) {
        const g = this.p[ad].govde; if (!this.bagliMi(ad)) continue;
        const yukari = g.quaternion.vmult(new C.Vec3(0, 1, 0));
        const eksen = yukari.cross(new C.Vec3(0, 1, 0));
        const k = kz * ds;
        g.angularVelocity.x += (eksen.x * 9 - g.angularVelocity.x) * k;
        g.angularVelocity.z += (eksen.z * 9 - g.angularVelocity.z) * k;
        g.angularVelocity.y *= 1 - .04 * ds;
      }
      const kalca = this.p.kalca.govde;
      const hedefY = this.capa.y + this.kalcaY * (.72 + .28 * ayakta);
      const k = .06 * ds;
      kalca.velocity.x += ((this.capa.x - kalca.position.x) * 3 - kalca.velocity.x) * k;
      kalca.velocity.y += ((hedefY - kalca.position.y) * 6 - kalca.velocity.y) * k * 2;
      kalca.velocity.z += ((this.capa.z - kalca.position.z) * 3 - kalca.velocity.z) * k;
    }
  }
  toplamKutle() { let m = 0; for (const ad in this.p) if (!this.p[ad].kopuk || ad === "kalca") m += this.p[ad].govde.mass; return m; }
  bagliMi(ad) { // kalçaya hâlâ bağlı mı
    let p = this.p[ad];
    while (p) { if (p.kopuk) return false; if (!p.ebeveyn) return true; p = this.p[p.ebeveyn]; }
    return true;
  }

  altAgac(ad) { const s = [ad]; for (const k in this.p) if (this.p[k].ebeveyn && s.includes(this.p[k].ebeveyn) && !s.includes(k)) s.push(k);
    // sıralı olduğundan bir geçiş yetmeyebilir
    let deg = true; while (deg) { deg = false; for (const k in this.p) if (this.p[k].ebeveyn && s.includes(this.p[k].ebeveyn) && !s.includes(k)) { s.push(k); deg = true; } }
    return s; }

  kop(ad) {
    const p = this.p[ad]; if (!p || p.kopuk || !p.eklem) return false;
    this.d.removeConstraint(p.eklem);
    p.kopuk = true;
    for (const k of this.altAgac(ad)) {
      const g = this.p[k].govde;
      g.collisionFilterGroup = GRUP_PARCA; g.collisionFilterMask = GRUP_DUNYA | GRUP_PARCA;
      if (g.type === C.Body.KINEMATIC) { g.type = C.Body.DYNAMIC; g.wakeUp(); }
      this.p[k].onceki = null;
    }
    return true;
  }

  // ---------------------------------------------------------------- kemik sürme
  // ana model: kopan alt ağaçlar eklem noktasında yok edilir; kopya: yalnız kopan alt ağaç görünür
  sur(model, kemikler, dinlenme, secim) {
    // her karede çağrıldığı için geçici nesneler havuzdan (çöp toplayıcı takılması olmasın)
    const T = this._t ||= { havuz: [], M: new THREE.Matrix4(), ters: new THREE.Matrix4(), pos: new THREE.Vector3(), quat: new THREE.Quaternion(), olc: new THREE.Vector3(), bir: new THREE.Vector3(1, 1, 1), S0: new THREE.Vector3(1e-4, 1e-4, 1e-4), q0: new THREE.Quaternion(), kq: new THREE.Quaternion(), yer: new THREE.Quaternion(), K: new THREE.Matrix4() };
    let hi = 0;
    const yeniM = () => T.havuz[hi] || (T.havuz[hi] = new THREE.Matrix4());
    const govdeM = (g, hedef) => hedef.compose(T.pos.set(g.position.x, g.position.y, g.position.z), T.quat.set(g.quaternion.x, g.quaternion.y, g.quaternion.z, g.quaternion.w), T.bir);
    const kok = model.children.find(c => c.name === "insan") || model;
    kok.updateMatrixWorld(false);
    const isle = (b, ebDunya) => {
      const ad = b.name, p = this.p[ad];
      const d = yeniM(); hi++;
      const dis = secim.dunya?.(ad);
      if (secim.gizli(ad)) {
        d.compose(secim.gizliNokta(ad, ebDunya), T.q0, T.S0);
      } else if (dis) {
        d.copy(dis);
      } else if (p) {
        govdeM(p.govde, d).multiply(p.ofset);
      } else if (ad === "boyun" && this.p.kafa && !secim.gizli("kafa")) {
        // boyun: göğüs ile kafa arasında yarı yarıya döner
        d.multiplyMatrices(ebDunya, dinlenme[ad].yerel);
        d.decompose(T.pos, T.quat, T.olc);
        T.kq.setFromRotationMatrix(govdeM(this.p.kafa.govde, T.K).multiply(this.p.kafa.ofset));
        T.yer.setFromRotationMatrix(dinlenme.kafa.yerel).invert();
        T.kq.multiply(T.yer);
        T.quat.slerp(T.kq, .5);
        d.compose(T.pos, T.quat, T.olc);
      } else {
        d.multiplyMatrices(ebDunya, secim.yerel?.(ad) || dinlenme[ad].yerel);
      }
      b.matrix.multiplyMatrices(T.ters.copy(ebDunya).invert(), d);
      b.matrixWorldNeedsUpdate = true;
      for (const c of b.children) if (c.isBone) isle(c, d);
    };
    const kalcaB = kemikler.kalca;
    isle(kalcaB, kalcaB.parent.matrixWorld);
    model.updateMatrixWorld(true);
  }

  // eklem dünya noktası (ebeveyn gövdenin pivotu)
  eklemNoktasi(ad, cocuktan = false) {
    const p = this.p[ad]; if (!p.eklem) return t3(p.govde.position);
    const g = cocuktan ? p.govde : this.p[p.ebeveyn].govde, piv = cocuktan ? p.pivotB : p.pivotA;
    return t3(g.pointToWorldFrame(piv));
  }

  itki(ad, kuvvet, nokta) {
    const g = this.p[ad]?.govde; if (!g) return;
    g.applyImpulse(v3(kuvvet), v3(nokta));
  }
  hepsi(fn) { for (const ad in this.p) fn(this.p[ad].govde, ad); }
  kaldir() { for (const ad in this.p) { const p = this.p[ad]; if (p.eklem && !p.kopuk) this.d.removeConstraint(p.eklem); this.d.removeBody(p.govde); } }
}
