package dev.customgui;
import static dev.customgui.Studio.Element;
public final class DesignClipboardTest {
    static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args){
        Element source=new Element(),target=new Element();
        source.type=target.type="button";source.textColor="FF00AA";source.surfaceRadius=9;source.normalImage="design.png";
        source.value="source";source.x=100;source.command="other";source.buyPrice=1;
        source.tooltipDesign=new DesignData.Tip();source.tooltipDesign.text="source tooltip";source.tooltipDesign.color="AA0000";
        DesignData.set(source,0,new DesignData.State());source.designStates[0].radius=11;
        target.value="target";target.x=12;target.command="keep";target.buyPrice=99;target.inputControl=null;
        target.tooltipDesign=new DesignData.Tip();target.tooltipDesign.text="keep tooltip";target.tooltipDesign.enabled=false;
        String id=target.mediaId;
        DesignClipboard.paste(source,target);
        check(target.textColor.equals("FF00AA")&&target.surfaceRadius==9&&target.normalImage.equals("design.png"),"style");
        check(target.value.equals("target")&&target.x==12&&target.command.equals("keep")&&target.buyPrice==99&&target.mediaId.equals(id),"identity/actions");
        check(!target.tooltipDesign.enabled&&target.tooltipDesign.text.equals("keep tooltip")&&target.tooltipDesign.color.equals("AA0000"),"tooltip content");
        target.designStates[0].radius=2;check(source.designStates[0].radius==11,"deep copy");
        target.type="slot";target.surfaceRadius=3;DesignClipboard.paste(source,target);check(target.surfaceRadius==3,"type isolation");
        System.out.println("DesignClipboardTest PASS");
    }
}
