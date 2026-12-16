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
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.AudioRecord;
import android.media.AudioRecordingConfiguration;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

/** User-armed microphone service. One worker owns all native model and audio resources. */
public final class WakeService extends Service {
    static final String TAG = "GeminiWake";
    static final String START = "pl.wskakuj.geminiwake.START";
    static final String STOP = "pl.wskakuj.geminiwake.STOP";
    static final String BOOT_START = "pl.wskakuj.geminiwake.BOOT_START";
    static final String BOOT_SHELL = "pl.wskakuj.geminiwake.BOOT_SHELL";
    private static final String TOKEN = "wake_internal_token";
    private boolean shellResume;
    private DriverMonitor driver;
    private long driveEpoch = -1;
    private boolean allowed() { return !cancelled && (driver == null || driver.matches(driveEpoch)); }
    static final String PREFS = "wake";
    static final String CHANNEL = "wake_listening";
    private static final int NOTICE = 17;
    private static final long LOCK_MS = 15 * 60 * 1000L;
    private static final long RENEW_MS = 5 * 60 * 1000L;
    private static final long POLL_MS = 250L;
    private static final int FRAME = 1280;
    static volatile boolean active;
    static volatile String status = "Nie nasluchuje";
    static volatile String phase = "STOPPED";
    static volatile SessionMetrics metrics;
    static volatile float micLevel;
    static volatile boolean levelWanted;
    static volatile long lastHitAt;
    private volatile boolean cancelled;
    private volatile boolean destroyed;
    private volatile Thread worker;
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private long nextRenew;

    @Override public IBinder onBind(Intent intent) { return null; }

    // The service must be addressable by the privileged ADB shell for the opted-in
    // boot action. All existing app-only actions require a private per-install token.
    private static synchronized String token(android.content.Context context) {
        SharedPreferences prefs=context.getSharedPreferences(PREFS,MODE_PRIVATE);
        String value=prefs.getString(TOKEN,null);
        if(value==null){value=java.util.UUID.randomUUID().toString();prefs.edit().putString(TOKEN,value).commit();}
        return value;
    }
    static Intent internal(android.content.Context context,String action){
        return new Intent(context,WakeService.class).setAction(action).putExtra(TOKEN,token(context));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        // Android delivers a null intent when recreating an already running sticky service.
        boolean restarting = intent == null;
        if (restarting) {
            if (!BootReceiver.eligible(this)) {
                stopSelf(startId);
                return START_NOT_STICKY;
            }
            Log.i(TAG, "SYSTEM_RESTART");
            ColorGoogleJob.schedule(this);
            intent = internal(this, BOOT_START);
        }
        String action = intent.getAction();
        if (!BOOT_SHELL.equals(action) && !token(this).equals(intent.getStringExtra(TOKEN))) {
            Log.w(TAG,"REJECTED_UNAUTHORIZED_ACTION"); if(worker==null)stopSelf(); return START_NOT_STICKY;
        }
        if (STOP.equals(action)) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("armed", false).apply();
            BootReceiver.cancelNotice(this);
            cancelled = true;
            if (worker == null) stopSelf();
            else worker.interrupt();
            return START_NOT_STICKY;
        }
        if (BOOT_START.equals(action) || BOOT_SHELL.equals(action)) {
            if (BOOT_SHELL.equals(action) && !BootReceiver.shellEligible(this)) { Log.i(TAG,"BOOT_SHELL_SKIPPED"); if(worker==null)stopSelf(); return START_NOT_STICKY; }
            if (worker != null) return START_NOT_STICKY;
            if (!BootReceiver.eligible(this)) { stopSelf(); return START_NOT_STICKY; }
            android.app.KeyguardManager keyguard = getSystemService(android.app.KeyguardManager.class);
            if (!restarting && (keyguard == null || keyguard.isKeyguardLocked())) {
                Log.i(TAG, "BOOT_START_REQUIRES_UNLOCK");
                stopSelf();
                return START_NOT_STICKY;
            }
            SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            shellResume=BOOT_SHELL.equals(action);
            if(shellResume)Log.i(TAG,"BOOT_SHELL_REQUEST");
            intent = internal(this, START)
                    .putExtra("phrase", p.getInt("phrase", 0))
                    .putExtra("threshold", p.getFloat("threshold", 0.05f))
                    .putExtra("score", p.getFloat("score", 3.5f))
                    .putExtra("eco", p.getBoolean("eco", false))
                    .putExtra("test", false);
            action = START;
        }
        if (!START.equals(action)) {
            if (worker == null) stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null) return START_NOT_STICKY;
        int phrase = 0; // UI v2 supports Hey Google only.
        micLevel = 0; lastHitAt = 0;
        float requested = intent.getFloatExtra("threshold", 0.05f);
        final float threshold = Float.isFinite(requested) ? Math.max(0.05f, Math.min(0.80f, requested)) : 0.05f;
        float requestedScore = intent.getFloatExtra("score", 3.5f);
        final float score = Float.isFinite(requestedScore) ? Math.max(1.0f, Math.min(4.0f, requestedScore)) : 3.5f;
        boolean test = intent.getBooleanExtra("test", false);
        boolean eco = intent.getBooleanExtra("eco", false);
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "GeminiWake: nasluchiwanie",
                    NotificationManager.IMPORTANCE_LOW));
            startForeground(NOTICE, notification("Ladowanie", "Model: " + WakeEngine.label(phrase)),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            PowerManager pm = getSystemService(PowerManager.class);
            lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeminiWake:Listening");
            lock.setReferenceCounted(false);
            SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
            if (p.getBoolean("driver_mode", false)) {
                driver = new DriverMonitor(this, p.getString("driver_address", ""));
                driver.start();
            } else renewLock();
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
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt("phrase", 0).putInt("session_hits", 0).putInt("session_resumes", 0)
                .putBoolean("armed", !test).apply();
        if(!shellResume)BootReceiver.cancelNotice(this);
        SessionMetrics session = new SessionMetrics(SystemClock.elapsedRealtime(),
                android.os.Process.getElapsedCpuTime());
        metrics = session;
        setPhase("LOADING", "Ladowanie modelu; eco=" + eco);
        worker = new Thread(() -> runSession(phrase, threshold, score, test, eco, session),
                "gemini-wake-audio");
        worker.start();
        return BootReceiver.eligible(this) && !test ? START_STICKY : START_NOT_STICKY;
    }

    private Notification notification(String title, String message) {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2, internal(this, STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_wake_notification)
                .setColor(0xff8ab4f8)
                .setContentTitle("GeminiWake - " + title)
                .setContentText(message)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stop)
                .build();
    }

    private void setStatus(String message) {
        if (destroyed) return;
        status = message;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("last_status", message).apply();
        Log.i(TAG, message);
    }

    private void setPhase(String state, String message) {
        if (destroyed) return;
        phase = state;
        if (!"LISTENING".equals(state)) micLevel = 0;
        setStatus(state + " " + message);
        String title = "Pauza mikrofonu";
        if ("LISTENING".equals(state)) { title = "mikrofon aktywny"; if(shellResume)BootReceiver.cancelNotice(this); }
        else if ("LOADING".equals(state)) title = "ladowanie modelu";
        else if ("WAITING_CAR".equals(state)) { title = "Czeka na samochód"; BootReceiver.cancelNotice(this); }
        getSystemService(NotificationManager.class).notify(NOTICE, notification(title, message));
    }

    private void count(String key) {
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply();
    }

    private void countHit() {
        lastHitAt = SystemClock.elapsedRealtime();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        prefs.edit().putInt("hits", prefs.getInt("hits", 0) + 1)
                .putInt("session_hits", prefs.getInt("session_hits", 0) + 1).apply();
    }

    /** Public audio information only. Other apps' identities are not needed. */
    private static String busyReason(AudioManager audio, int ownSession, boolean assistantOutput) {
        int mode = audio.getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION
                || mode == AudioManager.MODE_RINGTONE)
            return "audio_mode=" + mode;
        for (AudioRecordingConfiguration c : audio.getActiveRecordingConfigurations()) {
            if (ownSession >= 0 && c.getClientAudioSessionId() == ownSession) {
                if (c.isClientSilenced()) return "own_capture_silenced";
            } else if (!c.isClientSilenced()) {
                return "external_capture source=" + c.getClientAudioSource();
            }
        }
        if (assistantOutput) {
            for (AudioPlaybackConfiguration c : audio.getActivePlaybackConfigurations()) {
                int usage = c.getAudioAttributes().getUsage();
                if (usage == AudioAttributes.USAGE_ASSISTANT
                        || usage == AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    return "assistant_playback usage=" + usage;
            }
        }
        return null;
    }

    /** After a session request, give Gemini time to acquire audio. Wait for continuous quiet;
     * if assistant recording remains active, wait indefinitely rather than steal the microphone. */
    private void waitForQuiet(AudioManager audio, boolean afterAssistant, boolean eco) throws InterruptedException {
        QuietGate gate = new QuietGate(SystemClock.elapsedRealtime(),
                afterAssistant ? 8000L : 0L, afterAssistant ? 4000L : 2000L);
        String lastReason = null;
        while (allowed()) {
            renewLock();
            String reason = busyReason(audio, -1, afterAssistant);
            if (reason != null && !reason.equals(lastReason)) Log.i(TAG, "AUDIO_BUSY " + reason);
            if (reason == null && lastReason != null) Log.i(TAG, "AUDIO_IDLE");
            lastReason = reason;
            if (gate.ready(SystemClock.elapsedRealtime(), reason != null)) return;
            Thread.sleep(eco ? 500L : POLL_MS);
        }
    }

    private AudioRecord newRecord() {
        int min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) throw new IllegalStateException("Audio buffer: " + min);
        AudioRecord record = new AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(16000)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(Math.max(min * 4, FRAME * 2 * 8))
                .build();
        try {
            if (record.getState() != AudioRecord.STATE_INITIALIZED)
                throw new IllegalStateException("AudioRecord not initialized");
            record.startRecording();
            if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException("Microphone not recording");
            return record;
        } catch (RuntimeException error) {
            record.release();
            throw error;
        }
    }

    private static void releaseRecord(AudioRecord record) {
        if (record == null) return;
        try { record.stop(); } catch (RuntimeException ignored) {}
        try { record.release(); } catch (RuntimeException ignored) {}
        Log.i(TAG, "MIC_RELEASED");
    }

    /** Runs until a wake hit, a competing audio client, or explicit cancellation. */
    private String capture(WakeEngine engine, AudioManager audio, int phrase, float threshold,
                           float score, boolean test, boolean resuming, boolean eco,
                           SessionMetrics session) throws InterruptedException {
        AudioRecord record = null;
        SpeechGate gate = eco ? new SpeechGate(FRAME) : null;
        try {
            engine.newStream(phrase);
            if (!allowed()) return null;
            record = newRecord();
            int ownSession = record.getAudioSessionId();
            // Count a resume only once the recording configuration and input are live.
            short[] pcm = new short[FRAME];
            float[] frame = new float[FRAME];
            SpeechGate.Sink sink = new SpeechGate.Sink() {
                public String feed(short[] samples) {
                    for (int i = 0; i < FRAME; i++) frame[i] = samples[i] / 32768.0f;
                    return engine.accept(frame);
                }
                public void reset() { engine.newStream(phrase); }
            };
            int pos = 0;
            long nextCheck = 0;
            long lastTestHit = -1500L;
            boolean ready = false;
            long start = SystemClock.elapsedRealtime();
            long lastSamples = start;
            while (allowed()) {
                long now = SystemClock.elapsedRealtime();
                if (now >= nextCheck) {
                    if (!eco || !ready) renewLock();
                    String busy = busyReason(audio, ownSession, false);
                    AudioRecordingConfiguration own = record.getActiveRecordingConfiguration();
                    if (own != null && own.isClientSilenced()) busy = "own_capture_silenced";
                    if (busy != null) {
                        setPhase("PAUSED_AUDIO", busy);
                        return null;
                    }
                    if (!ready && own == null && now - start > 5000L)
                        throw new IllegalStateException("No active recording configuration");
                    nextCheck = now + (eco ? 1000 : 500);
                }
                // A nonblocking read keeps Stop responsive even if the driver stalls.
                int read = record.read(pcm, pos, FRAME - pos, AudioRecord.READ_NON_BLOCKING);
                if (read < 0) throw new IllegalStateException("Audio read: " + read);
                if (!allowed()) return null;
                if (read == 0) {
                    if (!ready && now - start > 5000L)
                        throw new IllegalStateException("No microphone samples");
                    if (ready && now - lastSamples > AudioRecoveryPolicy.STALL_MS)
                        throw new IllegalStateException("Audio input stalled");
                    // Wait for roughly the missing samples instead of polling every 20 ms.
                    Thread.sleep(eco ? Math.max(20L, Math.min(75L, (FRAME - pos) / 16L)) : 20L);
                    continue;
                }
                lastSamples = now;
                if (record.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException("Audio capture stopped");
                pos += read;
                if (pos < FRAME) {
                    if (eco) Thread.sleep(Math.max(5L, Math.min(75L, (FRAME - pos) / 16L)));
                    continue;
                }
                pos = 0;
                if (!ready) {
                    AudioRecordingConfiguration own = record.getActiveRecordingConfiguration();
                    if (own == null || own.isClientSilenced()) {
                        if (now - start > 5000L) throw new IllegalStateException("Microphone not live");
                        continue;
                    }
                    ready = true;
                    session.captureStarted(SystemClock.elapsedRealtime());
                    // AudioIn maintains its own lock on this device. ECO tests whether
                    // the explicit duplicate lock is unnecessary during live input.
                    if (eco) releaseHeldLock();
                    if (resuming) {
                        count("session_resumes");
                        Log.i(TAG, "MIC_REACQUIRED session=" + ownSession);
                    }
                    setPhase("LISTENING", "KWS_READY " + WakeEngine.label(phrase)
                            + " threshold=" + threshold + " score=" + score + " test=" + test + " eco=" + eco);
                }
                if (levelWanted && ready) {
                    float level = MicLevel.normalize(MicLevel.rms(pcm));
                    if (levelWanted && !destroyed) micLevel = level;
                }
                String hit = gate == null ? sink.feed(pcm) : gate.accept(pcm, sink);
                if (hit == null) continue;
                if (!allowed()) return null;
                if (!test) return hit;
                long detectedAt = SystemClock.elapsedRealtime();
                if (detectedAt - lastTestHit >= 1500) {
                    lastTestHit = detectedAt;
                    countHit();
                    setStatus("KWS_TEST_HIT " + hit + " t=" + detectedAt);
                } else Log.i(TAG, "KWS_TEST_DUPLICATE " + hit);
            }
            return null;
        } finally {
            if (eco) renewLock(); // protect handoff and reacquisition, not live capture
            releaseRecord(record);
            if (gate != null) Log.i(TAG, "ECO_STATS frames=" + gate.frames + " decoded=" + gate.decoded);
            micLevel = 0;
            session.captureEnded(SystemClock.elapsedRealtime());
            engine.releaseStream();
        }
    }

    private void runSession(int phrase, float threshold, float score, boolean test, boolean eco,
                            SessionMetrics session) {
        AudioManager audio = getSystemService(AudioManager.class);
        String finish = "Zatrzymano";
        boolean resume = false;
        int recoveryFailures = 0;
        long recoveryWindowStart = 0L;
        try {
            while (!cancelled) {
                if (driver != null) {
                    releaseHeldLock();
                    setPhase("WAITING_CAR", "Mikrofon wyłączony • " + getSharedPreferences(PREFS, MODE_PRIVATE).getString("driver_name", "samochód"));
                    driveEpoch = driver.awaitConnected();
                    if (!allowed()) continue;
                    Log.i(TAG, "DRIVER_CONNECTED");
                    renewLock();
                    setPhase("LOADING", "Połączono z samochodem");
                }
                try (WakeEngine engine = new WakeEngine()) {
                    if (!test && AssistantRepair.enabled(this))
                        AssistantRepair.restoreIfMissing(this, "session_start");
                    if (allowed()) engine.open(getAssets(), phrase, threshold, score);
                    while (allowed()) {
                        String reason = busyReason(audio, -1, false);
                        if (reason != null) {
                            setPhase("PAUSED_AUDIO", reason);
                            waitForQuiet(audio, false, eco);
                        }
                        if (!allowed()) break;
                        String hit = capture(engine, audio, phrase, threshold, score, test, resume, eco, session);
                        resume = true;
                        if (!allowed()) break;
                        if (hit == null) {
                            waitForQuiet(audio, false, eco);
                            continue;
                        }
                        countHit();
                        setPhase("ASSISTANT_PENDING", "KWS_HIT " + hit + " | mikrofon zwolniony");
                        Thread.sleep(300);
                        if (!allowed()) break;
                        reason = busyReason(audio, -1, false);
                        if (reason != null) {
                            setPhase("PAUSED_AUDIO", "Nie otwarto asystenta: " + reason);
                            waitForQuiet(audio, false, eco);
                            continue;
                        }
                        boolean serviceWasMissing = AssistantPolicy.missing(AssistantRepair.current(this));
                        if (!AssistantRepair.restoreIfMissing(this, "wake_hit")) {
                            setPhase("WAITING_ASSISTANT", "Brak usługi głosowej. Sprawdź ustawienia GeminiWake.");
                            waitForQuiet(audio, true, eco);
                            continue;
                        }
                        // Allow Android time to bind a newly configured service.
                        if (serviceWasMissing) Thread.sleep(2000L);
                        if (!allowed()) break;
                        if (serviceWasMissing && busyReason(audio, -1, false) != null) {
                            setPhase("PAUSED_AUDIO", "Audio zajęte przed wywołaniem asystenta");
                            waitForQuiet(audio, false, eco);
                            continue;
                        }
                        CtsProtocol.Result result = CtsProtocol.requestAssistantSession();
                        Log.i(TAG, "ASSISTANT_REQUEST accepted=" + result.success + " | " + result.detail);
                        // Only retry an explicit negative response. An accepted call may still
                        // be opening the overlay, and a transport error is ambiguous.
                        if (result.rejected) {
                            Thread.sleep(1100L);
                            if (!allowed()) break;
                            if (busyReason(audio, -1, false) == null
                                    && AssistantPolicy.GOOGLE.equals(AssistantRepair.current(this))) {
                                result = CtsProtocol.requestAssistantSession();
                                Log.i(TAG, "ASSISTANT_RETRY accepted=" + result.success + " | " + result.detail);
                            }
                        }
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putBoolean("assistant_failed", !result.success).apply();
                        if (result.success) {
                            setPhase("WAITING_ASSISTANT", "Gemini - oczekiwanie na zwolnienie audio");
                        } else {
                            setPhase("ASSISTANT_FAILED", "Nie udało się otworzyć asystenta. Sprawdź domyślnego asystenta.");
                        }
                        waitForQuiet(audio, true, eco);
                        if (allowed()) setStatus("RESUME_REQUEST");
                    }
                } catch (RuntimeException error) {
                    if (driver != null && !allowed()) {
                        Log.i(TAG, "DRIVER_CAPTURE_ENDED", error);
                    } else if (!test && allowed()) {
                        long now = SystemClock.elapsedRealtime();
                        if (recoveryWindowStart == 0L || now - recoveryWindowStart > AudioRecoveryPolicy.WINDOW_MS) {
                            recoveryWindowStart = now;
                            recoveryFailures = 0;
                        }
                        recoveryFailures++;
                        RecoveryHistory.record(this, "AUDIO_RETRY " + recoveryFailures + " " + error.getClass().getSimpleName());
                        if (!AudioRecoveryPolicy.canRetry(recoveryFailures)) throw error;
                        setPhase("RECOVERING_AUDIO", "Ponowna inicjalizacja " + recoveryFailures
                                + "/" + AudioRecoveryPolicy.MAX_RETRIES);
                        Thread.sleep(AudioRecoveryPolicy.delay(recoveryFailures));
                        resume = true;
                        continue;
                    } else throw error;
                }
                if (driver == null) break;
                releaseHeldLock();
                if (!cancelled) Log.i(TAG, "DRIVER_DISCONNECTED");
            }
        } catch (InterruptedException stopped) {
            if (!cancelled) {
                finish = "ERROR: interrupted";
                Log.e(TAG, finish, stopped);
            }
        } catch (Throwable error) {
            if (!cancelled) {
                finish = "ERROR: " + error.getClass().getSimpleName() + ": " + error.getMessage();
                Log.e(TAG, finish, error);
            }
        } finally {
            releaseLock();
            SessionMetrics.Snapshot summary = session.finish(SystemClock.elapsedRealtime(),
                    android.os.Process.getElapsedCpuTime());
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putLong("last_elapsed_ms", summary.elapsedMs)
                    .putLong("last_capture_ms", summary.captureMs)
                    .putLong("last_cpu_ms", summary.cpuMs).apply();
            Log.i(TAG, "SESSION_STATS elapsedMs=" + summary.elapsedMs
                    + " captureMs=" + summary.captureMs + " cpuMs=" + summary.cpuMs
                    + " eco=" + eco);
            // Failures must not silently erase the user's explicit resume preference.
            boolean failed = !cancelled && !"Zatrzymano".equals(finish);
            if (failed) RecoveryHistory.record(this, "SESSION_STOPPED " + finish);
            String last = finish;
            main.post(() -> {
                if (destroyed) return;
                phase = "STOPPED";
        micLevel = 0;
                setStatus(last);
                stopForeground(STOP_FOREGROUND_REMOVE);
                if (failed && !test) BootReceiver.showResumeNotice(this);
                stopSelf();
            });
        }
    }

    private synchronized void renewLock() {
        if (!allowed() || destroyed || lock == null) return;
        long now = SystemClock.elapsedRealtime();
        if (!lock.isHeld() || now >= nextRenew) {
            lock.acquire(LOCK_MS);
            nextRenew = now + RENEW_MS;
        }
    }

    private synchronized void releaseHeldLock() {
        if (lock != null && lock.isHeld()) {
            try { lock.release(); } catch (RuntimeException ignored) {}
        }
        nextRenew = 0;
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
        destroyed = true;
        if (worker != null) worker.interrupt();
        active = false;
        phase = "STOPPED";
        micLevel = 0;
        releaseLock();
        if (driver != null) { driver.close(); }
        super.onDestroy();
    }
}

