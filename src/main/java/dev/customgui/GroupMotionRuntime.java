package dev.customgui;

import java.util.*;
import static dev.customgui.Studio.*;

/** Ordinary folder motion. Scroll hierarchies are deliberately excluded to preserve clipping and hit areas. */
final class GroupMotionRuntime {
    private final IdentityHashMap<Element, Group> members=new IdentityHashMap<>();
    private int page=Integer.MIN_VALUE;
    private long start;
    private boolean settled;
    private static final class Group {
        final SceneMotion.Spec spec;
        double left=Double.POSITIVE_INFINITY,top=Double.POSITIVE_INFINITY,right=Double.NEGATIVE_INFINITY,bottom=Double.NEGATIVE_INFINITY;
        ElementMotion.Frame frame;
        Group(SceneMotion.Spec spec){this.spec=spec;}
        void add(Element a,ResponsiveLayout.Shift shift,ResponsiveLayout.Size size){
            left=Math.min(left,a.x+shift.x());top=Math.min(top,a.y+shift.y());
            right=Math.max(right,a.x+shift.x()+(double)size.w());bottom=Math.max(bottom,a.y+shift.y()+(double)size.h());
        }
        ElementMotion.Frame local(double cx,double cy){
            double k=frame.scale();
            return new ElementMotion.Frame(frame.dx()+(k-1)*(cx-(left+right)/2),
                frame.dy()+(k-1)*(cy-(top+bottom)/2),k,true,true);
        }
    }
    private static List<String> chain(String id,Map<String,Folder> folders){
        List<String> list=new ArrayList<>();
        Set<String> visited=new HashSet<>();
        while(id!=null&&!id.isBlank()&&visited.add(id)&&list.size()<128){
            list.add(id);Folder f=folders.get(id);id=f==null?"":f.parent;
        }
        return list;
    }
    private static Map<String,Folder> folderMap(Layout layout){
        Map<String,Folder> map=new HashMap<>();
        for(Folder f:layout.folders)if(f!=null&&f.id!=null)map.put(f.id,f);
        return map;
    }
    private static Set<String> excluded(Layout layout,Map<String,Folder> folders){
        Set<String> scroll=new HashSet<>(), excluded=new HashSet<>();
        for(Element a:layout.elements)if(ScrollScene.isScroll(a)){
            scroll.add(a.layerGroup);excluded.addAll(chain(a.layerGroup,folders));
        }
        for(String id:folders.keySet())for(String parent:chain(id,folders))
            if(scroll.contains(parent)){excluded.add(id);break;}
        return excluded;
    }
    static boolean eligible(Layout layout,Folder f){return !excluded(layout,folderMap(layout)).contains(f.id);}
    void begin(int p,List<Element> elements,Layout layout,long now){begin(p,elements,layout,now,a->ResponsiveLayout.Shift.ZERO);}
    void begin(int p,List<Element> elements,Layout layout,long now,java.util.function.Function<Element,ResponsiveLayout.Shift> placement){
        begin(p,elements,layout,now,placement,a->new ResponsiveLayout.Size(a.w,a.h));
    }
    void begin(int p,List<Element> elements,Layout layout,long now,java.util.function.Function<Element,ResponsiveLayout.Shift> placement,java.util.function.Function<Element,ResponsiveLayout.Size> sizing){
        if(page!=p){page=p;start=now;settled=false;}
        members.clear();
        if(settled)return;
        Map<String,Group> groups=new HashMap<>();
        for(Folder f:layout.folders)if(f!=null&&f.motion!=null&&f.motion.enabled())
            groups.put(f.id,new Group(SceneMotion.clean(f.motion)));
        if(groups.isEmpty()){settled=true;return;}
        Map<String,Folder> folders=folderMap(layout);
        for(String id:excluded(layout,folders))groups.remove(id);
        if(groups.isEmpty()){settled=true;return;}
        if(groups.values().stream().allMatch(g->now-start>=g.spec.duration)){settled=true;return;}
        for(Element a:elements){
            for(String id:chain(a.layerGroup,folders)){
                Group group=groups.get(id);
                if(group!=null){group.add(a,placement.apply(a),sizing.apply(a));members.put(a,group);break;}
            }
        }
        for(Group g:groups.values())
            g.frame=g.spec.frame((now-start)/(double)g.spec.duration,false);
    }
    boolean contains(Element a){return members.containsKey(a);}
    ElementMotion.Frame frame(Element a,double cx,double cy){
        Group group=members.get(a);
        return group==null?ElementMotion.Frame.IDENTITY:group.local(cx,cy);
    }
    static ElementMotion.Frame combine(ElementMotion.Frame group,ElementMotion.Frame element){
        return new ElementMotion.Frame(group.dx()+group.scale()*element.dx(),group.dy()+group.scale()*element.dy(),
            group.scale()*element.scale(),group.draw()&&element.draw(),group.interactive()&&element.interactive(),element.opacity(),element.angle());
    }
    void clear(){members.clear();page=Integer.MIN_VALUE;settled=false;}
}
