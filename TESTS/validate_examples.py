from pathlib import Path
from PIL import Image
root=Path(__file__).resolve().parents[1]
assert not (root/"src/main/resources/assets/customgui/templates").exists()
im=Image.open(root/"src/main/resources/assets/customgui/textures/gui/menu_icons.png")
assert im.size==(256,160) and im.mode=="RGBA"
assert all((r,g,b)==(232,239,248) if a else (r,g,b)==(0,0,0) for r,g,b,a in im.getdata())
for n in range(39):
    tile=im.crop((n%8*32,n//8*32,n%8*32+32,n//8*32+32))
    assert tile.getchannel("A").getbbox() is not None
print("Icon atlas: 39 tiles PASS")
