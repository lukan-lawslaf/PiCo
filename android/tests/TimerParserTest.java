import dev.pico.assistant.TimerParser;

/** Standalone parser checks runnable with javac and java. */
public final class TimerParserTest {
    private static int checked;
    private static int failures;

    public static void main(String[] args) {
        expect("ten seconds", 10);
        expect("ten seconds.", 10);
        expect("Ten second timer please.", 10);
        expect("10-second timer", 10);
        expect("Start diamond of ten seconds.", -1);
        expect("Timor of ten seconds.", -1);
        expect("Set ten second timer.", 10);
        expect("दो मिनट", 120);
        expect("set a timer for 10 seconds", 10);
        expect("Set the timer of 10 sec.", 10);
        expect("Set a timer for ten seconds.", 10);
        expect("10 second ka timer lagao", 10);
        expect("Please put on a timer for 10 seconds", 10);
        expect("Can you put a timer on for 10 seconds please?", 10);
        expect("Pico, please start a 1.5-minute timer.", 90);
        expect("Please set a timer, five seconds", 5);
        expect("Set a timer for 1 minute and 5 seconds", 65);
        expect("Set a timer for 30 seconds, and one minute", 90);
        expect("Set a timer for one hour, two minutes and three seconds", 3723);
        expect("set timer for 1m30s", 90);
        expect("set timer for 1m,30s", 90);
        expect("set a timer for sixty-five seconds", 65);
        expect("set a timer for one hundred and five seconds", 105);
        expect("set a timer for 1,000 seconds", 1000);
        expect("set a timer for half an hour", 1800);
        expect("Set an hour timer", 3600);
        expect("Set a minute timer", 60);
        expect("set a timer for .5 minutes", 30);
        expect("set a timer for 24 hours", 86400);
        expect("set a timer for 86400 seconds", 86400);
        expect("timer 10 seconds", 10);
        expect("Mujhe do minute aur panch second ka timer laga do", 125);
        expect("timer lagao dus second ka", 10);
        expect("दस सेकंड का टाइमर लगाओ।", 10);
        expect("कृपया १० सेकंड का टाइमर लगा दो।", 10);
        expect("दो मिनट और पाँच सेकंड का टाइमर सेट करो।", 125);
        expect("टाइमर १० सेकंड के लिए सेट कर दो।", 10);
        expect("डेढ़ मिनट का टाइमर लगाओ।", 90);
        expect("आधे घंटे का टाइमर लगा दो।", 1800);
        expect("टाइमर ５ मिनट के लिए लगाइए।", 300);

        expect("Timer", 0);
        expect("Timer lagao", 0);
        expect("टाइमर लगाओ।", 0);
        expect("set a timer for", 0);
        expect("set a timer for 10", 0);
        expect("set a timer for 24 hours and 1 second", 0);
        expect("set a timer for 0 seconds", 0);
        expect("set a timer for 0.5 seconds", 0);
        expect("set a timer for -10 seconds", 0);
        expect("set a timer for negative 10 seconds", 0);
        expect("set a timer for 1 / 2 minutes", 0);
        expect("set a timer for 5-10 seconds", 0);
        expect("set a timer for 5 or 10 seconds", 0);
        expect("set a timer for 5 seconds or 10 seconds", 0);
        expect("set a timer for 5 seconds and 10 seconds", 0);
        expect("set a 10 second timer and 20 second timer", 0);
        expect("set a 10 second timer for 20 seconds", 0);

        expect(null, -1);
        expect("Hello", -1);
        expect("timer settings", -1);
        expect("ten seconds left", -1);
        expect("ten seconds or twenty seconds", -1);
        expect("ten seconds until dinner", -1);
        expect("What is a 10 second timer?", -1);
        expect("How do I set a 10 second timer?", -1);
        expect("Can I set a 10 second timer?", -1);
        expect("Cancel my 10 second timer", -1);
        expect("Don't set a 10 second timer", -1);
        expect("Set a timer for 10 seconds if I tell you to", -1);
        expect("Timer 5 seconds left", -1);
        expect("10 second ka timer mat lagao", -1);
        expect("टाइमर मत लगाओ।", -1);
        expect("टाइमर कैसे लगाऊँ?", -1);

        if (failures != 0) {
            throw new AssertionError(failures + " of " + checked + " timer parser cases failed");
        }
        System.out.println(checked + " Android timer parser cases passed.");
    }

    private static void expect(String input, int expected) {
        int actual = TimerParser.seconds(input);
        if (actual != expected) {
            failures++;
            System.err.printf("'%s' expected %d but got %d%n", input, expected, actual);
        }
        checked++;
    }
}
