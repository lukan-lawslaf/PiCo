package dev.pico.assistant;

import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRecorder;
import android.media.audiofx.AcousticEchoCanceler;
import android.os.Process;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** Owns the media resources of a single user-started live conversation. */
final class LiveMedia implements AutoCloseable {
    interface Listener {
        void microphone(byte[] pcm);
        void frame(byte[] jpeg);
        void error(String safeMessage);
    }

    private static final int INPUT_RATE = 16000;
    private static final int OUTPUT_RATE = 24000;
    private static final int INPUT_SAMPLES = INPUT_RATE * 40 / 1000;
    private static final int MAX_OUTPUT_BYTES = OUTPUT_RATE * 2 * 6;

    private final Context context;
    private final Listener listener;
    private final Object lifecycle = new Object();
    private final Object inputLock = new Object();
    private final Object outputLock = new Object();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean failed = new AtomicBoolean();
    private final ArrayDeque<byte[]> audio = new ArrayDeque<>();

    private volatile boolean videoPaused;
    private volatile boolean muted;
    private boolean started, recording;
    private int inputGeneration, outputGeneration, queuedBytes;
    private AudioRecord recorder;
    private AudioTrack player;
    private AcousticEchoCanceler echoCanceler;
    private Thread microphoneThread, playbackThread;
    private LiveScreen screen;
    private LiveCamera camera;

    LiveMedia(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    void start(int resultCode, Intent projectionData, boolean rearCamera) throws Exception {
        synchronized (lifecycle) {
            if (closed.get() || started) throw new IllegalStateException("Live media is unavailable.");
            if (projectionData != null && rearCamera) throw new IllegalArgumentException("Choose one video source.");
            started = true;
            try {
                openAudio();
                if (projectionData != null) {
                    screen = new LiveScreen(context, this::deliverFrame, this::fail);
                    screen.start(resultCode, projectionData);
                    screen.pause(videoPaused);
                } else if (rearCamera) {
                    camera = new LiveCamera(context, this::deliverFrame, this::fail);
                    camera.start();
                    camera.pause(videoPaused);
                }
                microphoneThread = new Thread(this::readMicrophone, "Pico-live-microphone");
                playbackThread = new Thread(this::writePlayback, "Pico-live-playback");
                microphoneThread.start();
                playbackThread.start();
            } catch (Exception | LinkageError error) {
                close();
                throw error;
            }
        }
    }

    private void openAudio() {
        int inputMin = AudioRecord.getMinBufferSize(INPUT_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        int outputMin = AudioTrack.getMinBufferSize(OUTPUT_RATE, AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (inputMin <= 0 || outputMin <= 0) throw new IllegalStateException("Live audio is unavailable.");
        synchronized (inputLock) {
            recorder = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(INPUT_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(inputMin, INPUT_SAMPLES * 2 * 4)).build();
            if (recorder.getState() != AudioRecord.STATE_INITIALIZED)
                throw new IllegalStateException("Microphone is unavailable.");
            try {
                if (AcousticEchoCanceler.isAvailable()) {
                    echoCanceler = AcousticEchoCanceler.create(recorder.getAudioSessionId());
                    if (echoCanceler != null) echoCanceler.setEnabled(true);
                }
            } catch (RuntimeException unavailable) {
                // Echo cancellation is optional and device-dependent.
            }
        }
        synchronized (outputLock) {
            player = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(OUTPUT_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(outputMin, OUTPUT_RATE * 2 / 10))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            if (player.getState() != AudioTrack.STATE_INITIALIZED)
                throw new IllegalStateException("Voice playback is unavailable.");
            player.play();
        }
    }

    // Use Android media routing by default, including wired or Bluetooth headphones.
    // Explicit speaker selection belongs only to this track and dies with it.
    boolean speakerRequested(){
        synchronized(outputLock){return player!=null && player.getPreferredDevice()!=null;}
    }

    DeviceStep.Outcome route(boolean speaker){
        synchronized(outputLock){
            if(closed.get() || player==null)return DeviceStep.Outcome.fail("Live voice is not ready.");
            try{
                AudioDeviceInfo selected=null;
                if(speaker){
                    for(AudioDeviceInfo device:context.getSystemService(AudioManager.class)
                            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                        if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){selected=device;break;}
                    }
                    if(selected==null)return DeviceStep.Outcome.fail("No built-in speaker is available.");
                }
                if(player.setPreferredDevice(selected))return DeviceStep.Outcome.done(speaker?
                        "Requested the phone speaker for Pico Live.":"Restored automatic media output for Pico Live.");
            }catch(RuntimeException unavailable){ /* Android can reject a preferred device. */ }
            return DeviceStep.Outcome.fail("Android declined the Live output change.");
        }
    }

    void mute(boolean mute) {
        synchronized (inputLock) {
            if (closed.get() || muted == mute) return;
            muted = mute;
            inputGeneration++;
            if (mute) stopRecording();
            inputLock.notifyAll();
        }
    }

    private void stopRecording() {
        if (!recording) return;
        recording = false;
        try { recorder.stop(); } catch (RuntimeException unavailable) { /* Already stopped. */ }
    }

    private void readMicrophone() {
        short[] samples = new short[INPUT_SAMPLES];
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            while (!closed.get()) {
                AudioRecord source;
                int generation;
                synchronized (inputLock) {
                    while (!closed.get() && muted) inputLock.wait();
                    if (closed.get()) return;
                    source = recorder;
                    if (!recording) {
                        source.startRecording();
                        if (source.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                            throw new IllegalStateException("Microphone did not start.");
                        recording = true;
                    }
                    generation = inputGeneration;
                }
                int offset = 0;
                while (offset < samples.length && !closed.get() && !muted) {
                    int read = source.read(samples, offset, samples.length - offset, AudioRecord.READ_BLOCKING);
                    synchronized (inputLock) {
                        if (generation != inputGeneration || closed.get() || muted) break;
                        if (read <= 0) throw new IllegalStateException("Microphone read failed.");
                    }
                    offset += read;
                }
                synchronized (inputLock) {
                    if (offset != samples.length || generation != inputGeneration || closed.get() || muted) continue;
                }
                byte[] pcm = new byte[samples.length * 2];
                for (int i = 0; i < samples.length; i++) {
                    pcm[i * 2] = (byte) samples[i];
                    pcm[i * 2 + 1] = (byte) (samples[i] >>> 8);
                }
                synchronized (inputLock) {
                    if (generation != inputGeneration || closed.get() || muted) continue;
                }
                listener.microphone(pcm);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException unavailable) {
            if (!closed.get()) fail("Live microphone stopped. Start a new session to reconnect.");
        }
    }

    void play(byte[] pcm) {
        if (pcm == null || pcm.length < 2) return;
        int size = pcm.length & ~1;
        int start = Math.max(0, size - MAX_OUTPUT_BYTES);
        byte[] chunk = Arrays.copyOfRange(pcm, start, size);
        synchronized (outputLock) {
            if (closed.get()) return;
            while (queuedBytes + chunk.length > MAX_OUTPUT_BYTES) queuedBytes -= audio.removeFirst().length;
            audio.addLast(chunk);
            queuedBytes += chunk.length;
            outputLock.notifyAll();
        }
    }

    private void writePlayback() {
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
            while (!closed.get()) {
                byte[] chunk;
                int generation;
                synchronized (outputLock) {
                    while (audio.isEmpty() && !closed.get()) outputLock.wait();
                    if (closed.get()) return;
                    generation = outputGeneration;
                    chunk = audio.removeFirst();
                    queuedBytes -= chunk.length;
                }
                int offset = 0;
                while (offset < chunk.length) {
                    int written;
                    synchronized (outputLock) {
                        if (closed.get() || generation != outputGeneration) break;
                        written = player.write(chunk, offset, chunk.length - offset, AudioTrack.WRITE_NON_BLOCKING);
                        if (written < 0) throw new IllegalStateException("Audio playback failed.");
                        if (written == 0) outputLock.wait(10);
                    }
                    offset += written;
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException unavailable) {
            if (!closed.get()) fail("Live voice playback stopped. Start a new session to reconnect.");
        }
    }

    void interruptPlayback() {
        boolean unavailable = false;
        synchronized (outputLock) {
            clearPlayback();
            if (closed.get() || player == null) return;
            try {
                player.pause();
                player.flush();
                player.play();
            } catch (RuntimeException failure) {
                unavailable = true;
            }
        }
        if (unavailable) fail("Live voice playback stopped. Start a new session to reconnect.");
    }

    private void clearPlayback() {
        audio.clear();
        queuedBytes = 0;
        outputGeneration++;
        outputLock.notifyAll();
    }

    void pauseVideo(boolean pause) {
        videoPaused = pause;
        synchronized (lifecycle) {
            if (closed.get()) return;
            if (screen != null) screen.pause(pause);
            if (camera != null) camera.pause(pause);
        }
    }

    private void deliverFrame(byte[] frame) {
        if (!closed.get() && !videoPaused) listener.frame(frame);
    }

    private void fail(String message) {
        if (closed.get() || !failed.compareAndSet(false, true)) return;
        if (release()) listener.error(message);
    }

    @Override public void close() {
        release();
    }

    private boolean release() {
        if (!closed.compareAndSet(false, true)) return false;
        synchronized (lifecycle) {
            synchronized (inputLock) {
                stopRecording();
                inputGeneration++;
                inputLock.notifyAll();
            }
            synchronized (outputLock) {
                clearPlayback();
                if (player != null) {
                    try { player.pause(); player.flush(); } catch (RuntimeException ignored) { }
                }
            }
            if (screen != null) {
                try { screen.close(); } catch (RuntimeException ignored) { }
            }
            if (camera != null) {
                try { camera.close(); } catch (RuntimeException ignored) { }
            }
            join(microphoneThread);
            join(playbackThread);
            synchronized (inputLock) {
                if (echoCanceler != null) {
                    try { echoCanceler.release(); } catch (RuntimeException ignored) { }
                }
                if (recorder != null) {
                    try { recorder.release(); } catch (RuntimeException ignored) { }
                }
                recorder = null;
                echoCanceler = null;
            }
            synchronized (outputLock) {
                if (player != null) {
                    try { player.release(); } catch (RuntimeException ignored) { }
                }
                player = null;
            }
        }
        return true;
    }

    private static void join(Thread worker) {
        if (worker == null || worker == Thread.currentThread()) return;
        worker.interrupt();
        try { worker.join(1000); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
    }
}
