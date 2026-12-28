import json, zipfile, io, re
from pathlib import Path
from PIL import Image
root=Path(__file__).resolve().parents[1]
for path in sorted((root/"EXAMPLE-GUI").glob("*.zip")):
    assert path.read_bytes()==(root/"src/main/resources/assets/customgui/templates"/path.name).read_bytes()
    with zipfile.ZipFile(path) as z:
        assert z.testzip() is None
        l=json.loads(z.read("layout.json")); w,h=l["canvasW"],l["canvasH"]; es=l["elements"]
        assert len(es)<=500 and len(set(a["mediaId"] for a in es))==len(es)
        refs=set()
        for a in es:
            assert a["type"] in ["text","button","image","slot","scroll","inventory"]
            assert a["command"]=="" and not a.get("events") and not a.get("buy") and not a.get("sell")
            assert 0<=a["page"]<=l["pages"] and 1<=a["w"]<=4096 and 1<=a["h"]<=4096
            assert 0<=a["x"] and 0<=a["y"] and a["x"]+a["w"]<=w and a["y"]+a["h"]<=h
            if a.get("targetPage"): assert 1<=a["targetPage"]<=l["pages"]
            if a["type"]=="image": refs.add("textures/"+a["value"])
            if a.get("layerGroup"):
                assert any(f["id"]==a["layerGroup"] and f["page"]==a["page"] for f in l["folders"])
        assert set(z.namelist())=={"layout.json"}|refs
        for ref in refs:
            assert re.fullmatch(r"textures/[A-Za-z0-9_.-]+\.png",ref)
            im=Image.open(io.BytesIO(z.read(ref))); im.verify()
        if "shop" in path.name:
            assert len(l["shopProducts"])==13
            sd=next(a for a in es if a["type"]=="scroll"); assert sd["dynamicSource"]=="cgui_shop:catalog"
            tpl=[a for a in es if a["layerGroup"]==sd["dynamicTemplate"]]; assert len(tpl)==4
            left=min(a["x"] for a in tpl); right=max(a["x"]+a["w"] for a in tpl)
            assert sd["dynamicColumns"]*(right-left)+sd["dynamicGap"]+2*sd["dynamicPadding"]<=sd["w"]-sd["scrollThickness"]
            assert len({p["id"] for p in l["shopProducts"]})==13
            for p in l["shopProducts"]:
                assert re.fullmatch(r"minecraft:[a-z0-9_]+",p["itemId"]) and 1<=p["quantity"]<=64 and 1<=p["price"]<=4096
        else:
            assert l["runtimeCanvas"]["enabled"] and l["pages"]==4
            for page in range(1,5):
                assert {2,3,4}.issubset({a.get("targetPage") for a in es if a["page"]==page})
            for page in range(2,5):
                assert any(a.get("targetPage")==1 for a in es if a["page"]==page)
        print(path.name, "PASS", len(es),"elements",len(refs),"PNG")
im=Image.open(root/"src/main/resources/assets/customgui/textures/gui/menu_icons.png")
assert im.size==(256,160) and im.mode=="RGBA"
assert all((r,g,b)==(232,239,248) if a else (r,g,b)==(0,0,0) for r,g,b,a in im.getdata())
for n in range(39):
    tile=im.crop((n%8*32,n//8*32,n%8*32+32,n//8*32+32))
    assert tile.getchannel("A").getbbox() is not None
print("Icon atlas: 39 tiles PASS")
