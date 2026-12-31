package dev.customgui;
import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import static dev.customgui.Studio.*;

/** Six built-in themes and six local user slots. Applying is a single undo operation. */
final class PalettePanel extends ScaledScreen {
    final Editor owner;
    final Path file=ClientWorkspace.root().resolve("design-palettes.properties");
    final StylePalette[] custom=new StylePalette[6];
    boolean user=false;
    int selected=0;
    StudioField name;
    String status="";
    PalettePanel(Editor owner){super(Component.literal("색상 팔레트 / 디자인 프리셋"));this.owner=owner;
        var p=ClientScope.read(file);for(int i=0;i<custom.length;i++)custom[i]=StylePalette.decode(p.getProperty("preset."+i));
    }
    int w(){return Math.min(460,width-12);}int x(){return (width-w())/2;}int y(){return (height-244)/2;}
    StylePalette palette(int i){return user?custom[i]:StylePalette.BUILTINS.get(i);}
    void button(String s,int x,int y,int w,Runnable r){addRenderableWidget(new StudioButton(s,x,y,w,20,r));}
    @Override protected void init(){
        setupUi();int x=x()+10,y=y(),w=w()-20,half=(w-4)/2;
        button(user?"기본 팔레트":"• 기본 팔레트",x,y+24,half,()->{user=false;selected=0;rebuildWidgets();});
        button(user?"• 내 프리셋":"내 프리셋",x+half+4,y+24,half,()->{user=true;selected=0;rebuildWidgets();});
        name=new StudioField(font,x,y+142,w-100,20,Component.literal("프리셋 이름"));name.setMaxLength(32);
        var p=palette(selected);name.setValue(user&&p!=null?p.name():"내 디자인 "+(selected+1));addRenderableWidget(name);
        button("선택 스타일 저장",x+w-96,y+142,96,this::save);
        int a=(w-12)/4;
        button("전체 적용",x,y+169,a,()->apply(0));button("배경색",x+a+4,y+169,a,()->apply(1));
        button("테두리",x+2*(a+4),y+169,a,()->apply(2));button("글자색",x+3*(a+4),y+169,a,()->apply(3));
        button("내 슬롯 비우기",x,y+218,half,this::clear);
        button("돌아가기",x+half+4,y+218,half,this::onClose);
    }
    boolean write(){
        var p=new java.util.Properties();for(int i=0;i<custom.length;i++)if(custom[i]!=null)p.setProperty("preset."+i,custom[i].encode());
        return ClientScope.write(file,p);
    }
    void save(){
        if(!user){status="내 프리셋 탭의 슬롯을 선택하세요";return;}
        Element e=owner.selected;String n=name.getValue().trim();
        if(e==null||!owner.l.elements.contains(e)||!StylePalette.validName(n)){status="요소와 프리셋 이름을 확인하세요";return;}
        var old=custom[selected];custom[selected]=PaletteStyles.capture(e,n);
        if(!write()){custom[selected]=old;status="로컬 저장 실패";return;}status="프리셋 저장 완료";
    }
    void clear(){
        if(!user){status="내 프리셋 탭에서만 삭제할 수 있습니다";return;}
        var old=custom[selected];custom[selected]=null;if(!write()){custom[selected]=old;status="저장 실패";return;}
        name.setValue("내 디자인 "+(selected+1));status="프리셋 삭제 완료";
    }
    void apply(int mode){
        var p=palette(selected);if(p==null){status="먼저 팔레트를 선택하세요";return;}
        var targets=new LinkedHashSet<Element>(owner.group);if(owner.selected!=null)targets.add(owner.selected);
        targets.removeIf(e->!owner.l.elements.contains(e)||!PaletteStyles.supports(e,mode));
        if(targets.isEmpty()){status="지원되는 잠금 해제 요소를 선택하세요";return;}
        owner.checkpoint();for(var e:targets)PaletteStyles.apply(e,p,mode);
        owner.status=status=targets.size()+"개 요소 디자인 적용 (Ctrl+Z 가능)";
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float d){
        renderBackground(g);int x=x()+10,y=y(),w=w()-20;panel(g,x(),y,w(),244);
        g.drawString(font,"색상 팔레트 / 디자인 프리셋",x,y+10,EditorTheme.TEXT,false);
        int cell=(w-8)/3;
        for(int i=0;i<6;i++){
            int xx=x+(i%3)*(cell+4),yy=y+50+(i/3)*43;var p=palette(i);
            EditorTheme.button(g,xx,yy,cell,39,i==selected?EditorTheme.SELECTED:0xff292f38,i==selected);
            if(p==null){g.drawCenteredString(font,"빈 슬롯 "+(i+1),xx+cell/2,yy+15,EditorTheme.MUTED);continue;}
            g.drawString(font,font.plainSubstrByWidth(p.name(),cell-8),xx+4,yy+5,EditorTheme.TEXT,false);
            int sw=(cell-12)/3;String[] colors={p.background(),p.border(),p.text()};
            for(int k=0;k<3;k++){int sx=xx+4+k*(sw+2);g.fill(sx,yy+18,sx+sw,yy+34,0xff000000|Integer.parseInt(colors[k],16));}
        }
        g.drawString(font,font.plainSubstrByWidth(status.isEmpty()?"배경 · 테두리 · 글자 / PNG와 기능은 유지":status,w),x,y+198,EditorTheme.MUTED,false);
        renderControls(g,mx,my,d);
    }
    @Override boolean clickUi(double mx,double my,int b){
        int cell=(w()-28)/3;
        if(b==0&&mx>=x()+10&&mx<x()+w()-10&&my>=y()+50&&my<y()+132){
            int col=(int)(mx-x()-10)/(cell+4),row=(int)(my-y()-50)/43;if(col<3&&row<2){
                selected=row*3+col;var p=palette(selected);name.setValue(user&&p!=null?p.name():"내 디자인 "+(selected+1));return true;}
        }
        return super.clickUi(mx,my,b);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
