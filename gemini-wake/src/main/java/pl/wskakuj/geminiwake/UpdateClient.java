// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.media.AudioManager;
import android.util.Log;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

final class UpdateClient {
    static final int NOTICE = 19;
    static final String CHANNEL = "wake_updates";
    static final String RESULT = "pl.wskakuj.geminiwake.UPDATE_RESULT";
    static volatile int progress = -1;
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final class NoRelease extends IOException {}
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(WakeService.PREFS, Context.MODE_PRIVATE);
    }
    static void status(Context c, String text) {
        prefs(c).edit().putString("update_status", text).apply();
        Log.i(WakeService.TAG, "UPDATE " + text);
    }
    static Notification.Builder notification(Context c, String title, String text) {
        c.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "Aktualizacje GeminiWake", NotificationManager.IMPORTANCE_DEFAULT));
        return new Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title).setContentText(text).setOnlyAlertOnce(true);
    }
    static void notify(Context c, String text) {
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        PendingIntent open = PendingIntent.getActivity(c, 31, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        c.getSystemService(NotificationManager.class).notify(NOTICE,
                notification(c, "GeminiWake", text).setContentIntent(open).setAutoCancel(true).build());
    }
    private static void ensureRunning(Context c, boolean manual, AtomicBoolean stopped) throws InterruptedIOException {
        if (stopped.get() || (!manual && !UpdateScheduler.enabled(c)))
            throw new InterruptedIOException("Anulowano aktualizację");
    }
    private static HttpURLConnection connect(String address) throws IOException {
        for (int i = 0; i < 6; i++) {
            if (!UpdatePolicy.trustedUrl(address)) throw new IOException("Niezaufany adres aktualizacji");
            HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("User-Agent", "GeminiWake-Updater");
            conn.setRequestProperty("Accept", "application/octet-stream, application/json");
            try {
                int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    String next = conn.getHeaderField("Location");
                    if (next == null) throw new IOException("Brak adresu przekierowania");
                    address = new URL(new URL(address), next).toString();
                    conn.disconnect();
                    continue;
                }
                if (code == 404 && UpdatePolicy.API.equals(address)) throw new NoRelease();
                if (code != 200) throw new IOException("GitHub HTTP " + code);
                return conn;
            } catch (IOException | RuntimeException error) { conn.disconnect(); throw error; }
        }
        throw new IOException("Za dużo przekierowań");
    }
    private static JSONObject json(Context c, String url, boolean manual, AtomicBoolean stopped) throws Exception {
        HttpURLConnection conn = connect(url);
        try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                ensureRunning(c, manual, stopped);
                if (out.size() + n > 256 * 1024) throw new IOException("Za duże metadane");
                out.write(buf, 0, n);
            }
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally { conn.disconnect(); }
    }
    private static String asset(JSONArray assets, String tag, String name) throws Exception {
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.getJSONObject(i);
            if (!name.equals(a.optString("name"))) continue;
            String address = a.getString("browser_download_url");
            if (!UpdatePolicy.assetUrl(tag, name).equals(address))
                throw new IOException("Nieprawidłowy adres pliku wydania");
            return address;
        }
        throw new IOException("Brak pliku " + name);
    }
    private static String hex(byte[] bytes) {
        StringBuilder s = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) s.append(String.format(java.util.Locale.US, "%02x", b & 255));
        return s.toString();
    }
    private static Set<String> signers(PackageInfo info) throws Exception {
        if (info == null || info.signingInfo == null) throw new IOException("Brak podpisu APK");
        Set<String> out = new HashSet<>();
        for (Signature cert : info.signingInfo.getApkContentsSigners())
            out.add(hex(MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())));
        if (out.isEmpty()) throw new IOException("Brak certyfikatu");
        return out;
    }
    private static boolean idle(Context c) {
        AudioManager audio = c.getSystemService(AudioManager.class);
        int mode = audio.getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_RINGTONE) return false;
        if (WakeService.active) return "LISTENING".equals(WakeService.phase);
        for (android.media.AudioRecordingConfiguration r : audio.getActiveRecordingConfigurations())
            if (!r.isClientSilenced()) return false;
        return true;
    }
    static boolean run(Context c, boolean manual, AtomicBoolean stopped) {
        if (!BUSY.compareAndSet(false, true)) return manual;
        File apk = null;
        int newSession = -1;
        boolean committed = false;
        try {
            ensureRunning(c, manual, stopped);
            PackageManager pm = c.getPackageManager();
            PackageInstaller installer = pm.getPackageInstaller();
            int previous = prefs(c).getInt("update_session_id", -1);
            if (previous >= 0 && installer.getSessionInfo(previous) != null) {
                status(c, "Aktualizacja oczekuje na zakończenie instalacji.");
                return false;
            }
            prefs(c).edit().remove("update_session_id").apply();
            status(c, "Sprawdzanie GitHub Releases…");
            prefs(c).edit().putLong("update_last_check", System.currentTimeMillis()).apply();
            JSONObject release = json(c, UpdatePolicy.API, manual, stopped);
            String tag = release.getString("tag_name");
            if (release.optBoolean("draft") || release.optBoolean("prerelease")
                    || !tag.startsWith("geminiwake-v") || !UpdatePolicy.validVersion(tag.substring(12))) {
                status(c, "Brak stabilnego wydania GeminiWake.");
                return false;
            }
            JSONArray assets = release.getJSONArray("assets");
            JSONObject m = json(c, asset(assets, tag, "update.json"), manual, stopped);
            String version = m.getString("version"), name = m.getString("apk"), hash = m.getString("sha256");
            long code = m.getLong("versionCode"), size = m.getLong("size");
            PackageInfo installed = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (code <= installed.getLongVersionCode()) { status(c, "Masz aktualną wersję."); return false; }
            if (!UpdatePolicy.validRelease(tag, version, code, installed.getLongVersionCode(), hash, size, name))
                throw new IOException("Nieprawidłowe metadane wydania");
            if (!pm.canRequestPackageInstalls()) {
                status(c, "Dostępna " + version + ". Zezwól na instalację aktualizacji.");
                notify(c, "Nowa wersja " + version + " — wymagane zezwolenie.");
                return false;
            }
            if (!idle(c)) {
                status(c, "Dostępna " + version + ". Aktualizacja odłożona: aktywne audio.");
                return true;
            }
            apk = File.createTempFile("gemini-update-", ".apk", c.getCacheDir());
            HttpURLConnection conn = connect(asset(assets, tag, name));
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long total = 0;
            progress = 0;
            status(c, "Pobieranie " + version + "…");
            try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    ensureRunning(c, manual, stopped);
                    total += n;
                    if (total > size || total > UpdatePolicy.MAX_APK) throw new IOException("Nieprawidłowy rozmiar APK");
                    out.write(buffer, 0, n); digest.update(buffer, 0, n);
                    progress = (int)(100 * total / size);
                }
            } finally { conn.disconnect(); }
            if (total != size || !hash.equals(hex(digest.digest()))) throw new IOException("Niezgodna suma SHA-256 APK");
            status(c, "Weryfikacja pakietu i podpisu…");
            PackageInfo archive = pm.getPackageArchiveInfo(apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            if (archive == null || !c.getPackageName().equals(archive.packageName)
                    || code != archive.getLongVersionCode() || !version.equals(archive.versionName))
                throw new IOException("Niewłaściwy pakiet lub wersja APK");
            if (!signers(installed).equals(signers(archive)))
                throw new IOException("Podpis niezgodny. Wymagana jednorazowa instalacja stabilnie podpisanej wersji.");
            ensureRunning(c, manual, stopped);
            if (!idle(c)) { status(c, "Instalacja odłożona: aktywne audio."); return true; }
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(c.getPackageName());
            params.setSize(size);
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            newSession = installer.createSession(params);
            try (PackageInstaller.Session session = installer.openSession(newSession);
                 InputStream in = new FileInputStream(apk)) {
                try (OutputStream out = session.openWrite("base.apk", 0, size)) {
                    byte[] buffer = new byte[65536]; int n;
                    while ((n = in.read(buffer)) != -1) {
                        ensureRunning(c, manual, stopped);
                        out.write(buffer, 0, n);
                    }
                    session.fsync(out);
                }
                ensureRunning(c, manual, stopped);
                if (!idle(c)) { status(c, "Instalacja odłożona: aktywne audio."); return true; }
                PendingIntent callback = PendingIntent.getBroadcast(c, newSession,
                        new Intent(c, UpdateReceiver.class).setAction(RESULT),
                        PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                prefs(c).edit().putInt("update_session_id", newSession).putLong("update_target_code", code).commit();
                status(c, "Instalowanie " + version + "…");
                session.commit(callback.getIntentSender());
                committed = true;
            }
            return false;
        } catch (NoRelease none) {
            status(c, "Brak opublikowanej podpisanej wersji.");
            return false;
        } catch (InterruptedIOException cancelled) {
            status(c, "Pobieranie przerwane.");
            return !stopped.get() && (manual || UpdateScheduler.enabled(c));
        } catch (Exception error) {
            status(c, "Aktualizacja: " + error.getMessage());
            Log.w(WakeService.TAG, "UPDATE_FAILED", error);
            return false;
        } finally {
            if (newSession >= 0 && !committed) {
                try { c.getPackageManager().getPackageInstaller().abandonSession(newSession); }
                catch (RuntimeException ignored) {}
                prefs(c).edit().remove("update_session_id").apply();
            }
            if (apk != null) apk.delete();
            progress = -1;
            BUSY.set(false);
        }
    }
    static void afterReplacement(Context c) {
        long target = prefs(c).getLong("update_target_code", -1);
        try {
            PackageInfo installed = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            if (target > 0 && installed.getLongVersionCode() >= target) {
                prefs(c).edit().remove("update_session_id").remove("update_target_code").apply();
                status(c, "Zainstalowano " + installed.versionName);
                c.getSystemService(NotificationManager.class).cancel(NOTICE);
            }
        } catch (PackageManager.NameNotFoundException ignored) {}
        File[] files = c.getCacheDir().listFiles((dir, name) -> name.startsWith("gemini-update-") && name.endsWith(".apk"));
        if (files != null) for (File f : files) f.delete();
    }
}
