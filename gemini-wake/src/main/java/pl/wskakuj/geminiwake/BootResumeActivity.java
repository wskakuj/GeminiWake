// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Visible, unlocked activity; explicitly opted-in resume. Never dismisses keyguard or turns on screen. */
public final class BootResumeActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean resumed, requested, stopped;
    private TextView message;
    private final Runnable attempt = this::tryResume;

    @Override protected void onCreate(Bundle state) {
        setTheme(WakeDashboard.isDark(this)?R.style.BootResumePanelDark:R.style.BootResumePanel);
        super.onCreate(state);
        if (!BootReceiver.eligible(this)) { finish(); return; }
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        setTitle("GeminiWake");
        getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        int p = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(p, p, p, p);
        boolean dark=WakeDashboard.isDark(this);
        android.graphics.drawable.GradientDrawable panel=new android.graphics.drawable.GradientDrawable();
        panel.setColor(dark?(WakeDashboard.isSystemTheme(this)?0xff222633:0xff11151f):0xffffffff);
        panel.setCornerRadius(24*getResources().getDisplayMetrics().density);
        layout.setBackground(panel);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        message = new TextView(this);
        message.setTextSize(16);
        message.setText("Wznawianie nasłuchiwania…");
        layout.addView(message);
        Button cancel = new Button(this);
        cancel.setText("Anuluj wznowienie");
        cancel.setOnClickListener(v -> {
            stopped = true;
            ui.removeCallbacksAndMessages(null);
            getSharedPreferences(WakeService.PREFS, MODE_PRIVATE).edit()
                    .putBoolean("armed", false).apply();
            BootReceiver.cancelNotice(this);
            if (requested) {
                try { startService(WakeService.internal(this, WakeService.STOP)); }
                catch (RuntimeException ignored) {}
            }
            finish();
        });
        stylePill(cancel,dark);
        layout.addView(cancel);
        Button retry = new Button(this);
        retry.setText("Wznów teraz");
        retry.setOnClickListener(v -> {
            ui.removeCallbacks(attempt);
            tryResume();
        });
        stylePill(retry,dark);
        layout.addView(retry);
        setContentView(layout);
        getWindow().setLayout(android.view.WindowManager.LayoutParams.WRAP_CONTENT,
                android.view.WindowManager.LayoutParams.WRAP_CONTENT);
        getWindow().setGravity(android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
    }
    private void stylePill(Button button,boolean dark) {
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(dark?0xff1b2745:0xffe8edff);bg.setCornerRadius(30*getResources().getDisplayMetrics().density);
        button.setAllCaps(false);button.setTextColor(dark?0xff8ab4f8:0xff2b4acb);
        button.setBackgroundTintList(null);button.setStateListAnimator(null);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x224f68ba),bg,null));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=(int)(8*getResources().getDisplayMetrics().density);button.setLayoutParams(lp);
    }
    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        schedule();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) schedule();
        else ui.removeCallbacks(attempt);
    }
    private void schedule() {
        if (resumed && hasWindowFocus() && !requested && !stopped && message != null) {
            ui.removeCallbacks(attempt);
            ui.postDelayed(attempt, 1200L);
        }
    }
    private void tryResume() {
        if (!resumed || !hasWindowFocus() || requested || stopped || message == null) return;
        if (!BootReceiver.eligible(this)) { finish(); return; }
        if (WakeService.active) { BootReceiver.cancelNotice(this); finish(); return; }
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (keyguard == null || keyguard.isKeyguardLocked()) {
            message.setText("Odblokuj telefon, aby wznowić nasłuchiwanie.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                || (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED)) {
            message.setText("Otwórz GeminiWake i przyznaj mikrofon oraz powiadomienia.");
            return;
        }
        SharedPreferences p = getSharedPreferences(WakeService.PREFS, MODE_PRIVATE);
        if (AssistantRepair.enabled(this)) AssistantRepair.restoreIfMissing(this, "boot_visible");
        try {
            startForegroundService(WakeService.internal(this, WakeService.START)
                    .putExtra("phrase", p.getInt("phrase", 0))
                    .putExtra("threshold", p.getFloat("threshold", 0.05f))
                    .putExtra("score", p.getFloat("score", 3.5f))
                    .putExtra("eco", p.getBoolean("eco", false))
                    .putExtra("test", false));
            requested = true;
            message.setText("Uruchamianie nasłuchiwania...");
            awaitService(android.os.SystemClock.elapsedRealtime() + 5000);
        } catch (RuntimeException error) {
            message.setText("System zablokował start. Spróbuj ponownie w GeminiWake.");
            android.util.Log.w(WakeService.TAG, "BOOT_RESUME_FAILED", error);
        }
    }
    private void awaitService(long until) {
        if (stopped || isFinishing() || isDestroyed()) return;
        if (WakeService.active) {
            BootReceiver.cancelNotice(this);
            android.util.Log.i(WakeService.TAG, "BOOT_RESUME_SERVICE_STARTED");
            finish();
        } else if (android.os.SystemClock.elapsedRealtime() >= until) {
            requested = false;
            message.setText("Nie potwierdzono startu. Naciśnij Wznów teraz albo otwórz GeminiWake.");
        } else ui.postDelayed(() -> awaitService(until), 250);
    }
    @Override protected void onPause() {
        resumed = false;
        ui.removeCallbacks(attempt);
        super.onPause();
    }
    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}

