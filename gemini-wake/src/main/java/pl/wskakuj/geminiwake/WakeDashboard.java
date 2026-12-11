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
    final ScrollView scroll;
    final Button toggle;
    private final int surface, ink, muted, accent, tint, border, disabled;
    private final TextView chip, headline, detail;
    private final ImageView emblem;
    private final Bundle sections;
    private String previousState = "";

    WakeDashboard(Activity host, Bundle restored) {
        this.host = host;
        sections = restored == null ? new Bundle() : new Bundle(restored);
        surface = host.getColor(R.color.gw_surface);
        ink = host.getColor(R.color.gw_ink);
        muted = host.getColor(R.color.gw_muted);
        accent = host.getColor(R.color.gw_accent);
        tint = host.getColor(R.color.gw_tint);
        border = host.getColor(R.color.gw_border);
        disabled = host.getColor(R.color.gw_disabled);
        scroll = new ScrollView(host);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(host.getColor(R.color.gw_base));
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        page = column();
        page.setPadding(dp(20), dp(24), dp(20), dp(28));
        android.widget.FrameLayout.LayoutParams pageSize = new android.widget.FrameLayout.LayoutParams(
                -1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scroll.addView(page, pageSize);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob) -> {
            int width = Math.min(dp(600), r-l-v.getPaddingLeft()-v.getPaddingRight());
            if (width > 0 && page.getLayoutParams().width != width) {
                pageSize.width = width;
                page.setLayoutParams(pageSize);
            }
        });

        LinearLayout brand = row();
        brand.addView(icon(R.drawable.gw_wave, accent, tint, 38));
        TextView title = label("GeminiWake", 25, ink, true);
        title.setPadding(dp(10), 0, 0, 0);
        title.setAccessibilityHeading(true);
        brand.addView(title);
        page.addView(brand);

        LinearLayout hero = column();
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff303950, 0xff232c46, 0xff202641});
        gradient.setCornerRadius(dp(26));
        hero.setBackground(gradient);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));
        page.addView(hero, slot(22));
        LinearLayout line = row();
        emblem = icon(R.drawable.gw_power, 0xffe6ebff, 0xff404a65, 48);
        line.addView(emblem);
        chip = label("", 13, 0xffdce4ff, true);
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        LinearLayout.LayoutParams chipSize = new LinearLayout.LayoutParams(0, -2, 1);
        chipSize.leftMargin = dp(12);
        line.addView(chip, chipSize);
        hero.addView(line);
        headline = label("", 29, 0xfffafaff, true);
        headline.setAccessibilityHeading(true);
        hero.addView(headline, slot(20));
        detail = label("", 16, 0xffd6dcef, false);
        hero.addView(detail, slot(5));
        toggle = new Button(host);
        toggle.setAllCaps(false);
        toggle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        toggle.setTextSize(17);
        toggle.setMinHeight(dp(54));
        toggle.setTextColor(0xff192345);
        toggle.setPadding(dp(12), dp(10), dp(12), dp(10));
        toggle.setBackgroundTintList(null);
        toggle.setStateListAnimator(null);
        toggle.setBackground(ripple(0xffc7d4ff, 16, 0x22192345));
        hero.addView(toggle, slot(23));
    }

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
                    description = test ? "Powiedz „" + phrase + "”, aby sprawdzić wykrywanie."
                            : "Powiedz „" + phrase + "”, aby wywołać asystenta.";
                    glyph = R.drawable.gw_mic; break;
                case "LOADING":
                    tag = "Włączone"; title = "Przygotowuję nasłuch";
                    description = "Uruchamianie rozpoznawania frazy „" + phrase + "”.";
                    glyph = R.drawable.gw_wave; break;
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
        String key = tag + title + description;
        if (key.equals(previousState)) return;
        previousState = key;
        boolean capturing = active && "LISTENING".equals(phase);
        chip.setBackground(shape(capturing ? 0xff284f48 : 0xff414c68, 20));
        chip.setTextColor(capturing ? 0xffb5f5db : 0xffe6ebff);
        chip.setText(tag);
        emblem.setImageResource(glyph);
        headline.setText(title);
        detail.setText(description);
        toggle.setText(active ? "Wyłącz GeminiWake" : "Włącz GeminiWake");
    }

    final class Section {
        final LinearLayout body;
        private final TextView summary;
        private final Button header;
        private final String key, title;
        private final ImageView arrow;

        Section(LinearLayout parent, String key, String title, String sub, int glyph) {
            this.key = key;
            this.title = title;
            LinearLayout card = column();
            GradientDrawable bg = shape(surface, 20);
            bg.setStroke(dp(1), border);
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
            header.setOnClickListener(v -> expand(!open()));
            expand(sections.getBoolean(key));
        }

        void describe(String sub) {
            if (!sub.contentEquals(summary.getText())) summary.setText(sub);
            String spoken = title + ". " + sub;
            if (!spoken.contentEquals(header.getContentDescription() == null ? "" : header.getContentDescription()))
                header.setContentDescription(spoken);
        }

        boolean open() { return body.getVisibility() == View.VISIBLE; }

        void expand(boolean open) {
            body.setVisibility(open ? View.VISIBLE : View.GONE);
            sections.putBoolean(key, open);
            arrow.setRotation(open ? 180 : 0);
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
