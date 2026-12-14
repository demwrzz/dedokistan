# Blender (bpy) ile MakeHuman CC0 verisinden oyun için insan modeli kurar ve GLB dışa aktarır.
# Kullanım: python yap.py erkek|kadin cikti.glb
import sys, json, math
import numpy as np
import bpy
sys.path.insert(0, __file__.rsplit("/", 1)[0])
import pack

CINS = sys.argv[1]
CIKTI = sys.argv[2]
ERKEK = CINS == "erkek"

# ---------------------------------------------------------------- şekil
meta, B = pack.oku("base.pack")
P = B["positions"].reshape(-1, 3).astype(np.float64).copy()
g = "male" if ERKEK else "female"
hedefler = {
    f"macrodetails/caucasian-{g}-young": .34, f"macrodetails/african-{g}-young": .33, f"macrodetails/asian-{g}-young": .33,
    f"macrodetails/universal-{g}-young-maxmuscle-averageweight": .35 if ERKEK else .1,
    f"macrodetails/proportions/{g}-young-averagemuscle-averageweight-idealproportions": .6,
    f"macrodetails/height/{g}-young-averagemuscle-averageweight-maxheight": .15 if ERKEK else .05,
}
if not ERKEK:
    hedefler["breast/female-young-averagemuscle-averageweight-maxcup-averagefirmness"] = .1
for ad, w in hedefler.items():
    i, d = pack.hedef(ad)
    P[i] += d * w

# MH: desimetre, Y yukarı, yüz +Z  ->  Blender: metre, Z yukarı, yüz -Y
taban = P[:13380, 1].min()
def bl(p):
    p = np.asarray(p, dtype=np.float64)
    return np.stack([p[..., 0], -p[..., 2], p[..., 1] - taban], -1) * 0.1
PB = bl(P)

# ---------------------------------------------------------------- iskelet (oyun için sadeleştirilmiş)
kemikler = {b["name"]: b for b in meta["bones"]}
def eklem(ad):
    return PB[np.array(meta["joints"][ad])].mean(0)
KALAN = ["root", "spine03", "spine01", "neck01", "head",
         "clavicle.L", "upperarm01.L", "lowerarm01.L", "wrist.L",
         "clavicle.R", "upperarm01.R", "lowerarm01.R", "wrist.R",
         "upperleg01.L", "lowerleg01.L", "foot.L",
         "upperleg01.R", "lowerleg01.R", "foot.R",
         "jaw", "eye.L", "eye.R", "orbicularis03.L", "orbicularis03.R", "orbicularis04.L", "orbicularis04.R"]
AD = {"root": "kalca", "spine03": "karin", "spine01": "gogus", "neck01": "boyun", "head": "kafa",
      "clavicle.L": "omuz_L", "upperarm01.L": "kol_L", "lowerarm01.L": "onkol_L", "wrist.L": "el_L",
      "clavicle.R": "omuz_R", "upperarm01.R": "kol_R", "lowerarm01.R": "onkol_R", "wrist.R": "el_R",
      "upperleg01.L": "uyluk_L", "lowerleg01.L": "baldir_L", "foot.L": "ayak_L",
      "upperleg01.R": "uyluk_R", "lowerleg01.R": "baldir_R", "foot.R": "ayak_R",
      "jaw": "cene", "eye.L": "goz_L", "eye.R": "goz_R", "orbicularis03.L": "kapak_L", "orbicularis03.R": "kapak_R",
      "orbicularis04.L": "altkapak_L", "orbicularis04.R": "altkapak_R"}
def kalan_ata(ad):
    while ad not in KALAN:
        ad = kemikler[ad]["parent"]
    return ad
ESLE = {ad: kalan_ata(ad) for ad in kemikler}
# özel: göğüs/kürek kemiği karına değil göğse, pelvis kalçaya
UC = {  # kemik ucu: zincirdeki son birleşen kemiğin ucu
    "root": "spine05", "spine03": "spine04", "spine01": "spine02", "neck01": "neck03", "head": "head",
    "upperarm01.L": "upperarm02.L", "lowerarm01.L": "lowerarm02.L", "wrist.L": "finger3-1.L",
    "upperarm01.R": "upperarm02.R", "lowerarm01.R": "lowerarm02.R", "wrist.R": "finger3-1.R",
    "upperleg01.L": "upperleg02.L", "lowerleg01.L": "lowerleg02.L", "foot.L": "toe3-1.L",
    "upperleg01.R": "upperleg02.R", "lowerleg01.R": "lowerleg02.R", "foot.R": "toe3-1.R",
    "clavicle.L": "shoulder01.L", "clavicle.R": "shoulder01.R",
}

bpy.ops.wm.read_factory_settings(use_empty=True)
sah = bpy.context.scene
arm_d = bpy.data.armatures.new("iskelet")
arm = bpy.data.objects.new("insan", arm_d)
sah.collection.objects.link(arm)
bpy.context.view_layer.objects.active = arm
bpy.ops.object.mode_set(mode="EDIT")
eb = {}
for ad in KALAN:
    b = kemikler[ad]
    e = arm_d.edit_bones.new(AD[ad])
    bas = eklem(b["head"])
    if ad == "root":
        bas = eklem(kemikler["spine05"]["head"]) * np.array([1, 1, 1])
        bas = (eklem(kemikler["pelvis.L"]["tail"]) + eklem(kemikler["pelvis.R"]["tail"])) / 2 * .5 + bas * .5
    son = eklem(kemikler[UC.get(ad, ad)]["tail"])
    if ad == "head":
        son = bas + np.array([0, 0, .2])
    e.head = bas; e.tail = son
    if ad != "root":
        e.parent = eb[AD[kalan_ata(b["parent"])]]
    eb[AD[ad]] = e
bpy.ops.object.mode_set(mode="OBJECT")

# ---------------------------------------------------------------- ağırlıklar
wOff, wBone, wVal = B["wOff"], B["wBone"], B["wVal"]
bon_adlari = [b["name"] for b in meta["bones"]]
NV = len(P)
KI = {AD[k]: i for i, k in enumerate(KALAN)}
W = np.zeros((NV, len(KALAN)), np.float32)
for v in range(NV):
    for j in range(wOff[v], wOff[v + 1]):
        W[v, KI[AD[ESLE[bon_adlari[wBone[j]]]]]] += wVal[j]
s = W.sum(1, keepdims=True); s[s == 0] = 1; W /= s

def nesne(ad, verts, faces, uvs_per_loop, agirlik, ekstra=None):
    me = bpy.data.meshes.new(ad)
    me.from_pydata([tuple(v) for v in verts], [], [tuple(f) for f in faces])
    uv = me.uv_layers.new(name="UVMap")
    uv.data.foreach_set("uv", np.asarray(uvs_per_loop, np.float32).ravel())
    for p in me.polygons: p.use_smooth = True
    if ekstra is not None:
        at = me.attributes.new("_mhid", "FLOAT", "POINT")
        at.data.foreach_set("value", np.asarray(ekstra, np.float32))
    ob = bpy.data.objects.new(ad, me)
    sah.collection.objects.link(ob)
    ob.parent = arm
    for k, i in KI.items():
        vg = ob.vertex_groups.new(name=k)
        nz = np.nonzero(agirlik[:, i] > 0.002)[0]
        for v in nz: vg.add([int(v)], float(agirlik[v, i]), "REPLACE")
    md = ob.modifiers.new("arm", "ARMATURE"); md.object = arm
    mat = bpy.data.materials.get(ad) or bpy.data.materials.new(ad)
    me.materials.append(mat)
    return ob

# gövde
fv = B["faceVerts"].reshape(-1, 4).astype(np.int64)
fu = B["faceUVs"].reshape(-1, 4).astype(np.int64)
uvs = B["uvs"].reshape(-1, 2)
kul = np.unique(fv); yeni = -np.ones(NV, np.int64); yeni[kul] = np.arange(len(kul))
nesne("govde", PB[kul], yeni[fv], uvs[fu.ravel()], W[kul], ekstra=kul)

# ---------------------------------------------------------------- vekil parçalar (göz, kaş, saç, kıyafet)
def vekil(dosya, ad):
    m, a = pack.oku(dosya)
    refs = a["refs"].reshape(-1, 3).astype(np.int64)
    ws = a["weights"].reshape(-1, 3).astype(np.float64)
    off = a["offsets"].reshape(-1, 3).astype(np.float64)
    sc = np.array([abs(P[v1, ax] - P[v2, ax]) / den for ax, (v1, v2, den) in enumerate(m["scale"])])
    v = (P[refs] * ws[..., None]).sum(1) + off * sc
    agr = (W[refs] * ws[..., None].astype(np.float32)).sum(1)
    s = agr.sum(1, keepdims=True); s[s == 0] = 1; agr /= s
    fs = a["faceSizes"].astype(np.int64)
    fvv = a["faceVerts"].astype(np.int64); fuu = a["faceUVs"].astype(np.int64)
    u = a["uvs"].reshape(-1, 2)
    yuzler, luv, i = [], [], 0
    for n in fs:
        if n == 0: n = 4
        f = list(fvv[i:i + n]); g = list(fuu[i:i + n]); i += 4
        if n == 4 and f[2] == f[3]: f, g = f[:3], g[:3]
        yuzler.append(f); luv.extend(u[g])
    ob = nesne(ad, bl(v), yuzler, luv, agr)
    return ob, m, a

parcalar = {}
def ekle(dosya, ad):
    ob, m, a = vekil(dosya, ad)
    sil = a["deleteVerts"].astype(np.int64)
    parcalar[ad] = {"dosya": dosya, "sil": sil[sil < 13380].tolist(), "malz": m.get("material")}
    return ob

ekle("proxies/eyes_high-poly.pack", "gozler")
ekle("proxies/eyebrows_eyebrow001.pack" if ERKEK else "proxies/eyebrows_eyebrow010.pack", "kaslar")
ekle("proxies/eyelashes_eyelashes01.pack" if ERKEK else "proxies/eyelashes_eyelashes02.pack", "kirpik")
ekle("proxies/teeth_teeth_base.pack", "disler")
ekle("proxies/tongue_tongue01.pack", "dil")
SECIM = json.loads(sys.argv[3])
for ad, dosya in SECIM.items():
    ekle(dosya, ad)

json.dump({k: {"sil": v["sil"], "malz": v["malz"]} for k, v in parcalar.items()}, open(CIKTI.replace(".glb", ".json"), "w"))

bpy.ops.export_scene.gltf(filepath=CIKTI, export_format="GLB", export_image_format="NONE", export_skins=True,
                          export_attributes=True, export_animations=False, export_morph=False,
                          export_yup=True, export_apply=False)
print("TAMAM", CIKTI)
