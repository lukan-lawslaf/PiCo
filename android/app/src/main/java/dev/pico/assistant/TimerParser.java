package dev.pico.assistant;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses a single countdown command or duration in English or Hindi. */
public final class TimerParser {
    private static final int MAX_SECONDS = 24 * 60 * 60;
    private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{M}]+");
    private static final String UNIT = "hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s";
    private static final String POLITE = "(?:(?:hey )?pico[, ]+)?(?:please[, ]+)?"
            + "(?:(?:can|could|would|will) you )?(?:please[, ]+)?";
    private static final Pattern NON_REQUEST = Pattern.compile(
            "\\b(?:do not|don't|never|not|no|nahi|nahin|mat|if|unless|whether|pretend|imagine|"
                    + "only when|only after|as soon as|kaise|kya|kitna|kitne|kab|how|why|what|when|"
                    + "remaining|left|elapsed|to go|cancel|pause|stop|resume|restart|remove|delete|band)\\b");
    private static final Pattern ENGLISH_COMMAND = Pattern.compile("^" + POLITE
            + "(?:set(?: up)?|start|create|run|put(?: on)?|give me|i (?:want|need|would like)) "
            + "(?:me |an? (?!(?:" + UNIT + ")\\b)|the |my |another |kitchen |cooking |egg )*"
            + "(.*?)\\btimer\\b(.*)$");
    private static final Pattern HINDI_COMMAND = Pattern.compile("^" + POLITE
            + "(?:(?:mere liye|mujhe|kripya) )*(.*?)\\btimer\\b(.*?)"
            + "\\b(?:lagao|laga (?:do|de|dijiye|dijie)|lagaiye|"
            + "(?:set|start|chalu|shuru) (?:karo|kar do|kar dijiye|kijiye))\\b(.*)$");
    private static final Pattern SHORTHAND = Pattern.compile("^" + POLITE + "timer(?:$| (.*))");
    private static final Pattern TIMER = Pattern.compile("\\btimer\\b");
    private static final Pattern STARTS_WITH_CONNECTOR = Pattern.compile("^(?:for|of|to)(?: |$)");
    private static final Pattern LEADING_DURATION_WORDS = Pattern.compile("^(?:, *)?(?:on(?: |$))?"
            + "(?:(?:for(?: the next)?|of|to) )?");
    private static final Pattern TRAILING_DURATION_WORDS = Pattern.compile(" (?:ka|ki|ke|ke liye)$");
    private static final Pattern TRAILING_POLITENESS = Pattern.compile("(?:[, ]+(?:please|thanks|thank you|ji|na))?[.!?]*$");
    private static final String DECIMAL = "(?:(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]+)?|\\.[0-9]+)";
    private static final Pattern QUANTITY = Pattern.compile(DECIMAL);
    private static final Pattern DURATION_PART = Pattern.compile("(?:(" + DECIMAL + ") *-? *"
            + "|([a-z]+(?:[- ][a-z]+)*?)[ -]+)(" + UNIT + ")(?![a-z])");
    private static final Pattern SEPARATOR = Pattern.compile("(?: *, *(?:(?:and|aur) +)?| +(?:(?:and|aur) +)?|(?=[0-9]))");
    private static final Pattern HUNDREDS = Pattern.compile("(\\S+) hundred(?: (?:and )?(.+))?");

    private static final Map<String, String> HINDI = hindiAliases();
    private static final Map<String, Integer> NUMBERS = numberWords();

    private TimerParser() { }

    /** Returns seconds, 0 for a timer request needing clarification, or -1 for other input. */
    public static int seconds(String text) {
        if (text == null) {
            return -1;
        }
        String request = normalize(text);
        if (NON_REQUEST.matcher(request).find()) {
            return -1;
        }

        Matcher hindi = HINDI_COMMAND.matcher(request);
        if (hindi.matches()) {
            return singleDuration(hindi.group(1), hindi.group(2), hindi.group(3));
        }
        Matcher english = ENGLISH_COMMAND.matcher(request);
        if (english.matches()) {
            return singleDuration(english.group(1), english.group(2));
        }
        Matcher shorthand = SHORTHAND.matcher(request);
        if (shorthand.matches()) {
            String remainder = shorthand.group(1);
            if (remainder == null || STARTS_WITH_CONNECTOR.matcher(remainder).lookingAt()
                    || QUANTITY.matcher(remainder).lookingAt() || DURATION_PART.matcher(remainder).lookingAt()) {
                return singleDuration(remainder);
            }
        }
        if (request.endsWith(" timer")) {
            request = request.substring(0, request.length() - " timer".length());
        }
        int standaloneDuration = durationSeconds(request);
        return standaloneDuration == 0 ? -1 : standaloneDuration;
    }

    private static int singleDuration(String... phrases) {
        String duration = null;
        for (String phrase : phrases) {
            if (phrase == null) {
                continue;
            }
            String candidate = LEADING_DURATION_WORDS.matcher(phrase.trim()).replaceFirst("");
            candidate = TRAILING_DURATION_WORDS.matcher(candidate).replaceFirst("").trim();
            if (candidate.isEmpty()) {
                continue;
            }
            if (duration != null || TIMER.matcher(candidate).find()) {
                return 0;
            }
            duration = candidate;
        }
        return duration == null ? 0 : durationSeconds(duration);
    }

    static int durationSeconds(String duration) {
        // Three unit components with ordinary number words fit comfortably within this length.
        if (duration.length() > 256) {
            return 0;
        }
        Matcher part = DURATION_PART.matcher(duration);
        Matcher separator = SEPARATOR.matcher(duration);
        Set<Integer> seenUnits = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        int position = 0;
        while (position < duration.length()) {
            if (!part.region(position, duration.length()).lookingAt()) {
                return 0;
            }
            BigDecimal amount = amount(part.group(1) == null ? part.group(2) : part.group(1));
            char unit = part.group(3).charAt(0);
            int multiplier = unit == 'h' ? 3600 : unit == 'm' ? 60 : 1;
            if (amount == null || !seenUnits.add(multiplier)) {
                return 0;
            }
            total = total.add(amount.multiply(BigDecimal.valueOf(multiplier)));
            position = part.end();
            if (position < duration.length()) {
                if (!separator.region(position, duration.length()).lookingAt() || separator.end() == duration.length()) {
                    return 0;
                }
                position = separator.end();
            }
        }
        if (total.signum() <= 0 || total.compareTo(BigDecimal.valueOf(MAX_SECONDS)) > 0
                || total.stripTrailingZeros().scale() > 0) {
            return 0;
        }
        return total.intValueExact();
    }

    private static BigDecimal amount(String text) {
        if (QUANTITY.matcher(text).matches()) {
            return new BigDecimal(text.replace(",", ""));
        }
        String words = text.replace('-', ' ');
        switch (words) {
            case "half": case "half a": case "half an": case "aadha": case "adha":
                return new BigDecimal("0.5");
            case "a quarter": case "quarter": case "a quarter of a": case "a quarter of an":
                return new BigDecimal("0.25");
            case "one and a half": case "dedh": case "derh":
                return new BigDecimal("1.5");
            case "two and a half": case "dhai":
                return new BigDecimal("2.5");
            default:
                break;
        }
        Matcher hundreds = HUNDREDS.matcher(words);
        if (hundreds.matches()) {
            Integer count = NUMBERS.get(hundreds.group(1));
            Integer rest = hundreds.group(2) == null ? Integer.valueOf(0) : underHundred(hundreds.group(2));
            return count != null && count > 0 && count < 10 && rest != null
                    ? BigDecimal.valueOf(count * 100 + rest) : null;
        }
        Integer number = underHundred(words);
        return number == null ? null : BigDecimal.valueOf(number);
    }

    private static Integer underHundred(String words) {
        Integer exact = NUMBERS.get(words);
        if (exact != null) {
            return exact;
        }
        String[] pair = words.split(" ");
        if (pair.length != 2) {
            return null;
        }
        Integer tens = NUMBERS.get(pair[0]);
        Integer ones = NUMBERS.get(pair[1]);
        return tens != null && tens >= 20 && tens % 10 == 0 && ones != null && ones > 0 && ones < 10
                ? tens + ones : null;
    }

    static String normalize(String text) {
        String lower = Normalizer.normalize(text, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace('’', '\'').replace('।', '.').replace('॥', '.');
        StringBuilder digits = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char character = lower.charAt(i);
            int digit = Character.digit(character, 10);
            digits.append(digit < 0 ? character : (char) ('0' + digit));
        }
        Matcher word = WORD.matcher(digits);
        StringBuffer translated = new StringBuffer();
        while (word.find()) {
            String alias = HINDI.get(word.group());
            if (alias != null) {
                word.appendReplacement(translated, alias);
            }
        }
        word.appendTail(translated);
        String compact = translated.toString().replaceAll("[\\s\\p{Z}]+", " ").trim();
        return TRAILING_POLITENESS.matcher(compact).replaceFirst("").trim();
    }

    private static Map<String, Integer> numberWords() {
        Map<String, Integer> numbers = new HashMap<>();
        String[] english = ("zero one two three four five six seven eight nine ten eleven twelve thirteen "
                + "fourteen fifteen sixteen seventeen eighteen nineteen twenty").split(" ");
        String[] hindi = ("shunya ek do teen char panch chhah saat aath nau das gyarah barah terah "
                + "chaudah pandrah solah satrah atharah unnis bees").split(" ");
        for (int value = 0; value < english.length; value++) {
            numbers.put(english[value], value);
            numbers.put(hindi[value], value);
        }
        String[] tens = "thirty forty fifty sixty seventy eighty ninety".split(" ");
        String[] hindiTens = "tees chalis pachas saath sattar assi nabbe".split(" ");
        for (int i = 0; i < tens.length; i++) {
            numbers.put(tens[i], (i + 3) * 10);
            numbers.put(hindiTens[i], (i + 3) * 10);
        }
        numbers.put("a", 1);
        numbers.put("an", 1);
        numbers.put("chaar", 4);
        numbers.put("paanch", 5);
        numbers.put("chhe", 6);
        numbers.put("naw", 9);
        numbers.put("dus", 10);
        numbers.put("bis", 20);
        numbers.put("chaalis", 40);
        numbers.put("pachaas", 50);
        numbers.put("sau", 100);
        return numbers;
    }

    private static Map<String, String> hindiAliases() {
        Map<String, String> aliases = new HashMap<>();
        String[] devanagari = ("शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस "
                + "तीस चालीस पचास साठ सत्तर अस्सी नब्बे सौ").split(" ");
        String[] roman = ("shunya ek do teen char panch chhah saat aath nau das gyarah barah terah chaudah pandrah solah "
                + "satrah atharah unnis bees tees chalis pachas saath sattar assi nabbe sau").split(" ");
        for (int i = 0; i < devanagari.length; i++) {
            aliases.put(devanagari[i], roman[i]);
        }
        alias(aliases, "panch", "पांच");
        alias(aliases, "timer", "टाइमर", "टायमर");
        alias(aliases, "alarm", "अलार्म");
        alias(aliases, "cancel", "कैंसल", "कैंसिल");
        alias(aliases, "seconds", "सेकंड", "सेकण्ड", "सेकेंड", "सेकन्ड", "सेकन्ड्स");
        alias(aliases, "minutes", "मिनट", "मिनिट");
        alias(aliases, "hours", "घंटा", "घंटे", "घण्टा", "घण्टे", "ghanta", "ghante");
        alias(aliases, "aadha", "आधा", "आधे", "aadhe");
        alias(aliases, "dedh", "डेढ़");
        alias(aliases, "dhai", "ढाई");
        alias(aliases, "ka", "का");
        alias(aliases, "ki", "की");
        alias(aliases, "ke", "के");
        alias(aliases, "liye", "लिए", "लिये");
        alias(aliases, "aur", "और");
        alias(aliases, "kripya", "कृपया");
        alias(aliases, "mere", "मेरे");
        alias(aliases, "mujhe", "मुझे");
        alias(aliases, "lagao", "लगाओ", "लगाएँ", "लगाएं", "लगाना");
        alias(aliases, "laga", "लगा");
        alias(aliases, "lagaiye", "लगाइए", "लगाइये", "लगाईये");
        alias(aliases, "de", "दे", "दें");
        alias(aliases, "dijiye", "दीजिए", "दीजिये");
        alias(aliases, "kar", "कर");
        alias(aliases, "karo", "करो", "करें", "करिए");
        alias(aliases, "kijiye", "कीजिए", "कीजिये");
        alias(aliases, "set", "सेट");
        alias(aliases, "start", "स्टार्ट");
        alias(aliases, "chalu", "चालू");
        alias(aliases, "shuru", "शुरू");
        alias(aliases, "band", "बंद", "रोक", "रोको");
        alias(aliases, "nahi", "नहीं", "नही");
        alias(aliases, "mat", "मत");
        alias(aliases, "if", "अगर", "यदि");
        alias(aliases, "kaise", "कैसे");
        alias(aliases, "kya", "क्या");
        alias(aliases, "kab", "कब");
        alias(aliases, "kitna", "कितना", "कितनी");
        alias(aliases, "kitne", "कितने");
        alias(aliases, "remaining", "बाकी", "बचा");
        alias(aliases, "ji", "जी");
        alias(aliases, "na", "ना");
        return aliases;
    }

    private static void alias(Map<String, String> aliases, String canonical, String... forms) {
        for (String form : forms) {
            aliases.put(Normalizer.normalize(form, Normalizer.Form.NFKC), canonical);
        }
    }
}
