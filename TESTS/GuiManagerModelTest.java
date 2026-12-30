package dev.customgui;
import java.util.*;
public class GuiManagerModelTest {
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);}
 public static void main(String[] args){
    var n=GuiManagerModel.clean(Arrays.asList("광물상점","A_test","지도","광물상점","","../x",null));
    check(n.size()==3,"clean");
    var tags=Map.of("광물상점","상점","지도","여행");var stars=Set.of("지도");
    check(GuiManagerModel.filter(n,tags,stars,"상점",GuiManagerModel.ALL,false).equals(List.of("광물상점")),"query");
    check(GuiManagerModel.filter(n,tags,stars,"여행 지도",GuiManagerModel.ALL,false).equals(List.of("지도")),"multi word");
    check(GuiManagerModel.filter(n,tags,stars,"",GuiManagerModel.UNGROUPED,false).equals(List.of("A_test")),"ungrouped");
    check(GuiManagerModel.filter(n,tags,stars,"",GuiManagerModel.FAVORITES,false).equals(List.of("지도")),"favorites");
    check(GuiManagerModel.filter(n,tags,stars,"",GuiManagerModel.ALL,true).get(2).equals("A_test"),"descending");
    check(GuiManagerModel.category("전체").isEmpty()&&GuiManagerModel.category("x\ny").isEmpty(),"category validation");
    check(GuiManagerModel.pages(0,3)==1&&GuiManagerModel.pages(10,3)==4,"pages");
    System.out.println("GuiManagerModelTest PASS");
 }
}
