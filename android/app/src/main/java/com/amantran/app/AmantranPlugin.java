package com.amantran.app;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.util.Base64;

import androidx.core.content.FileProvider;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Native parts of Amantran:
 * - reads the phone's contacts and marks the ones on WhatsApp, using the entries WhatsApp
 *   itself adds to the phone's contacts (no WhatsApp API is involved);
 * - opens a guest's WhatsApp chat with the card photo attached and the message as its caption.
 *   The host always taps Send in WhatsApp; nothing is sent automatically.
 */
@CapacitorPlugin(
    name = "Amantran",
    permissions = { @Permission(strings = { Manifest.permission.READ_CONTACTS }, alias = "contacts") }
)
public class AmantranPlugin extends Plugin {

    private static final String WHATSAPP = "com.whatsapp";
    private static final String WHATSAPP_BUSINESS = "com.whatsapp.w4b";
    private static final String[] WHATSAPP_PROFILE_MIMETYPES = {
        "vnd.android.cursor.item/vnd.com.whatsapp.profile",
        "vnd.android.cursor.item/vnd.com.whatsapp.w4b.profile",
    };

    @PluginMethod
    public void getContacts(PluginCall call) {
        if (getPermissionState("contacts") != PermissionState.GRANTED) {
            requestPermissionForAlias("contacts", call, "contactsPermissionCallback");
            return;
        }
        loadContacts(call);
    }

    @PermissionCallback
    private void contactsPermissionCallback(PluginCall call) {
        if (getPermissionState("contacts") == PermissionState.GRANTED) {
            loadContacts(call);
        } else {
            call.reject("Contacts permission was not given", "permission_denied");
        }
    }

    private static String digits(String value) {
        return value == null ? "" : value.replaceAll("[^0-9]", "");
    }

    private void loadContacts(PluginCall call) {
        getBridge().execute(() -> {
            try {
                ContentResolver resolver = getContext().getContentResolver();

                // Numbers WhatsApp has marked as WhatsApp users, e.g. "919876543210@s.whatsapp.net".
                Set<String> whatsappNumbers = new HashSet<>();
                String placeholders = "?,?";
                try (Cursor c = resolver.query(
                    ContactsContract.Data.CONTENT_URI,
                    new String[] { ContactsContract.Data.DATA1 },
                    ContactsContract.Data.MIMETYPE + " IN (" + placeholders + ")",
                    WHATSAPP_PROFILE_MIMETYPES,
                    null
                )) {
                    while (c != null && c.moveToNext()) {
                        String jid = c.getString(0);
                        if (jid != null && jid.contains("@")) whatsappNumbers.add(digits(jid.substring(0, jid.indexOf('@'))));
                    }
                }

                // Contacts that WhatsApp has linked to its own account on this phone.
                Set<Long> whatsappContactIds = new HashSet<>();
                try (Cursor c = resolver.query(
                    ContactsContract.RawContacts.CONTENT_URI,
                    new String[] { ContactsContract.RawContacts.CONTACT_ID },
                    ContactsContract.RawContacts.ACCOUNT_TYPE + " IN (?,?)",
                    new String[] { WHATSAPP, WHATSAPP_BUSINESS },
                    null
                )) {
                    while (c != null && c.moveToNext()) whatsappContactIds.add(c.getLong(0));
                }

                Map<Long, JSObject> contacts = new LinkedHashMap<>();
                Map<Long, Set<String>> seenNumbers = new LinkedHashMap<>();
                try (Cursor c = resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    new String[] {
                        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER,
                        ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
                    },
                    null,
                    null,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
                )) {
                    while (c != null && c.moveToNext()) {
                        long id = c.getLong(0);
                        String name = c.getString(1);
                        String number = c.getString(2);
                        String normalized = c.getString(3);
                        if (number == null || number.trim().isEmpty()) continue;

                        String key = digits(normalized != null ? normalized : number);
                        Set<String> seen = seenNumbers.computeIfAbsent(id, k -> new HashSet<>());
                        if (!seen.add(key.length() > 10 ? key.substring(key.length() - 10) : key)) continue;

                        JSObject contact = contacts.get(id);
                        if (contact == null) {
                            contact = new JSObject();
                            contact.put("id", String.valueOf(id));
                            contact.put("name", name == null ? "" : name);
                            contact.put("phones", new JSArray());
                            contact.put("whatsapp", whatsappContactIds.contains(id));
                            contacts.put(id, contact);
                        }
                        boolean onWhatsApp = !key.isEmpty() && whatsappNumbers.contains(key);
                        JSObject phone = new JSObject();
                        phone.put("number", number);
                        phone.put("normalized", normalized);
                        phone.put("whatsapp", onWhatsApp);
                        ((JSArray) contact.get("phones")).put(phone);
                        if (onWhatsApp) contact.put("whatsapp", true);
                    }
                }

                JSArray list = new JSArray();
                for (JSObject contact : contacts.values()) list.put(contact);
                JSObject result = new JSObject();
                result.put("contacts", list);
                result.put("whatsappInfoAvailable", !whatsappNumbers.isEmpty() || !whatsappContactIds.isEmpty());
                call.resolve(result);
            } catch (Exception e) {
                call.reject("Couldn't read contacts: " + e.getMessage(), "read_failed");
            }
        });
    }

    private boolean isInstalled(String pkg) {
        try {
            getContext().getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    @PluginMethod
    public void whatsappStatus(PluginCall call) {
        JSObject result = new JSObject();
        result.put("whatsapp", isInstalled(WHATSAPP));
        result.put("business", isInstalled(WHATSAPP_BUSINESS));
        call.resolve(result);
    }

    /**
     * Opens WhatsApp with the card photo attached and the message as its caption.
     * With direct=true and a phone number, WhatsApp opens that person's chat; otherwise
     * WhatsApp asks which chat to send to.
     */
    @PluginMethod
    public void shareToWhatsApp(PluginCall call) {
        String imageBase64 = call.getString("imageBase64");
        String text = call.getString("text", "");
        String phone = digits(call.getString("phone", ""));
        String pkg = call.getString("package", WHATSAPP);
        boolean direct = Boolean.TRUE.equals(call.getBoolean("direct", true));
        if (imageBase64 == null || imageBase64.isEmpty()) {
            call.reject("No card image", "no_image");
            return;
        }
        if (!WHATSAPP.equals(pkg) && !WHATSAPP_BUSINESS.equals(pkg)) pkg = WHATSAPP;
        if (!isInstalled(pkg)) {
            call.reject("WhatsApp isn't installed", "not_installed");
            return;
        }

        try {
            File dir = new File(getContext().getCacheDir(), "cards");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("No cache folder");
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) if (f.lastModified() < System.currentTimeMillis() - 60 * 60 * 1000) f.delete();

            String base64 = imageBase64.contains(",") ? imageBase64.substring(imageBase64.indexOf(',') + 1) : imageBase64;
            File file = new File(dir, "invitation-" + System.currentTimeMillis() + ".jpg");
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(Base64.decode(base64, Base64.DEFAULT));
            }
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file);

            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType("image/jpeg");
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.putExtra(Intent.EXTRA_TEXT, text);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (direct && !phone.isEmpty()) intent.putExtra("jid", phone + "@s.whatsapp.net");
            intent.setPackage(pkg);
            getActivity().startActivity(intent);
            call.resolve();
        } catch (ActivityNotFoundException e) {
            call.reject("WhatsApp isn't installed", "not_installed");
        } catch (Exception e) {
            call.reject("Couldn't open WhatsApp: " + e.getMessage(), "share_failed");
        }
    }
}
