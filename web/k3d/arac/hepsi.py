# 3D kukla varlıklarını üretir: Blender (bpy) ile GLB modeller + WebP dokular + v/varlik.json
# Kullanım:  MH_VERI=/yol/ara3d-data/assets  BLENDER_PY=/yol/bpy-venv/bin/python  python3 hepsi.py
# Veri: npm "ara3d-data" (CC0, MakeHuman). Ayrıntı: ../v/LISANS.txt
import json, os, subprocess, sys
from PIL import Image

BURA = os.path.dirname(os.path.abspath(__file__))
VERI = os.environ.get("MH_VERI", "assets").rstrip("/")
BPY = os.environ.get("BLENDER_PY", sys.executable)
CIK = os.path.join(BURA, "..", "v")
os.makedirs(CIK, exist_ok=True)
liste = json.load(open(os.path.join(BURA, "liste.json")))
katalog = json.load(open(VERI + "/catalog.json"))

yazilan = set()
def doku(ad, boyut=1024, kalite=80, gri=False):
    """Kaynak dokuyu WebP'ye çevirir, varlık adını döndürür."""
    if not ad:
        return None
    hedef = os.path.splitext(ad)[0] + (".gri" if gri else "") + ".webp"
    if hedef in yazilan:
        return hedef
    if os.path.exists(os.path.join(CIK, hedef)) and not os.environ.get("YENIDEN"):
        yazilan.add(hedef)
        return hedef
    im = Image.open(os.path.join(VERI, "textures", ad))
    alfa = im.mode in ("RGBA", "LA", "P") and ("transparency" in im.info or im.mode in ("RGBA", "LA"))
    im = im.convert("RGBA" if alfa else "RGB")
    if gri:
        # saç: rengi çalışma anında verilir; parlaklığı normalize et
        a = im.getchannel("A") if alfa else None
        l = im.convert("L")
        lo, hi = l.getextrema()
        l = l.point(lambda v: int(40 + (v - lo) * 215 / max(1, hi - lo)))
        im = Image.merge("RGBA", (l, l, l, a)) if alfa else l.convert("RGB")
    if im.width > boyut:
        im = im.resize((boyut, boyut), Image.LANCZOS)
    im.save(os.path.join(CIK, hedef), "WEBP", quality=kalite, method=6)
    yazilan.add(hedef)
    return hedef

def malz(m, gri=False):
    if not m:
        return None
    return {
        "renk": doku(m.get("diffuse"), 1024, 80, gri),
        "normal": doku(m.get("normal"), 1024, 75),
        "puruz": m.get("roughness", .7), "alfa": m.get("alpha", "opaque"), "ciftYuz": m.get("doubleSided", False),
    }

varlik = {"lisans": "CC0 (MakeHuman, ara3d-data)", "cinsler": {}}
deri_kat = {s["id"]: s for s in katalog["skins"]}
for cins, ayar in liste.items():
    secim = {ad: f"proxies/{dosya}.pack" for ad, dosya in ayar["parcalar"].items()}
    glb = os.path.join(CIK, f"{cins}.glb")
    subprocess.run([BPY, os.path.join(BURA, "yap.py"), cins, glb, json.dumps(secim)], check=True,
                   env={**os.environ, "MH_VERI": VERI}, stdout=subprocess.DEVNULL)
    parca_bilgi = json.load(open(glb.replace(".glb", ".json")))
    os.remove(glb.replace(".glb", ".json"))
    parcalar = {}
    for ad, b in parca_bilgi.items():
        m = b["malz"]
        if ad == "gozler":
            m = None
        parcalar[ad] = {"malz": malz(m, gri=ad.startswith("sac")), "sil": b["sil"]}
    varlik["cinsler"][cins] = {
        "glb": f"{cins}.glb",
        "deriler": [{"id": d, "doku": doku(deri_kat[d]["material"]["diffuse"], 2048, 82)} for d in ayar["deriler"]],
        "parcalar": parcalar,
    }
varlik["gozler"] = {e["id"]: doku(e["material"]["diffuse"], 512, 85) for e in katalog["eyes"] if e["id"] in ("brown", "blue", "green", "darkbrown")}
json.dump(varlik, open(os.path.join(CIK, "varlik.json"), "w"), separators=(",", ":"))
print("tamam:", sorted(os.listdir(CIK)))
