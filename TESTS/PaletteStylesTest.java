package dev.customgui;
import static dev.customgui.Studio.Element;
public final class PaletteStylesTest {
    static void check(boolean v,String s){if(!v)throw new AssertionError(s);}
    public static void main(String[] args){
        var p=StylePalette.BUILTINS.get(2);var a=new Element();a.type="button";a.x=12;a.y=4;a.w=70;a.value="Test";a.command="keep";a.buyPrice=999;a.normalImage="keep.png";a.transparent=true;
        var s=new DesignData.State();s.image="state.png";DesignData.set(a,1,s);
        PaletteStyles.apply(a,p,0);
        check(a.surfaceColor.equals(p.background())&&a.textColor.equals(p.text())&&a.surfaceRadius==p.radius(),"style");
        check(a.x==12&&a.y==4&&a.w==70&&a.value.equals("Test")&&a.command.equals("keep")&&a.buyPrice==999&&a.normalImage.equals("keep.png")&&a.transparent&&s.image.equals("state.png"),"preserve");
        a.locked=true;PaletteStyles.apply(a,StylePalette.BUILTINS.get(0),0);check(a.surfaceColor.equals(p.background()),"locked");
        a.locked=false;String original=a.textColor;PaletteStyles.apply(a,StylePalette.BUILTINS.get(0),1);check(a.textColor.equals(original),"color only");
        check(PaletteStyles.capture(a,"saved").valid(),"capture");
        System.out.println("PaletteStylesTest PASS");
    }
}
