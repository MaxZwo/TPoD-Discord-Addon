package de.maxzwo.tpoddiscord;
import java.time.*;import java.util.*;
final class SmpSupportHours {
 static final List<String> LINES=List.of("Montag: 17:00 – 21:00 Uhr","Dienstag: 17:00 – 21:00 Uhr","Mittwoch: 17:00 – 21:00 Uhr","Donnerstag: 17:00 – 21:00 Uhr","Freitag: 17:00 – 22:00 Uhr","Samstag: 12:00 – 22:00 Uhr","Sonntag: 12:00 – 21:00 Uhr");
 static boolean open(ZonedDateTime instant){var now=instant.withZoneSameInstant(ZoneId.of("Europe/Berlin"));int day=now.getDayOfWeek().getValue();LocalTime t=now.toLocalTime(),start=LocalTime.of(day>=6?12:17,0),end=LocalTime.of(day==5||day==6?22:21,0);return !t.isBefore(start)&&t.isBefore(end);}
 static String name(boolean open){return (open?"🔓":"🔒")+"warte-auf-hilfe";}
}
