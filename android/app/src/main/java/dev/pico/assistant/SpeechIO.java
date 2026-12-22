package dev.pico.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognitionSupport;
import android.speech.RecognitionSupportCallback;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Owns the Activity's offline speech services. Call its methods on the main thread. */
public final class SpeechIO implements AutoCloseable {
    public interface Listener {
        void onTranscript(String transcript);
        void onListening(boolean listening);
        void onCheckingMic(boolean checking);
        void onVolume(float rms);
        void onSpeaking(boolean active);
        void onPlaybackComplete();
        void onNoSpeech(String message);
        void onSpeechError(String message);
    }

    private static final int MICROPHONE_PERMISSION = 410;
    private static final String RECOGNITION_UNAVAILABLE =
            "Offline speech recognition is unavailable on this phone. Use the keyboard.";
    private static final String PERMISSION_REQUIRED =
            "Allow microphone access in Android settings, or use the keyboard.";
    private static final String VOICE_UNAVAILABLE =
            "An offline English voice is unavailable. Read Pico's reply on screen.";

    private final Activity activity;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private SpeechRecognizer recognizer;
    private Runnable checkTimeout;
    private List<String> languages;
    private Locale onlineLanguage;
    private Locale recognitionLanguage;
    private int nextLanguage;
    private boolean listening;
    private boolean permissionPending;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech;
    private Locale speakingLanguage;
    private final ArrayDeque<String> remainingSpeech = new ArrayDeque<>();
    private long nextUtterance;
    private String activeUtterance;
    private boolean closed;

    public SpeechIO(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
    }

    /** Select the language for new online speech turns. Pass null for offline English. */
    public void setOnlineLanguage(String tag) {
        Locale language = SpeechLocales.parse(tag);
        if (tag != null && language == null) {
            throw new IllegalArgumentException("Enter a valid speech language tag.");
        }
        onlineLanguage = language;
    }

    public void toggleListening() {
        if (closed || permissionPending) {
            return;
        }
        if (recognizer != null) {
            if (listening) {
                try {
                    recognizer.stopListening();
                } catch (RuntimeException error) {
                    stopListening();
                    listener.onSpeechError(RECOGNITION_UNAVAILABLE);
                    return;
                }
                setListening(false);
            } else {
                stopListening();
            }
            return;
        }
        startListening(true);
    }

    void startLiveListening() {
        startListening(false);
    }

    static boolean hasOnDeviceRecognition(Activity activity) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && SpeechRecognizer.isOnDeviceRecognitionAvailable(activity);
    }

    private void startListening(boolean requestPermission) {
        if (closed || permissionPending || recognizer != null) return;
        if (!hasOnDeviceRecognition(activity)) {
            listener.onSpeechError(RECOGNITION_UNAVAILABLE);
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            if (!requestPermission) {
                listener.onSpeechError(PERMISSION_REQUIRED);
                return;
            }
            permissionPending = true;
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    MICROPHONE_PERMISSION);
            return;
        }
        beginTurn();
    }

    public void onRequestPermissionsResult(int requestCode, int[] grantResults) {
        if (closed || !permissionPending || requestCode != MICROPHONE_PERMISSION) {
            return;
        }
        permissionPending = false;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            toggleListening();
        } else {
            listener.onSpeechError(PERMISSION_REQUIRED);
        }
    }

    private static Intent request(String tag) {
        return new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
    }

    private void beginTurn() {
        stopSpeaking();
        nextLanguage = 0;
        recognitionLanguage = onlineLanguage;
        languages = recognitionLanguage == null
                ? EnglishPacks.order(Locale.getDefault(), Collections.emptyList())
                : Collections.singletonList(recognitionLanguage.toLanguageTag());
        try {
            SpeechRecognizer session = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
            recognizer = session;
            session.setRecognitionListener(new SessionListener(session));
            if (Build.VERSION.SDK_INT >= 33) {
                checkPacks(session);
            } else {
                listen(session);
            }
        } catch (RuntimeException error) {
            stopListening();
            listener.onSpeechError(RECOGNITION_UNAVAILABLE);
        }
    }

    // Only query Android's on-device service. Gboard manages its own models.
    private void checkPacks(SpeechRecognizer session) {
        listener.onCheckingMic(true);
        checkTimeout = () -> finishCheck(session, null);
        main.postDelayed(checkTimeout, 1400);
        try {
            session.checkRecognitionSupport(request(languages.get(0)), activity.getMainExecutor(),
                    new RecognitionSupportCallback() {
                @Override public void onSupportResult(RecognitionSupport result) {
                    List<String> installed = result.getInstalledOnDeviceLanguages();
                    // Some on-device services provide no language inventory.
                    if (installed.isEmpty() && result.getPendingOnDeviceLanguages().isEmpty()
                            && result.getSupportedOnDeviceLanguages().isEmpty()) installed = null;
                    finishCheck(session, installed);
                }
                @Override public void onError(int code) {
                    finishCheck(session, languageUnavailable(code) ? Collections.emptyList() : null);
                }
            });
        } catch (RuntimeException unsupported) {
            finishCheck(session, null);
        }
    }

    private void finishCheck(SpeechRecognizer session, List<String> installed) {
        if (closed || session != recognizer || checkTimeout == null) return;
        clearCheck();
        if (recognitionLanguage == null) {
            languages = EnglishPacks.order(Locale.getDefault(),
                    installed == null ? Collections.emptyList() : installed);
        } else if (installed != null) {
            languages = SpeechLocales.installed(recognitionLanguage, installed);
            if (languages.isEmpty()) {
                String error = recognitionError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE);
                releaseRecognizer(false);
                listener.onSpeechError(error);
                return;
            }
        }
        listen(session);
    }

    private void clearCheck() {
        if (checkTimeout == null) return;
        main.removeCallbacks(checkTimeout);
        checkTimeout = null;
        if (!closed) listener.onCheckingMic(false);
    }

    private void listen(SpeechRecognizer session) {
        try {
            session.startListening(request(languages.get(nextLanguage++)));
            setListening(true);
        } catch (RuntimeException error) {
            stopListening();
            listener.onSpeechError(RECOGNITION_UNAVAILABLE);
        }
    }

    /** Cancel and discard the turn when the Activity leaves the foreground. */
    public void stopListening() {
        permissionPending = false;
        releaseRecognizer(true);
    }

    private void releaseRecognizer(boolean cancel) {
        SpeechRecognizer session = recognizer;
        recognizer = null;
        clearCheck();
        if (session != null) {
            try {
                if (cancel) {
                    session.cancel();
                }
            } catch (RuntimeException ignored) {
                // The Android speech service can disconnect while a turn is ending.
            } finally {
                try {
                    session.destroy();
                } catch (RuntimeException ignored) {
                    // The local turn is already detached from the Activity.
                } finally {
                    setListening(false);
                }
            }
        }
    }

    private void setListening(boolean value) {
        if (listening != value) {
            listening = value;
            if (!closed) {
                listener.onListening(value);
            }
        }
    }

    private static boolean languageUnavailable(int error) {
        return error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE;
    }

    private String recognitionError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                if (recognitionLanguage != null) {
                    return "No offline speech pack for " + recognitionLanguage.getDisplayName()
                            + ". Check Android speech settings or use the keyboard.";
                }
                return "No usable offline English pack. Tap the mic on your keyboard.";
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return PERMISSION_REQUIRED;
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "I didn't catch that. Try again or use the keyboard.";
            default:
                return RECOGNITION_UNAVAILABLE;
        }
    }

    private final class SessionListener implements RecognitionListener {
        private final SpeechRecognizer session;

        SessionListener(SpeechRecognizer session) {
            this.session = session;
        }

        @Override public void onReadyForSpeech(Bundle params) {}
        @Override public void onBeginningOfSpeech() {}
        @Override public void onRmsChanged(float rmsdB) {
            if (recognizer == session && listening && !closed) listener.onVolume(rmsdB);
        }
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onPartialResults(Bundle results) {}
        @Override public void onEvent(int eventType, Bundle params) {}

        @Override public void onEndOfSpeech() {
            if (recognizer == session) {
                setListening(false);
            }
        }

        @Override public void onError(int error) {
            if (recognizer == session) {
                boolean retry = listening && languageUnavailable(error)
                        && nextLanguage < languages.size();
                releaseRecognizer(false);
                if (!closed && retry) {
                    try {
                        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
                        recognizer.setRecognitionListener(new SessionListener(recognizer));
                        listen(recognizer);
                        return;
                    } catch (RuntimeException unavailable) {
                        stopListening();
                    }
                }
                if (!closed && (error == SpeechRecognizer.ERROR_NO_MATCH
                        || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    listener.onNoSpeech(recognitionError(error));
                } else if (!closed) {
                    listener.onSpeechError(recognitionError(error));
                }
            }
        }

        @Override public void onResults(Bundle results) {
            if (recognizer != session) {
                return;
            }
            releaseRecognizer(false);
            if (closed) {
                return;
            }
            ArrayList<String> matches = results == null ? null
                    : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String text = matches == null || matches.isEmpty() || matches.get(0) == null
                    ? "" : matches.get(0).trim();
            if (text.isEmpty()) {
                listener.onNoSpeech(recognitionError(SpeechRecognizer.ERROR_NO_MATCH));
            } else {
                listener.onTranscript(text);
            }
        }
    }

    public void speak(String text) {
        if (closed || recognizer != null || text == null || text.trim().isEmpty()) {
            return;
        }
        pendingSpeech = text;
        speakingLanguage = onlineLanguage;
        if (tts == null) {
            tts = new TextToSpeech(activity.getApplicationContext(),
                    status -> main.post(() -> onTtsInitialized(status)));
        } else if (ttsReady) {
            playPendingSpeech();
        }
    }

    private void onTtsInitialized(int status) {
        if (closed || tts == null) {
            return;
        }
        if (status != TextToSpeech.SUCCESS) {
            boolean requested = pendingSpeech != null;
            pendingSpeech = null;
            tts.shutdown();
            tts = null;
            if (requested) {
                listener.onSpeechError(voiceUnavailable());
            }
            return;
        }
        ttsReady = true;
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String utteranceId) {
                main.post(() -> {
                    if (!closed && utteranceId.equals(activeUtterance)) listener.onSpeaking(true);
                });
            }
            @Override public void onDone(String utteranceId) {
                main.post(() -> finishUtterance(utteranceId, false));
            }
            @Override public void onStop(String utteranceId, boolean interrupted) {
                main.post(() -> finishUtterance(utteranceId, true));
            }
            @SuppressWarnings("deprecation")
            @Override public void onError(String utteranceId) {
                main.post(() -> finishUtterance(utteranceId, true));
            }
        });
        playPendingSpeech();
    }

    private void playPendingSpeech() {
        String text = pendingSpeech;
        pendingSpeech = null;
        if (text == null) {
            return;
        }
        if (!selectOfflineVoice()) {
            stopSpeaking();
            listener.onSpeechError(voiceUnavailable());
            return;
        }
        remainingSpeech.clear();
        remainingSpeech.addAll(speechChunks(text.trim(), TextToSpeech.getMaxSpeechInputLength()));
        playNextChunk();
    }

    private static List<String> speechChunks(String text, int limit) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < text.length()) {
            int end = Math.min(text.length(), start + limit);
            if (end < text.length()) {
                int boundary = end;
                int midpoint = start + limit / 2;
                while (boundary > midpoint && !Character.isWhitespace(text.charAt(boundary - 1))) {
                    boundary--;
                }
                if (boundary > midpoint) end = boundary;
                if (Character.isHighSurrogate(text.charAt(end - 1))
                        && Character.isLowSurrogate(text.charAt(end))) end--;
            }
            chunks.add(text.substring(start, end));
            start = end;
        }
        return chunks;
    }

    private void playNextChunk() {
        String utterance = Long.toString(++nextUtterance);
        activeUtterance = utterance;
        String text = remainingSpeech.removeFirst();
        try {
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utterance) == TextToSpeech.SUCCESS) return;
        } catch (RuntimeException disconnected) {
            // The voice service may disconnect between chunks.
        }
        finishUtterance(utterance, true);
    }

    private boolean selectOfflineVoice() {
        Locale preferred = speakingLanguage == null ? Locale.US : speakingLanguage;
        Voice current = tts.getVoice();
        if (isOfflineVoice(current) && (speakingLanguage == null || preferred.equals(current.getLocale()))) {
            return true;
        }
        Set<Voice> voices = tts.getVoices();
        if (voices == null) {
            return isOfflineVoice(current);
        }
        ArrayList<Voice> candidates = new ArrayList<>();
        for (Voice voice : voices) {
            if (isOfflineVoice(voice)) {
                candidates.add(voice);
            }
        }
        candidates.sort(Comparator.comparing((Voice voice) -> !preferred.equals(voice.getLocale()))
                .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
                .thenComparingInt(Voice::getLatency));
        for (Voice voice : candidates) {
            if (tts.setVoice(voice) == TextToSpeech.SUCCESS && isOfflineVoice(tts.getVoice())) {
                return true;
            }
        }
        return isOfflineVoice(tts.getVoice());
    }

    private boolean isOfflineVoice(Voice voice) {
        return voice != null && !voice.isNetworkConnectionRequired()
                && SpeechLocales.matches(speakingLanguage == null ? Locale.ENGLISH : speakingLanguage,
                        voice.getLocale())
                && (voice.getFeatures() == null
                || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
    }

    private String voiceUnavailable() {
        if (speakingLanguage == null) return VOICE_UNAVAILABLE;
        return "No offline voice for " + speakingLanguage.getDisplayName()
                + ". Read Pico's reply on screen.";
    }

    private void finishUtterance(String utterance, boolean failed) {
        if (activeUtterance != null && activeUtterance.equals(utterance)) {
            if (!failed && !remainingSpeech.isEmpty()) {
                playNextChunk();
                return;
            }
            remainingSpeech.clear();
            activeUtterance = null;
            if (!closed) listener.onSpeaking(false);
            if (!closed) {
                if (failed) listener.onSpeechError(voiceUnavailable());
                else listener.onPlaybackComplete();
            }
        }
    }

    public void stopSpeaking() {
        if (!closed) listener.onSpeaking(false);
        pendingSpeech = null;
        remainingSpeech.clear();
        activeUtterance = null;
        if (tts != null) {
            tts.stop();
        }
    }

    @Override public void close() {
        if (closed) {
            return;
        }
        closed = true;
        stopListening();
        stopSpeaking();
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
    }
}
