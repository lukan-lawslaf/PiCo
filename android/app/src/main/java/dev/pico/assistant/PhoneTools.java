package dev.pico.assistant;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/** Runs the allowlisted phone actions and hands communication off to Android apps. */
final class PhoneTools {
    private static final int CONTACTS_PERMISSION = 103;
    private static final int MAX_CONTACT_CHOICES = 12;
    private static final Map<MainActivity, ContactRequest> pendingPermission = new WeakHashMap<>();

    private PhoneTools() {}

    static void execute(MainActivity activity, String name, JSONObject args) {
        switch (name) {
            case "set_volume":
                setVolume(activity, args == null ? null : args.opt("percent"));
                break;
            case "toggle_flashlight":
                setFlashlight(activity, stringArg(args, "state").trim().toLowerCase(Locale.ROOT));
                break;
            case "get_battery":
                activity.reply(battery(activity));
                break;
            case "open_settings":
                openSettings(activity, stringArg(args, "section"));
                break;
            case "find_contact":
            case "draft_message":
            case "open_whatsapp_chat":
            case "dial_contact":
                String contact = stringArg(args, "contact").trim();
                String message = stringArg(args, "text");
                if (contact.isEmpty()) {
                    activity.reply("Which contact do you mean?");
                } else if (name.equals("draft_message") && message.trim().isEmpty()) {
                    activity.reply("What would you like the message to say?");
                } else {
                    withContacts(activity, new ContactRequest(name, contact, message));
                }
                break;
            default:
                activity.reply("That phone action isn’t available.");
        }
    }

    private static String stringArg(JSONObject args, String key) {
        Object value = args == null ? null : args.opt(key);
        return value instanceof String ? (String) value : "";
    }

    private static void setVolume(MainActivity activity, Object value) {
        double percent = value instanceof Number ? ((Number) value).doubleValue() : Double.NaN;
        if (percent < 0 || percent > 100 || percent != Math.rint(percent)) {
            activity.reply("Choose a volume percentage from 0 to 100.");
            return;
        }
        AudioManager audio = activity.getSystemService(AudioManager.class);
        if (audio == null || audio.isVolumeFixed()) {
            activity.reply("Media volume can’t be changed on this device.");
            return;
        }
        int stream = AudioManager.STREAM_MUSIC;
        int min = Build.VERSION.SDK_INT >= 28 ? audio.getStreamMinVolume(stream) : 0;
        int max = audio.getStreamMaxVolume(stream);
        if (max <= min) {
            activity.reply("Media volume can’t be changed on this device.");
            return;
        }
        int index = min + (int) Math.round((max - min) * percent / 100);
        try {
            audio.setStreamVolume(stream, index, AudioManager.FLAG_SHOW_UI);
            int actual = (int) Math.round(100.0 * (audio.getStreamVolume(stream) - min) / (max - min));
            activity.reply("Media volume is " + actual + "%.");
        } catch (SecurityException unavailable) {
            activity.reply("Android blocked the media volume change.");
        }
    }

    private static String battery(MainActivity activity) {
        BatteryManager manager = activity.getSystemService(BatteryManager.class);
        int percent = manager == null ? -1 : manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        Intent battery = activity.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if ((percent < 0 || percent > 100) && battery != null) {
            int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) percent = Math.round(100f * level / scale);
        }
        if (percent < 0 || percent > 100) return "Battery status isn’t available.";
        int status = battery == null ? BatteryManager.BATTERY_STATUS_UNKNOWN
                : battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
        return "Battery is at " + percent + "%"
                + (status == BatteryManager.BATTERY_STATUS_CHARGING ? " and charging." : ".");
    }

    private static void setFlashlight(MainActivity activity, String state) {
        if (!state.equals("on") && !state.equals("off") && !state.equals("toggle")) {
            activity.reply("Choose flashlight on, off, or toggle.");
            return;
        }
        CameraManager cameras = activity.getSystemService(CameraManager.class);
        try {
            String cameraId = cameras == null ? null : flashCamera(cameras);
            if (cameraId == null) {
                activity.reply("This device doesn’t have an available flashlight.");
            } else if (state.equals("toggle")) {
                toggleFlashlight(activity, cameras, cameraId);
            } else {
                changeFlashlight(activity, cameras, cameraId, state.equals("on"));
            }
        } catch (CameraAccessException | IllegalArgumentException | SecurityException unavailable) {
            activity.reply("The flashlight is unavailable right now.");
        }
    }

    private static String flashCamera(CameraManager cameras) throws CameraAccessException {
        String firstFlash = null;
        for (String id : cameras.getCameraIdList()) {
            CameraCharacteristics camera = cameras.getCameraCharacteristics(id);
            if (!Boolean.TRUE.equals(camera.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) continue;
            if (Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(camera.get(CameraCharacteristics.LENS_FACING))) {
                return id;
            }
            if (firstFlash == null) firstFlash = id;
        }
        return firstFlash;
    }

    private static void toggleFlashlight(MainActivity activity, CameraManager cameras, String cameraId) {
        Handler main = new Handler(Looper.getMainLooper());
        CameraManager.TorchCallback callback = new CameraManager.TorchCallback() {
            private boolean finished;

            private void finish(Boolean enabled) {
                if (finished) return;
                finished = true;
                cameras.unregisterTorchCallback(this);
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (enabled == null) {
                    activity.reply("The flashlight is unavailable right now.");
                } else {
                    changeFlashlight(activity, cameras, cameraId, !enabled);
                }
            }

            @Override public void onTorchModeChanged(String id, boolean enabled) {
                if (cameraId.equals(id)) finish(enabled);
            }

            @Override public void onTorchModeUnavailable(String id) {
                if (cameraId.equals(id)) finish(null);
            }
        };
        cameras.registerTorchCallback(callback, main);
        main.postDelayed(() -> callback.onTorchModeUnavailable(cameraId), 1000);
    }

    private static void changeFlashlight(MainActivity activity, CameraManager cameras, String id, boolean enabled) {
        try {
            cameras.setTorchMode(id, enabled);
            activity.reply(enabled ? "Flashlight is on." : "Flashlight is off.");
        } catch (CameraAccessException | IllegalArgumentException | SecurityException unavailable) {
            activity.reply("The flashlight is unavailable right now.");
        }
    }

    static String settingsAction(String section) {
        String action;
        switch (section.trim().toLowerCase(Locale.ROOT)) {
            case "alarms": return android.provider.AlarmClock.ACTION_SHOW_ALARMS;
            case "":
            case "main":
            case "general":
            case "settings": action = Settings.ACTION_SETTINGS; break;
            case "wifi":
            case "wi-fi": action = Settings.ACTION_WIFI_SETTINGS; break;
            case "bluetooth": action = Settings.ACTION_BLUETOOTH_SETTINGS; break;
            case "sound":
            case "volume": action = Settings.ACTION_SOUND_SETTINGS; break;
            case "display": action = Settings.ACTION_DISPLAY_SETTINGS; break;
            case "battery": action = Settings.ACTION_BATTERY_SAVER_SETTINGS; break;
            case "network":
            case "internet": action = Settings.ACTION_WIRELESS_SETTINGS; break;
            case "airplane mode":
            case "airplane_mode": action = Settings.ACTION_AIRPLANE_MODE_SETTINGS; break;
            case "notifications": action = Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS; break;
            case "apps": action = Settings.ACTION_APPLICATION_SETTINGS; break;
            case "accessibility": action = Settings.ACTION_ACCESSIBILITY_SETTINGS; break;
            case "location": action = Settings.ACTION_LOCATION_SOURCE_SETTINGS; break;
            case "security": action = Settings.ACTION_SECURITY_SETTINGS; break;
            default: return null;
        }
        return action;
    }

    private static void openSettings(MainActivity activity, String section) {
        String action=settingsAction(section);
        if(action==null){activity.reply("I can’t open that Settings section.");return;}
        boolean opened = launch(activity, new Intent(action));
        if (!opened && Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS.equals(action)) {
            opened = launch(activity, new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, activity.getPackageName()));
        }
        activity.reply(opened ? "Opening Settings."
                : "That Settings screen isn’t available on this device.");
    }

    private static void withContacts(MainActivity activity, ContactRequest request) {
        if (activity.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            lookup(activity, request);
            return;
        }
        if (pendingPermission.containsKey(activity)) return;
        pendingPermission.put(activity, request);
        activity.requestPermissions(new String[] {Manifest.permission.READ_CONTACTS}, CONTACTS_PERMISSION);
    }

    static void onRequestPermissionsResult(MainActivity activity, int code, int[] grants) {
        if (code != CONTACTS_PERMISSION) return;
        ContactRequest request = pendingPermission.remove(activity);
        if (request == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED) {
            lookup(activity, request);
        } else {
            activity.reply("Contacts access is off. You can allow it in Android’s Pico permissions.");
        }
    }

    static void onDestroy(MainActivity activity) {
        pendingPermission.remove(activity);
    }

    private static final java.util.concurrent.ExecutorService contactWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    private static void lookup(MainActivity activity, ContactRequest request) {
        contactWorker.execute(() -> {
            try {
                List<Contact> found=find(activity,request.name);
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed() && activity.isActive())
                        showMatches(activity,request,found);
                    else if (!activity.isFinishing() && !activity.isDestroyed())
                        activity.reply("Please return to Pico and try the contact again.");
                });
            } catch (RuntimeException error) {
                activity.runOnUiThread(() -> {
                    if (!activity.isDestroyed()) activity.reply("I couldn’t read contacts. Check Pico’s permissions.");
                });
            }
        });
    }

    private static void showMatches(MainActivity activity, ContactRequest request, List<Contact> choices) {
        if (choices.isEmpty()) {
            activity.reply("I couldn’t find a saved phone number for " + request.name + ".");
        } else if (choices.size() > MAX_CONTACT_CHOICES) {
            activity.reply("Several saved numbers match. Try a more specific contact name.");
        } else if (choices.size() == 1) {
            preview(activity, request, choices.get(0));
        } else {
            String[] labels = new String[choices.size()];
            for (int i = 0; i < labels.length; i++) labels[i] = choices.get(i).label();
            new AlertDialog.Builder(activity).setTitle("Choose a saved number")
                    .setItems(labels, (dialog, index) -> preview(activity, request, choices.get(index)))
                    .setNegativeButton("Cancel", null).show();
        }
    }

    private static List<Contact> find(MainActivity activity, String name) {
        Uri contacts = Phone.CONTENT_FILTER_URI.buildUpon().appendPath(name).build();
        String[] columns = {Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER,
                Phone.NORMALIZED_NUMBER, Phone.TYPE, Phone.LABEL};
        Map<String, Contact> exact = new LinkedHashMap<>();
        Map<String, Contact> partial = new LinkedHashMap<>();
        try (Cursor rows = activity.getContentResolver().query(contacts, columns, null, null,
                Phone.DISPLAY_NAME_PRIMARY + " ASC")) {
            while (rows != null && rows.moveToNext()) {
                String displayName = rows.getString(1);
                String number = rows.getString(2);
                String international = rows.getString(3);
                if (displayName == null || number == null || number.trim().isEmpty()) continue;
                String normalized = international == null ? PhoneNumberUtils.stripSeparators(number) : international;
                boolean exactMatch = displayName.trim().equalsIgnoreCase(name)
                        || normalized.equals(PhoneNumberUtils.stripSeparators(name));
                Map<String, Contact> matches = exactMatch ? exact : partial;
                if (matches.size() > MAX_CONTACT_CHOICES) continue;
                String type = Phone.getTypeLabel(activity.getResources(), rows.getInt(4), rows.getString(5)).toString();
                matches.putIfAbsent(rows.getLong(0) + ":" + normalized, new Contact(displayName, number, international, type));
            }
        }
        return new ArrayList<>((exact.isEmpty() ? partial : exact).values());
    }

    private static void preview(MainActivity activity, ContactRequest request, Contact contact) {
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity).setMessage(contact.label());
        switch (request.action) {
            case "find_contact":
                dialog.setTitle("Saved contact").setPositiveButton("Done", null).show();
                break;
            case "draft_message":
                dialog.setTitle("Review message draft").setMessage(contact.label() + "\n\n" + request.text)
                        .setPositiveButton("Open Messages", (box, button) -> {
                            Intent draft = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", contact.number, null))
                                    .putExtra("sms_body", request.text);
                            activity.reply(launch(activity, draft) ? "Opening your draft in Messages."
                                    : "I couldn’t open a messaging app.");
                        }).setNegativeButton("Cancel", null).show();
                break;
            case "open_whatsapp_chat":
                String number = whatsAppNumber(activity, contact);
                if (number == null) {
                    activity.reply("Save the contact’s phone number with its country code to open WhatsApp.");
                } else {
                    boolean draft=!request.text.isEmpty();
                    dialog.setTitle(draft?"Review WhatsApp draft":"Open WhatsApp chat?")
                            .setMessage(contact.name + "\n" + number + (draft?"\n\n"+request.text:""))
                            .setPositiveButton("Open WhatsApp", (box, button) -> openWhatsApp(activity, contact.name, number,request.text))
                            .setNegativeButton("Cancel", null).show();
                }
                break;
            case "dial_contact":
                dialog.setTitle("Open dialer?").setPositiveButton("Open dialer", (box, button) -> {
                    Intent dial = new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", contact.number, null));
                    activity.reply(launch(activity, dial) ? "Opening the dialer for " + contact.name + "."
                            : "I couldn’t open a dialer.");
                }).setNegativeButton("Cancel", null).show();
                break;
            default:
                throw new IllegalArgumentException("Unknown contact action");
        }
    }

    private static String whatsAppNumber(MainActivity activity, Contact contact) {
        String number = contact.international;
        if (number == null || !number.matches("\\+[1-9][0-9]{6,14}")) {
            number = PhoneNumberUtils.formatNumberToE164(contact.number, country(activity));
        }
        return number != null && number.matches("\\+[1-9][0-9]{6,14}") ? number : null;
    }

    static Uri whatsappUri(String number,String text){
        Uri.Builder chat=new Uri.Builder().scheme("https").authority("wa.me").appendPath(number.substring(1));
        if(!text.isEmpty())chat.appendQueryParameter("text",text);
        return chat.build();
    }

    private static void openWhatsApp(MainActivity activity, String name, String number,String text) {
        Uri chat = whatsappUri(number,text);
        Intent link = new Intent(Intent.ACTION_VIEW, chat).setPackage("com.whatsapp");
        boolean opened = launch(activity, link) || launch(activity, link.setPackage("com.whatsapp.w4b"));
        activity.reply(opened ? "Opening WhatsApp for " + name + (text.isEmpty()?".":". Check the draft and tap Send yourself.")
                : "I couldn’t open a WhatsApp app for that number.");
    }

    private static String country(MainActivity activity) {
        TelephonyManager phone = activity.getSystemService(TelephonyManager.class);
        if (phone != null) {
            try {
                String country = phone.getSimCountryIso();
                if (country != null && !country.isEmpty()) return country.toUpperCase(Locale.ROOT);
            } catch (UnsupportedOperationException unavailable) {
                // Tablets without a SIM can use the system locale.
            }
        }
        return Locale.getDefault().getCountry();
    }

    private static boolean launch(MainActivity activity, Intent intent) {
        try {
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            return false;
        }
    }

    private static final class ContactRequest {
        final String action;
        final String name;
        final String text;

        ContactRequest(String action, String name, String text) {
            this.action = action;
            this.name = name;
            this.text = text;
        }
    }

    private static final class Contact {
        final String name;
        final String number;
        final String international;
        final String type;

        Contact(String name, String number, String international, String type) {
            this.name = name;
            this.number = number;
            this.international = international;
            this.type = type;
        }

        String label() {
            return name + " · " + type + "\n" + number;
        }
    }
}
