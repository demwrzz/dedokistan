import gzip, json, struct, numpy as np
import os
A = os.environ.get("MH_VERI", "assets").rstrip("/") + "/"
TY = {"Uint32Array": np.uint32, "Uint16Array": np.uint16, "Uint8Array": np.uint8, "Float32Array": np.float32, "Int16Array": np.int16, "Int8Array": np.int8}
def oku(f):
    b = gzip.decompress(open(A + f, "rb").read())
    n = struct.unpack("<I", b[4:8])[0]
    h = json.loads(b[8:8 + n]); o = 8 + n
    ar = {}
    for a in h["arrays"]:
        t = TY[a["type"]]; ar[a["name"]] = np.frombuffer(b, t, a["length"], o + a["offset"])
    return h["meta"], ar
_T = None
def hedef(ad):
    global _T
    if _T is None: _T = oku("targets.pack")
    m, ar = _T
    s, c, sc = m["targets"][ad]
    idx = np.cumsum(ar["idx"][s:s + c].astype(np.int64))
    def v(a):  # değerler de fark kodlu: birikimli toplam (mod 65536) -> int16
        ham = ar[a + "lo"][s:s + c].astype(np.int64) | (ar[a + "hi"][s:s + c].astype(np.int64) << 8)
        return (np.cumsum(ham) & 0xFFFF).astype(np.uint16).view(np.int16).astype(np.float32) * sc
    return idx, np.stack([v("x"), v("y"), v("z")], 1)
