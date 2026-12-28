"""Regenerate the original editable template ZIPs (Python 3 + Pillow).
No Minecraft artwork is distributed: live item icons are rendered by the mod.
"""
import io, json, math, random, uuid, zipfile
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "EXAMPLE-GUI"
RES = ROOT / "src/main/resources/assets/customgui/templates"
OUT.mkdir(exist_ok=True); RES.mkdir(parents=True, exist_ok=True)
S = 3

def png(im):
    b = io.BytesIO(); im.save(b,format="PNG",optimize=True); return b.getvalue()

def panel(w,h,fill,edge,accent):
    im = Image.new("RGBA",(w*S,h*S)); d=ImageDraw.Draw(im)
    d.rounded_rectangle((2*S,2*S,(w-2)*S,(h-2)*S),radius=12*S,fill=fill,outline=edge,width=S)
    d.rounded_rectangle((13*S,13*S,16*S,36*S),radius=2*S,fill=accent)
    d.line((12*S,43*S,(w-12)*S,43*S),fill=edge,width=S)
    return png(im)

def e(kind,x,y,w,h,value,name,**kw):
    d=dict(type=kind,x=x,y=y,w=w,h=h,value=value,layerName=name,
           mediaId=str(uuid.uuid5(uuid.NAMESPACE_URL,"cgui-template/"+name+"/"+str(kw.get("page",1))+"/"+str(x)+"/"+str(y))),
           layerGroup="",layerGroupName="",page=1,command="",textShadow=False)
    d.update(kw); return d

def txt(x,y,w,h,value,name=None,**kw):
    opts=dict(textColor="E7EDF2",textShadow=False);opts.update(kw)
    return e("text",x,y,w,h,value,name or value,**opts)

def btn(x,y,w,h,value,name=None,**kw):
    opts=dict(textAlign="center",textVertical="center",textColor="E7EDF2",surfaceColor="273441",surfaceBorderColor="526B79",surfaceRadius=5);opts.update(kw)
    return e("button",x,y,w,h,value,name or value,**opts)

def image(x,y,w,h,file,name,**kw):
    return e("image",x,y,w,h,file,name,**kw)

def base(w,h,pages=1):
    return dict(canvasW=w,canvasH=h,pages=pages,backgrounds={"0":{"mode":"dark","opacity":52,"color":"111820"}},
                responsive={"mode":"native"},folders=[],elements=[],confirmExit=False)

def pack(name,l,assets):
    assert len({e["mediaId"] for e in l["elements"]})==len(l["elements"])
    f=OUT/(name+".zip")
    with zipfile.ZipFile(f,"w",zipfile.ZIP_DEFLATED) as z:
        z.writestr("layout.json",json.dumps(l,ensure_ascii=False,indent=2))
        for n,b in sorted(assets.items()): z.writestr("textures/"+n,b)
    (RES/f.name).write_bytes(f.read_bytes())

# SHOP — actual editable dynamic catalog + player's inventory. No admin command or
# direct slot trade flag; the installed shop provider authorizes every row click.
l=base(440,255)
l["economy"]="default"
l["apiDefaultSource"]="cgui_shop:catalog"
l["folders"]=[
    dict(id="minerals",name="광물 상품 목록",parent="",page=1,folded=False),
    dict(id="minerals_card",name="상품 카드 템플릿",parent="minerals",page=1,folded=False),
    dict(id="minerals_inventory",name="개인 인벤토리",parent="",page=1,folded=False)]
l["shopProducts"]=[
    dict(id=id,title=title,itemId="minecraft:"+id,quantity=q,price=price,side="buy")
    for id,title,q,price in [
        ("coal","석탄",8,1),("iron_ingot","철 주괴",4,2),("copper_ingot","구리 주괴",8,2),
        ("gold_ingot","금 주괴",2,3),("lapis_lazuli","청금석",8,2),("redstone","레드스톤",8,1),
        ("quartz","석영",4,2),("amethyst_shard","자수정 조각",4,2),("diamond","다이아몬드",1,8),
        ("obsidian","흑요석",2,3),("glowstone_dust","발광석 가루",4,2),("raw_iron","철 원석",4,2)]]
l["shopProducts"].append(dict(id="sell_iron",title="철 주괴 판매",itemId="minecraft:iron_ingot",quantity=8,price=1,side="sell"))
E=l["elements"]
E += [image(0,0,440,255,"cgui_mineral_frame.png","상점 외곽 프레임",locked=True),
      txt(23,13,280,19,"광물 거래소",textScale=150,textBold=True,textColor="F3E2C0"),
      txt(24,31,265,10,"광물과 자원 · 에메랄드 거래",textScale=85,textColor="B5C4CB"),
      txt(310,17,116,14,"MINERAL MARKET",textScale=90,textAlign="right",textColor="C3AB78"),
      txt(15,51,264,12,"상품 목록",textBold=True,textColor="E1D4B8"),
      txt(299,51,126,12,"내 인벤토리",textBold=True,textColor="E1D4B8"),
      e("scroll",12,66,277,164,"","광물 상품 스크롤",layerGroup="minerals",layerGroupName="광물 상품 목록",
        dynamicSource="cgui_shop:catalog",dynamicTemplate="minerals_card",dynamicColumns=2,dynamicGap=6,dynamicPadding=5,dynamicLimit=100,dynamicPreviewRows=100,
        scrollSmooth=True,scrollThickness=5,scrollThumbColor="B5A276",scrollTrackColor="26322F",surfaceColor="182622",surfaceBorderColor="495951",surfaceRadius=7),
      btn(17,71,126,46,"","상품 카드 배경",layerGroup="minerals_card",layerGroupName="상품 카드 템플릿",surfaceColor="263832",surfaceBorderColor="52695B",surfaceRadius=6),
      e("slot",23,81,26,26,"%row_item%","상품 아이템",layerGroup="minerals_card",layerGroupName="상품 카드 템플릿",transparent=True,slotCentered=True,itemSize=22),
      txt(54,77,83,15,"%row_title%","상품 이름",layerGroup="minerals_card",layerGroupName="상품 카드 템플릿",textBold=True,textScale=90,textColor="F3E2C0"),
      txt(54,94,83,16,"%row_detail%","거래 조건",layerGroup="minerals_card",layerGroupName="상품 카드 템플릿",textScale=70,textWrap=True,textColor="BDCFCA"),
      e("inventory",296,66,132,132,"","내 인벤토리",layerGroup="minerals_inventory",layerGroupName="개인 인벤토리",inventoryMode="all",inventoryColumns=6,inventoryGap=2,inventoryCompactTip=True,surfaceColor="273632",surfaceBorderColor="53645C",surfaceRadius=4),
      txt(299,202,125,26,"상품을 클릭해 거래\n보유 아이템은 오른쪽",textScale=85,textWrap=True,textColor="B5C4CB"),
      txt(15,237,410,12,"휠로 목록 이동 · ESC 닫기",textScale=85,textColor="A7B9AF")]
l["notice"]={"enabled":True}
pack("cgui_mineral_shop",l,{"cgui_mineral_frame.png":panel(440,255,"#172420","#506254","#BEA67A")})

# MAP — entirely original schematic map, with editable marker buttons and
# page-specific destination descriptions. Map never executes a teleport.
def map_art():
    w,h=298,202
    im=Image.new("RGBA",(w*S,h*S),"#1D3439"); d=ImageDraw.Draw(im)
    def pts(p): return [(int(x*S),int(y*S)) for x,y in p]
    def poly(p,c): d.polygon(pts(p),fill=c)
    def line(p,c,n=1): d.line(pts(p),fill=c,width=max(1,int(n*S)),joint="curve")
    def circle(x,y,r,c): d.ellipse(((x-r)*S,(y-r)*S,(x+r)*S,(y+r)*S),fill=c)
    land=[(-5,-5),(166,-5),(184,11),(217,8),(246,27),(299,45),(300,179),(271,188),(243,169),(207,188),(182,173),(154,192),(118,182),(94,202),(-5,206)]
    poly(land,"#718473")
    poly([(0,0),(126,0),(152,22),(138,57),(100,73),(70,54),(26,67),(0,41)],"#52695C")
    poly([(0,112),(44,103),(71,124),(103,155),(93,201),(0,201)],"#536F5B")
    poly([(158,7),(193,16),(218,15),(257,35),(277,65),(238,76),(207,55),(166,58)],"#A0A294")
    poly([(158,126),(204,116),(231,132),(251,163),(215,183),(181,163),(151,179),(128,162)],"#84936F")
    # River: layered, not a real geographic place.
    river=[(143,-8),(150,24),(139,47),(150,71),(158,92),(141,116),(149,144),(168,164),(153,183),(144,209)]
    line(river,"#335F69",13);line(river,"#50818A",8);line(river,"#7AA3A7",2)
    # subtle grid
    for x in range(20,w,23):line([(x,0),(x,h)],"#718F83",.3)
    for y in range(20,h,23):line([(0,y),(w,y)],"#718F83",.3)
    # mountains and forests
    rng=random.Random(18)
    for x,y in [(192,19),(211,26),(227,34),(244,47),(183,41),(204,50),(233,56)]:
        poly([(x-9,y+13),(x,y-5),(x+11,y+13)],"#4B5D5C")
        poly([(x-4,y+3),(x,y-5),(x+5,y+3),(x+2,y+2),(x,y+5)],"#E0E0C9")
    for x0,y0,x1,y1 in [(18,15,104,60),(10,117,75,181),(178,120,235,162)]:
        for _ in range(28):
            x,y=rng.randint(x0,x1),rng.randint(y0,y1)
            poly([(x-3,y+4),(x,y-4),(x+3,y+4)],"#395B48")
            line([(x,y+4),(x,y+6)],"#584D38",.8)
    road=[(67,82),(92,72),(116,88),(141,94),(162,93),(184,81),(201,63)]
    road2=[(67,82),(79,110),(111,132),(144,145),(169,149),(200,156),(237,172)]
    for route in [road,road2]:
        line(route,"#635B45",4);line(route,"#D9C69A",2)
    # settlement and dock pictograms
    for x,y in [(61,77),(71,74),(78,85),(53,85)]:
        d.rectangle((x*S,y*S,(x+5)*S,(y+4)*S),fill="#E1C8A0")
        poly([(x-1,y),(x+2.5,y-4),(x+6,y)],"#935F4E")
    line([(237,171),(253,179),(267,183)],"#D2B990",4)
    for x,y in [(246,175),(253,179),(260,181)]: circle(x,y,1.2,"#495358")
    # compass
    circle(271,24,15,"#2B4445"); line([(271,11),(271,37)],"#D8D4B9",.7);line([(258,24),(284,24)],"#D8D4B9",.7)
    poly([(271,11),(267,25),(271,23),(275,25)],"#E0C588")
    poly([(271,37),(267,25),(271,27),(275,25)],"#718880")
    # border mask and map frame
    mask=Image.new("L",im.size);ImageDraw.Draw(mask).rounded_rectangle((0,0,w*S-1,h*S-1),radius=7*S,fill=255)
    im.putalpha(mask);d=ImageDraw.Draw(im);d.rounded_rectangle((0,0,w*S-1,h*S-1),radius=7*S,outline="#D6C599",width=S)
    return png(im)

l=base(450,270,4)
l["runtimeCanvas"]=dict(enabled=True,pan=True,zoom=True,blankDrag=True,controls=True,minZoom=60,maxZoom=225,initialZoom=100,panLimit=650)
l["folders"]=[dict(id="map_art",name="지도 프레임 / 배경",parent="",page=0,folded=False)]
E=l["elements"]
E += [image(0,0,450,270,"cgui_travel_frame.png","여행 지도 프레임",page=0,locked=True,layerGroup="map_art",layerGroupName="지도 프레임 / 배경"),
      image(12,51,298,202,"cgui_travel_land.png","가상 지역 지도 원본",page=0,layerGroup="map_art",layerGroupName="지도 프레임 / 배경"),
      txt(23,13,245,20,"아르덴 여행 지도",page=0,textScale=150,textBold=True,textColor="F2E1BB"),
      txt(24,31,250,10,"지역 선택 · 위치 안내",page=0,textScale=85,textColor="B8C8C0"),
      txt(316,16,120,14,"ARDEN / ATLAS",page=0,textAlign="right",textColor="C7B788",textScale=95)]
places=[("마을",67,82,"중앙 마을","교역과 휴식의 중심.\n상점과 안내소를 배치하기 좋은 지역.","C9A96B"),
        ("광산",201,63,"북쪽 산맥","광물 탐색 지역.\n산길과 광산 입구를 안내하세요.","C5CACE"),
        ("항구",237,172,"동쪽 항구","여행의 출발점.\n다른 지역으로 이어지는 길을 표시하세요.","8EC6C8")]
for page in range(1,5):
    f="map_ui_"+str(page);l["folders"].append(dict(id=f,name="지역 안내 "+str(page),parent="",page=page,folded=False))
    grp=dict(page=page,layerGroup=f,layerGroupName="지역 안내 "+str(page))
    for i,(name,x,y,title,desc,color) in enumerate(places):
        active=page==i+2
        E.append(btn(12+x-17,51+y-8,34,17,name,name+" 지도 핀",targetPage=i+2,surfaceColor="3E5448" if active else "273D37",surfaceBorderColor=color,textColor="F5EBD4",textScale=86,**grp))
    if page==1:
        E.extend([txt(320,53,118,13,"방문 지역",textBold=True,textColor="EAD8B2",**grp),
            txt(320,69,116,22,"지도 또는 목록에서\n지역을 선택하세요.",textScale=85,textWrap=True,textColor="AAC0BC",**grp)])
        for i,(name,x,y,title,desc,color) in enumerate(places):
            E.append(btn(320,99+i*32,118,26,title,targetPage=i+2,surfaceBorderColor=color,surfaceColor="31453D",**grp))
    else:
        name,x,y,title,desc,color=places[page-2]
        E.extend([txt(320,54,118,20,title,textScale=125,textBold=True,textColor=color,**grp),
                  txt(320,84,116,76,desc,textWrap=True,textScale=90,textColor="D0DCD3",**grp),
                  btn(320,174,118,26,"전체 지도",targetPage=1,surfaceColor="31453D",**grp)])
    E.extend([txt(320,219,118,32,"휠: 확대 / 축소\n가운데 드래그: 이동",textWrap=True,textScale=80,textColor="A7BEB6",**grp)])
pack("cgui_travel_map",l,{"cgui_travel_frame.png":panel(450,270,"#243832","#788C77","#C2AF83"),"cgui_travel_land.png":map_art()})
