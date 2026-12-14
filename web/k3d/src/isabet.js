// Hızlı isabet: iskeletli modele ışın atmak (three.js'te her köşeyi işlemcide yeniden hesaplar,
// telefonda 100+ ms) yerine yalnızca ışının geçtiği vücut parçalarının üçgenleri, o kareye özgü
// önbelleğe alınmış köşe konumlarıyla denenir.
import * as THREE from "three";

const SURULEN_VARSAYILAN = "gogus";
const _v = new THREE.Vector3(), _a = new THREE.Vector3(), _b = new THREE.Vector3(), _c = new THREE.Vector3();
const _n = new THREE.Vector3(), _p = new THREE.Vector3(), _bar = new THREE.Vector3();
const _m = new THREE.Matrix4();

// geometri başına: üçgenlerin baskın parçaya göre bölümü (kopyalar aynı geometriyi paylaşır)
const bolumOnbellek = new WeakMap();

export class Isabet {
  constructor(parcaAdi) {
    this.parcaAdi = parcaAdi; // kemik adı -> sürülen parça adı
    this.kare = 1;
    this.durum = new WeakMap(); // mesh -> {poz Float32Array, damga Uint32Array, F Float32Array[], fDamga}
  }
  yeniKare() { this.kare++; }

  bolum(mesh) {
    const g = mesh.geometry;
    let b = bolumOnbellek.get(g);
    if (b) return b;
    const J = g.attributes.skinIndex, W = g.attributes.skinWeight, I = g.index ? g.index.array : null;
    const adlar = mesh.skeleton.bones.map(k => this.parcaAdi(k.name));
    const n = I ? I.length / 3 : g.attributes.position.count / 3;
    const gecici = {};
    const top = {};
    for (let t = 0; t < n; t++) {
      for (const k in top) top[k] = 0;
      for (let j = 0; j < 3; j++) {
        const v = I ? I[t * 3 + j] : t * 3 + j;
        for (let k = 0; k < 4; k++) { const w = W.getComponent(v, k); if (w > 0) { const ad = adlar[J.getComponent(v, k)]; top[ad] = (top[ad] || 0) + w; } }
      }
      let en = SURULEN_VARSAYILAN, ew = -1; for (const k in top) if (top[k] > ew) { ew = top[k]; en = k; }
      (gecici[en] ||= []).push(t);
    }
    b = {};
    for (const k in gecici) b[k] = Uint32Array.from(gecici[k]);
    bolumOnbellek.set(g, b);
    return b;
  }

  _durum(mesh) {
    let d = this.durum.get(mesh);
    const n = mesh.geometry.attributes.position.count;
    if (!d) {
      d = { poz: new Float32Array(n * 3), damga: new Uint32Array(n), F: mesh.skeleton.bones.map(() => new Float32Array(16)), fDamga: 0 };
      this.durum.set(mesh, d);
    }
    if (d.fDamga !== this.kare) {
      // kemik başına tek matris: dünya = M * BMI * Kemik * KemikTers * BM
      const sk = mesh.skeleton, onM = new THREE.Matrix4().multiplyMatrices(mesh.matrixWorld, mesh.bindMatrixInverse);
      for (let i = 0; i < sk.bones.length; i++) {
        _m.multiplyMatrices(sk.bones[i].matrixWorld, sk.boneInverses[i]).premultiply(onM).multiply(mesh.bindMatrix);
        d.F[i].set(_m.elements);
      }
      d.fDamga = this.kare;
    }
    return d;
  }

  // köşenin o anki dünya konumu (önbellekli)
  kose(mesh, d, i, hedef) {
    const o = i * 3;
    if (d.damga[i] !== this.kare) {
      const P = mesh.geometry.attributes.position, J = mesh.geometry.attributes.skinIndex, W = mesh.geometry.attributes.skinWeight;
      const x = P.getX(i), y = P.getY(i), z = P.getZ(i);
      let rx = 0, ry = 0, rz = 0;
      for (let k = 0; k < 4; k++) {
        const w = W.getComponent(i, k); if (w === 0) continue;
        const e = d.F[J.getComponent(i, k)];
        rx += w * (e[0] * x + e[4] * y + e[8] * z + e[12]);
        ry += w * (e[1] * x + e[5] * y + e[9] * z + e[13]);
        rz += w * (e[2] * x + e[6] * y + e[10] * z + e[14]);
      }
      d.poz[o] = rx; d.poz[o + 1] = ry; d.poz[o + 2] = rz; d.damga[i] = this.kare;
    }
    return hedef.set(d.poz[o], d.poz[o + 1], d.poz[o + 2]);
  }

  // ray: THREE.Ray, isler: [{mesh, parcalar: [ad...]}] -> en yakın isabet
  at(ray, isler, enUzak = Infinity) {
    let en = null, enT = enUzak;
    for (const { mesh, parcalar } of isler) {
      const g = mesh.geometry, I = g.index ? g.index.array : null, b = this.bolum(mesh), d = this._durum(mesh);
      const cift = mesh.material.side === THREE.DoubleSide;
      for (const ad of parcalar) {
        const liste = b[ad]; if (!liste) continue;
        for (let q = 0; q < liste.length; q++) {
          const t = liste[q];
          const ia = I ? I[t * 3] : t * 3, ib = I ? I[t * 3 + 1] : t * 3 + 1, ic = I ? I[t * 3 + 2] : t * 3 + 2;
          this.kose(mesh, d, ia, _a); this.kose(mesh, d, ib, _b); this.kose(mesh, d, ic, _c);
          const h = ray.intersectTriangle(_a, _b, _c, !cift && false, _p);
          if (!h) continue;
          const dist = ray.origin.distanceTo(_p);
          if (dist >= enT) continue;
          enT = dist;
          THREE.Triangle.getBarycoord(_p, _a, _b, _c, _bar);
          THREE.Triangle.getNormal(_a, _b, _c, _n);
          if (_n.dot(ray.direction) > 0) _n.negate();
          const U = g.attributes.uv;
          const uv = U ? new THREE.Vector2(
            U.getX(ia) * _bar.x + U.getX(ib) * _bar.y + U.getX(ic) * _bar.z,
            U.getY(ia) * _bar.x + U.getY(ib) * _bar.y + U.getY(ic) * _bar.z) : null;
          en = { object: mesh, point: _p.clone(), normal: _n.clone(), uv, distance: dist, ad, face: { a: ia, b: ib, c: ic } };
        }
      }
    }
    return en;
  }
}

// ışının yaklaşık parça kürelerine giriş mesafesi (sıralama ve eleme için)
export function kureGiris(ray, merkez, yaricap) {
  _v.subVectors(merkez, ray.origin);
  const tca = _v.dot(ray.direction);
  const d2 = _v.lengthSq() - tca * tca, r2 = yaricap * yaricap;
  if (d2 > r2) return null;
  const thc = Math.sqrt(r2 - d2);
  const t0 = tca - thc, t1 = tca + thc;
  if (t1 < 0) return null;
  return Math.max(0, t0);
}
