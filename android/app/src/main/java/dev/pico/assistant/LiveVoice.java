package dev.pico.assistant;

import android.os.Handler;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Coordinates foreground speech turns. All calls run on the main thread. */
final class LiveVoice {
    private enum Phase { IDLE, LISTENING, PROCESSING, SPEAKING, REARMING }

    private static final long REARM_DELAY_MS = 350;
    private static final long RECOGNITION_TIMEOUT_MS = 25000;
    private static final long PLAYBACK_TIMEOUT_MS = 180000;
    private static final int MAX_EMPTY_TURNS = 3;

    interface SessionIO {
        void schedule(Runnable callback, long delay);
        void cancel(Runnable callback);
        void listen();
        void speak(String text);
        void stopAudio();
    }

    private final SessionIO io;
    private final BooleanSupplier canListen;
    private final Consumer<String> submit;
    private final Consumer<String> showError;
    private final Runnable update;
    private final Runnable rearm = this::listen;
    private final Runnable timeout = this::onTimeout;
    private Phase phase = Phase.IDLE;
    private int emptyTurns;

    LiveVoice(Handler main, SpeechIO speech, BooleanSupplier canListen, Consumer<String> submit,
              Consumer<String> showError, Runnable update) {
        this(new SessionIO() {
            public void schedule(Runnable callback, long delay) { main.postDelayed(callback, delay); }
            public void cancel(Runnable callback) { main.removeCallbacks(callback); }
            public void listen() { speech.startLiveListening(); }
            public void speak(String text) { speech.speak(text); }
            public void stopAudio() {
                speech.stopListening();
                speech.stopSpeaking();
            }
        }, canListen, submit, showError, update);
    }

    LiveVoice(SessionIO io, BooleanSupplier canListen, Consumer<String> submit,
              Consumer<String> showError, Runnable update) {
        this.io = io;
        this.canListen = canListen;
        this.submit = submit;
        this.showError = showError;
        this.update = update;
    }

    boolean isActive() {
        return phase != Phase.IDLE;
    }

    String status() {
        switch (phase) {
            case LISTENING: case REARMING: return "Live voice active";
            case PROCESSING: return "Preparing a reply…";
            case SPEAKING: return "Playing reply…";
            default: return "";
        }
    }

    void start() {
        if (isActive() || !canListen.getAsBoolean()) return;
        io.stopAudio();
        emptyTurns = 0;
        phase = Phase.REARMING;
        listen();
    }

    boolean stop() {
        if (!isActive()) return false;
        phase = Phase.IDLE;
        io.cancel(rearm);
        io.cancel(timeout);
        io.stopAudio();
        update.run();
        return true;
    }

    private void listen() {
        if (phase != Phase.REARMING) return;
        if (!canListen.getAsBoolean()) {
            stop();
            return;
        }
        phase = Phase.LISTENING;
        io.schedule(timeout, RECOGNITION_TIMEOUT_MS);
        io.listen();
        update.run();
    }

    boolean acceptTranscript(String text) {
        if (!isActive()) return false;
        if (phase != Phase.LISTENING) return true;
        if (!canListen.getAsBoolean()) {
            stop();
            return true;
        }
        io.cancel(timeout);
        emptyTurns = 0;
        phase = Phase.PROCESSING;
        submit.accept(text);
        return true;
    }

    boolean retryAfterSilence() {
        if (phase != Phase.LISTENING || ++emptyTurns >= MAX_EMPTY_TURNS) return false;
        scheduleNextTurn();
        return true;
    }

    boolean playReply(String text) {
        if (!isActive()) return false;
        if (phase == Phase.PROCESSING) {
            if (text.trim().isEmpty()) {
                stop();
                return true;
            }
            phase = Phase.SPEAKING;
            long timeoutMs = Math.max(PLAYBACK_TIMEOUT_MS, 30000L + 90L * text.length());
            io.schedule(timeout, timeoutMs);
            io.speak(text);
            update.run();
        }
        return true;
    }

    void onPlaybackComplete() {
        if (phase != Phase.SPEAKING) return;
        scheduleNextTurn();
    }

    private void scheduleNextTurn() {
        io.cancel(timeout);
        phase = Phase.REARMING;
        update.run();
        io.schedule(rearm, REARM_DELAY_MS);
    }

    private void onTimeout() {
        String reason = phase == Phase.SPEAKING ? "Pico’s voice stopped responding."
                : "Speech recognition timed out.";
        if (stop()) showError.accept(reason);
    }
}
