// Ortam: beton oda, tavandan sarkan lamba ve ışık konisi, eşyalar, ortam ışığı (CC0 HDRI), temas gölgesi
import * as THREE from "three";
import * as C from "cannon-es";
import { EXRLoader } from "three/examples/jsm/loaders/EXRLoader.js";

// ---------------------------------------------------------------- yordamsal dokular
function gurultuTuval(boy, olcek, tohum = 1) {
  // birkaç oktav değer gürültüsü (küçük rastgele tuvali büyüterek)
  const c = document.createElement("canvas"); c.width = c.height = boy; const x = c.getContext("2d");
  x.fillStyle = "#808080"; x.fillRect(0, 0, boy, boy);
  const k = document.createElement("canvas"), kx = k.getContext("2d");
  let s = tohum * 9301 + 49297;
  const rnd = () => (s = (s * 9301 + 49297) % 233280) / 233280;
  for (let o = 0; o < 6; o++) {
    const n = Math.max(2, Math.round(boy / (olcek / 2 ** o)));
    k.width = k.height = n;
    const d = kx.createImageData(n, n);
    for (let i = 0; i < d.data.length; i += 4) { const v = rnd() * 255; d.data[i] = d.data[i + 1] = d.data[i + 2] = v; d.data[i + 3] = 255; }
    kx.putImageData(d, 0, 0);
    x.globalAlpha = .5 / (o + 1); x.imageSmoothingEnabled = true; x.imageSmoothingQuality = "high";
    // döşenebilir olsun diye kenarlar sarılarak çizilir
    for (const dx of [-boy, 0, boy]) for (const dy of [-boy, 0, boy]) x.drawImage(k, dx, dy, boy, boy);
  }
  x.globalAlpha = 1;
  return c;
}
// yükseklik tuvalinden normal haritası
function normalHaritasi(yuk, guc = 2) {
  const w = yuk.width, h = yuk.height, src = yuk.getContext("2d").getImageData(0, 0, w, h).data;
  const c = document.createElement("canvas"); c.width = w; c.height = h; const x = c.getContext("2d"); const d = x.createImageData(w, h);
  const H = (i, j) => src[(((j + h) % h) * w + ((i + w) % w)) * 4] / 255;
  for (let j = 0; j < h; j++) for (let i = 0; i < w; i++) {
    const dx = (H(i + 1, j) - H(i - 1, j)) * guc, dy = (H(i, j + 1) - H(i, j - 1)) * guc;
    const l = Math.hypot(dx, dy, 1), o = (j * w + i) * 4;
    d.data[o] = (-dx / l * .5 + .5) * 255; d.data[o + 1] = (dy / l * .5 + .5) * 255; d.data[o + 2] = (1 / l * .5 + .5) * 255; d.data[o + 3] = 255;
  }
  x.putImageData(d, 0, 0);
  return c;
}
function doku(c, tekrar = [1, 1], renk = true) {
  const t = new THREE.CanvasTexture(c); if (renk) t.colorSpace = THREE.SRGBColorSpace;
  t.wrapS = t.wrapT = THREE.RepeatWrapping; t.repeat.set(...tekrar); t.anisotropy = 8; return t;
}

export function betonDokulari(boy = 1024) {
  const g = gurultuTuval(boy, boy / 3, 7), ince = gurultuTuval(boy, boy / 40, 3);
  const c = document.createElement("canvas"); c.width = c.height = boy; const x = c.getContext("2d");
  x.fillStyle = "#6a6964"; x.fillRect(0, 0, boy, boy);
  x.globalCompositeOperation = "overlay"; x.globalAlpha = .9; x.drawImage(g, 0, 0); x.globalAlpha = .5; x.drawImage(ince, 0, 0);
  x.globalCompositeOperation = "source-over"; x.globalAlpha = 1;
  // lekeler, yağ izleri
  for (let i = 0; i < 26; i++) {
    const px = Math.random() * boy, py = Math.random() * boy, r = 30 + Math.random() * 140;
    const gr = x.createRadialGradient(px, py, 0, px, py, r); gr.addColorStop(0, `rgba(25,22,18,${.12 + Math.random() * .18})`); gr.addColorStop(1, "rgba(25,22,18,0)");
    x.fillStyle = gr; x.beginPath(); x.arc(px, py, r, 0, 7); x.fill();
  }
  // çatlaklar
  x.strokeStyle = "rgba(20,18,16,.55)"; x.lineCap = "round";
  for (let i = 0; i < 9; i++) {
    let px = Math.random() * boy, py = Math.random() * boy, a = Math.random() * 6.28; x.lineWidth = 1 + Math.random() * 1.5; x.beginPath(); x.moveTo(px, py);
    for (let k = 0; k < 18; k++) { a += (Math.random() - .5) * .9; px += Math.cos(a) * 9; py += Math.sin(a) * 9; x.lineTo(px, py); }
    x.stroke();
  }
  // derz çizgileri (döküm beton plakaları)
  x.strokeStyle = "rgba(18,17,15,.6)"; x.lineWidth = 3;
  for (let i = 0; i <= boy; i += boy / 2) { x.beginPath(); x.moveTo(i, 0); x.lineTo(i, boy); x.stroke(); x.beginPath(); x.moveTo(0, i); x.lineTo(boy, i); x.stroke(); }
  // yükseklik ve pürüzlülük
  const y = document.createElement("canvas"); y.width = y.height = boy; const yx = y.getContext("2d");
  yx.drawImage(ince, 0, 0); yx.globalAlpha = .4; yx.drawImage(g, 0, 0); yx.globalAlpha = 1;
  yx.strokeStyle = "#000"; yx.lineWidth = 4; for (let i = 0; i <= boy; i += boy / 2) { yx.beginPath(); yx.moveTo(i, 0); yx.lineTo(i, boy); yx.stroke(); yx.beginPath(); yx.moveTo(0, i); yx.lineTo(boy, i); yx.stroke(); }
  const pr = document.createElement("canvas"); pr.width = pr.height = boy; const px = pr.getContext("2d");
  px.fillStyle = "#e0e0e0"; px.fillRect(0, 0, boy, boy); px.globalCompositeOperation = "multiply"; px.drawImage(g, 0, 0);
  return { renk: c, normal: normalHaritasi(y, 1.6), puruz: pr };
}

function duvarDokulari() {
  const W = 1024, H = 512;
  const g = gurultuTuval(512, 160, 11), ince = gurultuTuval(512, 14, 5);
  const c = document.createElement("canvas"); c.width = W; c.height = H; const x = c.getContext("2d");
  // üst: kirli kirli beyaz boya, alt: koyu yeşil-gri yağlı boya (kurum duvarı)
  x.fillStyle = "#8d8b84"; x.fillRect(0, 0, W, H * .55);
  x.fillStyle = "#3e4a44"; x.fillRect(0, H * .55, W, H * .45);
  x.fillStyle = "#2b2f2c"; x.fillRect(0, H * .55 - 6, W, 8);
  x.globalCompositeOperation = "overlay"; x.globalAlpha = .8; x.drawImage(g, 0, 0, W, H); x.drawImage(ince, 0, 0, W, H);
  x.globalCompositeOperation = "source-over";
  // aşağıya doğru kir ve nem izleri
  const gr = x.createLinearGradient(0, H * .7, 0, H); gr.addColorStop(0, "rgba(20,18,14,0)"); gr.addColorStop(1, "rgba(20,18,14,.55)");
  x.globalAlpha = 1; x.fillStyle = gr; x.fillRect(0, 0, W, H);
  for (let i = 0; i < 40; i++) { const px = Math.random() * W; const l = 30 + Math.random() * 160; const yy = Math.random() * H * .5; x.fillStyle = `rgba(40,35,25,${Math.random() * .12})`; x.fillRect(px, yy, 2 + Math.random() * 5, l); }
  // dökülmüş boya parçaları
  for (let i = 0; i < 30; i++) { x.fillStyle = `rgba(110,108,100,${.3 + Math.random() * .4})`; x.beginPath(); x.ellipse(Math.random() * W, H * .55 + Math.random() * H * .4, 3 + Math.random() * 14, 2 + Math.random() * 8, Math.random() * 3, 0, 7); x.fill(); }
  const y = document.createElement("canvas"); y.width = W; y.height = H; const yx = y.getContext("2d"); yx.drawImage(ince, 0, 0, W, H); yx.globalAlpha = .5; yx.drawImage(g, 0, 0, W, H);
  return { renk: c, normal: normalHaritasi(y, 1.2) };
}

function tahtaDokusu() {
  const c = document.createElement("canvas"); c.width = c.height = 512; const x = c.getContext("2d");
  for (let i = 0; i < 6; i++) {
    const y0 = i * 512 / 6; const ton = 120 + Math.random() * 30;
    x.fillStyle = `rgb(${ton},${ton * .72 | 0},${ton * .45 | 0})`; x.fillRect(0, y0, 512, 512 / 6);
    for (let k = 0; k < 60; k++) { x.strokeStyle = `rgba(60,35,15,${Math.random() * .25})`; x.lineWidth = 1 + Math.random() * 2; x.beginPath(); const yy = y0 + Math.random() * 512 / 6; x.moveTo(0, yy); x.bezierCurveTo(170, yy + (Math.random() - .5) * 8, 340, yy + (Math.random() - .5) * 8, 512, yy + (Math.random() - .5) * 6); x.stroke(); }
    x.fillStyle = "rgba(30,18,8,.8)"; x.fillRect(0, y0, 512, 3);
  }
  x.strokeStyle = "rgba(40,25,10,.9)"; x.lineWidth = 26; x.strokeRect(13, 13, 486, 486);
  x.beginPath(); x.moveTo(20, 20); x.lineTo(492, 492); x.stroke();
  return c;
}
function varilDokusu() {
  const c = document.createElement("canvas"); c.width = 512; c.height = 256; const x = c.getContext("2d");
  x.fillStyle = "#6e1f17"; x.fillRect(0, 0, 512, 256);
  const g = gurultuTuval(256, 40, 21); x.globalCompositeOperation = "overlay"; x.drawImage(g, 0, 0, 512, 256); x.globalCompositeOperation = "source-over";
  for (let i = 0; i < 90; i++) { x.fillStyle = `rgba(${90 + Math.random() * 60},${40 + Math.random() * 30},20,${Math.random() * .6})`; x.beginPath(); x.ellipse(Math.random() * 512, Math.random() * 256, 2 + Math.random() * 18, 1 + Math.random() * 8, 0, 0, 7); x.fill(); }
  x.fillStyle = "rgba(230,200,60,.85)"; x.fillRect(0, 110, 512, 26);
  return c;
}

// ---------------------------------------------------------------- oda
export function odaKur(sahne, dunya, r, mobil, grupDunya) {
  const sonuc = {};
  // ortam ışığı: CC0 (Poly Haven) depo HDRI'si, yalnızca yansıma/ortam ışığı için
  const pm = new THREE.PMREMGenerator(r);
  new EXRLoader().load("v/ortam.exr", t => {
    t.mapping = THREE.EquirectangularReflectionMapping;
    sahne.environment = pm.fromEquirectangular(t).texture; t.dispose();
  });
  sahne.environmentIntensity = .42;
  sahne.environmentRotation = new THREE.Euler(0, 1.2, 0);
  sahne.background = new THREE.Color(0x0d0e10);
  sahne.fog = new THREE.FogExp2(0x0d0e10, .085);

  // zemin dokuları (efekt.js'deki Zemin kullanır)
  const b = betonDokulari(mobil ? 512 : 1024);
  sonuc.zeminDoku = { map: doku(b.renk, [3, 3]), normalMap: doku(b.normal, [3, 3], false), roughnessMap: doku(b.puruz, [3, 3], false) };

  // duvarlar
  const d = duvarDokulari();
  const duvarMalz = new THREE.MeshStandardMaterial({ map: doku(d.renk, [2.5, 1]), normalMap: doku(d.normal, [2.5, 1], false), normalScale: new THREE.Vector2(.6, .6), roughness: .9 });
  for (const [x, z, ry] of [[0, -5, 0], [-5, 0, Math.PI / 2], [5, 0, -Math.PI / 2], [0, 5, Math.PI]]) {
    const m = new THREE.Mesh(new THREE.PlaneGeometry(10, 4.2), duvarMalz); m.position.set(x, 2.1, z); m.rotation.y = ry; m.receiveShadow = true; sahne.add(m);
    // süpürgelik
    const s = new THREE.Mesh(new THREE.BoxGeometry(10, .12, .03), new THREE.MeshStandardMaterial({ color: 0x1f2320, roughness: .7 }));
    s.position.set(x * .997, .06, z * .997); s.rotation.y = ry; sahne.add(s);
  }
  { const g = new C.Body({ mass: 0, collisionFilterGroup: grupDunya }); g.addShape(new C.Plane()); g.position.set(0, 4.2, 0); g.quaternion.setFromEuler(Math.PI / 2, 0, 0); dunya.addBody(g); }
  const tavan = new THREE.Mesh(new THREE.PlaneGeometry(10, 10), new THREE.MeshStandardMaterial({ color: 0x2a2a2a, roughness: 1 }));
  tavan.rotation.x = Math.PI / 2; tavan.position.y = 4.2; sahne.add(tavan);

  // tavandan sarkan lamba: ana ışık
  const lambaY = 3.05, lambaP = new THREE.Vector3(.3, lambaY, .8);
  const lamba = new THREE.SpotLight(0xffd9a8, 27, 9, .72, .6, 1.3);
  lamba.position.copy(lambaP); lamba.target.position.set(0, .85, 0);
  lamba.castShadow = true; lamba.shadow.mapSize.set(mobil ? 1024 : 2048, mobil ? 1024 : 2048);
  lamba.shadow.bias = -.0003; lamba.shadow.normalBias = .02; lamba.shadow.radius = 4; lamba.shadow.camera.near = .3; lamba.shadow.camera.far = 8;
  sahne.add(lamba, lamba.target);
  sonuc.lamba = lamba;
  const metal = new THREE.MeshStandardMaterial({ color: 0x2b2e30, metalness: .8, roughness: .45, side: THREE.DoubleSide });
  const abajur = new THREE.Mesh(new THREE.ConeGeometry(.22, .2, 24, 1, true), metal); abajur.position.copy(lambaP).add(new THREE.Vector3(0, .09, 0)); sahne.add(abajur);
  const ampul = new THREE.Mesh(new THREE.SphereGeometry(.045, 16, 12), new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: 0xffd9a8, emissiveIntensity: 6 })); ampul.position.copy(lambaP).add(new THREE.Vector3(0, .02, 0)); sahne.add(ampul);
  const kablo = new THREE.Mesh(new THREE.CylinderGeometry(.006, .006, 4.2 - lambaY - .18), new THREE.MeshStandardMaterial({ color: 0x111111 }));
  kablo.position.copy(lambaP).setY((4.2 + lambaY + .18) / 2); sahne.add(kablo);
  // ışık konisi (sahte hacimsel ışık): yukarıdan aşağıya ve kenarlara doğru solar
  const koniMalz = new THREE.ShaderMaterial({
    transparent: true, depthWrite: false, blending: THREE.AdditiveBlending, side: THREE.DoubleSide,
    uniforms: { renk: { value: new THREE.Color(0xffd9a8) }, guc: { value: .11 } },
    vertexShader: `varying float vY; varying vec3 vN; varying vec3 vV;
      void main(){ vY = uv.y; vec4 mv = modelViewMatrix * vec4(position,1.); vN = normalize(normalMatrix * normal); vV = normalize(-mv.xyz); gl_Position = projectionMatrix * mv; }`,
    fragmentShader: `uniform vec3 renk; uniform float guc; varying float vY; varying vec3 vN; varying vec3 vV;
      void main(){ float kenar = pow(abs(dot(normalize(vN), normalize(vV))), 1.6); float a = guc * kenar * pow(vY, 1.6); gl_FragColor = vec4(renk * a, a); }`,
  });
  const koniBoy = lambaY - .05;
  const koni = new THREE.Mesh(new THREE.CylinderGeometry(.06, 1.7, koniBoy, 32, 1, true), koniMalz);
  koni.position.set(lambaP.x * .6, koniBoy / 2, lambaP.z * .6); koni.renderOrder = 5;
  sahne.add(koni);
  sonuc.koni = koni;

  // dolgu ve kenar ışıkları
  const dolgu = new THREE.DirectionalLight(0xaabbff, .55); dolgu.position.set(-2, 1.6, 4); sahne.add(dolgu);
  const kenar = new THREE.DirectionalLight(0xffe8d0, 1.1); kenar.position.set(-1.5, 3, -4); sahne.add(kenar);
  sonuc.dolgu = dolgu; sonuc.kenar = kenar;

  // eşyalar (arka köşelerde) + fizik çarpıştırıcıları
  const sabit = (sekil, x, y, z, ry = 0) => { const g = new C.Body({ mass: 0, collisionFilterGroup: grupDunya }); g.addShape(sekil); g.position.set(x, y, z); g.quaternion.setFromEuler(0, ry, 0); dunya.addBody(g); };
  const tahta = new THREE.MeshStandardMaterial({ map: doku(tahtaDokusu()), roughness: .85 });
  for (const [x, y, z, s, ry] of [[-3.6, .35, -3.9, .7, .2], [-2.85, .3, -4.1, .6, -.15], [-3.4, 1.0, -3.95, .6, .5], [3.9, .35, 1.8, .7, .7]]) {
    const m = new THREE.Mesh(new THREE.BoxGeometry(s, s, s), tahta); m.position.set(x, y, z); m.rotation.y = ry; m.castShadow = m.receiveShadow = true; sahne.add(m);
    sabit(new C.Box(new C.Vec3(s / 2, s / 2, s / 2)), x, y, z, ry);
  }
  const varilMalz = new THREE.MeshStandardMaterial({ map: doku(varilDokusu()), roughness: .55, metalness: .5 });
  const varilProfil = []; for (let i = 0; i <= 20; i++) { const t = i / 20; varilProfil.push(new THREE.Vector2(.29 + (Math.abs(t - .33) < .02 || Math.abs(t - .66) < .02 ? .012 : 0), t * .88)); }
  for (const [x, z] of [[3.3, -3.8], [3.95, -3.3]]) {
    const v = new THREE.Mesh(new THREE.LatheGeometry(varilProfil, 32), varilMalz); v.position.set(x, 0, z); v.castShadow = v.receiveShadow = true; sahne.add(v);
    const kapak = new THREE.Mesh(new THREE.CircleGeometry(.29, 32), varilMalz); kapak.rotation.x = -Math.PI / 2; kapak.position.set(x, .88, z); sahne.add(kapak);
    sabit(new C.Cylinder(.3, .3, .88, 12), x, .44, z);
  }
  // metal sandalye
  {
    const s = new THREE.Group(), cm = new THREE.MeshStandardMaterial({ color: 0x3a3f44, metalness: .7, roughness: .4 });
    const otur = new THREE.Mesh(new THREE.BoxGeometry(.45, .03, .42), cm); otur.position.y = .46; s.add(otur);
    const sirt = new THREE.Mesh(new THREE.BoxGeometry(.45, .4, .03), cm); sirt.position.set(0, .7, -.2); s.add(sirt);
    for (const [x, z] of [[-.2, -.19], [.2, -.19], [-.2, .19], [.2, .19]]) { const a = new THREE.Mesh(new THREE.CylinderGeometry(.012, .012, .46), cm); a.position.set(x, .23, z); s.add(a); }
    s.position.set(2.6, 0, -3.2); s.rotation.y = -.6; s.traverse(o => { if (o.isMesh) { o.castShadow = true; o.receiveShadow = true; } }); sahne.add(s);
    sabit(new C.Box(new C.Vec3(.23, .25, .22)), 2.6, .25, -3.2, -.6);
  }

  // temas gölgesi: kuklanın altında yumuşak kararma (yere oturtur)
  const gc = document.createElement("canvas"); gc.width = gc.height = 128; const gx = gc.getContext("2d");
  const gr = gx.createRadialGradient(64, 64, 0, 64, 64, 64); gr.addColorStop(0, "rgba(0,0,0,.55)"); gr.addColorStop(.5, "rgba(0,0,0,.25)"); gr.addColorStop(1, "rgba(0,0,0,0)");
  gx.fillStyle = gr; gx.fillRect(0, 0, 128, 128);
  const golge = new THREE.Mesh(new THREE.PlaneGeometry(1, 1), new THREE.MeshBasicMaterial({ map: new THREE.CanvasTexture(gc), transparent: true, depthWrite: false, toneMapped: false }));
  golge.rotation.x = -Math.PI / 2; golge.position.y = .004; golge.renderOrder = 1; sahne.add(golge);
  sonuc.golge = golge;
  // ışık titremesi (eski lamba)
  let t = 0, titre = 0;
  sonuc.guncelle = (dt, kalca, kafa) => {
    t += dt;
    if (Math.random() < dt * .08) titre = .25;
    titre = Math.max(0, titre - dt);
    const f = titre > 0 ? (Math.random() < .5 ? .35 : 1) : 1 + Math.sin(t * 50) * .01;
    lamba.intensity = 27 * f; ampul.material.emissiveIntensity = 6 * f; koniMalz.uniforms.guc.value = .11 * f;
    if (kalca) {
      const h = Math.max(0, Math.min(1, (kalca.y - .1) / 1.2));
      golge.position.set((kalca.x + (kafa?.x ?? kalca.x)) / 2, .004, (kalca.z + (kafa?.z ?? kalca.z)) / 2);
      const uz = kafa ? Math.hypot(kafa.x - kalca.x, kafa.z - kalca.z) : 0;
      golge.scale.set(.85 + uz * .6, .85 + uz * 1.4, 1);
      golge.rotation.z = kafa ? -Math.atan2(kafa.z - kalca.z, kafa.x - kalca.x) + Math.PI / 2 : 0;
      golge.material.opacity = 1 - h * .35;
    }
  };
  return sonuc;
}
