// SPDX-License-Identifier: GPL-3.0-only
package pl.wskakuj.geminiwake;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

/** Activity-only presentation, with no background work or service ownership. */
final class WakeDashboard {
    private final Activity host;
    final LinearLayout page;
    final FrameLayout root;
    final OrbView orb;
    final ScrollView scroll;
    final Button toggle;
    private final int surface, ink, muted, accent, tint, border, disabled, base, surface2, success, warning;
    final boolean dark;
    private final TextView chip, headline, detail;
    private final TextView captureValue, hitValue, cpuValue;
    private final ImageView emblem;
    private final Bundle sections;
    private String previousState = "";

    WakeDashboard(Activity host, Bundle restored) {
        this.host = host;
        sections = restored == null ? new Bundle() : new Bundle(restored);
        dark = isDark(host);
        boolean oled = dark && !isSystemTheme(host);
        base = dark ? (oled ? 0xff05070d : 0xff11151f) : 0xfff6f7fb;
        surface = dark ? (oled ? 0xff11151f : 0xff222633) : 0xffffffff;
        surface2 = dark ? (oled ? 0xff171d2b : 0xff2a3040) : 0xffeef1f8;
        ink = dark ? 0xfff4f6ff : 0xff141a2a;
        muted = dark ? 0xffa7b0c4 : 0xff55617a;
        accent = dark ? 0xff8ab4f8 : 0xff2b4acb;
        tint = dark ? 0xff1b2745 : 0xffe8edff;
        border = surface2;
        disabled = muted;
        success = dark ? 0xff7ee2b8 : 0xff137a4b;
        warning = dark ? 0xfff9c784 : 0xff9a5b00;
        host.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(base));
        host.getWindow().getDecorView().setSystemUiVisibility(dark ? 0 :
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new FrameLayout(host);
        root.setBackgroundColor(base);
        scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1,-1));
        page = column();
        page.setPadding(dp(20),dp(20),dp(20),dp(104));
        FrameLayout.LayoutParams pageSize = new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        scroll.addView(page,pageSize);
        LinearLayout bottom = column();
        bottom.setGravity(Gravity.CENTER_HORIZONTAL);
        View fade = new View(host);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{base & 0x00ffffff,base}));
        bottom.addView(fade,new LinearLayout.LayoutParams(-1,dp(22)));
        LinearLayout bar=column();
        bar.setBackgroundColor(base);
        bar.setPadding(dp(20),0,dp(20),dp(16));
        bottom.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        toggle = new Button(host);
        toggle.setAllCaps(false);
        toggle.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        toggle.setTextSize(17);
        toggle.setMinHeight(dp(60));
        toggle.setPadding(dp(18),dp(12),dp(18),dp(12));
        toggle.setBackgroundTintList(null);
        toggle.setStateListAnimator(null);
        bar.addView(toggle,new LinearLayout.LayoutParams(-1,-2));
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            scroll.setPadding(bars.left,bars.top,bars.right,0);
            bottom.setPadding(bars.left,0,bars.right,bars.bottom);
            return insets;
        });
        root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int width=Math.min(dp(600),r-l-scroll.getPaddingLeft()-scroll.getPaddingRight());
            if(width>0 && pageSize.width!=width){pageSize.width=width;page.setLayoutParams(pageSize);}
            if(width>0 && bar.getLayoutParams().width!=width){bar.getLayoutParams().width=width;bar.requestLayout();}
        });
        bottom.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int padding=b-t+dp(12);
            if(page.getPaddingBottom()!=padding)page.setPadding(dp(20),dp(20),dp(20),padding);
        });
        LinearLayout brand=row();
        brand.addView(icon(R.drawable.gw_wave,accent,tint,38));
        TextView title=label("GeminiWake",20,ink,true);
        title.setPadding(dp(10),0,0,0);title.setAccessibilityHeading(true);
        brand.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView version=label("0.4.4",12,muted,true);
        version.setPadding(dp(10),dp(6),dp(10),dp(6));version.setBackground(shape(surface2,99));
        brand.addView(version);
        page.addView(brand);
        LinearLayout scene=column();scene.setGravity(Gravity.CENTER_HORIZONTAL);
        page.addView(scene,slot(20));
        FrameLayout orbFrame=new FrameLayout(host);
        orb=new OrbView(host);orbFrame.addView(orb,new FrameLayout.LayoutParams(-1,-1));
        emblem=icon(R.drawable.gw_power,0xffffffff,0,40);
        orbFrame.addView(emblem,new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.CENTER));
        scene.addView(orbFrame,new LinearLayout.LayoutParams(dp(232),dp(232)));
        headline=label("",34,ink,true);headline.setGravity(Gravity.CENTER);headline.setAccessibilityHeading(true);
        scene.addView(headline,slot(4));
        detail=label("",16,muted,false);detail.setGravity(Gravity.CENTER);
        scene.addView(detail,slot(8));
        chip=label("Hey Google",15,accent,true);chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(16),dp(8),dp(16),dp(8));chip.setBackground(shape(tint,99));
        LinearLayout.LayoutParams chipSize=new LinearLayout.LayoutParams(-2,-2);chipSize.topMargin=dp(14);
        scene.addView(chip,chipSize);
        LinearLayout bento=row();bento.setBaselineAligned(false);
        page.addView(bento,slot(24));
        captureValue=tile(bento,"NASŁUCH",false);
        hitValue=tile(bento,"WYKRYCIA",true);
        cpuValue=tile(bento,"CPU",true);
    }

    static boolean isSystemTheme(Activity host) {
        return "system".equals(host.getSharedPreferences(WakeService.PREFS,0).getString("ui_theme","dark"));
    }
    static boolean isDark(Activity host) {
        String theme=host.getSharedPreferences(WakeService.PREFS,0).getString("ui_theme","dark");
        if("light".equals(theme))return false;
        if("system".equals(theme))return (host.getResources().getConfiguration().uiMode & 0x30)==0x20;
        return true;
    }
    private TextView tile(LinearLayout parent,String name,boolean gap) {
        LinearLayout box=column();box.setGravity(Gravity.CENTER);box.setBackground(shape(surface2,20));
        box.setPadding(dp(6),dp(14),dp(6),dp(14));
        LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(0,-2,1);
        if(gap)size.leftMargin=dp(8);
        parent.addView(box,size);
        TextView value=label("—",20,ink,true);value.setGravity(Gravity.CENTER);
        value.setFontFeatureSettings("tnum"); value.setMaxLines(1);
        value.setAutoSizeTextTypeUniformWithConfiguration(12,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        box.addView(value,new LinearLayout.LayoutParams(-1,-2));
        TextView caption=label(name,12,muted,true);caption.setGravity(Gravity.CENTER);
        box.addView(caption,slot(5));return value;
    }
    void setStats(String duration,int hits,double cpu) {
        setText(captureValue,duration);
        setText(hitValue,Integer.toString(hits));
        setText(cpuValue,String.format(java.util.Locale.forLanguageTag("pl-PL"),"%.1f%%",cpu));
    }
    private static void setText(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}

    void state(boolean active, String phase, boolean test, String phrase, String device, boolean driver) {
        String tag, title, description;
        int glyph;
        if (!active) {
            tag = "Wyłączone";
            title = "Nasłuch wyłączony";
            description = driver ? "Po włączeniu aplikacja poczeka na zestaw " + device + "."
                    : "Włącz aplikację, aby korzystać z frazy „" + phrase + "”.";
            glyph = R.drawable.gw_power;
        } else {
            switch (phase) {
                case "WAITING_CAR":
                    tag = "Czuwanie"; title = "Czekam na samochód";
                    description = device + "\nMikrofon wyłączony";
                    glyph = R.drawable.gw_car; break;
                case "LISTENING":
                    tag = test ? "Tryb testowy" : "Mikrofon aktywny"; title = "Nasłuchuję";
                    description = test ? "Powiedz frazę, aby sprawdzić wykrywanie."
                            : "Powiedz frazę, aby wywołać asystenta.";
                    glyph = R.drawable.gw_mic; break;
                case "LOADING":
                    tag = "Włączone"; title = "Przygotowuję nasłuch";
                    description = "Uruchamianie rozpoznawania frazy „" + phrase + "”.";
                    glyph = R.drawable.gw_wave; break;
                case "ASSISTANT_FAILED":
                    tag = "Błąd"; title = "Asystent niedostępny";
                    description = "Sprawdź wybór Google w sekcji Asystent i ColorGoogle.";
                    glyph = R.drawable.gw_pause; break;
                case "ASSISTANT_PENDING":
                case "WAITING_ASSISTANT":
                    tag = "Przerwa"; title = "Przerwa na asystenta";
                    description = "Nasłuch wznowi się, gdy mikrofon będzie dostępny.";
                    glyph = R.drawable.gw_pause; break;
                default:
                    tag = "Oczekiwanie"; title = "Czekam na mikrofon";
                    description = "GeminiWake wznowi nasłuch automatycznie.";
                    glyph = R.drawable.gw_clock;
            }
        }
        String key = tag + title + description + test;
        if (key.equals(previousState)) return;
        previousState = key;
        orb.state(active ? phase : "STOPPED");
        chip.setText(test ? "Hey Google · tryb testowy" : "Hey Google");
        chip.setTextColor(test ? warning : accent);
        emblem.setImageResource(glyph);
        headline.setText(title);
        detail.setText(description);
        toggle.setText(active ? "Wyłącz nasłuch" : "Włącz nasłuch");
        int fg=active?ink:0xffffffff;
        toggle.setTextColor(fg);
        android.graphics.drawable.Drawable power=host.getDrawable(R.drawable.gw_power).mutate();
        power.setTint(fg);power.setBounds(0,0,dp(22),dp(22));
        toggle.setCompoundDrawablesRelative(power,null,null,null);
        toggle.setCompoundDrawablePadding(dp(8));
        GradientDrawable button = active ? shape(surface2,30) :
                new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,new int[]{0xff315cca,0xff784bc9});
        button.setCornerRadius(dp(30));
        toggle.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),button,shape(0xffffffff,30)));
    }

    final class Section {
        final LinearLayout body;
        private final TextView summary;
        private final Button header;
        private final String key, title;
        private final ImageView arrow;
        private final View dot;
        private String status = "neutralny";

        Section(LinearLayout parent, String key, String title, String sub, int glyph) {
            this.key = key;
            this.title = title;
            LinearLayout card = column();
            GradientDrawable bg = shape(surface, 24);
            card.setBackground(bg);
            card.setClipToOutline(true);
            parent.addView(card, slot(12));
            android.widget.FrameLayout heading = new android.widget.FrameLayout(host);
            LinearLayout line = row();
            line.setPadding(dp(14), dp(14), dp(14), dp(14));
            line.addView(icon(glyph, accent, tint, 38));
            LinearLayout copy = column();
            copy.setPadding(dp(12), 0, dp(8), 0);
            copy.addView(label(title, 17, ink, true));
            summary = label(sub, 14, muted, false);
            copy.addView(summary);
            line.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            dot=new View(host);
            LinearLayout.LayoutParams dotSize=new LinearLayout.LayoutParams(dp(8),dp(8));dotSize.rightMargin=dp(8);
            line.addView(dot,dotSize);dot.setBackground(shape(muted,99));
            arrow = icon(R.drawable.gw_chevron, muted, 0, 24);
            line.addView(arrow);
            line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            heading.addView(line);
            header = new Button(host);
            header.setBackgroundTintList(null);
            header.setStateListAnimator(null);
            header.setBackground(ripple(0, 16, 0x224f68ba));
            heading.addView(header, new android.widget.FrameLayout.LayoutParams(-1, -1));
            card.addView(heading);
            body = column();
            body.setPadding(dp(16), 0, dp(16), dp(16));
            card.addView(body);
            header.setOnClickListener(v -> {
                if(android.animation.ValueAnimator.areAnimatorsEnabled()) {
                    android.transition.TransitionManager.beginDelayedTransition(card, new android.transition.AutoTransition().setDuration(220));
                }
                expand(!open());
            });
            expand(sections.getBoolean(key));
        }

        void describe(String sub) {
            if (!sub.contentEquals(summary.getText())) summary.setText(sub);
            String spoken = title + ". " + sub + ". Status: " + status;
            if (!spoken.contentEquals(header.getContentDescription() == null ? "" : header.getContentDescription()))
                header.setContentDescription(spoken);
        }

        void setStatus(int level) {
            String next=level>0?"OK":level<0?"uwaga":"neutralny";
            if(next.equals(status))return;
            status=next;dot.setBackground(shape(level>0?success:level<0?warning:muted,99));
            describe(summary.getText().toString());
        }

        boolean open() { return body.getVisibility() == View.VISIBLE; }

        void expand(boolean open) {
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            sections.putBoolean(key, open);
            if(android.animation.ValueAnimator.areAnimatorsEnabled() && arrow.isShown()) arrow.animate().rotation(open?180:0).setDuration(220).start();
            else arrow.setRotation(open?180:0);
            header.setStateDescription(open ? "Rozwinięte" : "Zwinięte");
            describe(summary.getText().toString());
        }
    }

    Bundle expandedSections() { return new Bundle(sections); }

    void styleControls(LinearLayout parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View v = parent.getChildAt(i);
            if (v instanceof CompoundButton) {
                CompoundButton choice = (CompoundButton) v;
                choice.setTextColor(enabledColors(ink));
                choice.setButtonTintList(new ColorStateList(new int[][]{
                        {-android.R.attr.state_enabled}, {android.R.attr.state_checked}, {}},
                        new int[]{disabled, accent, muted}));
                choice.setMinHeight(dp(48));
                choice.setTextSize(16);
            } else if (v instanceof Button) {
                Button b = (Button) v;
                b.setAllCaps(false);
                b.setTextSize(15);
                b.setTextColor(enabledColors(accent));
                b.setBackgroundTintList(null);
                b.setStateListAnimator(null);
                b.setMinHeight(dp(48));
                b.setPadding(dp(14), dp(10), dp(14), dp(10));
                b.setBackground(ripple(tint, 13, 0x224f68ba));
                b.setLayoutParams(slot(8));
            } else if (v instanceof TextView) {
                TextView text = (TextView) v;
                text.setTextColor(muted);
                text.setTextSize(15);
                text.setPadding(0, dp(7), 0, dp(7));
            } else if (v instanceof SeekBar) {
                v.setMinimumHeight(dp(48));
                SeekBar seek=(SeekBar)v;seek.setThumbTintList(ColorStateList.valueOf(accent));seek.setProgressTintList(ColorStateList.valueOf(accent));seek.setProgressBackgroundTintList(ColorStateList.valueOf(tint));
            } else if (v instanceof ProgressBar) {
                ((ProgressBar)v).setProgressTintList(ColorStateList.valueOf(accent));
            } else if (v instanceof LinearLayout) {
                styleControls((LinearLayout) v);
            }
        }
    }

    private ColorStateList enabledColors(int normal) {
        return new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{disabled, normal});
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(host);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private TextView label(String text, int sp, int color, boolean bold) {
        TextView v = new TextView(host);
        v.setText(text);
        v.setTextColor(color);
        v.setTextSize(sp);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return v;
    }

    private ImageView icon(int art, int color, int bg, int size) {
        ImageView v = new ImageView(host);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(size), dp(size)));
        if (bg != 0) {
            v.setBackground(shape(bg, size / 3));
            int pad = dp((size - 24) / 2);
            v.setPadding(pad,pad,pad,pad);
        }
        v.setImageResource(art);
        v.setColorFilter(color);
        return v;
    }

    private LinearLayout.LayoutParams slot(int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.topMargin = dp(top);
        return params;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(radius));
        d.setColor(color);
        return d;
    }

    private RippleDrawable ripple(int color, int radius, int pressed) {
        return new RippleDrawable(ColorStateList.valueOf(pressed), shape(color,radius), shape(0xffffffff,radius));
    }

    private int dp(int value) { return Math.round(value * host.getResources().getDisplayMetrics().density); }
}

