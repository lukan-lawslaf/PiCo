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
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;

/** Owns the Activity's offline speech services. Call its methods on the main thread. */
public final class SpeechIO implements AutoCloseable {
    public interface Listener {
        void onTranscript(String transcript);
        void onListening(boolean listening);
        void onVolume(float rms);
        void onSpeaking(boolean active);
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
    private boolean listening;
    private boolean permissionPending;
    private TextToSpeech tts;
    private boolean ttsReady;
    private String pendingSpeech;
    private long nextUtterance;
    private String activeUtterance;
    private boolean closed;

    public SpeechIO(Activity activity, Listener listener) {
        this.activity = activity;
        this.listener = listener;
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
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || !SpeechRecognizer.isOnDeviceRecognitionAvailable(activity)) {
            listener.onSpeechError(RECOGNITION_UNAVAILABLE);
            return;
        }
        if (activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            permissionPending = true;
            activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                    MICROPHONE_PERMISSION);
            return;
        }
        startListening();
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

    private void startListening() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        stopSpeaking();
        Intent request = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US.toLanguageTag())
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(activity);
            recognizer.setRecognitionListener(new SessionListener(recognizer));
            recognizer.startListening(request);
        } catch (RuntimeException error) {
            stopListening();
            listener.onSpeechError(RECOGNITION_UNAVAILABLE);
            return;
        }
        setListening(true);
    }

    /** Cancel and discard the turn when the Activity leaves the foreground. */
    public void stopListening() {
        permissionPending = false;
        releaseRecognizer(true);
    }

    private void releaseRecognizer(boolean cancel) {
        SpeechRecognizer session = recognizer;
        recognizer = null;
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

    private static String recognitionError(int error) {
        switch (error) {
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "Offline English recognition is unavailable. Use the keyboard.";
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
                releaseRecognizer(false);
                if (!closed) {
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
                listener.onSpeechError(recognitionError(SpeechRecognizer.ERROR_NO_MATCH));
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
                listener.onSpeechError(VOICE_UNAVAILABLE);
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
            listener.onSpeechError(VOICE_UNAVAILABLE);
            return;
        }
        String utterance = Long.toString(++nextUtterance);
        activeUtterance = utterance;
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utterance) != TextToSpeech.SUCCESS) {
            finishUtterance(utterance, true);
        }
    }

    private boolean selectOfflineVoice() {
        if (isOfflineEnglish(tts.getVoice())) {
            return true;
        }
        Set<Voice> voices = tts.getVoices();
        if (voices == null) {
            return false;
        }
        ArrayList<Voice> candidates = new ArrayList<>();
        for (Voice voice : voices) {
            if (isOfflineEnglish(voice)) {
                candidates.add(voice);
            }
        }
        candidates.sort(Comparator.comparing((Voice voice) -> !Locale.US.equals(voice.getLocale()))
                .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
                .thenComparingInt(Voice::getLatency));
        for (Voice voice : candidates) {
            if (tts.setVoice(voice) == TextToSpeech.SUCCESS && isOfflineEnglish(tts.getVoice())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isOfflineEnglish(Voice voice) {
        return voice != null && !voice.isNetworkConnectionRequired()
                && Locale.ENGLISH.getLanguage().equals(voice.getLocale().getLanguage())
                && (voice.getFeatures() == null
                || !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
    }

    private void finishUtterance(String utterance, boolean failed) {
        if (activeUtterance != null && activeUtterance.equals(utterance)) {
            activeUtterance = null;
            if (!closed) listener.onSpeaking(false);
            if (failed && !closed) {
                listener.onSpeechError(VOICE_UNAVAILABLE);
            }
        }
    }

    public void stopSpeaking() {
        if (!closed) listener.onSpeaking(false);
        pendingSpeech = null;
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
