package dev.pico.assistant;

import java.time.ZonedDateTime;
import java.util.Objects;

/** Standalone checks for offline reminder and calendar time parsing. */
public final class LocalWhenTest {
    public static void main(String[] args) {
        ZonedDateTime now = ZonedDateTime.parse("2026-12-15T19:30+05:30[Asia/Kolkata]");
        check("in five minutes", now, now.plusMinutes(5));
        check("in 2 days", now, now.plusDays(2));
        check("tomorrow at 7 p.m.", now, now.plusDays(1).withHour(19).withMinute(0));
        check("2026-12-16T19:05", now, now.plusDays(1).withMinute(5));
        check("2026-12-16 19:05", now, now.plusDays(1).withMinute(5));
        check("at 7 PM", now, now.plusDays(1).withMinute(0));
        check("today at 7 PM", now, null);
        check("tomorrow at 7", now, null);
        check("tomorrow at 24:00", now, null);
        check("in 0 minutes", now, null);
        check("2026-02-30T19:00", now, null);
        ZonedDateTime beforeGap = ZonedDateTime.parse("2026-03-07T12:00-05:00[America/New_York]");
        check("tomorrow at 2:30 AM", beforeGap, null);
        System.out.println("12 local time checks passed.");
    }

    private static void check(String input, ZonedDateTime now, ZonedDateTime expected) {
        ZonedDateTime actual = LocalWhen.parse(input, now);
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(input + ": expected " + expected + ", got " + actual);
        }
    }
}
