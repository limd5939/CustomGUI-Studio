package dev.customgui;

import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** One configured bundle per click; the server uses the same saved input policy. */
final class QuickTrade {
    private QuickTrade() {}
    static final List<String> MODES = List.of("dialog", "buy", "sell", "split");
    static final List<String> LABELS = List.of("거래창 열기", "좌클릭 즉시 구매", "좌클릭 즉시 판매", "좌클릭 구매 / 우클릭 판매");
    enum Action { BUY, SELL, NONE }
    static final int DEFAULT_SHIFT = 8, MAX_SHIFT = 64;

    static int shiftBundles(int stored) {
        return stored<=0?DEFAULT_SHIFT:Math.min(MAX_SHIFT,stored);
    }
    static int units(boolean shift, int stored, int maxUnits) {
        return shift?Math.min(shiftBundles(stored),Math.max(1,Math.min(4096,maxUnits))):1;
    }
    static String cleanTip(String text){
        if(text==null)return "";
        text=text.replace("\r\n","\n").replace('\r','\n').replaceAll("[\\p{Cntrl}&&[^\n]]"," ");
        return text.substring(0,Math.min(384,text.length()));
    }
    static String tooltip(String custom,String hint,int quantity,int shiftUnits,String item,String buyPrice,String sellPrice){
        String src=cleanTip(custom);
        if(src.isBlank())src="%trade_hint%\n1회 클릭 = %quantity%개\nShift+클릭 = %shift_quantity%개";
        var fields=Map.of("trade_hint",hint,"quantity",Integer.toString(quantity),"shift_quantity",Integer.toString(quantity*shiftUnits),
            "shift_bundles",Integer.toString(shiftUnits),"item",item==null?"":item,"buy_price",buyPrice,"sell_price",sellPrice);
        var matcher=java.util.regex.Pattern.compile("%([a-z_]+)%").matcher(src.replace("\\n","\n"));
        var out=new StringBuffer();
        while(matcher.find())matcher.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(fields.getOrDefault(matcher.group(1),matcher.group())));
        matcher.appendTail(out);
        return cleanTip(out.toString());
    }

    // Layouts from 0.9.9.9 did not store a click mode; keep their split mapping.
    static String directMode(String mode) {
        return "buy".equals(mode) || "sell".equals(mode) ? mode : "split";
    }
    static int index(boolean direct, String mode) {
        return direct ? MODES.indexOf(directMode(mode)) : 0;
    }
    static String label(boolean direct, String mode) {
        return LABELS.get(index(direct, mode));
    }
    static Action action(int button, boolean buys, boolean sells) {
        return action(button, buys, sells, "split");
    }
    static Action action(int button, boolean buys, boolean sells, String mode) {
        return switch (directMode(mode)) {
            case "buy" -> button == 0 && buys ? Action.BUY : Action.NONE;
            case "sell" -> button == 0 && sells ? Action.SELL : Action.NONE;
            default -> button == 0 && buys ? Action.BUY : button == 1 && sells ? Action.SELL : Action.NONE;
        };
    }
    static boolean permits(boolean buy, boolean buys, boolean sells, String mode) {
        Action wanted = buy ? Action.BUY : Action.SELL;
        return action(0, buys, sells, mode) == wanted || action(1, buys, sells, mode) == wanted;
    }
    static String hint(boolean buys, boolean sells) {
        return hint(buys, sells, "split");
    }
    static String hint(boolean buys, boolean sells, String mode) {
        var left = action(0, buys, sells, mode);
        var right = action(1, buys, sells, mode);
        if (left == Action.BUY && right == Action.SELL) return "좌클릭 구매 · 우클릭 판매";
        if (left == Action.BUY) return "좌클릭 구매";
        if (left == Action.SELL) return "좌클릭 판매";
        if (right == Action.SELL) return "우클릭 판매";
        return "거래 비활성";
    }
    /** A duplicated/missing ID is not a valid target; never guess by index. */
    static <T> int uniqueIndex(List<T> values, Predicate<T> match) {
        int found = -1;
        for (int i = 0; i < values.size(); i++) if (match.test(values.get(i))) {
            if (found >= 0) return -1;
            found = i;
        }
        return found;
    }
}
