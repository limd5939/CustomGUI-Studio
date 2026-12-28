package dev.customgui;

import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Global viewport scaling and per-element anchors; all changes are applied together. */
final class ResponsivePanel extends Studio.ScaledScreen {
    private final Editor owner;
    private final ResponsiveLayout.Settings draft;
    private ResponsiveLayout.Anchor anchor;
    private final List<Element> eligible,selection;
    private final Element primary;
    private boolean batch,anchorEdited;
    private StudioField dx,dy;
    private String status="";
    ResponsivePanel(Editor owner){
        super(Component.literal("반응형 GUI / 앵커"));this.owner=owner;
        draft=owner.l.responsive==null?new ResponsiveLayout.Settings():owner.l.responsive.clean();
        var markers=ScrollScene.markers(owner.l);var folders=ScrollScene.folders(owner.l);
        eligible=owner.l.elements.stream().filter(a->(a.page==0||a.page==owner.currentPage)&&!a.dynamicGenerated&&!a.dynamicTemplateHidden
            &&a.mediaId!=null&&!a.mediaId.isBlank()&&ScrollScene.owner(a,markers,folders)==null).toList();
        Element chosen=owner.selected;
        if(!owner.activeFolder.isBlank()){
            Element marker=ScrollScene.marker(owner.l,owner.currentPage,owner.activeFolder);
            if(marker!=null)chosen=marker;
        }
        primary=chosen!=null&&eligible.contains(chosen)?chosen:null;
        selection=owner.group.stream().filter(eligible::contains).filter(a->!a.locked).toList();
        anchor=primary==null||primary.anchor==null?new ResponsiveLayout.Anchor():primary.anchor.clean();
    }
    private int pw(){return Math.min(344,width-8);}
    private int px(){return (width-pw())/2;}
    private int py(){return Math.max(1,(height-250)/2);}
    private void btn(String label,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(label,x,y,w,19,r));}
    private boolean read(){
        if(primary==null||primary.locked)return true;
        try{
            int x=Integer.parseInt(dx.getValue()),y=Integer.parseInt(dy.getValue());
            if(Math.abs((long)x)>4096||Math.abs((long)y)>4096)throw new IllegalArgumentException();
            if(x!=anchor.offsetX||y!=anchor.offsetY)anchorEdited=true;
            anchor.offsetX=x;anchor.offsetY=y;status="";return true;
        }catch(IllegalArgumentException e){status="오프셋 범위: -4096 ~ 4096";return false;}
    }
    private List<Element> targets(){
        if(primary==null||primary.locked)return List.of();
        if(!batch)return List.of(primary);
        var list=new ArrayList<>(selection);if(!list.contains(primary))list.add(primary);return list;
    }
    private String name(Element a){return a.layerName==null||a.layerName.isBlank()?a.type+" / "+a.value:a.layerName;}
    private void selectTarget(int x,int y,int w){
        if(!read())return;
        var changed=targets();
        boolean common=changed.stream().anyMatch(a->a.page==0);
        var options=eligible.stream().filter(a->!changed.contains(a)&&(!common||a.page==0)).toList();
        var names=new ArrayList<String>();names.add("연결 없음");
        int i=0;
        for(var a:options){names.add(name(a)+" · "+a.x+", "+a.y);if(a.mediaId.equals(anchor.target))i=names.size()-1;}
        openChoices(names,i,x,y,w,19,k->{anchor.target=k==0?"":options.get(k-1).mediaId;anchorEdited=true;rebuildWidgets();});
    }
    private boolean validLink(){
        if(!"linked".equals(anchor.mode))return true;
        var changed=new HashSet<String>();for(var a:targets())changed.add(a.mediaId);
        boolean common=targets().stream().anyMatch(a->a.page==0);
        var byId=new HashMap<String,Element>();for(var a:eligible)byId.put(a.mediaId,a);
        Set<String> seen=new HashSet<>();
        for(String id=anchor.target;!id.isBlank();){
            if(changed.contains(id)||!seen.add(id))return false;
            var a=byId.get(id);if(a==null||common&&a.page!=0)return false;
            if(a.anchor==null||!"linked".equals(a.anchor.mode))return true;
            id=Objects.toString(a.anchor.target,"");
        }
        return false;
    }
    @Override protected void init(){
        setupUi();int x=px()+10,y=py(),w=pw()-20,h=(w-4)/2;
        int mode=ResponsiveLayout.MODES.indexOf(draft.mode);
        btn("GUI 배율: "+ResponsiveLayout.MODE_LABELS.get(mode)+" ▾",x,y+24,w,()->{
            if(read())openChoices(ResponsiveLayout.MODE_LABELS,mode,x,y+24,w,19,k->{draft.mode=ResponsiveLayout.MODES.get(k);rebuildWidgets();});
        });
        if(primary!=null&&!primary.locked){
            int i=ResponsiveLayout.ANCHORS.indexOf(anchor.mode);
            btn("기준점: "+ResponsiveLayout.ANCHOR_LABELS.get(i)+" ▾",x,y+70,w,()->{if(read())openChoices(ResponsiveLayout.ANCHOR_LABELS,i,x,y+70,w,19,k->{anchor.mode=ResponsiveLayout.ANCHORS.get(k);anchorEdited=true;rebuildWidgets();});});
            if("linked".equals(anchor.mode)){
                String target=eligible.stream().filter(a->a.mediaId.equals(anchor.target)).findFirst().map(this::name).orElse("연결 없음");
                btn("연결 대상: "+font.plainSubstrByWidth(target,w-85)+" ▾",x,y+92,w,()->selectTarget(x,y+92,w));
            }
            dx=new StudioField(font,x,y+126,h,18,Component.literal("X 오프셋"));
            dy=new StudioField(font,x+h+4,y+126,h,18,Component.literal("Y 오프셋"));
            dx.setMaxLength(6);dy.setMaxLength(6);dx.setValue(""+anchor.offsetX);dy.setValue(""+anchor.offsetY);addRenderableWidget(dx);addRenderableWidget(dy);
            btn((batch?"✓ ":"□ ")+"선택 요소 일괄 ("+selection.size()+")",x,y+150,h,()->{if(read()){batch=!batch;rebuildWidgets();}});
            btn("기준점 초기화",x+h+4,y+150,h,()->{anchor=new ResponsiveLayout.Anchor();anchorEdited=true;rebuildWidgets();});
        }
        btn("취소",x,y+223,h,this::onClose);
        var apply=new StudioButton("적용",x+h+4,y+223,h,19,()->{
            if(!read())return;
            if((anchorEdited||batch)&&!targets().isEmpty()&&!validLink()){status="연결 대상 / 순환 연결을 확인하세요";return;}
            owner.checkpoint();owner.l.responsive=draft.clean();
            if(anchorEdited||batch)for(var a:targets())if(owner.l.elements.contains(a)&&!a.locked)a.anchor=anchor.clean();
            onClose();
        });apply.primaryAction=true;addRenderableWidget(apply);
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px()+10,y=py();panel(g,px(),y,pw(),250);
        g.drawString(font,"반응형 GUI / 앵커",x,y+8,EditorTheme.TEXT,false);
        if(primary!=null&&!primary.locked){
            g.drawString(font,font.plainSubstrByWidth("선택: "+name(primary),pw()-20),x,y+54,0xffaab8c8,false);
            g.drawString(font,"X 오프셋",x,y+115,0xffaab8c8,false);g.drawString(font,"Y 오프셋",x+(pw()-16)/2,y+115,0xffaab8c8,false);
            g.drawString(font,"기존 위치를 유지하며 화면 여백에 비례해 이동",x,y+178,0xffaab8c8,false);
            g.drawString(font,"연결: 대상의 이동량을 따라감 · 스크롤은 영역 전체",x,y+191,0xffaab8c8,false);
        }else{
            g.drawString(font,"요소 또는 스크롤 컨테이너를 선택하면 앵커 편집 가능",x,y+70,0xffaab8c8,false);
            g.drawString(font,"스크롤 내부 요소는 컨테이너 기준으로 이동합니다",x,y+84,0xffaab8c8,false);
        }
        g.drawString(font,font.plainSubstrByWidth(status.isBlank()?"적용 후 GUI 미리보기에서 확인하세요":status,pw()-20),x,y+208,status.isBlank()?0xffaab8c8:0xffffba80,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
