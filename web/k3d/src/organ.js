// Karın açıldığında görünen iç organlar: bağırsak zinciri + kalp, karaciğer, mide, böbrek
import * as THREE from "three";
import * as C from "cannon-es";
import { GRUP_DUNYA, GRUP_PARCA } from "./fizik.js";

function organDoku(taban, damar) {
  const c = document.createElement("canvas"); c.width = c.height = 256; const x = c.getContext("2d");
  x.fillStyle = taban; x.fillRect(0, 0, 256, 256);
  for (let i = 0; i < 900; i++) { x.fillStyle = `rgba(255,255,255,${Math.random() * .05})`; x.beginPath(); x.arc(Math.random() * 256, Math.random() * 256, Math.random() * 6, 0, 7); x.fill(); }
  x.strokeStyle = damar; x.lineWidth = 1.5;
  for (let i = 0; i < 26; i++) { x.beginPath(); let px = Math.random() * 256, py = Math.random() * 256; x.moveTo(px, py); for (let k = 0; k < 6; k++) { px += (Math.random() - .5) * 50; py += (Math.random() - .5) * 50; x.lineTo(px, py); } x.stroke(); }
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.RepeatWrapping; return t;
}
// malzemeler bir kez üretilir (karın açılınca doku çizip shader derlemek takılma yapıyordu)
const MALZ = {};
const islak = (taban, damar, tekrar = 1) => MALZ[taban] ||= (() => { const t = organDoku(taban, damar); t.repeat.set(tekrar, 1); return new THREE.MeshPhysicalMaterial({ map: t, roughness: .32, clearcoat: .9, clearcoatRoughness: .15, sheen: .4, sheenColor: new THREE.Color(1, .6, .6) }); })();
export function organMalzemeleri() {
  return [islak("#7a0d14", "rgba(40,0,10,.6)"), islak("#5a1414", "rgba(30,0,0,.5)"), islak("#c98a7c", "rgba(150,40,50,.5)"), islak("#6b1a1e", "rgba(30,0,0,.5)"), islak("#d9958c", "rgba(160,50,60,.45)", 6)];
}

export const ORGAN_ADI = { kalp: "KALP", ciger: "KARACİĞER", mide: "MİDE", bobrek: "BÖBREK", bagirsak: "BAĞIRSAK" };
export const IYELIK = { kalp: "kalbim", ciger: "karaciğerim", mide: "midem", bobrek: "böbreğim", bagirsak: "bağırsaklarım" };

export class Organlar {
  constructor(sahne, dunya, rag) {
    this.s = sahne; this.d = dunya; this.r = rag; this.liste = []; this.bag = null; this.acik = false;
  }
  ac() {
    if (this.acik) return; this.acik = true;
    const kar = this.r.p.karin.govde, gog = this.r.p.gogus.govde;
    const yerlestir = (ad, govdeAna, yerel, geo, mat, r, kutle) => {
      const m = new THREE.Mesh(geo, mat); m.castShadow = true; this.s.add(m);
      const g = new C.Body({ mass: kutle, linearDamping: .4, angularDamping: .5, collisionFilterGroup: GRUP_PARCA, collisionFilterMask: GRUP_DUNYA | GRUP_PARCA });
      g.addShape(new C.Sphere(r));
      g.position.copy(govdeAna.pointToWorldFrame(yerel)); this.d.addBody(g);
      const b = new C.PointToPointConstraint(govdeAna, yerel, g, new C.Vec3(0, 0, 0), 40);
      this.d.addConstraint(b);
      const o = { ad, m, g, bag: b, ana: govdeAna, yerel, kopuk: false };
      m.userData.organ = o; this.liste.push(o); return o;
    };
    const kalp = new THREE.SphereGeometry(.045, 20, 16); kalp.scale(1, 1.15, .85);
    yerlestir("kalp", kar, new C.Vec3(-.02, .09, .05), kalp, islak("#7a0d14", "rgba(40,0,10,.6)"), .04, .3);
    const ciger = new THREE.SphereGeometry(.07, 20, 14); ciger.scale(1.4, .6, .8);
    yerlestir("ciger", kar, new C.Vec3(-.05, .07, .04), ciger, islak("#5a1414", "rgba(30,0,0,.5)"), .05, .5);
    const mide = new THREE.SphereGeometry(.055, 18, 14); mide.scale(1.2, .8, .8);
    yerlestir("mide", kar, new C.Vec3(.06, .05, .05), mide, islak("#c98a7c", "rgba(150,40,50,.5)"), .045, .3);
    const bob = new THREE.SphereGeometry(.035, 16, 12); bob.scale(.7, 1.1, .6);
    yerlestir("bobrek", kar, new C.Vec3(.07, -.05, .03), bob, islak("#6b1a1e", "rgba(30,0,0,.5)"), .03, .15);
    // bağırsak: küre zinciri, üstüne her karede yeniden kurulan boru
    const N = 16, zincir = [];
    for (let i = 0; i < N; i++) {
      const t = i / (N - 1), yerel = new C.Vec3(Math.sin(t * 9) * .07, .0 - t * .12, .07 + Math.cos(t * 9) * .012);
      const g = new C.Body({ mass: .08, linearDamping: .5, angularDamping: .6, collisionFilterGroup: GRUP_PARCA, collisionFilterMask: GRUP_DUNYA | GRUP_PARCA });
      g.addShape(new C.Sphere(.022)); g.position.copy(kar.pointToWorldFrame(yerel)); this.d.addBody(g);
      zincir.push({ g, yerel });
      if (i) this.d.addConstraint(new C.DistanceConstraint(zincir[i - 1].g, g, .034, 200));
    }
    // her boğum karına yumuşakça bağlı; çekilince kopar
    for (const z of zincir) { z.bag = new C.PointToPointConstraint(kar, z.yerel, z.g, new C.Vec3(0, 0, 0), 6); this.d.addConstraint(z.bag); }
    const mat = islak("#d9958c", "rgba(160,50,60,.45)", 6);
    const m = new THREE.Mesh(new THREE.BufferGeometry(), mat); m.castShadow = true; m.frustumCulled = false; this.s.add(m);
    this.bag = { zincir, m, kopuk: false, ad: "bagirsak" };
    m.userData.organ = this.bag;
  }
  // tutulan organı fazla çekince kopart
  cek(o) {
    if (!o || o.kopuk) return false;
    if (o === this.bag) {
      let kopan = 0;
      for (const z of o.zincir) {
        if (!z.bag) { kopan++; continue; }
        const d = z.g.position.distanceTo(this.r.p.karin.govde.pointToWorldFrame(z.yerel));
        if (d > .22) { this.d.removeConstraint(z.bag); z.bag = null; kopan++; }
      }
      if (kopan > o.zincir.length * .6) { o.kopuk = true; return true; }
      return false;
    }
    const d = o.g.position.distanceTo(o.ana.pointToWorldFrame(o.yerel));
    if (d > .28) { this.d.removeConstraint(o.bag); o.kopuk = true; return true; }
    return false;
  }
  adim() {
    for (const o of this.liste) { o.m.position.copy(o.g.position); o.m.quaternion.copy(o.g.quaternion); }
    if (this.bag) {
      const pts = this.bag.zincir.map(z => new THREE.Vector3(z.g.position.x, z.g.position.y, z.g.position.z));
      const egri = new THREE.CatmullRomCurve3(pts);
      const yeni = new THREE.TubeGeometry(egri, 40, .02, 8, false), m = this.bag.m;
      // GPU tamponunu her karede yeniden ayırmak yerine aynı tampona yaz
      if (!m.geometry.attributes.position) { m.geometry.dispose(); m.geometry = yeni; }
      else {
        m.geometry.attributes.position.array.set(yeni.attributes.position.array); m.geometry.attributes.position.needsUpdate = true;
        m.geometry.attributes.normal.array.set(yeni.attributes.normal.array); m.geometry.attributes.normal.needsUpdate = true;
        yeni.dispose();
      }
    }
  }
  govdeler() { const g = this.liste.map(o => [o.g, o]); if (this.bag) for (const z of this.bag.zincir) g.push([z.g, this.bag]); return g; }
  meshler() { const m = this.liste.map(o => o.m); if (this.bag) m.push(this.bag.m); return m; }
  kaldir() {
    for (const o of this.liste) { this.s.remove(o.m); this.d.removeBody(o.g); if (!o.kopuk) this.d.removeConstraint(o.bag); }
    if (this.bag) { this.s.remove(this.bag.m); for (const z of this.bag.zincir) { this.d.removeBody(z.g); if (z.bag) this.d.removeConstraint(z.bag); } }
    // zincir kısıtları gövdelerle birlikte etkisizleşir
    this.d.constraints.filter(c => c instanceof C.DistanceConstraint && this.bag?.zincir.some(z => z.g === c.bodyA)).forEach(c => this.d.removeConstraint(c));
    this.liste = []; this.bag = null; this.acik = false;
  }
}
