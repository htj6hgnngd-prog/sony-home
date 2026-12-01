package local.sony.ps5shortcut;
import java.util.*;
class PortSelectorTest {
    static PortSelector.Input in(String id,String label,String custom,boolean hidden){return new PortSelector.Input(id,label,custom,hidden);}
    static void eq(String expected,String got){if(!Objects.equals(expected,got))throw new AssertionError("Expected "+expected+" got "+got);}
    public static void main(String[] args){
        eq("HW4",PortSelector.choose(Arrays.asList(in("HW3","HDMI 2","",false),in("HW4","HDMI 3","PlayStation 5",false),in("HW5","HDMI 4","",false))));
        eq("HW11",PortSelector.choose(Arrays.asList(in("HW11","HDMI3 (ARC)","",false))));
        eq("HW11",PortSelector.choose(Arrays.asList(in("HW4","HDMI 3","",true),in("HW11","HDMI 3","",false))));
        eq(null,PortSelector.choose(Arrays.asList(in("HW3","HDMI 2","HDMI 3",false))));
        eq(null,PortSelector.choose(Arrays.asList(in("HW3","HDMI 30","",false))));
        eq(null,PortSelector.choose(Arrays.asList(in("HW4","HDMI 3","",false),in("HW11","HDMI 3","",false))));
        eq("custom",PortSelector.choose(Arrays.asList(in("custom","External input","HDMI 3",false))));
        eq(null,PortSelector.choose(Collections.emptyList()));
        String confirmed="com.sony.dtv.tvinput.external/.ExternalTvInputService/HDMI300004";
        List<String> standby=PortSelector.launchOrder(Collections.emptyList());
        if(!standby.equals(Collections.singletonList(confirmed)))throw new AssertionError(standby);
        List<String> fallback=PortSelector.launchOrder(Arrays.asList(in("HW4","HDMI 3","",false)));
        if(!fallback.equals(Arrays.asList(confirmed,"HW4")))throw new AssertionError(fallback);
        System.out.println("HDMI 3 selection and confirmed CEC device priority: all 10 checks passed");
    }
}
