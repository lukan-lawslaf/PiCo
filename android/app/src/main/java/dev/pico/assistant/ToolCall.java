package dev.pico.assistant;

import org.json.JSONException;
import org.json.JSONObject;
import java.time.LocalTime;
import java.util.Iterator;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Independent evidence from the *original* request. Never run a model-generated argument directly. */
final class ToolCall {
    final String name, prompt;
    final JSONObject args = new JSONObject();

    private ToolCall(String name, String prompt, Object... pairs) {
        this.name = name;
        this.prompt = prompt;
        try {
            for (int i=0; i<pairs.length; i+=2) args.put((String)pairs[i], pairs[i+1]);
        } catch (JSONException e) { throw new IllegalArgumentException(e); }
    }

    static ToolCall ask(String question) { return new ToolCall("", question); }

    boolean argumentsIn(String original) {
        String text=original.toLowerCase(Locale.ROOT);
        for (Iterator<String> keys=args.keys(); keys.hasNext();) {
            String key=keys.next();
            String slot=String.valueOf(args.opt(key)).toLowerCase(Locale.ROOT);
            if (slot.isEmpty() || !Pattern.compile("(?<![\\p{L}\\p{N}])"+Pattern.quote(slot)+"(?![\\p{L}\\p{N}])").matcher(text).find()) return false;
        }
        return true;
    }

    boolean matches(Needle.Prediction p) {
        if (!p.safe || name.isEmpty() || !name.equals(p.name) || p.args.length()!=args.length()) return false;
        for (Iterator<String> keys=args.keys(); keys.hasNext();) {
            String key=keys.next();
            Object value=args.opt(key), proposed=p.args.opt(key);
            if (value instanceof Integer) {
                if (!value.equals(proposed)) return false;
            } else if (!(proposed instanceof String) || !value.toString().equalsIgnoreCase((String)proposed)) {
                if (!"time".equals(key) || !(proposed instanceof String)) return false;
                LocalTime t=CancelRequest.alarmTime(value.toString());
                if (t==null || !t.equals(CancelRequest.alarmTime((String)proposed))) return false;
            }
        }
        return true;
    }

    private static Matcher match(String text, String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(text);
    }

    static String clean(String raw) {
        return raw.trim().replace('’','\'').replaceAll("\\s+"," ")
                .replaceFirst("(?i)^(?:(?:hey )?pico[, ]+)?(?:please[, ]+)?(?:(?:can|could|would|will) you (?:please )?)?","")
                .replaceFirst("(?i)(?:,? please)?[.!?।]*$","").trim();
    }

    static boolean blocked(String raw) {
        return match(raw,".*(?:\\b(?:don't|dont|do not|never|not|mat|nahi|nahin|unless|if|instead|except|pretend|imagine)\\b|मत |नहीं ).*").matches();
    }

    static ToolCall evidence(String raw) {
        String q=clean(raw);
        String low=q.toLowerCase(Locale.ROOT);
        Matcher m;
        // Literal payloads aren't instructions. Preserve case and punctuation.
        String literal=raw.trim().replaceFirst("(?i)^(?:(?:hey )?pico[, ]+)?(?:please[, ]+)?(?:(?:can|could|would|will) you (?:please )?)?","");
        m=match(literal,"(?:create (?:a )?note|save (?:a )?note|take (?:a )?note|note down|note)(?: that)?[ :]+(.+)");
        if (m.matches()) return new ToolCall("create_note","Create a note: "+m.group(1),"text",m.group(1));
        m=match(literal,"remember(?: that)?[ :]+(.+)");
        if (m.matches()) return new ToolCall("remember","Remember "+m.group(1),"text",m.group(1));
        m=match(literal,"(?:draft |write |send )?(?:an? )?(?:text message|text|message|sms|msg) (?:to )?(.+?)(?: saying | that |: *|, | with message )(.+)");
        if (m.matches() && !blocked(m.group(1))) return new ToolCall("draft_message","Draft a message to "+m.group(1)+" saying "+m.group(2),
                "contact",m.group(1),"text",m.group(2));
        if (blocked(q)) return null;

        CancelRequest cancel=CancelRequest.parse(raw);
        if (cancel!=null) {
            switch(cancel.target) {
                case TIMER: return new ToolCall("cancel_timer",q);
                case NEXT_ALARM: return new ToolCall("dismiss_alarm","Dismiss my next alarm","time","next");
                case ALARM: return cancel.time==null ? new ToolCall("dismiss_alarm","Dismiss my alarm")
                    : new ToolCall("dismiss_alarm","Dismiss the alarm at "+cancel.time,"time",cancel.time.toString());
                case SHOW_ALARMS: return new ToolCall("open_settings","Show alarms","section","alarms");
                default: return ask("Which one? Say “cancel timer” or “cancel my 7 AM alarm”.");
            }
        }
        if (low.matches("how much time is left(?: on (?:my |the )?timer)?|time left|timer status|check (?:my |the )?timer"))
            return new ToolCall("get_timer_status","Check timer status");
        int seconds=TimerParser.seconds(q.replaceAll("(?i)\\bcountdown(?: timer)?\\b","timer"));
        if (seconds<0 && q.toLowerCase(Locale.ROOT).contains("timer")) seconds=TimerParser.seconds(raw);
        if (seconds>0) return new ToolCall("set_timer","Set a timer for "+seconds+" seconds","seconds",seconds);
        if (seconds==0) return ask("How long should the timer run?");
        m=match(q,"(?:set|create|add) (?:me )?(?:an? |the |my )?alarm(?: (?:for |at )?(.+))?|wake me up(?: at (.+))?");
        if (m.matches()) {
            String time=m.group(1)==null?m.group(2):m.group(1);
            if (CancelRequest.alarmTime(time)==null) return ask("What time? Include AM or PM, like 7 AM.");
            return new ToolCall("set_alarm","Set an alarm for "+time,"time",time);
        }
        if (low.matches("what time is it( right now| now)?|what('s| is) the time( right now| now)?|tell me the time|current time|time"))
            return new ToolCall("get_time","What time is it?");
        if (low.matches("what day( of the week)? is it( today)?|what('s| is) (the date( today)?|today's date)|tell me the date|date|today's date"))
            return new ToolCall("get_date","What is today's date?");
        if (low.matches("(?:(?:what's|what is|check|tell me|show|get|read) )?(?:my |the |phone )?battery(?: level| status| charge| percentage| percent)?"
                + "|how much (?:battery|charge)(?: do i have| is)?(?: left| remaining)?"))
            return new ToolCall("get_battery","Check battery level");
        m=match(q,"(?:set |change |turn )?(?:(?:the|my) )?(?:media |music )?volume (?:to |at )?(\\d{1,3})\\s*(?:%|percent)?");
        if (m.matches()) {
            int value=Integer.parseInt(m.group(1));
            return value>100 ? ask("What volume from 0 to 100 percent?") :
                    new ToolCall("set_volume","Set volume to "+value+" percent","percent",value);
        }
        m=match(q,"(?:(?:turn|switch|toggle) )?(?:(on|off) )?(?:the |my )?(?:flash ?light|torch)(?: (on|off)(?: karo)?)?");
        if (m.matches()) {
            if (m.group(1)!=null && m.group(2)!=null) return ask("Flashlight on or off?");
            String state=m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):"toggle";
            return new ToolCall("toggle_flashlight","Flashlight "+state,"state",state.toLowerCase(Locale.ROOT));
        }
        m=match(q,"(?:open |show |go to )?(?:the )?(?:(.+?) )?settings(?: for (.+))?");
        if (m.matches()) {
            String section=m.group(1)!=null?m.group(1):m.group(2);
            return section==null ? new ToolCall("open_settings","Open settings") :
                    new ToolCall("open_settings","Open "+section+" settings","section",section);
        }
        m=match(q,"(?:open )?(?:whats ?app(?: chat)? (?:with |for )?|chat with )(.+?)(?: on whats ?app)?");
        if (m.matches() && !low.contains(" and ") && !low.endsWith(" chat") && !low.endsWith(" kholo"))
            return new ToolCall("open_whatsapp_chat","Open WhatsApp chat with "+m.group(1),"contact",m.group(1));
        m=match(q,"(?:call|dial|phone|find contact|look up contact|search contacts for) (.+)");
        if (m.matches() && !low.contains(" and ")) return new ToolCall(low.matches("(call|dial|phone) .*")?"dial_contact":"find_contact",q,"contact",m.group(1));
        m=match(q,"(?:search (?:my )?notes(?: for)?|find notes(?: about| containing)?|recall|forget|what do you remember about) (.+)");
        if (m.matches()) return new ToolCall(low.startsWith("forget ")?"forget":low.startsWith("recall ")||low.startsWith("what ")?"recall":"search_notes",q,"query",m.group(1));
        m=match(q,"(?:remind me(?: to)?|(?:set|create|add) (?:a |an )?(?:reminder|(?:calendar )?event)(?: for| to| called)?) (.+)");
        if (m.matches()) {
            boolean reminder=low.startsWith("remind") || low.matches("^(set|create|add) (a )?reminder .*");
            Matcher parts=match(m.group(1),"(.+?) ((?:in |at |tomorrow |today |\\d{4}-\\d\\d-\\d\\d).+)");
            String title,when;
            Matcher first=match(m.group(1),"((?:in |at |tomorrow |today ).+?) to (.+)");
            if (first.matches()) { title=first.group(2); when=first.group(1); }
            else if (parts.matches()) { title=parts.group(1); when=parts.group(2); }
            else return ask("Include a task and time, like “Remind me to stretch in 10 minutes”.");
            return new ToolCall(reminder?"set_reminder":"create_event",q,"text",title,"when",when);
        }
        if (low.matches("(?:describe|analyze|explain) (?:the |my |this |a |an )?(?:image|photo|picture)"))
            return new ToolCall("describe_image","Describe the image");
        if (low.matches("(?:describe|analyze|explain|what's on|what is on) (?:the |my |this |a |an )?(?:screen|screenshot)"))
            return new ToolCall("describe_screen","Describe my screen");
        if (low.matches("(?:extract|read|copy) (?:the )?text(?: (?:from|in|on) (?:the |this |a |an |my )?(?:image|photo|picture|screenshot))?|ocr"))
            return new ToolCall("extract_text","Extract text from an image");
        AppRequest app=AppRequest.parse(raw);
        if (app!=null && !low.matches("start (?:an? |the )?(?:countdown|alarm|timer|reminder|event)\\b.*"))
            return new ToolCall("open_app","Open "+app.name+(app.extraAction?" only":""),"app",app.name);
        if (low.matches("(?:set (?:the )?(?:volume|alarm|timer)|open|call|dial|remember|forget|recall|find contact|draft message|remind me|create note|create event|search notes)"))
            return ask("What details should I use? Include a name, time or value.");
        if (low.matches("(?:send|text|message|draft|whatsapp|sms) .*"))
            return ask("Who and what message? Try “Draft a message to Sam saying I'm on my way”.");
        return null;
    }
}
