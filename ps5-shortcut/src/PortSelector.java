package local.sony.ps5shortcut;
import java.util.*;
import java.util.regex.*;
final class PortSelector {
    private static final Pattern HDMI=Pattern.compile("(?i)HDMI\\s*[-_:]?\\s*(\\d+)");
    static class Input {
        final String id, label, custom; final boolean hidden;
        Input(String id,String label,String custom,boolean hidden){this.id=id;this.label=label;this.custom=custom;this.hidden=hidden;}
    }
    static int port(String s) {
        Matcher m=HDMI.matcher(s==null?"":s);
        return m.find()?Integer.parseInt(m.group(1)):-1;
    }
    static final String SONY_PS5="com.sony.dtv.tvinput.external/.ExternalTvInputService/HDMI300004";
    // Try the exact CEC device confirmed on the owner's BRAVIA even in standby.
    static List<String> launchOrder(List<Input> inputs) {
        List<String> order=new ArrayList<>();
        order.add(SONY_PS5);
        String fallback=choose(inputs);
        if(fallback!=null && !order.contains(fallback))order.add(fallback);
        return order;
    }
    static String choose(List<Input> inputs) {
        List<Input> matches=new ArrayList<>();
        for(Input i:inputs){
            int p=port(i.label), c=port(i.custom);
            if(p==3 || (p<0 && c==3)) matches.add(i);
        }
        if(matches.size()==1)return matches.get(0).id;
        String visible=null;
        for(Input i:matches)if(!i.hidden){if(visible!=null)return null;visible=i.id;}
        return visible;
    }
}
