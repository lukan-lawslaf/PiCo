package dev.pico.assistant;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Intent dates use device local time unless the user asks for a relative duration. */
final class LocalWhen {
    private static final Pattern CLOCK = Pattern.compile(
            "^(?:(today|tomorrow) )?(?:at )?(\\d{1,2})(?::(\\d{2}))? *(am|pm)?$");
    private static final Pattern DAYS = Pattern.compile("^(\\d{1,5}) days?$");
    private static final DateTimeFormatter DISPLAY =
            DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT);

    private LocalWhen() {}

    static ZonedDateTime parse(String input, ZonedDateTime now) {
        String text = TimerParser.normalize(input);
        if (text.startsWith("in ")) {
            String duration = text.substring(3);
            int seconds = TimerParser.durationSeconds(duration);
            if (seconds > 0) return now.plusSeconds(seconds);
            Matcher days = DAYS.matcher(duration);
            return days.matches() && Integer.parseInt(days.group(1)) > 0
                    ? now.plusDays(Integer.parseInt(days.group(1))) : null;
        }

        try {
            LocalDateTime local = LocalDateTime.parse(text.replace(' ', 'T').replace('t', 'T'));
            return futureOccurrence(local, now);
        } catch (DateTimeParseException ignored) {
            // Try spoken clock time below.
        }
        Matcher clock = CLOCK.matcher(text.replaceFirst("([ap])\\. *m$", "$1m"));
        if (!clock.matches()) return null;
        int hour = Integer.parseInt(clock.group(2));
        int minute = clock.group(3) == null ? 0 : Integer.parseInt(clock.group(3));
        String halfDay = clock.group(4);
        if (halfDay != null) {
            if (hour < 1 || hour > 12) return null;
            hour = hour % 12 + ("pm".equals(halfDay) ? 12 : 0);
        } else if (clock.group(3) == null || hour > 23) {
            return null;
        }
        if (minute > 59) return null;
        String day = clock.group(1);
        LocalDate date = now.toLocalDate();
        if ("tomorrow".equals(day)) date = date.plusDays(1);
        LocalDateTime local = date.atTime(LocalTime.of(hour, minute));
        ZonedDateTime result = futureOccurrence(local, now);
        if (result == null && day == null && !local.isAfter(now.toLocalDateTime())) {
            result = futureOccurrence(local.plusDays(1), now);
        }
        return result;
    }

    private static ZonedDateTime futureOccurrence(LocalDateTime local, ZonedDateTime now) {
        for (ZoneOffset offset : now.getZone().getRules().getValidOffsets(local)) {
            ZonedDateTime time = ZonedDateTime.ofStrict(local, offset, now.getZone());
            if (time.isAfter(now)) return time;
        }
        return null;
    }

    static String display(ZonedDateTime when) {
        return DISPLAY.withLocale(Locale.getDefault()).format(when);
    }
}
