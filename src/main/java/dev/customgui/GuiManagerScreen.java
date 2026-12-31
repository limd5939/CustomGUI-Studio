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
    final Set<String> folders=new LinkedHashSet<>();
    final Path prefsFile;
    String query="",filter=GuiManagerModel.ALL,selected="",status="";
    boolean grid=true,descending=false;
    int page=0;long lastClick;String lastName="";
    StudioField search;
    final Set<String> picked=new LinkedHashSet<>();
    final ManagerThumbs thumbs=new ManagerThumbs();
    boolean duplicatePending;
    GuiManagerScreen(List<String> names){
        super(Component.literal("서버 GUI 라이브러리"));
        this.names=GuiManagerModel.clean(names);
        String scope=ClientScope.id();prefsFile=scope==null?null:ROOT.resolve("personal").resolve(scope).resolve("manager.properties");
        if(prefsFile!=null){
            var p=ClientScope.read(prefsFile);
            grid=!"list".equals(p.getProperty("view"));descending="true".equals(p.getProperty("descending"));
            for(String n:p.stringPropertyNames()){
                if(n.startsWith("tag.")&&GuiManagerModel.validName(n.substring(4))&&!GuiManagerModel.migrate(p.getProperty(n)).isEmpty())tags.put(n.substring(4),GuiManagerModel.migrate(p.getProperty(n)));
                if(n.startsWith("folder.")&&folders.size()<GuiManagerModel.MAX_FOLDERS&&!GuiManagerModel.category(n.substring(7)).isEmpty()&&"true".equals(p.getProperty(n)))folders.add(GuiManagerModel.category(n.substring(7)));
                if(n.startsWith("star.")&&GuiManagerModel.validName(n.substring(5))&&"true".equals(p.getProperty(n)))stars.add(n.substring(5));
            }
        }
        refresh();
    }
    void savePrefs(){
        if(prefsFile==null)return;
        var p=new java.util.Properties();p.setProperty("view",grid?"grid":"list");p.setProperty("descending",Boolean.toString(descending));
        tags.forEach((n,t)->p.setProperty("tag."+n,t));stars.forEach(n->p.setProperty("star."+n,"true"));folders.forEach(n->p.setProperty("folder."+n,"true"));
        if(!ClientScope.write(prefsFile,p))status="분류 저장 실패";
    }
    void replaceNames(List<String> list){
        names=GuiManagerModel.clean(list);tags.keySet().retainAll(names);stars.retainAll(names);
        if(!names.contains(selected))selected="";
        if(!filters().contains(filter))filter=GuiManagerModel.ALL;
        thumbs.clear();if(status.isEmpty()||status.equals("서버 목록 요청 중"))status="목록 갱신 완료";refresh();savePrefs();rebuildWidgets();
    }
    List<String> filters(){
        var f=new ArrayList<>(List.of(GuiManagerModel.ALL,GuiManagerModel.FAVORITES,GuiManagerModel.UNGROUPED));
        f.addAll(folderPaths());return f;
    }
    List<String> folderPaths(){return GuiManagerModel.folders(names,tags,folders);}
    void refresh(){shown=GuiManagerModel.filter(names,tags,stars,query,filter,descending);page=Math.max(0,Math.min(page,GuiManagerModel.pages(shown.size(),per())-1));picked.retainAll(shown);if(!picked.contains(selected))selected=picked.stream().findFirst().orElse("");}
    int left(){return 12;}int right(){return width-12;}int top(){return 78;}int bottom(){return height-84;}
    int cols(){return grid?Math.max(1,(right()-left())/132):1;}
    int rowHeight(){return grid?94:26;}
    int rows(){return Math.max(1,(bottom()-top())/rowHeight());}
    int per(){return cols()*rows();}
    int cell(){return (right()-left())/cols();}
    void btn(String t,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(t,x,y,w,20,r));}
    void selectedAction(java.util.function.Consumer<String> action){if(picked.size()==1&&names.contains(selected))action.accept(selected);else status="GUI 하나를 선택하세요";}
    @Override protected void init(){
        setupUi();refresh();
        int x=left(),w=right()-x;
        search=new StudioField(font,x,25,w-150,20,Component.literal("GUI 검색"));
        search.setMaxLength(80);search.setValue(query);search.setResponder(v->{query=v;page=0;refresh();});addRenderableWidget(search);
        btn("새로고침",right()-144,25,72,()->{duplicatePending=false;status="서버 목록 요청 중";ClientSync.manage();});
        btn("닫기",right()-68,25,68,this::onClose);
        int fw=Math.max(84,w-180);
        btn("분류: "+font.plainSubstrByWidth(filter,fw-44)+" ▾",x,50,fw,()->{
            var f=filters();var labels=f.stream().map(n->List.of(GuiManagerModel.ALL,GuiManagerModel.FAVORITES,GuiManagerModel.UNGROUPED).contains(n)?n:GuiManagerModel.folderLabel(n)).toList();openChoices(labels,f.indexOf(filter),x,50,fw,20,i->{filter=f.get(i);page=0;refresh();rebuildWidgets();});
        });
        btn(descending?"이름 Z-A":"이름 A-Z",x+fw+4,50,60,()->{descending=!descending;page=0;refresh();savePrefs();rebuildWidgets();});
        btn(grid?"격자":"목록",x+fw+68,50,48,()->{grid=!grid;page=0;refresh();savePrefs();rebuildWidgets();});
        btn("폴더 관리",x+fw+120,50,w-fw-120,()->minecraft.setScreen(new ManagerFolders(this)));
        int y=height-78;
        btn("‹",x,y,32,()->{page=Math.max(0,page-1);});
        btn("›",x+36,y,32,()->{page=Math.min(GuiManagerModel.pages(shown.size(),per())-1,page+1);});
        btn("새 GUI",right()-146,y,68,()->minecraft.setScreen(new NameDialog(this,false,"")));
        btn("ZIP 가져오기",right()-74,y,74,()->minecraft.setScreen(new TemplateGallery(this)));
        int bw=(w-24)/7;
        btn("편집",x,height-27,bw,()->selectedAction(ClientSync::edit));
        btn("열기",x+bw+4,height-27,bw,()->selectedAction(ClientSync::open));
        btn("분류",x+2*(bw+4),height-27,bw,()->{if(picked.isEmpty())status="GUI를 선택하세요";else minecraft.setScreen(new NameDialog(this,true,selected));});
        btn("즐겨찾기",x+3*(bw+4),height-27,bw,()->selectedAction(n->{if(!stars.add(n))stars.remove(n);refresh();savePrefs();}));
        btn("복제",x+4*(bw+4),height-27,bw,()->selectedAction(n->{if(!duplicatePending)minecraft.setScreen(new CopyDialog(this,n));}));
        btn("이력",x+5*(bw+4),height-27,bw,()->selectedAction(n->minecraft.setScreen(new HistoryScreen(this,n))));
        btn("삭제",x+6*(bw+4),height-27,bw,()->selectedAction(n->minecraft.setScreen(new StudioConfirm(ok->{minecraft.setScreen(this);if(ok)ClientSync.delete(n);},Component.literal("GUI 삭제"),Component.literal(n+" 삭제? 미디어는 유지됩니다.")))));
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);panel(g,5,5,width-10,height-10);int x=left(),w=right()-x;
        g.drawString(font,font.plainSubstrByWidth(ClientWorkspace.label() + " · GUI 라이브러리", Math.max(40,w-90)),x,12,EditorTheme.TEXT,false);
        g.drawString(font,shown.size()+" / "+names.size()+"개",right()-font.width(shown.size()+" / "+names.size()+"개"),12,EditorTheme.MUTED,false);
        thumbs.retain(grid?shown.subList(Math.min(shown.size(),page*per()),Math.min(shown.size(),(page+1)*per())):List.of());
        for(int i=0;i<per()&&page*per()+i<shown.size();i++){
            String n=shown.get(page*per()+i);int xx=x+(i%cols())*cell(),yy=top()+(i/cols())*rowHeight(),cw=cell()-4,ch=rowHeight()-4;
            boolean hover=mx>=xx&&mx<xx+cw&&my>=yy&&my<yy+ch;
            EditorTheme.button(g,xx,yy,cw,ch,picked.contains(n)?EditorTheme.SELECTED:hover?0xff36414e:0xff292f38,picked.contains(n));
            String tag=tags.getOrDefault(n,GuiManagerModel.UNGROUPED);
            if(grid){
                g.fill(xx+5,yy+5,xx+cw-5,yy+60,0xff1d242d);
                if(!thumbs.draw(g,n,xx+6,yy+6,cw-12,53)){icon(g,"layers",xx+cw/2-10,yy+12,20);g.drawCenteredString(font,"캡처 없음",xx+cw/2,yy+39,EditorTheme.MUTED);}
                if(stars.contains(n))g.drawString(font,"★",xx+cw-15,yy+8,0xffe4bd75,false);
                g.drawString(font,font.plainSubstrByWidth(n,cw-16),xx+8,yy+65,EditorTheme.TEXT,false);
                g.drawString(font,font.plainSubstrByWidth(tag,cw-16),xx+8,yy+78,EditorTheme.MUTED,false);
            }else{
                icon(g,"layers",xx+6,yy+5,12);
                g.drawString(font,font.plainSubstrByWidth(n,cw*2/3-28),xx+24,yy+7,EditorTheme.TEXT,false);
                g.drawString(font,font.plainSubstrByWidth(tag,cw/3-20),xx+cw*2/3,yy+7,EditorTheme.MUTED,false);
                if(stars.contains(n))g.drawString(font,"★",xx+cw-15,yy+7,0xffe4bd75,false);
            }
        }
        if(shown.isEmpty())g.drawCenteredString(font,names.isEmpty()?"등록된 GUI가 없습니다":"검색 결과가 없습니다",width/2,(top()+bottom())/2,EditorTheme.MUTED);
        g.drawString(font,(page+1)+" / "+GuiManagerModel.pages(shown.size(),per()),x+76,height-72,EditorTheme.TEXT,false);
        String detail=picked.isEmpty()?"Ctrl+클릭 다중 선택 · Ctrl+A 전체":picked.size()>1?picked.size()+"개 선택 · 분류 설정":selected+" · "+tags.getOrDefault(selected,GuiManagerModel.UNGROUPED)+(stars.contains(selected)?" · 즐겨찾기":"");
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?detail:status+" · "+detail,w),x,height-43,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
        if(query.isEmpty()&&search!=null&&!search.isFocused())g.drawString(font,"이름 또는 분류 검색",x+8,31,EditorTheme.MUTED,false);
    }
    @Override boolean clickUi(double x,double y,int b){
        if(b==0&&x>=left()&&x<right()&&y>=top()&&y<top()+rows()*rowHeight()){
            int col=(int)(x-left())/cell(),row=(int)(y-top())/rowHeight(),index=page*per()+row*cols()+col;
            if(col<cols()&&index<shown.size()&&(int)(x-left())%cell()<cell()-4&&(int)(y-top())%rowHeight()<rowHeight()-4){
                String n=shown.get(index);status="";long now=System.nanoTime();
                if(hasControlDown()){if(!picked.add(n))picked.remove(n);selected=picked.contains(n)?n:picked.stream().findFirst().orElse("");lastName="";if(search!=null)search.setFocused(false);return true;}
                picked.clear();picked.add(n);selected=n;
                if(n.equals(lastName)&&now-lastClick<400_000_000L){lastName="";ClientSync.edit(n);}else{lastName=n;lastClick=now;}
            }
            if(search!=null)search.setFocused(false);return true;
        }
        return super.clickUi(x,y,b);
    }
    @Override boolean scrollUi(double x,double y,double d){if(y>=top()&&y<bottom()){page=Math.max(0,Math.min(GuiManagerModel.pages(shown.size(),per())-1,page+(d<0?1:-1)));return true;}return super.scrollUi(x,y,d);}
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==65&&hasControlDown()&&(search==null||!search.isFocused())){
            picked.clear();picked.addAll(shown);selected=picked.stream().findFirst().orElse("");lastName="";return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void removed(){thumbs.clear();super.removed();}
    private static final class CopyDialog extends ScaledScreen{
        final GuiManagerScreen owner;final String source;StudioField input;String status="";
        CopyDialog(GuiManagerScreen o,String n){super(Component.literal("GUI 복제"));owner=o;source=n;}
        int w(){return Math.min(350,width-16);}int x(){return (width-w())/2;}int y(){return (height-130)/2;}
        @Override protected void init(){
            setupUi();int xx=x()+10,yy=y(),ww=w()-20;
            input=new StudioField(font,xx,yy+44,ww,20,Component.literal("새 이름"));input.setMaxLength(64);
            input.setValue(source.length()<=59?source+"_copy":"");addRenderableWidget(input);
            addRenderableWidget(new StudioButton("취소",xx,yy+102,(ww-4)/2,20,this::onClose));
            addRenderableWidget(new StudioButton("복제",xx+(ww+4)/2,yy+102,(ww-4)/2,20,()->{
                String n=input.getValue().trim();
                if(!GuiManagerModel.validName(n)||owner.names.stream().anyMatch(v->v.equalsIgnoreCase(n))){status="사용 가능한 새 이름을 입력하세요";return;}
                onClose();owner.duplicatePending=true;owner.status="서버 복제 요청 중";ClientSync.duplicate(source,n);
            }));
        }
        @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
            renderBackground(g);panel(g,x(),y(),w(),130);
            g.drawString(font,"GUI 복제",x()+10,y()+10,EditorTheme.TEXT,false);
            g.drawString(font,font.plainSubstrByWidth(source+" → 새 GUI 이름",w()-20),x()+10,y()+29,EditorTheme.MUTED,false);
            g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"저장된 GUI 기준 · 원본 유지":status,w()-20),x()+10,y()+77,EditorTheme.MUTED,false);
            renderControls(g,mx,my,d);
        }
        @Override public void onClose(){minecraft.setScreen(owner);}
    }
    private static final class NameDialog extends ScaledScreen {
        final GuiManagerScreen owner;final boolean tag;final String target;final List<String> targets;StudioField input;String status="";
        NameDialog(GuiManagerScreen owner,boolean tag,String target){super(Component.literal(tag?"분류 설정":"GUI 생성"));this.owner=owner;this.tag=tag;this.target=target;this.targets=List.copyOf(owner.picked);}
        int pw(){return Math.min(360,width-16);}int px(){return (width-pw())/2;}int py(){return (height-142)/2;}
        @Override protected void init(){
            setupUi();int x=px()+10,y=py(),w=pw()-20;
            input=new StudioField(font,x,y+47,w,20,Component.literal("이름"));input.setMaxLength(tag?GuiManagerModel.MAX_PATH:64);input.setValue(tag&&targets.size()==1?owner.tags.getOrDefault(target,""):"");addRenderableWidget(input);
            if(tag)addRenderableWidget(new StudioButton("기존 분류 선택 ▾",x,y+72,w,20,()->{var f=owner.folderPaths();openChoices(f.stream().map(GuiManagerModel::folderLabel).toList(),f.indexOf(input.getValue()),x,y+72,w,20,i->input.setValue(f.get(i)));}));
            addRenderableWidget(new StudioButton("취소",x,y+114,(w-4)/2,20,this::onClose));
            addRenderableWidget(new StudioButton("적용",x+(w+4)/2,y+114,(w-4)/2,20,this::apply));
        }
        void apply(){
            String v=input.getValue().trim();
            if(tag){String c=GuiManagerModel.category(v);if(!v.isEmpty()&&c.isEmpty()){status="예약된 분류 이름 또는 잘못된 문자";return;}
                for(String n:targets)if(owner.names.contains(n)){if(c.isEmpty())owner.tags.remove(n);else owner.tags.put(n,c);}owner.savePrefs();if(!owner.filters().contains(owner.filter))owner.filter=GuiManagerModel.ALL;owner.refresh();onClose();
            }else{if(!GuiManagerModel.validName(v)){status="문자·숫자·_·- (최대 64자)";return;}if(owner.names.contains(v)){status="이미 등록된 이름입니다";return;}onClose();ClientSync.edit(v);}
        }
        @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
            renderBackground(g);int x=px()+10,y=py(),w=pw()-20;panel(g,px(),y,pw(),142);
            g.drawString(font,tag?"분류 설정":"새 GUI",x,y+10,EditorTheme.TEXT,false);
            g.drawString(font,font.plainSubstrByWidth(tag?(targets.size()+"개 · 예: 상점/광물 · 빈 값은 미분류"):"GUI의 고유 이름",w),x,y+30,EditorTheme.MUTED,false);
            g.drawString(font,font.plainSubstrByWidth(status,w),x,y+100,0xffffbb88,false);renderControls(g,mx,my,d);
        }
        @Override public void onClose(){minecraft.setScreen(owner);}
    }
}
