// Efektler: kan damlaları, zemin lekeleri, ateş/duman/kıvılcım, patlama ışığı, sesler
import * as THREE from "three";

// ---------------------------------------------------------------- zemin (beton + kan lekeleri)
export class Zemin {
  constructor(sahne, boy = 10, dokular = null) {
    this.boy = boy;
    let t = dokular?.map;
    if (!t) {
    const c = document.createElement("canvas"); c.width = c.height = 1024; const x = c.getContext("2d");
    x.fillStyle = "#5b5d60"; x.fillRect(0, 0, 1024, 1024);
    for (let i = 0; i < 60000; i++) { const g = Math.random() * 40 | 0; x.fillStyle = `rgba(${g},${g},${g + 4},${Math.random() * .12})`; x.fillRect(Math.random() * 1024, Math.random() * 1024, 2 + Math.random() * 3, 2 + Math.random() * 3); }
    for (let i = 0; i < 40; i++) { const g = x.createRadialGradient(0, 0, 0, 0, 0, 120); g.addColorStop(0, "rgba(30,28,26,.18)"); g.addColorStop(1, "rgba(0,0,0,0)"); x.save(); x.translate(Math.random() * 1024, Math.random() * 1024); x.fillStyle = g; x.fillRect(-120, -120, 240, 240); x.restore(); }
    x.strokeStyle = "rgba(20,20,22,.35)"; x.lineWidth = 3;
    for (let i = 0; i <= 1024; i += 256) { x.beginPath(); x.moveTo(i, 0); x.lineTo(i, 1024); x.stroke(); x.beginPath(); x.moveTo(0, i); x.lineTo(1024, i); x.stroke(); }
    t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(3, 3); t.anisotropy = 8;
    }
    // kan katmanı ayrı tuvalde (tekrarlamasız)
    this.kc = document.createElement("canvas"); this.kc.width = this.kc.height = 1024; this.kx = this.kc.getContext("2d");
    this.kt = new THREE.CanvasTexture(this.kc); this.kt.colorSpace = THREE.SRGBColorSpace;
    const mat = new THREE.MeshStandardMaterial({ map: t, roughness: dokular ? 1 : .88, metalness: 0 });
    if (dokular?.normalMap) { mat.normalMap = dokular.normalMap; mat.normalScale.set(.7, .7); }
    if (dokular?.roughnessMap) mat.roughnessMap = dokular.roughnessMap;
    mat.onBeforeCompile = sh => {
      sh.uniforms.kanDoku = { value: this.kt };
      sh.vertexShader = sh.vertexShader.replace("#include <common>", "#include <common>\nvarying vec2 vZuv;").replace("#include <uv_vertex>", "#include <uv_vertex>\nvZuv = uv;");
      sh.fragmentShader = sh.fragmentShader.replace("#include <common>", "#include <common>\nuniform sampler2D kanDoku;\nvarying vec2 vZuv;")
        .replace("#include <map_fragment>", "#include <map_fragment>\nvec4 kz = texture2D(kanDoku, vZuv);\ndiffuseColor.rgb = mix(diffuseColor.rgb, kz.rgb, kz.a);\nfloat zIslak = smoothstep(0.55, 0.95, kz.a);")
        .replace("#include <roughnessmap_fragment>", "#include <roughnessmap_fragment>\nroughnessFactor = mix(roughnessFactor, 0.8, zIslak);");
    };
    this.m = new THREE.Mesh(new THREE.PlaneGeometry(boy, boy), mat);
    this.m.rotation.x = -Math.PI / 2; this.m.receiveShadow = true;
    sahne.add(this.m);
    this.kirli = false;
  }
  _uv(x, z) { return [(x / this.boy + .5) * 1024, (z / this.boy + .5) * 1024]; }
  leke(x, z, r, renk = "rgba(95,0,4,", a = .9) {
    const [X, Y] = this._uv(x, z), R = r / this.boy * 1024, k = this.kx;
    // düz renk: yarı saydam kenarlar dokuda açık renkli halka bırakıyordu
    k.fillStyle = renk + a + ")"; k.beginPath();
    // düzensiz kenar
    for (let i = 0; i <= 12; i++) { const t = i / 12 * 6.283, rr = R * (.75 + Math.random() * .4); k.lineTo(X + Math.cos(t) * rr, Y + Math.sin(t) * rr); }
    k.fill(); this.kirli = true;
  }
  is(x, z, r) { this.leke(x, z, r, "rgba(12,10,10,", .55); }
  temizle() { this.kx.clearRect(0, 0, 1024, 1024); this.kt.needsUpdate = true; }
  guncelle() { if (this.kirli) { this.kt.needsUpdate = true; this.kirli = false; } }
}

// ---------------------------------------------------------------- kan damlaları
export class KanSistemi {
  constructor(sahne, zemin, max = 900) {
    this.z = zemin; this.max = max;
    const g = new THREE.SphereGeometry(1, 6, 5);
    this.m = new THREE.InstancedMesh(g, new THREE.MeshStandardMaterial({ color: 0x5a0004, roughness: .2, metalness: 0 }), max);
    this.m.instanceMatrix.setUsage(THREE.DynamicDrawUsage); this.m.count = 0; this.m.frustumCulled = false;
    sahne.add(this.m);
    this.d = []; this.M = new THREE.Matrix4(); this.Q = new THREE.Quaternion();
  }
  pus(nokta, yon, adet = 20, hiz = 2.5, boy = .008) {
    for (let i = 0; i < adet && this.d.length < this.max; i++) {
      const v = yon.clone().multiplyScalar(hiz * (.4 + Math.random() * .8)).add(new THREE.Vector3((Math.random() - .5) * hiz * .7, (Math.random() - .2) * hiz * .6, (Math.random() - .5) * hiz * .7));
      this.d.push({ p: nokta.clone(), v, r: boy * (.35 + Math.random() * .6), t: 0 });
    }
  }
  adim(dt) {
    const M = this.M, S = new THREE.Vector3(), V = new THREE.Vector3();
    let n = 0;
    for (let i = this.d.length - 1; i >= 0; i--) {
      const d = this.d[i]; d.t += dt; d.v.y -= 9.8 * dt; d.p.addScaledVector(d.v, dt);
      if (d.p.y <= .003) { this.z.leke(d.p.x, d.p.z, d.r * 2.2 + Math.random() * .006, "rgba(" + (70 + Math.random() * 30 | 0) + ",0,3,", .85); this.d.splice(i, 1); continue; }
      if (d.t > 4) { this.d.splice(i, 1); continue; }
    }
    for (const d of this.d) {
      V.copy(d.v); const s = Math.min(3, 1 + V.length() * .25);
      this.Q.setFromUnitVectors(new THREE.Vector3(0, 1, 0), V.lengthSq() > 1e-6 ? V.normalize() : new THREE.Vector3(0, 1, 0));
      S.set(d.r, d.r * s, d.r);
      M.compose(d.p, this.Q, S); this.m.setMatrixAt(n++, M);
    }
    this.m.count = n; this.m.instanceMatrix.needsUpdate = true;
  }
  temizle() { this.d.length = 0; this.m.count = 0; }
}

// ---------------------------------------------------------------- ateş, duman, kıvılcım (billboard parçacıklar)
function yumusakDoku(renkler) {
  const c = document.createElement("canvas"); c.width = c.height = 64; const x = c.getContext("2d");
  const g = x.createRadialGradient(32, 32, 0, 32, 32, 32);
  renkler.forEach(([o, r]) => g.addColorStop(o, r)); x.fillStyle = g; x.fillRect(0, 0, 64, 64);
  const t = new THREE.CanvasTexture(c); t.colorSpace = THREE.SRGBColorSpace; return t;
}
// Her tür tek bir örneklenmiş (instanced) çizimle: yüzlerce parçacık = 5 çizim çağrısı
export class Parcacik {
  constructor(sahne, kamera, max = 320) {
    this.sahne = sahne; this.kamera = kamera; this.max = max; this.liste = [];
    const mk = (map, ek = {}) => new THREE.MeshBasicMaterial({ map, transparent: true, depthWrite: false, toneMapped: false, ...ek });
    const doku = {
      ates: mk(yumusakDoku([[0, "rgba(255,250,210,1)"], [.3, "rgba(255,170,40,.9)"], [.7, "rgba(220,60,10,.4)"], [1, "rgba(120,20,0,0)"]]), { blending: THREE.AdditiveBlending }),
      duman: mk(yumusakDoku([[0, "rgba(60,58,56,.55)"], [.6, "rgba(40,40,40,.25)"], [1, "rgba(30,30,30,0)"]]), { toneMapped: true }),
      kivilcim: mk(yumusakDoku([[0, "rgba(255,255,255,1)"], [.3, "rgba(255,220,120,1)"], [1, "rgba(255,120,0,0)"]]), { blending: THREE.AdditiveBlending }),
      sok: mk(yumusakDoku([[0, "rgba(255,255,255,1)"], [.3, "rgba(140,200,255,.9)"], [1, "rgba(60,100,255,0)"]]), { blending: THREE.AdditiveBlending }),
      et: mk(yumusakDoku([[0, "rgba(150,10,20,1)"], [.6, "rgba(120,5,10,.9)"], [1, "rgba(80,0,0,0)"]]), { toneMapped: true }),
    };
    const geo = new THREE.PlaneGeometry(1, 1);
    this.tur = {};
    for (const ad in doku) {
      const m = new THREE.InstancedMesh(geo, doku[ad], max);
      m.count = 0; m.frustumCulled = false; m.renderOrder = ad === "duman" ? 2 : 3;
      m.instanceMatrix.setUsage(THREE.DynamicDrawUsage);
      sahne.add(m); this.tur[ad] = m;
    }
    this._m = new THREE.Matrix4(); this._s = new THREE.Vector3(); this._say = {};
  }
  ekle(tur, p, v, boy, omur, buyu = 1, yercekim = 0) {
    if (this.liste.length >= this.max * 2) return;
    this.liste.push({ p: p.clone(), v, boy, omur, t: 0, buyu, yercekim, tur });
  }
  ates(p, guc = 1) {
    for (let i = 0; i < 2 * guc; i++) this.ekle("ates", p.clone().add(new THREE.Vector3((Math.random() - .5) * .06, 0, (Math.random() - .5) * .06)), new THREE.Vector3((Math.random() - .5) * .2, .6 + Math.random() * .6, (Math.random() - .5) * .2), .07 + Math.random() * .07, .35 + Math.random() * .3, 1.6);
    if (Math.random() < .35 * guc) this.ekle("duman", p.clone().add(new THREE.Vector3(0, .1, 0)), new THREE.Vector3((Math.random() - .5) * .2, .5, (Math.random() - .5) * .2), .1, 1.4, 3.2);
  }
  kivilcim(p, adet = 10, hiz = 3) { for (let i = 0; i < adet; i++) this.ekle("kivilcim", p, new THREE.Vector3((Math.random() - .5), Math.random() * .8, (Math.random() - .5)).normalize().multiplyScalar(hiz * (.3 + Math.random())), .025 + Math.random() * .02, .25 + Math.random() * .3, .5, 9); }
  sok(p) { for (let i = 0; i < 3; i++) this.ekle("sok", p.clone().add(new THREE.Vector3((Math.random() - .5) * .1, (Math.random() - .5) * .1, (Math.random() - .5) * .1)), new THREE.Vector3(), .05 + Math.random() * .08, .08, 1.5); }
  patlama(p) {
    for (let i = 0; i < 45; i++) this.ekle("ates", p, new THREE.Vector3((Math.random() - .5), Math.random() * .9, (Math.random() - .5)).normalize().multiplyScalar(1 + Math.random() * 4), .25 + Math.random() * .3, .5 + Math.random() * .5, 2.2);
    for (let i = 0; i < 26; i++) this.ekle("duman", p.clone().add(new THREE.Vector3(0, .2, 0)), new THREE.Vector3((Math.random() - .5) * 1.5, .6 + Math.random() * 1.2, (Math.random() - .5) * 1.5), .5, 2.6 + Math.random(), 3);
    this.kivilcim(p, 40, 8);
  }
  et(p, adet = 16, hiz = 4) { for (let i = 0; i < adet; i++) this.ekle("et", p, new THREE.Vector3((Math.random() - .5), Math.random(), (Math.random() - .5)).normalize().multiplyScalar(hiz * (.3 + Math.random())), .03 + Math.random() * .04, 1.4, 1, 9.8); }
  adim(dt, zemin) {
    const say = this._say; for (const ad in this.tur) say[ad] = 0;
    const kq = this.kamera.quaternion, M = this._m, S = this._s;
    for (let i = this.liste.length - 1; i >= 0; i--) {
      const q = this.liste[i]; q.t += dt;
      const k = q.t / q.omur;
      if (k >= 1) { this.liste[i] = this.liste[this.liste.length - 1]; this.liste.pop(); continue; }
      q.v.y -= q.yercekim * dt; q.p.addScaledVector(q.v, dt);
      if (q.yercekim && q.p.y < .01) { q.p.y = .01; q.v.multiplyScalar(.2); if (q.tur === "et" && zemin && Math.random() < .1) zemin.leke(q.p.x, q.p.z, .03); }
      let b = q.boy * (1 + (q.buyu - 1) * k);
      if (q.tur !== "duman") b *= 1 - k * .7;
      const m = this.tur[q.tur], n = say[q.tur];
      if (n >= this.max) continue;
      M.compose(q.p, kq, S.set(b, b, b)); m.setMatrixAt(n, M); say[q.tur] = n + 1;
    }
    for (const ad in this.tur) { const m = this.tur[ad]; m.count = say[ad]; if (say[ad]) m.instanceMatrix.needsUpdate = true; }
  }
  temizle() { this.liste.length = 0; for (const ad in this.tur) this.tur[ad].count = 0; }
}

// ---------------------------------------------------------------- elektrik arkı
export class Ark {
  constructor(sahne) {
    this.g = new THREE.BufferGeometry(); this.g.setAttribute("position", new THREE.BufferAttribute(new Float32Array(3 * 40), 3));
    this.l = new THREE.Line(this.g, new THREE.LineBasicMaterial({ color: 0xbfe0ff, transparent: true, opacity: .95, blending: THREE.AdditiveBlending }));
    this.l.frustumCulled = false; this.l.visible = false; sahne.add(this.l);
  }
  ciz(a, b) {
    const p = this.g.attributes.position; const n = 40;
    for (let i = 0; i < n; i++) {
      const t = i / (n - 1), j = Math.sin(t * Math.PI) * .06;
      p.setXYZ(i, a.x + (b.x - a.x) * t + (Math.random() - .5) * j, a.y + (b.y - a.y) * t + (Math.random() - .5) * j, a.z + (b.z - a.z) * t + (Math.random() - .5) * j);
    }
    p.needsUpdate = true; this.l.visible = true;
  }
  gizle() { this.l.visible = false; }
}

// ---------------------------------------------------------------- ses (WebAudio ile üretilir, dosya yok)
export class Ses {
  constructor() { this.acik = true; this.c = null; }
  _c() {
    if (!this.c) { try { this.c = new (window.AudioContext || window.webkitAudioContext)(); this.ana = this.c.createGain(); this.ana.gain.value = .7; this.ana.connect(this.c.destination); } catch { return null; } }
    if (this.c.state === "suspended") this.c.resume();
    return this.c;
  }
  _gurultu(sure) {
    const c = this.c, b = c.createBuffer(1, Math.max(1, c.sampleRate * sure | 0), c.sampleRate), d = b.getChannelData(0);
    for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    const s = c.createBufferSource(); s.buffer = b; return s;
  }
  _zarf(g, t, a, s, sev = 1) { g.gain.setValueAtTime(0, t); g.gain.linearRampToValueAtTime(sev, t + a); g.gain.exponentialRampToValueAtTime(.001, t + a + s); }
  cal(tur, guc = 1) {
    if (!this.acik) return; const c = this._c(); if (!c) return; const t = c.currentTime;
    const gurultu = (sure, frek, q, sev, tip = "lowpass") => {
      const s = this._gurultu(sure), f = c.createBiquadFilter(), g = c.createGain();
      f.type = tip; f.frequency.value = frek; f.Q.value = q; s.connect(f); f.connect(g); g.connect(this.ana);
      this._zarf(g, t, .004, sure, sev); s.start(t); s.stop(t + sure + .05);
    };
    const ton = (frek, sure, tip, sev, bit = frek * .5) => {
      const o = c.createOscillator(), g = c.createGain(); o.type = tip; o.frequency.setValueAtTime(frek, t); o.frequency.exponentialRampToValueAtTime(Math.max(20, bit), t + sure);
      o.connect(g); g.connect(this.ana); this._zarf(g, t, .005, sure, sev); o.start(t); o.stop(t + sure + .05);
    };
    switch (tur) {
      case "tokat": gurultu(.12, 2400, .8, .9 * guc, "bandpass"); ton(180, .1, "sine", .5 * guc); break;
      case "darbe": gurultu(.22, 420, 1, 1.1 * guc); ton(90, .25, "sine", .9 * guc, 40); break;
      case "kemik": gurultu(.08, 3200, 4, .8, "bandpass"); gurultu(.18, 700, 1, .6); break;
      case "bicak": gurultu(.18, 5200, 2, .35 * guc, "highpass"); break;
      case "sapla": gurultu(.15, 900, 2, .8); ton(120, .12, "triangle", .4); break;
      case "silah": gurultu(.45, 1800, .5, 1.3); ton(160, .3, "square", .35, 40); break;
      case "patlama": gurultu(1.6, 300, .7, 1.6); ton(60, 1.2, "sine", 1.2, 25); break;
      case "bip": ton(1800, .08, "square", .2, 1800); break;
      case "testere": gurultu(.12, 1400, 6, .45, "bandpass"); ton(95 + Math.random() * 15, .12, "sawtooth", .25, 90); break;
      case "alev": gurultu(.2, 600, .6, .25); break;
      case "sok": ton(60, .12, "square", .3, 60); gurultu(.1, 4000, 3, .25, "bandpass"); break;
      case "metal": ton(1300, .5, "triangle", .5, 1250); ton(2650, .35, "sine", .3, 2600); break;
      case "fiskir": gurultu(.3, 900, 3, .35, "bandpass"); break;
    }
  }
}
