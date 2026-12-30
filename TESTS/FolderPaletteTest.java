package dev.customgui;
import java.util.*;
public final class FolderPaletteTest {
    static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
    public static void main(String[] args){
        var names=List.of("ore","food","travel");
        var tags=new HashMap<>(Map.of("ore","Shop/Ore","food","Shop/Food","travel","Travel"));
        var folders=new LinkedHashSet<>(List.of("Shop/Empty","Other"));
        var paths=GuiManagerModel.folders(names,tags,folders);
        check(paths.containsAll(List.of("Shop","Shop/Ore","Shop/Empty","Other")),"ancestors");
        check(GuiManagerModel.filter(names,tags,Set.of(),"","Shop",false).equals(List.of("food","ore")),"parent filter");
        check(!GuiManagerModel.under("Shopper","Shop"),"prefix boundary");
        check(!GuiManagerModel.rename("Shop","Shop/Ore/New",tags,folders,paths),"cycle");
        check(!GuiManagerModel.rename("Shop","Travel",tags,folders,paths),"collision");
        check(GuiManagerModel.rename("Shop","Market",tags,folders,paths),"rename");
        check(tags.get("ore").equals("Market/Ore")&&folders.contains("Market/Empty"),"rename descendants");
        paths=GuiManagerModel.folders(names,tags,folders);
        check(!GuiManagerModel.emptyFolder("Market",tags,paths)&&GuiManagerModel.emptyFolder("Market/Empty",tags,paths),"empty only");
        check(GuiManagerModel.category("A//B").isEmpty()&&GuiManagerModel.category("A/전체").isEmpty(),"validation");
        check(GuiManagerModel.migrate("A//B").equals("A／／B"),"legacy migration");
        for(var p:StylePalette.BUILTINS)check(p.valid()&&p.equals(StylePalette.decode(p.encode())),"palette round trip");
        check(StylePalette.decode("bad|color")==null&&StylePalette.decode("X|000000|FFFFFF|FFFFFF|99|100|100|false")==null,"palette reject");
        System.out.println("FolderPaletteTest PASS");
    }
}
