package local.sony.home;
import java.util.*;
public class MaintenanceTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  HistoryRefreshGate gate=new HistoryRefreshGate();
  check(gate.begin());check(!gate.begin());check(!gate.begin());check(gate.finish());check(gate.begin());check(!gate.finish());
  check(gate.begin());gate.cancelPending();check(!gate.finish());
  Set<String> a=new HashSet<>(Arrays.asList("a","b")),b=new HashSet<>(Arrays.asList("b"));
  check(CleanupReport.noLongerVisible(a,b)==1);
  check(CleanupReport.noLongerVisible(a,null)==-1);
  check(CleanupReport.noLongerVisible(Collections.emptySet(),b)==-1);
  check(CleanupReport.message(2,a,b,100*1048576L,130*1048576L).contains("100 → 130"));
  check(CleanupReport.message(2,null,null,100*1048576L,90*1048576L).contains("не подтверждено"));
  check(CleanupReport.message(0,a,b,100,100).contains("нечего"));
  ContinueRow.Item first=new ContinueRow.Item("a","u","title","art",1,10,100);
  ContinueRow.Item same=new ContinueRow.Item("a","u","title","art",1,10,100);
  ContinueRow.Item progress=new ContinueRow.Item("a","u","title","art",1,20,100);
  check(ContinueRow.sameContents(Arrays.asList(first),Arrays.asList(same)));
  check(!ContinueRow.sameContents(Arrays.asList(first),Arrays.asList(progress)));
  check(!ContinueRow.sameContents(Arrays.asList(first),Collections.emptyList()));
  System.out.println("Maintenance tests passed");
 }
}
