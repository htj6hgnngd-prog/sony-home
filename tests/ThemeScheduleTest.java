package local.sony.home;
import java.time.Instant;
public class ThemeScheduleTest {
 static void expect(String timestamp,boolean night){if(ThemeSchedule.isNight(Instant.parse(timestamp))!=night)throw new AssertionError(timestamp);}
 public static void main(String[] args){
  expect("2026-11-30T02:59:59Z",true);expect("2026-11-30T03:00:00Z",false);
  expect("2026-11-30T14:59:59Z",false);expect("2026-11-30T15:00:00Z",true);
  expect("2026-11-30T21:00:00Z",true);expect("2027-07-01T15:00:00Z",true);
  System.out.println("Six Moscow schedule checks passed");
 }
}
