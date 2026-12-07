// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

/** Explicitly armed microphone service. Test mode continues after hits; normal mode is one-shot. */
public final class WakeService extends Service {
    static final String TAG = "GeminiWake";
    static final String START = "pl.wskakuj.geminiwake.START";
    static final String STOP = "pl.wskakuj.geminiwake.STOP";
    static final String PREFS = "wake";
    static final String CHANNEL = "wake_listening";
    private static final int NOTICE = 17;
    private static final long SESSION_MS = 30 * 60 * 1000L;
    static volatile boolean active;
    static volatile String status = "Nie nasluchuje";
    private volatile boolean cancelled;
    private volatile Thread worker;
    private PowerManager.WakeLock lock;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? "" : intent.getAction();
        if (STOP.equals(action)) {
            cancelled = true;
            if (worker == null) stopSelf();
            return START_NOT_STICKY;
        }
        if (!START.equals(action)) {
            if (worker == null) stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null) return START_NOT_STICKY;
        int phrase = intent.getIntExtra("phrase", 0) == 1 ? 1 : 0;
        float requested = intent.getFloatExtra("threshold", 0.20f);
        final float threshold = Float.isFinite(requested) ? Math.max(0.05f, Math.min(0.80f, requested)) : 0.20f;
        float requestedScore = intent.getFloatExtra("score", 2.5f);
        final float score = Float.isFinite(requestedScore) ? Math.max(1.0f, Math.min(4.0f, requestedScore)) : 2.5f;
        boolean test = intent.getBooleanExtra("test", false);
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "GeminiWake: nasluchiwanie",
                    NotificationManager.IMPORTANCE_LOW));
            startForeground(NOTICE, notification("Ladowanie modelu: " + WakeEngine.label(phrase)),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            PowerManager pm = getSystemService(PowerManager.class);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeminiWake:Listening");
            lock.setReferenceCounted(false);
            lock.acquire(SESSION_MS + 15000L);
        } catch (RuntimeException error) {
            setStatus("START_ERROR: " + error.getClass().getSimpleName());
            Log.e(TAG, "START_ERROR", error);
            active = false;
            releaseLock();
            stopSelf();
            return START_NOT_STICKY;
        }
        cancelled = false;
        active = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt("session_hits", 0).apply();
        setStatus("Ladowanie modelu...");
        worker = new Thread(() -> runOnce(phrase, threshold, score, test), "gemini-wake-audio");
        worker.start();
        return START_NOT_STICKY;
    }

    private Notification notification(String message) {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, WakeService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("GeminiWake - mikrofon aktywny")
                .setContentText(message)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop)
                .build();
    }

    private void setStatus(String message) {
        status = message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("last_status", message).apply();
        Log.i(TAG, message);
    }

    private boolean inCall(AudioManager manager) {
        int mode = manager.getMode();
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_RINGTONE;
    }

    private void countHit() {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt("hits", prefs.getInt("hits", 0) + 1)
                .putInt("session_hits", prefs.getInt("session_hits", 0) + 1).apply();
    }

    private void runOnce(int phrase, float threshold, float score, boolean test) {
        AudioRecord record = null;
        String hit = null;
        String finish = "Zatrzymano";
        AudioManager audio = getSystemService(AudioManager.class);
        long deadline = SystemClock.elapsedRealtime() + SESSION_MS;
        try (WakeEngine engine = new WakeEngine()) {
            if (inCall(audio)) throw new IllegalStateException("Trwa rozmowa");
            engine.open(getAssets(), phrase, threshold, score);
            if (cancelled) return;
            final int size = 1280;
            int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) throw new IllegalStateException("Audio buffer: " + min);
            record = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                    .setBufferSizeInBytes(Math.max(min * 4, size * 2 * 8))
                    .build();
            if (record.getState() != AudioRecord.STATE_INITIALIZED)
                throw new IllegalStateException("AudioRecord not initialized");
            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("Microphone not recording");
            setStatus("KWS_READY " + WakeEngine.label(phrase) + " threshold=" + threshold + " score=" + score + " paths=8 test=" + test);
            getSystemService(NotificationManager.class).notify(NOTICE,
                    notification("Powiedz: " + WakeEngine.label(phrase)));
            short[] pcm = new short[size];
            float[] frame = new float[size];
            int pos = 0;
            int silentChecks = 0;
            long nextCheck = 0;
            long lastTestHit = -1500;
            while (!cancelled && SystemClock.elapsedRealtime() < deadline) {
                long time = SystemClock.elapsedRealtime();
                if (time >= nextCheck) {
                    if (inCall(audio)) { finish = "STOP: wykryto rozmowe"; break; }
                    AudioRecordingConfiguration config = record.getActiveRecordingConfiguration();
                    if (config != null && config.isClientSilenced()) {
                        if (++silentChecks >= 5) { finish = "STOP: system wyciszyl mikrofon"; break; }
                    } else silentChecks = 0;
                    nextCheck = time + 500;
                }
                int read = record.read(pcm, pos, size - pos, AudioRecord.READ_BLOCKING);
                if (read < 0) throw new IllegalStateException("Audio read: " + read);
                if (cancelled) break;
                if (read == 0) { SystemClock.sleep(10); continue; }
                pos += read;
                if (pos < size) continue;
                pos = 0;
                for (int i = 0; i < size; i++) frame[i] = pcm[i] / 32768.0f;
                String detected = engine.accept(frame);
                if (detected == null) continue;
                if (!test) { hit = detected; break; }
                long detectedAt = SystemClock.elapsedRealtime();
                if (detectedAt - lastTestHit >= 1500) {
                    lastTestHit = detectedAt;
                    countHit();
                    setStatus("KWS_TEST_HIT " + detected + " t=" + detectedAt);
                } else {
                    Log.i(TAG, "KWS_TEST_DUPLICATE " + detected);
                }
            }
            if (hit == null && !cancelled && SystemClock.elapsedRealtime() >= deadline)
                finish = "STOP: limit 30 minut";
        } catch (Throwable error) {
            hit = null;
            finish = "ERROR: " + error.getClass().getSimpleName() + ": " + error.getMessage();
            Log.e(TAG, finish, error);
        } finally {
            // Release audio before any assistant request; no reacquire in this MVP.
            if (record != null) {
                try { record.stop(); } catch (RuntimeException ignored) {}
                try { record.release(); } catch (RuntimeException ignored) {}
            }
            Log.i(TAG, "MIC_RELEASED");
            try {
                if (hit != null && !cancelled) {
                    countHit();
                    setStatus("KWS_HIT " + hit);
                    finish = "Wykryto " + hit + " (tryb testowy)";
                    if (!test) {
                        SystemClock.sleep(300);
                        if (!cancelled && !inCall(audio)) {
                            CtsProtocol.Result result = CtsProtocol.requestAssistantSession();
                            finish = "KWS_HIT " + hit + " | accepted=" + result.success + " | " + result.detail;
                        } else finish = "STOP: anulowano wywolanie asystenta";
                    }
                }
            } catch (Throwable error) {
                finish = "LAUNCH_ERROR: " + error;
                Log.e(TAG, finish, error);
            } finally {
                setStatus(finish);
                releaseLock();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
    }

    private synchronized void releaseLock() {
        if (lock != null) {
            if (lock.isHeld()) {
                try { lock.release(); } catch (RuntimeException ignored) {}
            }
            lock = null;
        }
    }

    @Override public void onDestroy() {
        cancelled = true;
        active = false;
        // Worker releases its own AudioRecord. WakeLock also has a safety timeout.
        releaseLock();
        super.onDestroy();
    }
}
