package dev.customgui;
import java.nio.file.Path;
import java.util.*;
import static dev.customgui.Studio.*;

/** Optional client-local preferences, never imported into server authorization. */
final class PersonalVariables {
    final Path file;
    final Editor owner;
    final Set<String> keys;
    Map<String,String> last=Map.of();
    PersonalVariables(Editor ed){
        owner=ed;
        String scope=ClientScope.id();
        String id=ed.l.variableStorageId;
        keys=GuiVariables.persistent(ed.l.variablePersistent,ed.l.variableDefaults);
        file=scope==null||keys.isEmpty()||id==null||!id.matches("[0-9a-fA-F-]{36}")?null:ROOT.resolve("personal").resolve(scope).resolve("variables").resolve(ClientScope.hash(ed.name+"\n"+id)+".properties");
        if(file==null)return;
        var p=ClientScope.read(file);
        for(String k:keys){String v=p.getProperty(k);if(compatible(k,v))ed.variables.set(k,v);}
        last=snapshot();
    }
    boolean compatible(String key,String value){
        if(!GuiVariables.value(value))return false;
        return owner.l.elements.stream().filter(a->a.inputControl!=null&&key.equals(a.inputControl.key)).allMatch(a->FormInput.initialCompatible(a.inputControl,value));
    }
    Map<String,String> snapshot(){
        var out=new LinkedHashMap<String,String>();
        for(String k:keys){String v=owner.variables.get(k);if(compatible(k,v))out.put(k,v);}
        return out;
    }
    void flush(){
        if(file==null)return;var now=snapshot();if(now.equals(last))return;
        var p=new java.util.Properties();p.putAll(now);if(ClientScope.write(file,p))last=now;
    }
}
