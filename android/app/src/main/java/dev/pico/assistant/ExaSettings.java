package dev.pico.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;

/** Independent of both the chat endpoint and the Google project. */
final class ExaSettings {
    private static final String ALIAS="pico.exa.v1";
    private final SharedPreferences prefs;

    ExaSettings(Context context) { prefs=context.getSharedPreferences("exa",Context.MODE_PRIVATE); }
    boolean automatic(){return prefs.getBoolean("automatic",true);}
    void automatic(boolean on){prefs.edit().putBoolean("automatic",on).apply();}
    boolean saved(){return prefs.contains("token");}

    void save(String key) throws Exception {
        if(!key.matches("[A-Za-z0-9_.-]{16,256}"))throw new IllegalArgumentException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,CloudSettings.secret(ALIAS,true));
        byte[] token=c.doFinal(key.getBytes(StandardCharsets.US_ASCII));
        if(!prefs.edit().putString("iv",Base64.encodeToString(c.getIV(),Base64.NO_WRAP))
                .putString("token",Base64.encodeToString(token,Base64.NO_WRAP)).commit())
            throw new java.io.IOException();
    }

    String key() throws Exception {
        if(!saved())return "";
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,CloudSettings.secret(ALIAS,false),
                new GCMParameterSpec(128,Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(prefs.getString("token",""),Base64.NO_WRAP)),StandardCharsets.US_ASCII);
    }

    void clear() throws Exception {
        prefs.edit().remove("token").remove("iv").apply();
        CloudSettings.removeSecret(ALIAS);
    }
}
