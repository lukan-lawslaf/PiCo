package dev.pico.assistant.check;

import android.app.Instrumentation;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.os.Bundle;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Base64;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

final class CloudUsb {
    private static final int SHELL_UID = 2000;
    private static final int TRANSFER_TIMEOUT_MS = 20_000;
    private static final int NONCE_LENGTH = 22;
    private static final int MAX_KEY_LENGTH = 512;

    static void run(Instrumentation test, Bundle out, Bundle args) {
        String socket = args.getString("socket", "");
        String hostNonce = args.getString("client", "");
        String save = args.getString("save", "no");
        if (!socket.matches("pico-cloud-[0-9a-f]{32}") || !hostNonce.matches("[A-Za-z0-9_-]{22}")
                || !("no".equals(save) || "yes".equals(save))) {
            throw new IllegalArgumentException("Invalid cloud USB test arguments");
        }

        String key;
        try {
            key = receiveKey(test, socket, hostNonce);
        } catch (Exception failure) {
            throw new IllegalStateException("Cloud USB credential transfer failed");
        }

        try {
            String summary;
            if("gemini".equals(args.getString("provider"))) {
                if(!key.matches("[A-Za-z0-9_.-]{16,256}") || key.startsWith("sk-or-") || !"yes".equals(save))
                    throw new IllegalStateException();
                android.content.Context context=test.getTargetContext();
                Class<?> type=context.getClassLoader().loadClass("dev.pico.assistant.GeminiSettings");
                java.lang.reflect.Constructor<?> ctor=type.getDeclaredConstructor(android.content.Context.class);
                ctor.setAccessible(true);
                Object settings=ctor.newInstance(context);
                java.lang.reflect.Method read=type.getDeclaredMethod("key");
                java.lang.reflect.Method store=type.getDeclaredMethod("save",String.class,String.class);
                java.lang.reflect.Method model=type.getDeclaredMethod("model");
                read.setAccessible(true);store.setAccessible(true);model.setAccessible(true);
                store.invoke(settings,key,model.invoke(settings));
                if(!key.equals(read.invoke(settings))) throw new IllegalStateException();
                summary="Google key encrypted and verified - capture off";
            } else {
                if(!key.startsWith("sk-or-")) throw new IllegalStateException();
                summary=CloudCheck.usbCheck(test.getTargetContext(), key, "yes".equals(save));
            }
            if (summary == null || summary.contains(key) || summary.contains("sk-or-")
                    || !summary.matches("[A-Za-z0-9= -]{1,256}")) {
                throw new IllegalStateException();
            }
            out.putString("cloud_usb", summary);
        } catch (Throwable failure) {
            throw new IllegalStateException("Cloud USB check failed");
        }
    }

    private static String receiveKey(Instrumentation test, String socket, String hostNonce) throws Exception {
        byte[] random = new byte[16];
        new SecureRandom().nextBytes(random);
        String deviceNonce = Base64.encodeToString(random, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        try (LocalServerSocket server = new LocalServerSocket(socket)) {
            Bundle ready = new Bundle();
            ready.putString("cloud_usb_ready", deviceNonce);
            test.sendStatus(1, ready);

            long deadline = SystemClock.elapsedRealtime() + TRANSFER_TIMEOUT_MS;
            StructPollfd poll = new StructPollfd();
            poll.fd = server.getFileDescriptor();
            poll.events = (short) OsConstants.POLLIN;
            StructPollfd[] sockets = {poll};
            while (Os.poll(sockets, remaining(deadline)) > 0 && (poll.revents & OsConstants.POLLIN) != 0) {
                try (LocalSocket peer = server.accept()) {
                    if (peer.getPeerCredentials().getUid() != SHELL_UID) {
                        continue;
                    }
                    return receiveKey(peer, deviceNonce, hostNonce, deadline);
                }
            }
            throw new IOException();
        }
    }

    private static String receiveKey(LocalSocket peer, String deviceNonce, String hostNonce, long deadline)
            throws IOException {
        OutputStream output = peer.getOutputStream();
        output.write(deviceNonce.getBytes(StandardCharsets.US_ASCII));
        output.flush();
        byte[] challenge = new byte[NONCE_LENGTH];
        read(peer, challenge, deadline);
        if (!MessageDigest.isEqual(challenge,
                hostNonce.getBytes(StandardCharsets.US_ASCII))) {
            throw new IOException();
        }
        output.write(1);
        output.flush();

        byte[] header = new byte[2];
        read(peer, header, deadline);
        int length = ((header[0] & 255) << 8) | (header[1] & 255);
        if (length < 7 || length > MAX_KEY_LENGTH) {
            throw new IOException();
        }
        byte[] encoded = new byte[length];
        try {
            read(peer, encoded, deadline);
            String key = new String(encoded, StandardCharsets.US_ASCII);
            if (!key.matches("[A-Za-z0-9_.-]+")) {
                throw new IOException();
            }
            return key;
        } finally {
            Arrays.fill(encoded, (byte) 0);
        }
    }

    private static void read(LocalSocket peer, byte[] value, long deadline) throws IOException {
        InputStream input = peer.getInputStream();
        int offset = 0;
        while (offset < value.length) {
            peer.setSoTimeout(remaining(deadline));
            int count = input.read(value, offset, value.length - offset);
            if (count < 0) {
                throw new IOException();
            }
            offset += count;
        }
    }

    private static int remaining(long deadline) throws IOException {
        long millis = deadline - SystemClock.elapsedRealtime();
        if (millis <= 0) {
            throw new IOException();
        }
        return (int) millis;
    }
}
