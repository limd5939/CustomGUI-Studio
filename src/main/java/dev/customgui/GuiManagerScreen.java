package dev.customgui;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Server list remains authoritative. Categories and favorites are local organization metadata. */
class GuiManagerScreen extends ScaledScreen {
    List<String> names,shown=List.of();
    final Map<String,String> tags=new HashMap<>();
    final Set<String> stars=new HashSet<>();
    final Path prefsFile;
    String query="",filter=GuiManagerModel.ALL,selected="",status="";
    boolean grid=true,descending=false;
    int page=0;long lastClick;String lastName="";
    StudioField search;
    GuiManagerScreen(List<String> names){
        super(Component.literal("서버 GUI 라이브러리"));
        this.names=GuiManagerModel.clean(names);
        String scope=ClientScope.id();prefsFile=scope==null?null:ROOT.resolve("personal").resolve(scope).resolve("manager.properties");
        if(prefsFile!=null){
            var p=ClientScope.read(prefsFile);
            grid=!"list".equals(p.getProperty("view"));descending="true".equals(p.getProperty("descending"));
            for(String n:p.stringPropertyNames()){
                if(n.startsWith("tag.")&&GuiManagerModel.validName(n.substring(4))&&!GuiManagerModel.category(p.getProperty(n)).isEmpty())tags.put(n.substring(4),GuiManagerModel.category(p.getProperty(n)));
                if(n.startsWith("star.")&&GuiManagerModel.validName(n.substring(5))&&"true".equals(p.getProperty(n)))stars.add(n.substring(5));
            }
        }
        refresh();
    }
    void savePrefs(){
        if(prefsFile==null)return;
        var p=new Properties();p.setProperty("view",grid?"grid":"list");p.setProperty("descending",Boolean.toString(descending));
        tags.forEach((n,t)->p.setProperty("tag."+n,t));stars.forEach(n->p.setProperty("star."+n,"true"));
        if(!ClientScope.write(prefsFile,p))status="분류 저장 실패";
    }
    void replaceNames(List<String> list){
        names=GuiManagerModel.clean(list);tags.keySet().retainAll(names);stars.retainAll(names);
        if(!names.contains(selected))selected="";
        if(!filters().contains(filter))filter=GuiManagerModel.ALL;
        status="목록 갱신 완료";refresh();savePrefs();rebuildWidgets();
    }
    List<String> filters(){
        var f=new ArrayList<>(List.of(GuiManagerModel.ALL,GuiManagerModel.FAVORITES,GuiManagerModel.UNGROUPED));
        f.addAll(GuiManagerModel.categories(names,tags));return f;
    }
    void refresh(){shown=GuiManagerModel.filter(names,tags,stars,query,filter,descending);page=Math.max(0,Math.min(page,GuiManagerModel.pages(shown.size(),per())-1));if(!shown.contains(selected))selected="";}
    int left(){return 12;}int right(){return width-12;}int top(){return 78;}int bottom(){return height-84;}
    int cols(){return grid?Math.max(1,(right()-left())/132):1;}
    int rowHeight(){return grid?63:26;}
    int rows(){return Math.max(1,(bottom()-top())/rowHeight());}
    int per(){return cols()*rows();}
    int cell(){return (right()-left())/cols();}
    void btn(String t,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(t,x,y,w,20,r));}
    void selectedAction(java.util.function.Consumer<String> action){if(!selected.isEmpty()&&names.contains(selected))action.accept(selected);else status="GUI를 먼저 선택하세요";}
    @Override protected void init(){
        setupUi();refresh();
        int x=left(),w=right()-x;
        search=new StudioField(font,x,25,w-150,20,Component.literal("GUI 검색"));
        search.setMaxLength(80);search.setValue(query);search.setResponder(v->{query=v;page=0;refresh();});addRenderableWidget(search);
        btn("새로고침",right()-144,25,72,()->{status="서버 목록 요청 중";ClientSync.manage();});
        btn("닫기",right()-68,25,68,this::onClose);
        int fw=Math.max(84,w-216);
        btn("분류: "+font.plainSubstrByWidth(filter,fw-44)+" ▾",x,50,fw,()->{
            var f=filters();openChoices(f,f.indexOf(filter),x,50,fw,20,i->{filter=f.get(i);page=0;refresh();rebuildWidgets();});
        });
        btn(descending?"이름 Z-A":"이름 A-Z",x+fw+4,50,72,()->{descending=!descending;page=0;refresh();savePrefs();rebuildWidgets();});
        btn(grid?"격자 ▦":"목록 ≡",x+fw+80,50,w-fw-80,()->{grid=!grid;page=0;refresh();savePrefs();rebuildWidgets();});
        int y=height-78;
        btn("‹",x,y,32,()->{page=Math.max(0,page-1);});
        btn("›",x+36,y,32,()->{page=Math.min(GuiManagerModel.pages(shown.size(),per())-1,page+1);});
        btn("새 GUI",right()-146,y,68,()->minecraft.setScreen(new NameDialog(this,false,"")));
        btn("ZIP 가져오기",right()-74,y,74,()->minecraft.setScreen(new TemplateGallery(this)));
        int bw=(w-16)/5;
        btn("편집",x,height-27,bw,()->selectedAction(ClientSync::edit));
        btn("열기",x+bw+4,height-27,bw,()->selectedAction(ClientSync::open));
        btn("분류 설정",x+2*(bw+4),height-27,bw,()->selectedAction(n->minecraft.setScreen(new NameDialog(this,true,n))));
        btn("즐겨찾기",x+3*(bw+4),height-27,bw,()->selectedAction(n->{if(!stars.add(n))stars.remove(n);refresh();savePrefs();}));
        btn("삭제",x+4*(bw+4),height-27,bw,()->selectedAction(n->minecraft.setScreen(new StudioConfirm(ok->{minecraft.setScreen(this);if(ok)ClientSync.delete(n);},Component.literal("GUI 삭제"),Component.literal(n+" 삭제? 미디어는 유지됩니다.")))));
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);panel(g,5,5,width-10,height-10);int x=left(),w=right()-x;
        g.drawString(font,"GUI 라이브러리",x,12,EditorTheme.TEXT,false);
        g.drawString(font,shown.size()+" / "+names.size()+"개",right()-font.width(shown.size()+" / "+names.size()+"개"),12,EditorTheme.MUTED,false);
        for(int i=0;i<per()&&page*per()+i<shown.size();i++){
            String n=shown.get(page*per()+i);int xx=x+(i%cols())*cell(),yy=top()+(i/cols())*rowHeight(),cw=cell()-4,ch=rowHeight()-4;
            boolean hover=mx>=xx&&mx<xx+cw&&my>=yy&&my<yy+ch;
            EditorTheme.button(g,xx,yy,cw,ch,n.equals(selected)?EditorTheme.SELECTED:hover?0xff36414e:0xff292f38,n.equals(selected));
            String tag=tags.getOrDefault(n,GuiManagerModel.UNGROUPED);
            if(grid){
                icon(g,"layers",xx+8,yy+7,20);
                if(stars.contains(n))g.drawString(font,"★",xx+cw-15,yy+8,0xffe4bd75,false);
                g.drawString(font,font.plainSubstrByWidth(n,cw-16),xx+8,yy+32,EditorTheme.TEXT,false);
                g.drawString(font,font.plainSubstrByWidth(tag,cw-16),xx+8,yy+44,EditorTheme.MUTED,false);
            }else{
                icon(g,"layers",xx+6,yy+5,12);
                g.drawString(font,font.plainSubstrByWidth(n,cw*2/3-28),xx+24,yy+7,EditorTheme.TEXT,false);
                g.drawString(font,font.plainSubstrByWidth(tag,cw/3-20),xx+cw*2/3,yy+7,EditorTheme.MUTED,false);
                if(stars.contains(n))g.drawString(font,"★",xx+cw-15,yy+7,0xffe4bd75,false);
            }
        }
        if(shown.isEmpty())g.drawCenteredString(font,names.isEmpty()?"등록된 GUI가 없습니다":"검색 결과가 없습니다",width/2,(top()+bottom())/2,EditorTheme.MUTED);
        g.drawString(font,(page+1)+" / "+GuiManagerModel.pages(shown.size(),per()),x+76,height-72,EditorTheme.TEXT,false);
        String detail=selected.isEmpty()?"GUI 선택 · 더블 클릭 편집":selected+" · "+tags.getOrDefault(selected,GuiManagerModel.UNGROUPED)+(stars.contains(selected)?" · 즐겨찾기":"");
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?detail:status+" · "+detail,w),x,height-43,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
        if(query.isEmpty()&&search!=null&&!search.isFocused())g.drawString(font,"이름 또는 분류 검색",x+8,31,EditorTheme.MUTED,false);
    }
    @Override boolean clickUi(double x,double y,int b){
        if(b==0&&x>=left()&&x<right()&&y>=top()&&y<top()+rows()*rowHeight()){
            int col=(int)(x-left())/cell(),row=(int)(y-top())/rowHeight(),index=page*per()+row*cols()+col;
            if(col<cols()&&index<shown.size()&&(int)(x-left())%cell()<cell()-4&&(int)(y-top())%rowHeight()<rowHeight()-4){
                String n=shown.get(index);selected=n;status="";long now=System.nanoTime();
                if(n.equals(lastName)&&now-lastClick<400_000_000L){lastName="";ClientSync.edit(n);}else{lastName=n;lastClick=now;}
            }
            if(search!=null)search.setFocused(false);return true;
        }
        return super.clickUi(x,y,b);
    }
    @Override boolean scrollUi(double x,double y,double d){if(y>=top()&&y<bottom()){page=Math.max(0,Math.min(GuiManagerModel.pages(shown.size(),per())-1,page+(d<0?1:-1)));return true;}return super.scrollUi(x,y,d);}
    private static final class NameDialog extends ScaledScreen {
        final GuiManagerScreen owner;final boolean tag;final String target;StudioField input;String status="";
        NameDialog(GuiManagerScreen owner,boolean tag,String target){super(Component.literal(tag?"분류 설정":"GUI 생성"));this.owner=owner;this.tag=tag;this.target=target;}
        int pw(){return Math.min(360,width-16);}int px(){return (width-pw())/2;}int py(){return (height-142)/2;}
        @Override protected void init(){
            setupUi();int x=px()+10,y=py(),w=pw()-20;
            input=new StudioField(font,x,y+47,w,20,Component.literal("이름"));input.setMaxLength(tag?32:64);input.setValue(tag?owner.tags.getOrDefault(target,""):"");addRenderableWidget(input);
            if(tag)addRenderableWidget(new StudioButton("기존 분류 선택 ▾",x,y+72,w,20,()->{var f=GuiManagerModel.categories(owner.names,owner.tags);openChoices(f,f.indexOf(input.getValue()),x,y+72,w,20,i->input.setValue(f.get(i)));}));
            addRenderableWidget(new StudioButton("취소",x,y+114,(w-4)/2,20,this::onClose));
            addRenderableWidget(new StudioButton("적용",x+(w+4)/2,y+114,(w-4)/2,20,this::apply));
        }
        void apply(){
            String v=input.getValue().trim();
            if(tag){String c=GuiManagerModel.category(v);if(!v.isEmpty()&&c.isEmpty()){status="예약된 분류 이름 또는 잘못된 문자";return;}
                if(c.isEmpty())owner.tags.remove(target);else owner.tags.put(target,c);owner.savePrefs();owner.refresh();onClose();
            }else{if(!GuiManagerModel.validName(v)){status="문자·숫자·_·- (최대 64자)";return;}if(owner.names.contains(v)){status="이미 등록된 이름입니다";return;}onClose();ClientSync.edit(v);}
        }
        @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
            renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),142);
            g.drawString(font,tag?"분류 설정":"새 GUI",x,y+10,EditorTheme.TEXT,false);
            g.drawString(font,font.plainSubstrByWidth(tag?target+" · 빈 값은 미분류":"GUI의 고유 이름",w),x,y+30,EditorTheme.MUTED,false);
            g.drawString(font,font.plainSubstrByWidth(status,w),x,y+100,0xffffbb88,false);renderControls(g,mx,my,d);
        }
        @Override public void onClose(){minecraft.setScreen(owner);}
    }
}
