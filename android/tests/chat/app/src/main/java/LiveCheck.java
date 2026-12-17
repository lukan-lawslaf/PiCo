package dev.pico.assistant.check;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static dev.pico.assistant.check.RouteCheck.method;

final class LiveCheck {
    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class FakeIO implements InvocationHandler {
        final Map<Runnable, Long> scheduled = new LinkedHashMap<>();
        final List<String> playback = new ArrayList<>();
        int listeningStarts;
        int audioStops;

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "schedule": scheduled.put((Runnable) args[0], (Long) args[1]); break;
                case "cancel": scheduled.remove(args[0]); break;
                case "listen": listeningStarts++; break;
                case "speak": playback.add((String) args[0]); break;
                case "stopAudio": audioStops++; break;
                default: throw new AssertionError(method);
            }
            return null;
        }

        Runnable takeCallback() {
            expect(scheduled.size() == 1, "Expected exactly one scheduled callback");
            Runnable callback = scheduled.keySet().iterator().next();
            scheduled.remove(callback);
            return callback;
        }
    }

    private static void checkTurns(ClassLoader loader) throws Exception {
        Class<?> type = loader.loadClass("dev.pico.assistant.LiveVoice");
        Class<?> io = loader.loadClass("dev.pico.assistant.LiveVoice$SessionIO");
        FakeIO fake = new FakeIO();
        Object ports = Proxy.newProxyInstance(loader, new Class<?>[]{io}, fake);
        Constructor<?> constructor = type.getDeclaredConstructor(io, BooleanSupplier.class,
                Consumer.class, Consumer.class, Runnable.class);
        constructor.setAccessible(true);
        boolean[] allowed = {false};
        List<String> transcripts = new ArrayList<>(), errors = new ArrayList<>();
        Object live = constructor.newInstance(ports, (BooleanSupplier) () -> allowed[0],
                (Consumer<String>) transcripts::add, (Consumer<String>) errors::add, (Runnable) () -> {});

        Method active = method(type, "isActive"), start = method(type, "start"), stop = method(type, "stop");
        Method transcript = method(type, "acceptTranscript", String.class);
        Method reply = method(type, "playReply", String.class);
        Method complete = method(type, "onPlaybackComplete");
        Method silence = method(type, "retryAfterSilence");

        start.invoke(live);
        expect(!(Boolean) active.invoke(live) && fake.listeningStarts == 0, "Started outside foreground");
        expect(!(Boolean) transcript.invoke(live, "draft") && transcripts.isEmpty(), "Claimed a push-to-talk transcript");
        expect(!(Boolean) stop.invoke(live) && fake.audioStops == 0, "Stopped ordinary speech while idle");

        allowed[0] = true;
        start.invoke(live);
        expect((Boolean) active.invoke(live) && fake.listeningStarts == 1, "Did not start listening");
        expect((Boolean) transcript.invoke(live, "one") && transcripts.equals(java.util.Collections.singletonList("one")),
                "Did not submit the recognized turn");
        transcript.invoke(live, "duplicate");
        expect(transcripts.size() == 1 && fake.scheduled.isEmpty(), "Submitted a duplicate result");
        expect((Boolean) reply.invoke(live, "first reply") && fake.playback.size() == 1, "Did not play the live reply");
        expect(fake.listeningStarts == 1 && fake.scheduled.size() == 1
                && fake.scheduled.values().iterator().next() >= 180000L, "Opened the mic during playback");

        complete.invoke(live);
        complete.invoke(live);
        transcript.invoke(live, "late");
        expect(fake.listeningStarts == 1 && transcripts.size() == 1, "Skipped the delay between playback and listening");
        fake.takeCallback().run();
        expect(fake.listeningStarts == 2, "Did not rearm after playback");
        expect((Boolean) silence.invoke(live), "Did not retry a quiet turn");
        fake.takeCallback().run();
        expect((Boolean) silence.invoke(live), "Did not allow a second quiet-turn retry");
        fake.takeCallback().run();
        expect(!(Boolean) silence.invoke(live) && fake.listeningStarts == 4, "Exceeded quiet-turn retry limit");
        stop.invoke(live);
        expect(fake.scheduled.isEmpty() && !(Boolean) active.invoke(live), "Stop left a microphone callback scheduled");

        start.invoke(live);
        transcript.invoke(live, "two");
        reply.invoke(live, "second reply");
        complete.invoke(live);
        Runnable staleRearm = fake.takeCallback();
        stop.invoke(live);
        int startsBeforeStop = fake.listeningStarts;
        staleRearm.run();
        complete.invoke(live);
        expect(!(Boolean) reply.invoke(live, "late reply") && fake.playback.size() == 2
                && fake.listeningStarts == startsBeforeStop && fake.scheduled.isEmpty(), "Late work reactivated a stopped session");

        start.invoke(live);
        transcript.invoke(live, "three");
        reply.invoke(live, "third reply");
        complete.invoke(live);
        allowed[0] = false;
        fake.takeCallback().run();
        expect(!(Boolean) active.invoke(live) && fake.listeningStarts == startsBeforeStop + 1
                && errors.isEmpty(), "Rearmed after the foreground gate closed");

        allowed[0] = true;
        start.invoke(live);
        fake.takeCallback().run();
        expect(!(Boolean) active.invoke(live) && errors.size() == 1, "Speech timeout did not end the session");
    }

    @SuppressWarnings("unchecked")
    private static void checkPlayback(ClassLoader loader) throws Exception {
        Class<?> type = loader.loadClass("dev.pico.assistant.SpeechIO");
        Class<?> listenerType = loader.loadClass("dev.pico.assistant.SpeechIO$Listener");
        List<String> calls = new ArrayList<>();
        Object observer = Proxy.newProxyInstance(loader, new Class<?>[]{listenerType}, (proxy, method, args) -> {
            calls.add(method.getName());
            return null;
        });
        Object speech = type.getConstructor(Activity.class, listenerType).newInstance(null, observer);
        Field utterance = type.getDeclaredField("activeUtterance");
        utterance.setAccessible(true);
        Method finish = method(type, "finishUtterance", String.class, boolean.class);
        utterance.set(speech, "new");
        finish.invoke(speech, "old", false);
        expect(calls.isEmpty(), "Stale utterance reported playback complete");
        finish.invoke(speech, "new", false);
        finish.invoke(speech, "new", false);
        expect(calls.size() == 2 && calls.get(1).equals("onPlaybackComplete"), "Current utterance did not complete once");

        Method chunks = method(type, "speechChunks", String.class, int.class);
        StringBuilder longReply = new StringBuilder();
        for (int i = 0; i < 3999; i++) longReply.append('x');
        longReply.append("\uD83C\uDF0D followed by the last sentence.");
        String reply = longReply.toString();
        List<String> parts = (List<String>) chunks.invoke(null, reply, 4000);
        expect(parts.size() == 2 && parts.get(0).length() == 3999 && parts.get(1).charAt(0) == '\uD83C'
                && reply.equals(String.join("", parts)), "Long reply was truncated or a surrogate pair was split");
    }

    static void run(Instrumentation test, Bundle out) throws Exception {
        ClassLoader loader = test.getTargetContext().getClassLoader();
        FutureTask<Void> work = new FutureTask<>(() -> {
            checkTurns(loader);
            checkPlayback(loader);
            return null;
        });
        test.runOnMainSync(work);
        work.get();
        out.putString("live_voice", "Foreground gating, silence, turn-taking, stop, timeout, stale callbacks and long replies passed");
    }
}
