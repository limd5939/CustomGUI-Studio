package dev.customgui;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static dev.customgui.Studio.*;

/** Local design-only components, independent of GUI IDs, commands, and server data. */
final class ComponentLibrary {
    static final int SLOTS=8, MAX_ELEMENTS=64;
    private static final int MAX_BYTES=2*1024*1024;
    private static final Set<String> TYPES=Set.of("image","text","button","slot","inventory","player_model","slider");
    static final class Entry {
        String name="";
        ArrayList<Element> elements=new ArrayList<>();
        ArrayList<Folder> folders=new ArrayList<>();
    }
    private static Path path(){return ClientWorkspace.root().resolve("components.json");}
    static Entry[] read() throws IOException {
        var slots=new Entry[SLOTS];Path p=path();
        if(!Files.exists(p))return slots;
        if(Files.size(p)>MAX_BYTES)throw new IOException("component file too large");
        try{
            var input=G.fromJson(Files.readString(p),Entry[].class);
            if(input!=null)for(int i=0;i<Math.min(SLOTS,input.length);i++)if(input[i]!=null){
                validate(input[i]);slots[i]=input[i];
            }
            return slots;
        }catch(RuntimeException e){throw new IOException("invalid component library",e);}
    }
    private static void validate(Entry e){
        if(e.name==null||e.name.isBlank()||e.name.length()>48||e.elements==null||e.folders==null||e.elements.isEmpty()
            ||e.elements.size()>MAX_ELEMENTS||e.folders.size()>MAX_ELEMENTS)throw new IllegalArgumentException("컴포넌트 형식 오류");
        Set<String> ids=new HashSet<>(),folders=new HashSet<>();
        for(var f:e.folders)if(f==null||f.id==null||f.id.isBlank()||!folders.add(f.id))throw new IllegalArgumentException("폴더 ID 오류");
        for(var a:e.elements)if(a==null||!TYPES.contains(a.type)||a.mediaId==null||!ids.add(a.mediaId)
            ||a.w<1||a.w>4096||a.h<1||a.h>4096||Math.abs((long)a.x)>100000||Math.abs((long)a.y)>100000)
            throw new IllegalArgumentException("요소 형식 오류");
        Map<String,String> parents=new HashMap<>();
        for(var f:e.folders)parents.put(f.id,Objects.toString(f.parent,""));
        for(var f:e.folders){
            Set<String> seen=new HashSet<>();
            for(String id=f.id;!id.isBlank();id=parents.getOrDefault(id,""))
                if(!seen.add(id))throw new IllegalArgumentException("폴더 순환 오류");
        }
    }
    static synchronized void write(Entry[] slots)throws IOException{
        String json=G.toJson(slots);
        if(json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>MAX_BYTES)throw new IOException("component library size limit");
        Path p=path();Files.createDirectories(p.getParent());Path temp=Files.createTempFile(p.getParent(),"components-",".tmp");
        try{
            Files.writeString(temp,json);
            try{Files.move(temp,p,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,p,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
    private static Element visualCopy(Element a){
        Element b=G.fromJson(G.toJson(a),Element.class);
        b.inputControl=null;b.command="";b.eventCommand="";b.events=new ArrayList<>();b.clickEvents=new ArrayList<>();b.eventClose=false;b.eventDelay=0;
        b.buy=false;b.sell=false;b.builtinTrade=false;b.tradePage=0;b.savedTradePage=0;b.targetPage=0;b.stockId="";
        b.showStock=false;b.personalLimit=0;b.globalLimit=0;b.questId="";
        b.dynamicSource="";b.dynamicTemplate="";b.mediaAction="none";b.mediaTarget="";
        b.watchMode="off";b.inventoryHotbarClick=false;b.locked=false;b.editorHidden=false;
        b.timeline=b.timeline==null?null:b.timeline.clean();
        return b;
    }
    static Entry capture(Editor owner,String name){
        name=name.strip();if(name.isBlank()||name.length()>48)throw new IllegalArgumentException("이름을 1~48자로 입력하세요");
        Set<Element> picked=Collections.newSetFromMap(new IdentityHashMap<>());
        String root=owner.activeFolder;
        boolean folderSelected=owner.folder(root)!=null;
        if(folderSelected){
            for(var a:owner.l.elements)if(a.page==owner.currentPage&&owner.under(a.layerGroup,root))picked.add(a);
        }else{picked.addAll(owner.group);if(owner.selected!=null)picked.add(owner.selected);}
        if(picked.isEmpty()||picked.size()>MAX_ELEMENTS)throw new IllegalArgumentException("요소 1~64개를 선택하세요");
        Entry e=new Entry();e.name=name;
        Set<String> folders=new HashSet<>();
        if(folderSelected)for(var f:owner.l.folders)if(owner.under(f.id,root))folders.add(f.id);
        for(var a:owner.l.elements)if(picked.contains(a)){
            if(a.type==null||!TYPES.contains(a.type)||a.dynamicGenerated||a.dynamicTemplateHidden||!Objects.toString(a.dynamicSource,"").isBlank()||a.buy||a.sell||a.builtinTrade)
                throw new IllegalArgumentException("스크롤 / 거래 / 퀘스트 등은 저장할 수 없습니다");
            if(!folderSelected&&picked.size()>1){
                String id=Objects.toString(a.layerGroup,"");Set<String> seen=new HashSet<>();
                while(!id.isBlank()&&seen.add(id)){var f=owner.folder(id);if(f==null)break;folders.add(id);id=Objects.toString(f.parent,"");}
            }
            e.elements.add(visualCopy(a));
        }
        for(var f:owner.l.folders)if(folders.contains(f.id))e.folders.add(G.fromJson(G.toJson(f),Folder.class));
        validate(e);return e;
    }
    static void insert(Editor owner,Entry e){
        validate(e);
        if(owner.l.elements.size()+e.elements.size()>500||owner.l.folders.size()+e.folders.size()>500)throw new IllegalArgumentException("GUI 요소 / 폴더 한도 초과");
        Map<String,String> media=new HashMap<>(),folders=new HashMap<>();
        for(var a:e.elements)media.put(a.mediaId,UUID.randomUUID().toString());
        for(var f:e.folders)folders.put(f.id,UUID.randomUUID().toString());
        int minX=e.elements.stream().mapToInt(a->a.x).min().orElse(0),minY=e.elements.stream().mapToInt(a->a.y).min().orElse(0);
        int maxX=e.elements.stream().mapToInt(a->a.x+a.w).max().orElse(0),maxY=e.elements.stream().mapToInt(a->a.y+a.h).max().orElse(0);
        int dx=(owner.cw()-(maxX-minX))/2-minX,dy=(owner.ch()-(maxY-minY))/2-minY;
        ArrayList<Folder> copiedFolders=new ArrayList<>();ArrayList<Element> copied=new ArrayList<>();
        for(var f:e.folders){
            Folder b=G.fromJson(G.toJson(f),Folder.class);b.id=folders.get(f.id);b.parent=folders.getOrDefault(f.parent,"");b.page=owner.currentPage;b.folded=false;b.emptyPosition=owner.l.elements.size();copiedFolders.add(b);
        }
        for(var a:e.elements){
            Element b=visualCopy(a);b.mediaId=media.get(a.mediaId);b.layerGroup=folders.getOrDefault(a.layerGroup,"");
            if(b.layerGroup.isBlank())b.layerGroupName="";
            if(b.timeline!=null&&"button".equals(b.timeline.trigger)){
                if(b.timeline.source.isBlank()||!media.containsKey(b.timeline.source))b.timeline.enabled=false;
                b.timeline.source=media.getOrDefault(b.timeline.source,"");
            }
            ResponsiveLayout.remap(b.anchor,media);
            b.page=owner.currentPage;b.x+=dx;b.y+=dy;copied.add(b);
        }
        owner.checkpoint();owner.select(null);owner.l.folders.addAll(copiedFolders);owner.l.elements.addAll(copied);owner.group.addAll(copied);owner.refreshSelection(copied.get(copied.size()-1));
    }
}
