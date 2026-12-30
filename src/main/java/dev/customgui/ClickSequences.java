package dev.customgui;

import java.util.*;
import net.minecraft.client.Minecraft;
import static dev.customgui.Studio.*;

/** One bounded queue per live GUI. Never runs from authoring preview or a generated API row. */
final class ClickSequences {
    private record Job(Editor owner,Element source,ArrayDeque<EventStep> steps,long due){}
    private static final ArrayList<Job> jobs=new ArrayList<>();
    private static Object connection;
    static boolean supports(Element a){return a!=null&&a.inputControl==null&&!a.dynamicGenerated&&!a.buy&&!a.sell&&List.of("button","text","image","slot").contains(a.type);}
    static boolean configured(Element a){return supports(a)&&a.clickEvents!=null&&!a.clickEvents.isEmpty();}
    static boolean valid(EventStep e,int pages){return e!=null&&ClickEventRules.valid(e.kind,e.value,e.delay,pages);}
    static boolean linked(EventStep e,Map<String,String> defaults){
        if(e==null||e.kind==null)return false;
        var vars=GuiVariables.sanitize(defaults);
        return switch(e.kind){
            case "set_var","add_var" -> {var a=GuiVariables.assignment(e.value);yield a!=null&&vars.containsKey(a.key());}
            case "if_var" -> {var b=GuiVariables.branch(e.value);yield b!=null&&vars.containsKey(b.key());}
            default -> true;
        };
    }
    static void remap(Element a,Map<String,String> ids){
        if(a.clickEvents==null)return;
        for(var e:a.clickEvents)if(e!=null&&e.value!=null&&ClickEventRules.target(e.kind))e.value=ids.getOrDefault(e.value,e.value);
    }
    static void pageChanged(Element a,int old,int replacement,boolean deleted){
        if(a.clickEvents==null)return;
        for(var e:a.clickEvents)if(e!=null&&"page".equals(e.kind))try{
            int n=Integer.parseInt(e.value);
            if(n==old)e.value=Integer.toString(replacement);
            else if(deleted&&n>old)e.value=Integer.toString(n-1);
        }catch(NumberFormatException ignored){}
    }
    static void click(Editor ed,Element a){
        if(!configured(a))return;
        if(ed.parent!=null||ed.tradeRoot!=null){ed.dynamicNotice("미리보기 · 클릭 이벤트 "+a.clickEvents.size()+"개 (실행 안 함)");return;}
        var mc=Minecraft.getInstance();if(mc.player==null||mc.screen!=ed)return;
        sync();
        if(jobs.size()>=16||jobs.stream().anyMatch(j->j.source==a))return;
        if(a.clickEvents.size()>32||a.clickEvents.stream().anyMatch(e->!valid(e,ed.l.pages)||!linked(e,ed.l.variableDefaults))){ed.dynamicNotice("클릭 이벤트 설정 확인");return;}
        var steps=new ArrayDeque<EventStep>();
        for(var e:a.clickEvents){var copy=new EventStep();copy.kind=e.kind;copy.value=e.value;copy.delay=e.delay;steps.add(copy);}
        jobs.add(new Job(ed,a,steps,ClickEventRules.due(System.nanoTime(),steps.peek().delay)));
        tick();
    }
    static void sync(){
        var mc=Minecraft.getInstance();
        if(connection!=mc.getConnection()){connection=mc.getConnection();jobs.clear();}
        jobs.removeIf(j->mc.screen!=j.owner);
    }
    static void tick(){
        sync();long now=System.nanoTime();var mc=Minecraft.getInstance();
        for(int i=0;i<jobs.size();){
            Job j=jobs.get(i);
            if(mc.screen!=j.owner){jobs.remove(i);continue;}
            if(now<j.due){i++;continue;}
            EventStep e=j.steps.removeFirst();
            try{
                int skip=0;boolean ok=true;
                switch(e.kind){
                    case "set_var","add_var" -> {var a=GuiVariables.assignment(e.value);ok="set_var".equals(e.kind)?j.owner.variables.set(a.key(),a.value()):j.owner.variables.add(a.key(),a.value());}
                    case "if_var" -> {var b=GuiVariables.branch(e.value);if(!j.owner.variables.matches(b))skip=b.skip();}
                    case "skip" -> skip=GuiVariables.skip(e.value);
                    default -> WatchEvents.run(new WatchEvents.Step(connection,j.owner,now,e));
                }
                while(skip-->0&&!j.steps.isEmpty())j.steps.removeFirst();
                if(!ok){j.owner.dynamicNotice("변수 값 변경 실패");jobs.remove(i);continue;}
            }catch(Exception ex){System.err.println("CustomGUI click event: "+ex);jobs.remove(i);continue;}
            if(j.steps.isEmpty()||mc.screen!=j.owner||"close".equals(e.kind)||"open".equals(e.kind)){jobs.remove(i);continue;}
            long due=ClickEventRules.due(now,j.steps.peek().delay);
            jobs.set(i,new Job(j.owner,j.source,j.steps,due));
            if(j.steps.peek().delay>0)i++;
        }
    }
}
