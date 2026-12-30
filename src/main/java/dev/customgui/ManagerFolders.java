package dev.customgui;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Folder operations edit personal organization metadata, not server layout files. */
final class ManagerFolders extends ScaledScreen {
    final GuiManagerScreen owner;
    String selected="",status="";
    StudioField name;
    int page;
    ManagerFolders(GuiManagerScreen owner){super(Component.literal("GUI 폴더 관리"));this.owner=owner;if(owner.folderPaths().contains(owner.filter))selected=owner.filter;}
    int w(){return Math.min(430,width-16);}int x(){return (width-w())/2;}int y(){return (height-246)/2;}
    int per(){return 5;}
    List<String> rows(){return owner.folderPaths();}
    void btn(String t,int x,int y,int w,Runnable action){addRenderableWidget(new StudioButton(t,x,y,w,20,action));}
    @Override protected void init(){
        setupUi();int x=x()+10,y=y(),w=w()-20;
        name=new StudioField(font,x,y+145,w,20,Component.literal("폴더 경로"));name.setMaxLength(GuiManagerModel.MAX_PATH);name.setValue(selected);addRenderableWidget(name);
        int a=(w-8)/3;
        btn("새 폴더",x,y+170,a,this::create);
        btn("경로 변경",x+a+4,y+170,a,this::rename);
        btn("빈 폴더 삭제",x+2*(a+4),y+170,a,this::remove);
        btn("‹",x,y+119,24,()->page=Math.max(0,page-1));btn("›",x+28,y+119,24,()->page=Math.min(GuiManagerModel.pages(rows().size(),per())-1,page+1));
        btn("하위 폴더 +",x+w-86,y+119,86,()->name.setValue(selected.isEmpty()?"":selected+"/"));
        btn("돌아가기",x,y+218,(w-4)/2, this::onClose);
        btn("선택 폴더 열기",x+(w+4)/2,y+218,(w-4)/2,()->{if(rows().contains(selected)){owner.filter=selected;owner.page=0;owner.refresh();onClose();}else status="폴더를 선택하세요";});
    }
    void changed(){owner.savePrefs();if(!owner.filters().contains(owner.filter))owner.filter=GuiManagerModel.ALL;owner.refresh();page=Math.min(page,GuiManagerModel.pages(rows().size(),per())-1);}
    void create(){
        String p=GuiManagerModel.category(name.getValue());
        if(p.isEmpty()||rows().contains(p)||owner.folders.size()>=GuiManagerModel.MAX_FOLDERS){status="경로 형식 / 중복 / 폴더 개수를 확인하세요";return;}
        owner.folders.add(p);selected=p;status="폴더 생성 완료";changed();
    }
    void rename(){
        String p=GuiManagerModel.category(name.getValue());
        if(!GuiManagerModel.rename(selected,p,owner.tags,owner.folders,rows())){status="대상 경로가 잘못되었거나 이미 존재합니다";return;}
        if(GuiManagerModel.under(owner.filter,selected))owner.filter=p+owner.filter.substring(selected.length());
        selected=p;status="하위 분류까지 경로 변경 완료";changed();
    }
    void remove(){
        if(!GuiManagerModel.emptyFolder(selected,owner.tags,rows())){status="GUI 또는 하위 폴더가 있는 폴더는 삭제할 수 없습니다";return;}
        owner.folders.remove(selected);selected="";name.setValue("");status="빈 폴더 삭제 완료";changed();
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=x()+10,y=y(),w=w()-20;panel(g,x(),y,w(),246);
        g.drawString(font,"GUI 폴더 관리",x,y+10,EditorTheme.TEXT,false);
        var list=rows();for(int i=0;i<per()&&page*per()+i<list.size();i++){
            String p=list.get(page*per()+i);int yy=y+27+i*18;
            if(p.equals(selected))EditorTheme.rounded(g,x,yy,w,17,3,EditorTheme.SELECTED);
            int indent=Math.min(54,12*(int)p.chars().filter(c->c=='/').count());
            icon(g,"folder",x+indent+3,yy+2,12);
            long n=owner.names.stream().filter(v->GuiManagerModel.under(owner.tags.getOrDefault(v,""),p)).count();
            g.drawString(font,font.plainSubstrByWidth(GuiManagerModel.leaf(p),w-indent-65),x+indent+21,yy+4,EditorTheme.TEXT,false);
            g.drawString(font,n+"개",x+w-35,yy+4,EditorTheme.MUTED,false);
        }
        if(list.isEmpty())g.drawCenteredString(font,"등록된 폴더가 없습니다",width/2,y+65,EditorTheme.MUTED);
        g.drawString(font,(page+1)+"/"+GuiManagerModel.pages(list.size(),per()),x+60,y+125,EditorTheme.TEXT,false);
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"경로 예: 상점/광물 · 로컬 분류만 변경":status,w),x,y+198,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
    }
    @Override boolean clickUi(double mx,double my,int b){
        int idx=page*per()+(int)(my-y()-27)/18;
        if(b==0&&mx>=x()+10&&mx<x()+w()-10&&my>=y()+27&&my<y()+117&&idx<rows().size()){
            selected=rows().get(idx);name.setValue(selected);return true;
        }
        return super.clickUi(mx,my,b);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
