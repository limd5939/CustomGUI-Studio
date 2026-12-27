package dev.customgui;
public final class NoticeStyleTest {
    static void check(boolean b){if(!b)throw new AssertionError("notice invariant");}
    public static void main(String[] args){
        var n=new NoticeStyle();
        check(n.format("buy","사과 1개 구매 완료","사과","1").equals("사과 1개 구매 완료"));
        n.set("buy","%title% %count%개! %message%");
        check(n.format("buy","완료","사과","3").equals("사과 3개! 완료"));
        check(n.format("buy","%count%","$\\","2").equals("$\\ 2개! %count%"));
        n.set("error","");
        check(n.format("error","거절","","").isEmpty());
        check(n.format("sell","판매","","").equals("판매"));
        n.enabled=false; check(n.format("buy","완료","","").isEmpty());n.enabled=true;
        n.scale=999;n.offsetX=-9999;n.radius=-1;n.duration=0;n.background="bad";
        var s=n.sanitized();
        check(s.scale==250&&s.offsetX==-2048&&s.radius==0&&s.duration==500&&s.background.equals("23303E"));
        check(NoticeStyle.from(null).enabled);
        System.out.println("NoticeStyleTest PASS");
    }
}
