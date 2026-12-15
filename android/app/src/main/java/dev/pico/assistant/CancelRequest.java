package dev.pico.assistant;

import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parse one explicit cancellation before either timer creation or chat. */
final class CancelRequest {
    enum Target { TIMER, ALARM, NEXT_ALARM, SHOW_ALARMS, CLARIFY }

    final Target target;
    final int seconds;
    final LocalTime time;

    private CancelRequest(Target target, int seconds, LocalTime time) {
        this.target = target;
        this.seconds = seconds;
        this.time = time;
    }

    private static final Pattern PREFIX = Pattern.compile("^(?:(?:hey )?pico[, ]+)?"
            + "(?:please[, ]+)?(?:(?:can|could|would|will) you )?(?:please[, ]+|kripya )?");
    private static final Pattern ENGLISH = Pattern.compile(
            "(?:cancel|remove|delete|stop|clear|end|disable|dismiss|turn off|switch off|unset) (.+)");
    private static final Pattern HINDI = Pattern.compile(
            "(.+?) (?:(?:cancel|remove|delete|stop|band|off) (?:karo|kar do|kar de|kar dijiye|kijiye)|hata do|hatao)");
    private static final Pattern SUBJECT = Pattern.compile(
            "(?:(.+?) )?(timer|alarm)(?: (?:for|of|at) (.+))?");
    private static final List<String> HOUR_WORDS = Arrays.asList(
            "zero", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine", "ten", "eleven", "twelve");
    private static final Pattern ALARM_TIME = Pattern.compile("([0-9]{1,2}|" + String.join("|", HOUR_WORDS)
            + ")(?::([0-9]{2}))?(?:\\s*([ap])\\.?\\s*m\\.?)?");

    static CancelRequest parse(String command) {
        String text = PREFIX.matcher(TimerParser.normalize(command)).replaceFirst("");
        if (text.matches("(?:show|manage|view|open) (?:(?:my|the) )?alarms?"))
            return new CancelRequest(Target.SHOW_ALARMS, 0, null);
        Matcher verb = ENGLISH.matcher(text);
        if (!verb.matches()) {
            verb = HINDI.matcher(text);
            if (!verb.matches()) return null;
        }
        String object = verb.group(1).replaceFirst("^(?:the|my|this|that|an?|mera|mere) ", "");
        CancelRequest clarify = new CancelRequest(Target.CLARIFY, 0, null);
        if (object.matches("it|one|that|this")) return clarify;
        Matcher match = SUBJECT.matcher(object);
        if (!match.matches()) {
            return object.matches(".*\\b(?:timers?|alarms?)\\b.*") ? clarify : null;
        }
        if (match.group(1) != null && match.group(3) != null) return clarify;
        String detail = match.group(1) != null ? match.group(1) : match.group(3);
        if ("timer".equals(match.group(2))) {
            if (detail == null || detail.matches("running|active|current|pico"))
                return new CancelRequest(Target.TIMER, 0, null);
            int seconds = TimerParser.durationSeconds(detail.replaceFirst(" (ka|ki)$", ""));
            return seconds > 0 ? new CancelRequest(Target.TIMER, seconds, null) : clarify;
        }
        if (detail == null) return new CancelRequest(Target.ALARM, 0, null);
        if ("next".equals(detail)) return new CancelRequest(Target.NEXT_ALARM, 0, null);
        LocalTime time = alarmTime(detail.replaceFirst(" (ka|ki)$", ""));
        return time == null ? clarify : new CancelRequest(Target.ALARM, 0, time);
    }

    static LocalTime alarmTime(String text) {
        if (text == null) {
            return null;
        }
        if (text.equalsIgnoreCase("noon")) {
            return LocalTime.NOON;
        }
        if (text.equalsIgnoreCase("midnight")) {
            return LocalTime.MIDNIGHT;
        }
        Matcher match = ALARM_TIME.matcher(text.toLowerCase(Locale.ROOT));
        if (!match.matches()) {
            return null;
        }
        String hours = match.group(1);
        boolean numeric = Character.isDigit(hours.charAt(0));
        int hour = numeric ? Integer.parseInt(hours) : HOUR_WORDS.indexOf(hours.toLowerCase(Locale.ROOT));
        String minutes = match.group(2);
        int minute = minutes == null ? 0 : Integer.parseInt(minutes);
        String meridiem = match.group(3);
        if (hour > 23 || minute > 59) {
            return null;
        }
        if (meridiem != null) {
            if (hour == 0 || hour > 12) {
                return null;
            }
            hour = hour % 12 + (meridiem.equalsIgnoreCase("p") ? 12 : 0);
        } else if (!numeric || minutes == null || (hour <= 12 && !hours.startsWith("0"))) {
            // An unqualified 7:30 can mean either morning or evening.
            return null;
        }
        return LocalTime.of(hour, minute);
    }
}
