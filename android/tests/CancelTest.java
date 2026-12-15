package dev.pico.assistant;

import java.time.LocalTime;
import static dev.pico.assistant.CancelRequest.Target.*;

public class CancelTest {
    private static int checks;

    private static CancelRequest expect(String text, CancelRequest.Target target) {
        CancelRequest r = CancelRequest.parse(text);
        if ((r == null ? null : r.target) != target) throw new AssertionError(text);
        checks++;
        return r;
    }

    private static void time(String text, int h, int m) {
        if (!LocalTime.of(h, m).equals(expect(text, ALARM).time)) throw new AssertionError(text);
    }

    public static void main(String[] args) {
        for (String s : new String[]{"Remove my timer.", "Stop the timer!", "timer cancel karo",
                "Hey Pico, can you please delete the timer?", "Cancel timer", "clear my timer",
                "turn off the timer", "Timer band kar do", "टाइमर बंद करो", "timer hata do"}) {
            if (expect(s, TIMER).seconds != 0) throw new AssertionError(s);
        }
        for (String s : new String[]{"cancel my 10-second timer", "remove timer for ten seconds",
                "10 second ka timer cancel kar do"}) {
            if (expect(s, TIMER).seconds != 10) throw new AssertionError(s);
        }
        for (String s : new String[]{"alarm band karo", "cancel alarm", "remove the alarm",
                "please dismiss my alarm", "अलार्म बंद कर दो", "switch off my alarm"}) {
            if (expect(s, ALARM).time != null) throw new AssertionError(s);
        }
        time("Cancel the 7 AM alarm.", 7, 0);
        time("Delete my alarm for 7:30 p.m.", 19, 30);
        time("please turn off my alarm at 12 PM", 12, 0);
        time("Cancel midnight alarm", 0, 0);
        time("Cancel the 12 AM alarm", 0, 0);
        time("Remove my alarm for 18:20", 18, 20);
        time("7 am ka alarm band karo", 7, 0);
        time("Dismiss my alarm at seven AM", 7, 0);
        expect("cancel my next alarm", NEXT_ALARM);
        expect("show my alarms", SHOW_ALARMS);
        for (String s : new String[]{"remove one", "stop it", "cancel all alarms", "delete my 7 alarm",
                "remove timer and alarm", "cancel alarm for 27:20", "cancel my 10 second timer for 20 seconds",
                "cancel alarm for 5 pm and 6 pm", "cancel my timer if I leave", "timer mat band karo",
                "stop timer tomorrow", "cancel my 7:77 PM alarm"}) expect(s, CLARIFY);
        for (String s : new String[]{"do not cancel my timer", "don't cancel alarm", "never stop the timer",
                "What is an alarm?", "set alarm for 7 am", "start ten second timer", "cancel my order",
                "How do I cancel my alarm?", "What's the time?", "open Clock"}) expect(s, null);
        System.out.println(checks + " cancellation checks passed.");
    }
}
