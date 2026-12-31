package dev.customgui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.function.BiConsumer;
import static dev.customgui.Studio.*;

/** Edit the product's fixed Shift bundle count and display-only hover message. */
final class QuickTradeSettingsScreen extends ScaledScreen {
    final Screen parent;
    final boolean editShift;
    final BiConsumer<Integer,String> apply;
    final int initialUnits;
    final String initialTip;
    EditBox units, tip;
    String status="";

    QuickTradeSettingsScreen(Screen parent,int units,String tip,boolean editShift,BiConsumer<Integer,String> apply){
        super(Component.literal("Shift 거래 / 툴팁"));
        this.parent=parent;this.initialUnits=QuickTrade.shiftBundles(units);
        this.initialTip=QuickTrade.cleanTip(tip);this.editShift=editShift;this.apply=apply;
    }
    int pw(){return Math.min(440,width-12);}
    int px(){return (width-pw())/2;}
    int py(){return Math.max(3,(height-246)/2);}
    void btn(String name,int x,int y,int w,Runnable action){
        addRenderableWidget(new StudioButton(name,x,y,w,20,action));
    }
    @Override protected void init(){
        setupUi();
        if(height<252){
            uiFactor=Math.min(uiFactor,minecraft.getWindow().getGuiScaledHeight()/252f);
            width=(int)(minecraft.getWindow().getGuiScaledWidth()/uiFactor);
            height=(int)(minecraft.getWindow().getGuiScaledHeight()/uiFactor);
        }
        int x=px()+10,y=py(),w=pw()-20;
        if(editShift){
            units=new StudioField(font,x,y+36,80,18,Component.literal("Shift 거래 묶음"));
            units.setMaxLength(2);units.setValue(Integer.toString(initialUnits));addRenderableWidget(units);
            int part=Math.max(25,(w-92)/4);
            for(int i=0;i<4;i++){int n=new int[]{1,8,16,64}[i];btn(Integer.toString(n),x+88+i*part,y+35,part-3,()->units.setValue(Integer.toString(n)));}
        }
        tip=new StudioField(font,x,y+78,w,18,Component.literal("거래 툴팁 문구"));
        tip.setMaxLength(384);tip.setValue(initialTip.replace("\n","\\n"));addRenderableWidget(tip);
        int half=(w-4)/2;
        btn("자동 문구",x,y+101,half,()->tip.setValue(""));
        btn("예제 입력",x+half+4,y+101,half,()->tip.setValue("%item%\\n%trade_hint%\\n클릭 %quantity%개 / Shift %shift_quantity%개"));
        btn("취소",x,y+220,half,this::onClose);
        btn("적용",x+half+4,y+220,half,()->{
            int n=initialUnits;
            if(editShift)try{
                n=Integer.parseInt(units.getValue());if(n<1||n>QuickTrade.MAX_SHIFT)throw new NumberFormatException();
            }catch(NumberFormatException e){status="Shift 묶음은 1~64 사이 정수로 입력하세요.";return;}
            apply.accept(n,QuickTrade.cleanTip(tip.getValue()));
            minecraft.setScreen(parent);
        });
    }
    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);
        int x=px()+10,y=py(),w=pw()-20;
        panel(g,px(),y,pw(),246);
        g.drawCenteredString(font,"Shift 거래 / 툴팁 설정",width/2,y+8,0xffe4edf5);
        g.drawString(font,editShift?"Shift+클릭 묶음 수 (1~64, 최대 묶음 제한 적용)":"Shift 묶음 수는 연결된 상품 설정을 사용합니다.",x,y+24,0xffb5cbdc,false);
        g.drawString(font,"직접 문구 (비우면 자동 / \\n = 줄바꿈)",x,y+65,0xffb5cbdc,false);
        g.drawWordWrap(font,Component.literal("변수: %item% 상품명, %quantity% 일반 수량, %shift_quantity% 일괄 수량, %shift_bundles% 일괄 묶음, %trade_hint% 클릭 방식, %buy_price% 구매가, %sell_price% 판매가"),x,y+130,w,0xffb5cbdc);
        g.drawString(font,font.plainSubstrByWidth(status.isBlank()?"적용 후 요소/상품을 저장하세요.":status,w),x,y+205,0xffffc58a,false);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
