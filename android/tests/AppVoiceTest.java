package dev.pico.assistant;

import java.util.Arrays;
import java.util.Collections;
import java.util.Locale;

public class AppVoiceTest {
    private static int count;
    private static void expect(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        count++;
    }
    public static void main(String[] args) {
        String game = "com.supercell.clashroyale";
        for(String command : new String[] {"Open Clash Royal","launch Clash Royale.","Clash Royal kholo",
                "Hey Pico, open clash royal please","could you open Clash Royale?"}) {
            AppRequest request=AppRequest.parse(command);
            expect(request.score("Clash Royale",game)==0 && !request.extraAction,command);
        }
        AppRequest whats=AppRequest.parse("Open WhatsApp and send msg to Sam.");
        expect(whats.extraAction && whats.name.equals("WhatsApp"),"separate second action");
        expect(AppRequest.parse("open Whats App, then message a friend").extraAction,"comma");
        expect(AppRequest.parse("open Whats App").score("WhatsApp","com.whatsapp")==0,"WhatsApp");
        expect(AppRequest.parse("open You Tube").score("YouTube","x")==2,"spaces");
        expect(AppRequest.parse("Open T.V. Player").score("TV Player","x")==2,"punctuation");
        expect(AppRequest.parse("Open Café").score("Café","x")==1,"Unicode");
        expect(AppRequest.parse("Chrome open karo").score("Chrome","com.android.chrome")==0,"Hindi");
        expect(AppRequest.parse("open Maps app").score("Maps","x")==3,"app suffix");
        expect(AppRequest.parse("open clash").score("Clash Royale",game)==AppRequest.SUGGEST,"prefix");
        expect(AppRequest.parse("Open Spotfy").score("Spotify","x")>=AppRequest.SUGGEST
                && AppRequest.parse("Open Spotfy").score("Spotify","x")<AppRequest.NONE,"typo suggestion");
        expect(AppRequest.parse("open cat").score("Car","x")==AppRequest.NONE,"short names");
        expect(AppRequest.parse("open Candy and Joy").name.equals("Candy and Joy"),"legitimate and");
        for(String s:new String[]{"Don't open camera","Chrome mat kholo","Open Chrome if I ask",
                "how to open camera","open ...","WhatsApp","hello","send a message to Sam"})
            expect(AppRequest.parse(s)==null,s);
        expect(EnglishPacks.order(Locale.US,Arrays.asList("en_GB","fr-FR")).equals(
                Collections.singletonList("en-GB")),"UK only");
        expect(EnglishPacks.order(Locale.UK,Arrays.asList("en-US","en-GB")).get(0).equals("en-GB"),"prefer phone locale");
        expect(EnglishPacks.order(Locale.UK,Collections.singletonList("en-IN")).get(0).equals("en-IN"),"installed India");
        expect(EnglishPacks.order(Locale.UK,Collections.emptyList()).get(0).equals("en-GB"),"no service inventory");
        expect(EnglishPacks.order(Locale.FRANCE,Arrays.asList("fr","en_CA")).get(0).equals("en-CA"),"English only");
        System.out.println(count+" app and language checks passed.");
    }
}
