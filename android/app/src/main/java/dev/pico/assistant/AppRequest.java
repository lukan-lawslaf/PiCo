package dev.pico.assistant;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local app name matching. Only unique exact matches and known aliases may auto-open. */
final class AppRequest {
    static final int SUGGEST = 10;
    static final int NONE = 100;
    private static final Pattern OPEN = Pattern.compile(
            "^(?:(?:hey )?pico[, ]+)?(?:please,? )?(?:(?:can|could|would|will) you (?:please )?)?"
            + "(?:open|launch|start) (.+)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern HINDI = Pattern.compile(
            "^(.+?) (?:kholo|khol do|open karo|खोलो|खोल दो)[.!?]*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern MORE = Pattern.compile(
            "(?:\\s*,?\\s+(?:and(?: then)?|then|aur|और|&)\\s+|,\\s*)"
            + "(?:send|message|msg|text|call|dial|share|play|search|open|start|write|tell|chat|type|forward|reply|post|delete|make)\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CLEAN = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]");
    private static final Pattern UNSAFE = Pattern.compile(
            "\\b(?:don't|dont|not|never|mat|nahi|if|unless|instead|except|मत|नहीं)\\b",Pattern.CASE_INSENSITIVE);
    final String name;
    final boolean extraAction;
    private final String key;

    private AppRequest(String name, boolean extraAction) {
        this.name = name;
        this.extraAction = extraAction;
        key = normalize(name);
    }

    static AppRequest parse(String command) {
        String clean = command.trim().replace('’','\'').replaceAll("\\s+"," ");
        if (UNSAFE.matcher(clean).find()) return null;
        Matcher open = OPEN.matcher(clean);
        if (!open.matches()) {
            open = HINDI.matcher(clean);
            if (!open.matches()) return null;
        }
        String name = open.group(1);
        Matcher more = MORE.matcher(name);
        boolean extra = more.find();
        if (extra) name = name.substring(0,more.start()).trim();
        name = name.replaceFirst("(?i)(?:,? please)?[.!?।]+$|(?i),? please$", "").trim();
        if (normalize(name).isEmpty()) return null;
        return new AppRequest(name, extra);
    }

    private static String normalize(String text) {
        return CLEAN.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private String aliasPackage() {
        switch(key) {
            case "clashroyal": case "clashroyale": case "clashroyle": case "clashroyel":
                return "com.supercell.clashroyale";
            case "whatsapp": case "whatsap": case "whatsup": case "watsapp":
                return "com.whatsapp";
            case "clashofclans": case "coc": return "com.supercell.clashofclans";
            case "googlechrome": case "chrome": return "com.android.chrome";
            case "youtube": case "yt": return "com.google.android.youtube";
            case "insta": case "instagram": return "com.instagram.android";
            default: return "";
        }
    }

    int score(String label, String packageName) {
        if (!packageName.isEmpty() && packageName.equals(aliasPackage())) return 0;
        if (name.equalsIgnoreCase(label)) return 1;
        String actual = normalize(label);
        if (actual.isEmpty()) return NONE;
        if (key.equals(actual)) return 2;
        if (key.equals(actual+"app") || key.equals("the"+actual+"app")) return 3;
        if (key.length()<3 || actual.length()<3) return NONE;
        if (actual.startsWith(key)) return SUGGEST;
        if (key.length()>=4 && actual.contains(key)) return SUGGEST+2;
        if (key.length()<4 || key.length()>64) return NONE;
        int max = key.length()<8 ? 1 : 2;
        if (Math.abs(key.length()-actual.length())>max) return NONE;
        int difference = distance(key,actual);
        return difference<=max ? SUGGEST+difference : NONE;
    }

    private static int distance(String a,String b) {
        int[] row=new int[b.length()+1];
        for(int j=0;j<row.length;j++) row[j]=j;
        for(int i=1;i<=a.length();i++) {
            int corner=row[0];
            row[0]=i;
            for(int j=1;j<row.length;j++) {
                int old=row[j];
                row[j]=Math.min(Math.min(row[j-1],old)+1,corner+(a.charAt(i-1)==b.charAt(j-1)?0:1));
                corner=old;
            }
        }
        return row[b.length()];
    }
}
