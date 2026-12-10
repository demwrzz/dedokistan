"""roblox/src içindeki betikleri tek bir Roblox yer dosyasına (.rbxlx) paketler.

    python3 roblox/derle.py  ->  roblox/DedokistanDenemeOdasi.rbxlx

Dosyayı Roblox Studio'da aç, File > Publish to Roblox ile yayınla, sonra Discord'da
`.robloxyer <place ID>` yaz. Uygulamadaki "Roblox'ta giy ve yürü" butonu bu yere bağlanır.
"""
from __future__ import annotations

import os
from xml.sax.saxutils import escape

KOK = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(KOK, "src")
CIKTI = os.path.join(KOK, "DedokistanDenemeOdasi.rbxlx")

_ref = 0


def ref() -> str:
    global _ref
    _ref += 1
    return f"RBX{_ref:08X}"


def betik(sinif: str, ad: str, dosya: str) -> str:
    with open(os.path.join(SRC, dosya), encoding="utf-8") as f:
        kod = f.read()
    # Not: dosya </roblox> ile bitmeli (sonda satır sonu olursa Open Cloud yayınlama 500 veriyor).
    return (f'<Item class="{sinif}" referent="{ref()}"><Properties>'
            f'<string name="Name">{escape(ad)}</string>'
            f'<ProtectedString name="Source">{escape(kod)}</ProtectedString>'
            f'</Properties></Item>')


def modul(ad: str, dosya: str) -> str:
    return betik("ModuleScript", ad, dosya)


def servis(sinif: str, icerik: str = "", ozellik: str = "") -> str:
    return (f'<Item class="{sinif}" referent="{ref()}"><Properties>'
            f'<string name="Name">{sinif}</string>{ozellik}</Properties>{icerik}</Item>')


def main() -> None:
    starter_player = (f'<Item class="StarterPlayer" referent="{ref()}"><Properties>'
                      f'<string name="Name">StarterPlayer</string></Properties>'
                      + servis("StarterPlayerScripts", betik("LocalScript", "Dolap", "Dolap.client.luau")
                                               + betik("LocalScript", "Kule", "Kule.client.luau")
                                               + betik("LocalScript", "Forge", "Forge.client.luau"))
                      + servis("StarterCharacterScripts") + "</Item>")
    govde = "".join([
        servis("Workspace", ozellik='<bool name="FilteringEnabled">true</bool>'),
        servis("Lighting"),
        servis("ReplicatedStorage", modul("Katalog", "Katalog.module.luau")
                                          + modul("Silahlar", "Silahlar.module.luau")),
        servis("ServerScriptService", modul("Veri", "Veri.module.luau")
               + betik("Script", "Karakter", "Karakter.server.luau")
               + betik("Script", "Magaza", "Magaza.server.luau")
               + betik("Script", "Savas", "Savas.server.luau")
               + betik("Script", "Dunya", "Dunya.server.luau")
               + betik("Script", "DenemeOdasi", "DenemeOdasi.server.luau")),
        servis("ServerStorage"),
        servis("StarterGui"),
        starter_player,
        servis("Players"),
        servis("SoundService"),
        servis("Chat"),
        servis("TextChatService"),
    ])
    xml = ('<roblox xmlns:xmime="http://www.w3.org/2005/05/xmlmime" '
           'xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance" '
           'xsi:noNamespaceSchemaLocation="http://www.roblox.com/roblox.xsd" version="4">'
           '<External>null</External><External>nil</External>' + govde + '</roblox>')
    with open(CIKTI, "w", encoding="utf-8") as f:
        f.write(xml)
    print(CIKTI, len(xml), "bayt")


if __name__ == "__main__":
    main()
