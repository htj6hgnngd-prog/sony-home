package local.sony.home;
import java.time.Instant;
import java.time.ZoneId;
final class ThemeSchedule {
 private static final ZoneId MOSCOW=ZoneId.of("Europe/Moscow");
 static boolean isNight(Instant now){int hour=now.atZone(MOSCOW).getHour();return hour>=18||hour<6;}
}
