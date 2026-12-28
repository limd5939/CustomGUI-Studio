"""Draw a small, original monochrome icon set. No low-alpha resampling ringing."""
from pathlib import Path
from PIL import Image,ImageDraw
names="folder folder_open folder_add folder_remove next prev down save export import close redo paste align scroll link zoom focus panel canvas surface tooltip motion timeline transition group_motion notice anchor components resize monitor dock undock keyboard ruler inventory player duplicate element_add".split()
root=Path(__file__).resolve().parents[1]
atlas=Image.new("RGBA",(256,160))
scale=8; ink=255
for i,n in enumerate(names):
    mask=Image.new("L",(24*scale,24*scale))
    d=ImageDraw.Draw(mask)
    def pt(p):return [round(p[0]*scale),round(p[1]*scale)]
    def line(*points,weight=2.6):
        xy=[tuple(pt(p)) for p in points]; ww=round(weight*scale)
        d.line(xy,fill=ink,width=ww,joint="curve")
        for x,y in xy: d.ellipse((x-ww//2,y-ww//2,x+ww//2,y+ww//2),fill=ink)
    def rect(x,y,w,h,weight=2.5):
        d.rounded_rectangle((x*scale,y*scale,(x+w)*scale,(y+h)*scale),radius=2*scale,outline=ink,width=round(weight*scale))
    def ellipse(x,y,r,weight=2.5):
        d.ellipse(((x-r)*scale,(y-r)*scale,(x+r)*scale,(y+r)*scale),outline=ink,width=round(weight*scale))
    def arrow(x,y,dx,dy):
        line((x,y),(x+dx,y+dy))
        a,b=x+dx,y+dy;sx,sy=(dx/max(abs(dx),abs(dy)),dy/max(abs(dx),abs(dy)))
        line((a-5*sx+4*sy,b-5*sy-4*sx),(a,b),(a-5*sx-4*sy,b-5*sy+4*sx))
    if n.startswith("folder"):
        line((3,6),(9,6),(11,9),(21,9),(21,20),(3,20),(3,6))
        if n=="folder_open":line((3,20),(7,12),(22,12),(19,20),weight=2.2)
        elif n=="folder_add":line((8,14),(16,14));line((12,11),(12,17))
        elif n=="folder_remove":line((8,14),(16,14))
    elif n=="next":line((9,5),(16,12),(9,19),weight=3)
    elif n=="prev":line((15,5),(8,12),(15,19),weight=3)
    elif n=="down":line((5,9),(12,16),(19,9),weight=3)
    elif n=="save":
        line((4,4),(18,4),(21,7),(21,20),(4,20),(4,4));line((8,4),(8,9),(16,9),(16,4));line((8,20),(8,14),(17,14),(17,20))
    elif n in ("export","import"):
        line((4,14),(4,20),(20,20),(20,14))
        arrow(12,15 if n=="export" else 3,0,-11 if n=="export" else 11)
    elif n=="close":line((5,5),(19,19),weight=3);line((19,5),(5,19),weight=3)
    elif n=="redo":line((4,18),(4,13),(7,10),(19,10));line((14,5),(19,10),(14,15))
    elif n=="paste":
        rect(5,6,14,15);line((9,5),(9,3),(15,3),(15,5));line((9,11),(15,11));line((9,15),(15,15))
    elif n=="align":line((4,3),(4,21));line((8,5),(19,5));line((8,12),(14,12));line((8,19),(19,19))
    elif n=="scroll":rect(4,3,16,18);line((8,7),(13,7));line((8,12),(13,12));line((8,17),(13,17));line((17,6),(17,18),weight=1.8)
    elif n=="link":line((9,13),(5,17),(3,15),(3,12),(9,6),(12,6),(14,8));line((15,11),(19,7),(21,9),(21,12),(15,18),(12,18),(10,16));line((9,15),(15,9))
    elif n=="zoom":ellipse(10,10,6);line((15,15),(21,21));line((7,10),(13,10))
    elif n=="focus":
        for x,y,sx,sy in [(3,3,1,1),(21,3,-1,1),(3,21,1,-1),(21,21,-1,-1)]:
            line((x+5*sx,y),(x,y),(x,y+5*sy),weight=2.4)
        ellipse(12,12,3)
    elif n=="panel":rect(3,4,18,16);line((14,5),(14,19))
    elif n=="canvas":rect(3,5,18,14);line((7,9),(17,9));line((7,15),(14,15))
    elif n=="surface":rect(3,5,18,14);line((5,17),(15,7));line((12,17),(19,10))
    elif n=="tooltip":line((3,4),(21,4),(21,16),(12,16),(7,21),(7,16),(3,16),(3,4));line((7,9),(17,9));line((7,13),(13,13),weight=1.8)
    elif n=="motion":line((7,4),(20,12),(7,20),(7,4),weight=3);line((3,8),(3,16))
    elif n=="timeline":line((3,7),(21,7));line((3,17),(21,17));d.ellipse((6*scale,4*scale,12*scale,10*scale),fill=ink);d.ellipse((13*scale,14*scale,19*scale,20*scale),fill=ink)
    elif n=="transition":arrow(3,7,15,0);arrow(21,17,-15,0)
    elif n=="group_motion":rect(3,4,9,9);rect(13,12,8,8);arrow(14,6,6,0)
    elif n=="notice":line((5,17),(7,13),(7,8),(9,5),(15,5),(17,8),(17,13),(19,17),(5,17));line((10,21),(14,21))
    elif n=="anchor":rect(3,3,18,18);line((12,5),(12,19));line((5,12),(19,12));ellipse(12,12,4)
    elif n=="components":
        for x,y in [(3,3),(14,3),(3,14),(14,14)]:rect(x,y,7,7,weight=2)
    elif n=="resize":line((3,10),(3,3),(10,3));line((14,21),(21,21),(21,14));arrow(7,17,10,-10)
    elif n=="monitor":rect(3,4,18,13);line((12,17),(12,21));line((7,21),(17,21))
    elif n=="dock":rect(3,4,18,16);line((15,4),(15,20));arrow(5,12,7,0)
    elif n=="undock":line((12,4),(4,4),(4,20),(20,20),(20,12));arrow(9,15,11,-11)
    elif n=="keyboard":rect(3,6,18,12);line((6,10),(8,10));line((11,10),(13,10));line((16,10),(18,10));line((7,14),(17,14))
    elif n=="ruler":rect(3,7,18,10);line((7,8),(7,12));line((12,8),(12,13));line((17,8),(17,12))
    elif n=="inventory":
        for x in (3,10,17):
            for y in (3,10,17):d.rectangle((x*scale,y*scale,(x+4)*scale,(y+4)*scale),fill=ink)
    elif n=="player":ellipse(12,5,3);line((12,9),(12,15));line((5,10),(12,12),(19,10));line((7,21),(12,15),(17,21))
    elif n=="duplicate":line((4,15),(4,4),(15,4));rect(9,9,12,12)
    elif n=="element_add":rect(3,3,18,18);line((7,12),(17,12));line((12,7),(12,17))
    alpha=mask.resize((32,32),Image.Resampling.BOX)
    tile=Image.new("RGBA",(32,32),(232,239,248,0));tile.putalpha(alpha)
    # All the zero-coverage pixels have zero RGB; transparent edges will not
    # be colored by an accidentally disabled blend state.
    tile.putdata([(232,239,248,a) if a else (0,0,0,0) for a in alpha.getdata()])
    atlas.paste(tile,(i%8*32,i//8*32))
atlas.save(root/"src/main/resources/assets/customgui/textures/gui/menu_icons.png",optimize=True)
