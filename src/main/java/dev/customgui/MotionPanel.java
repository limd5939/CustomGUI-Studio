package dev.customgui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import static dev.customgui.Studio.*;

/** Element animation authoring. All edits stay in the draft until Apply. */
final class MotionPanel extends Studio.ScaledScreen {
    private final Studio.Editor owner;
    private final Studio.Element element;
    private final List<Studio.Element> targets;
    private ElementMotion.Settings draft, preset;
    private final Map<String, EditBox> fields = new LinkedHashMap<>();
    private int tab;
    private boolean batch, presetChanged;
    private String status = "";

    MotionPanel(Studio.Editor owner, Studio.Element element) {
        super(Component.literal("요소 연출 / 표시 조건"));
        this.owner = owner; this.element = element;
        targets = owner.group.stream().filter(a -> owner.l.elements.contains(a) && !a.locked && ElementMotion.supports(a.type)).toList();
        draft = (element.motion == null ? new ElementMotion.Settings() : element.motion).sanitized();
        preset = owner.l.motionPreset == null ? null : owner.l.motionPreset.sanitized();
    }

    int pw() { return Math.min(330, width - 12); }
    int px() { return (width - pw()) / 2; }
    int py() { return Math.max(3, (height - 254) / 2); }
    private void btn(String text,int x,int y,int w,Runnable action) { addRenderableWidget(new StudioButton(text,x,y,w,20,action)); }
    private void field(String text,String value,int x,int y,int w,int max) {
        var box=new StudioField(font,x,y,w,18,Component.literal(text));
        box.setMaxLength(max);box.setValue(value);fields.put(text,box);addRenderableWidget(box);
    }
    private void field(String text,int value,int x,int y,int w) { field(text,Integer.toString(value),x,y,w,5); }
    private int num(String key,int min,int max) {
        int n=Integer.parseInt(fields.get(key).getValue());
        if(n<min||n>max)throw new IllegalArgumentException(key);return n;
    }
    private boolean read() {
        try {
            if(tab==2) {
                int health=num("체력 기준 %",1,100);
                String held=fields.get("주 손 아이템 ID").getValue().trim();
                if("holding".equals(draft.condition)) {
                    var id=ResourceLocation.tryParse(held);
                    if(id==null||!net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id))throw new IllegalArgumentException("아이템 ID");
                    held=id.toString();
                }
                draft.health=health;draft.heldItem=held;
            } else if(tab==0) {
                int duration=num("시간 ms",50,2000),delay=num("지연 ms",0,3000),d=num("거리 px",0,2048);
                int scale=num("등장 크기 %",10,250), dx=num("시작 X", -2048,2048),dy=num("시작 Y",-2048,2048);
                draft.duration=duration;draft.delay=delay;draft.distance=d;
                if(scale!=draft.initialScale())draft.startScale=scale;
                draft.offsetX=dx;draft.offsetY=dy;
            } else {
                int hover=num("호버 %",100,130),press=num("클릭 %",70,100),pulse=num("반복 폭 %",0,15),period=num("반복 주기 ms",300,5000);
                draft.hover=hover;draft.press=press;draft.pulse=pulse;draft.period=period;
            }
            status="";return true;
        }catch(IllegalArgumentException ex){status="입력 범위 또는 아이템 ID 확인";return false;}
    }
    private void change(Runnable r){if(read()){r.run();rebuildWidgets();}}

    @Override protected void init() {
        setupUi();fields.clear();
        int x=px()+12,y=py(),w=pw()-24,h=(w-4)/2,t=(w-8)/3;
        String[] tabs={"등장 / 퇴장","마우스 / 반복","표시 조건"};
        for(int i=0;i<tabs.length;i++){int k=i;btn((tab==i?"• ":"")+tabs[i],x+i*(t+4),y+22,t,()->change(()->tab=k));}
        if(tab==0){
            int i=ElementMotion.EFFECTS.indexOf(draft.effect);
            btn("등장: "+ElementMotion.EFFECT_LABELS.get(i)+"  ▾",x,y+47,w,()->{if(read())openChoices(ElementMotion.EFFECT_LABELS,i,x,y+47,w,20,k->{draft.effect=ElementMotion.EFFECTS.get(k);rebuildWidgets();});});
            field("시간 ms",draft.duration,x,y+81,t);field("지연 ms",draft.delay,x+t+4,y+81,t);field("거리 px",draft.distance,x+2*(t+4),y+81,t);
            field("등장 크기 %",draft.initialScale(),x,y+115,t);field("시작 X",draft.offsetX,x+t+4,y+115,t);field("시작 Y",draft.offsetY,x+2*(t+4),y+115,t);
            btn("페이드: "+(draft.fade||"fade".equals(draft.effect)?"ON":"OFF"),x,y+140,h,()->change(()->{
                if("fade".equals(draft.effect)){draft.effect="none";draft.fade=false;}else draft.fade=!draft.fade;
            }));
            btn("조건 퇴장: "+(draft.exit?"ON":"OFF"),x+h+4,y+140,h,()->change(()->draft.exit=!draft.exit));
            btn("프리셋 저장",x,y+165,h,()->change(()->{preset=draft.sanitized();presetChanged=true;status="적용하면 프리셋도 저장됩니다";}));
            btn("프리셋 불러오기",x+h+4,y+165,h,()->{
                if(preset!=null){draft=preset.sanitized();status="프리셋 불러옴";rebuildWidgets();}
                else status="저장된 프리셋이 없습니다";
            });
        }else if(tab==1){
            field("호버 %",draft.hover,x,y+61,h);field("클릭 %",draft.press,x+h+4,y+61,h);
            field("반복 폭 %",draft.pulse,x,y+97,h);field("반복 주기 ms",draft.period,x+h+4,y+97,h);
            int c=ElementMotion.CURVES.indexOf(draft.easing);
            btn("속도 곡선: "+ElementMotion.CURVE_LABELS.get(c)+"  ▾",x,y+125,w,()->{if(read())openChoices(ElementMotion.CURVE_LABELS,c,x,y+125,w,20,k->{draft.easing=ElementMotion.CURVES.get(k);rebuildWidgets();});});
            btn("등장 / 퇴장 샘플 재생",x,y+150,w,()->{if(read())minecraft.setScreen(new MotionSample(this,draft.sanitized()));});
        }else{
            int i=ElementMotion.CONDITIONS.indexOf(draft.condition);
            btn("표시: "+ElementMotion.CONDITION_LABELS.get(i)+"  ▾",x,y+47,w,()->{if(read())openChoices(ElementMotion.CONDITION_LABELS,i,x,y+47,w,20,k->{draft.condition=ElementMotion.CONDITIONS.get(k);rebuildWidgets();});});
            btn("조건 반전: "+(draft.invert?"ON":"OFF"),x,y+71,w,()->change(()->draft.invert=!draft.invert));
            field("체력 기준 %",draft.health,x,y+105,w);field("주 손 아이템 ID",draft.heldItem,x,y+137,w,128);
            btn("현재 손 아이템 사용",x,y+160,w,()->{
                var p=minecraft.player;
                if(p!=null&&!p.getMainHandItem().isEmpty())fields.get("주 손 아이템 ID").setValue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.getMainHandItem().getItem()).toString());
            });
        }
        btn("초기화",x,y+190,h,()->{draft=new ElementMotion.Settings();status="기본값 복원 (적용 시 저장)";rebuildWidgets();});
        btn((batch?"✓ ":"□ ")+"선택 요소 일괄 ("+targets.size()+")",x+h+4,y+190,h,()->change(()->batch=!batch));
        btn("취소",x,y+230,h,this::onClose);
        var apply=new StudioButton("적용",x+h+4,y+230,h,20,()->{
            if(!read()||!owner.l.elements.contains(element))return;
            owner.checkpoint();
            element.motion=draft.sanitized();
            if(batch)for(var a:targets)if(owner.l.elements.contains(a)&&!a.locked)a.motion=draft.sanitized();
            if(presetChanged)owner.l.motionPreset=preset.sanitized();
            owner.refreshSelection(element);onClose();
        });
        apply.primaryAction=true;addRenderableWidget(apply);
    }

    @Override protected void renderUi(GuiGraphics g,int mx,int my,float dt){
        renderBackground(g);int x=px(),y=py();panel(g,x,y,pw(),254);
        g.drawString(font,font.plainSubstrByWidth("요소 연출 / "+element.layerName,pw()-24),x+12,y+7,EditorTheme.TEXT,false);
        for(var e:fields.entrySet())g.drawString(font,e.getKey(),e.getValue().getX()-4,e.getValue().getY()-11,0xffb8c5d4);

        String help=tab==0?"직접 이동: 시작 X/Y · 그 외: 거리 px":tab==2?"플레이어 실제 상태 기준":"선택 일괄: 각 요소 독립 연출";
        g.drawString(font,font.plainSubstrByWidth(status.isBlank()?help:status,pw()-24),x+12,y+215,status.isBlank()?0xffaab8c8:0xffffba80);
        renderControls(g,mx,my,dt);
    }
    @Override public void onClose(){minecraft.setScreen(owner);}
}
