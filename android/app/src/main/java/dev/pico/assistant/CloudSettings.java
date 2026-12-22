package dev.pico.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** One active provider. A stored token is bound to the exact base URL. */
final class CloudSettings {
    static final String OPENROUTER="https://openrouter.ai/api/v1";
    static final String NEMOTRON="nvidia/nemotron-3.5-super-vl:free";
    static final String DECIDER="perplexity/pplx-decider-flash-v1.3:free";
    private static final String ALIAS="pico.provider.v1";
    final String base, model;
    final String language;
    final boolean reasoning;
    final String effort;
    static String effort(String value) {
        return value!=null && value.matches("auto|off|low|medium|high") ? value : "auto";
    }
    final boolean enabled, tools, review, saved;
    private final SharedPreferences prefs;

    CloudSettings(Context c) {
        prefs=c.getSharedPreferences("provider",Context.MODE_PRIVATE);
        base=prefs.getString("base",OPENROUTER);
        model=prefs.getString("model",NEMOTRON);
        language=prefs.getString("language","system");
        effort=effort(prefs.getString("effort",prefs.getBoolean("reasoning",true)?"auto":"off"));
        reasoning=!"off".equals(effort);
        saved=prefs.contains("token");
        enabled=saved && prefs.getBoolean("enabled",false);
        tools=prefs.getBoolean("tools",true);
        review=tools && base.equals(OPENROUTER) && prefs.getBoolean("review",false);
    }

    static boolean connected(Context c) {
        ConnectivityManager manager=c.getSystemService(ConnectivityManager.class);
        Network n=manager.getActiveNetwork();
        NetworkCapabilities caps=n==null?null:manager.getNetworkCapabilities(n);
        return caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    static String validBase(String input) {
        String url=input.trim().replaceAll("/+$","");
        URI parsed=URI.create(url);
        if(!"https".equals(parsed.getScheme()) || parsed.getHost()==null ||
                parsed.getRawUserInfo()!=null || parsed.getRawQuery()!=null || parsed.getRawFragment()!=null
                || !parsed.normalize().equals(parsed) || parsed.getPort()>65535 || url.length()>512)
            throw new IllegalArgumentException("Enter an HTTPS API base without credentials, query or fragment.");
        return url;
    }

    private static KeyStore store() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return ks;
    }

    private static SecretKey secret(boolean create) throws Exception {
        return secret(ALIAS,create);
    }
    static synchronized SecretKey secret(String alias,boolean create) throws Exception {
        SecretKey key=(SecretKey)store().getKey(alias,null);
        if(key!=null || !create) return key;
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }

    void save(String url,String id,String key,boolean on,boolean actions,boolean check) throws Exception {
        save(url,id,key,on,actions,check,model.equals(id) && base.equals(validBase(url))?effort:"auto",language);
    }

    String voiceTag() {
        if(!"system".equals(language)) return language;
        // Let Android pick an installed regional variant of the system language.
        String code=java.util.Locale.getDefault().getLanguage();
        return code.isEmpty()?null:code;
    }

    void save(String url,String id,String key,boolean on,boolean actions,boolean check,
              boolean think,String voiceTag) throws Exception {
        save(url,id,key,on,actions,check,think?"auto":"off",voiceTag);
    }
    void save(String url,String id,String key,boolean on,boolean actions,boolean check,
              String preference,String voiceTag) throws Exception {
        String level=OPENROUTER.equals(validBase(url))?effort(preference):"auto";
        url=validBase(url);
        id=id.trim();
        if(!id.matches("[A-Za-z0-9_./:@+-]{1,180}") || DECIDER.equals(id))
            throw new IllegalArgumentException("Enter a chat model ID. Decider is a separate action check.");
        if(check && actions && !OPENROUTER.equals(url))
            throw new IllegalArgumentException("Turn off Decider before using another provider.");
        if(key.isEmpty() && (!saved || !base.equals(url)))
            throw new IllegalArgumentException("Enter a key for this API base.");
        SharedPreferences.Editor editor=prefs.edit();
        if(!key.isEmpty()) {
            if(!key.matches("[!-~]{1,1024}")) throw new IllegalArgumentException("Check the API key format.");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE,secret(true));
            cipher.updateAAD(url.getBytes(StandardCharsets.UTF_8));
            editor.putString("iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP));
            editor.putString("token",Base64.encodeToString(
                    cipher.doFinal(key.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP));
        }
        if(!editor.putString("base",url).putString("model",id).putBoolean("enabled",on)
                .putString("effort",level).putBoolean("reasoning",!"off".equals(level)).putString("language",voiceTag)
                .putBoolean("tools",actions).putBoolean("review",actions && check).commit())
            throw new java.io.IOException();
    }

    String key() throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,secret(false),new GCMParameterSpec(128,
                Base64.decode(prefs.getString("iv",""),Base64.NO_WRAP)));
        cipher.updateAAD(base.getBytes(StandardCharsets.UTF_8));
        return new String(cipher.doFinal(Base64.decode(prefs.getString("token",""),Base64.NO_WRAP)),
                StandardCharsets.UTF_8);
    }

    void clear() throws Exception {
        if(!prefs.edit().clear().commit()) throw new java.io.IOException();
        store().deleteEntry(ALIAS);
    }

    static void removeSecret(String alias) throws Exception { store().deleteEntry(alias); }
}
