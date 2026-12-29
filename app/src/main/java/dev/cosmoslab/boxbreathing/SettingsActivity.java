package dev.cosmoslab.boxbreathing;

import android.Manifest;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

/** Every change saves immediately; the main screen reloads on return. */
public class SettingsActivity extends Screen {
    static final String DONATE_URL =
            "https://www.paypal.com/donate/?business=nathancrosty%40gmail.com&item_name=Box+Breathing&currency_code=USD";
    private static final int[][] PRESETS = {{4, 4, 4, 4}, {6, 6, 6, 6}, {4, 7, 8, 0}, {5, 0, 5, 0}};
    private static final String[] PRESET_NAMES = {"Box", "Long box", "4-7-8", "Coherent"};

    private final List<Runnable> refreshers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(8), dp(20), dp(32));
        scroll.addView(col);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        View back = icon(R.drawable.ic_back, "Back", v -> finish());
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(48), dp(48));
        bl.leftMargin = -dp(12); // lines the arrow itself up with the text below
        top.addView(back, bl);
        top.addView(text("Settings", 22, BoxView.TEXT));
        col.addView(top);

        heading(col, "Pattern");
        LinearLayout presets = new LinearLayout(this);
        for (int i = 0; i < PRESETS.length; i++) {
            int[] p = PRESETS[i];
            TextView chip = chip(PRESET_NAMES[i]);
            chip.setOnClickListener(v -> {
                for (int k = 0; k < 4; k++) prefs.put(Prefs.PHASE_KEYS[k], p[k]);
                refresh();
            });
            refreshers.add(() -> select(chip, Arrays.equals(prefs.phases(), p)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
            if (i > 0) lp.leftMargin = dp(8);
            presets.addView(chip, lp);
        }
        presets.setPadding(0, 0, 0, dp(12));
        col.addView(presets);
        IntFunction<String> secs = v -> v + " s";
        IntFunction<String> holdSecs = v -> v == 0 ? "Skip" : v + " s";
        stepper(col, "Breathe in", Prefs.IN, 1, 30, secs);
        stepper(col, "Hold (full)", Prefs.HOLD_IN, 0, 30, holdSecs);
        stepper(col, "Breathe out", Prefs.OUT, 1, 30, secs);
        stepper(col, "Hold (empty)", Prefs.HOLD_OUT, 0, 30, holdSecs);

        heading(col, "Session");
        stepper(col, "Length", Prefs.MINUTES, 0, 60, v -> v == 0 ? "Open" : v + " min");
        stepper(col, "Get-ready countdown", Prefs.LEAD, 0, 10, v -> v == 0 ? "Off" : v + " s");
        segmented(col, "Count", Prefs.COUNT, new String[]{"up", "down"}, new String[]{"Up", "Down"});
        toggle(col, "Keep running with the screen off", 4, Prefs.BACKGROUND, () -> {
            // Android 13+ needs permission to show the session notification; asked only when turned on
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        });
        col.addView(text("Ticks and cues continue when the screen turns off or you switch apps. "
                + "Shows a notification while a session runs.", 13, BoxView.MUTED));
        toggle(col, "Hide buttons during a session", 4, Prefs.HIDE_BUTTONS, null);
        col.addView(text("Only the square and the round stay on screen. Tap to show the buttons.", 13, BoxView.MUTED));

        heading(col, "Sound");
        segmented(col, "Every second", Prefs.SECOND,
                new String[]{"tick", "beep", "voice", "off"}, new String[]{"Tick", "Clock", "Voice", "Off"});
        segmented(col, "Phase change", Prefs.CUE,
                new String[]{"chime", "voice", "off"}, new String[]{"Chime", "Voice", "Off"});
        slider(col, "Volume", Prefs.VOLUME, 100, null, () -> {
            // with no tick or clock chosen, let the chime show how loud this is
            if (!preview()) sounds.play(Sounds.CHIME_HOLD, prefs.gain());
        });
        toggle(col, "Vibrate on phase change", 14, Prefs.VIBRATE, null);

        TextView note = text("The phone volume buttons set the overall level; the slider sets it "
                + "relative to other media. The screen stays on during a session.", 13, BoxView.MUTED);
        note.setPadding(0, dp(8), 0, 0);
        col.addView(note);

        heading(col, "Color");
        colors(col);

        heading(col, "Safety");
        TextView safety = text(Prefs.DISCLAIMER, 13, BoxView.MUTED);
        safety.setLineSpacing(0, 1.15f);
        col.addView(safety);

        if (!BuildConfig.PLAY) addSupport(col);

        setRoot(scroll);
        refresh();
    }

    /** Hue, Strength and Brightness, repainting the screen as they move, and Reset for the default teal. */
    private void colors(LinearLayout col) {
        int[] rainbow = new int[7];
        for (int i = 0; i < 7; i++) rainbow[i] = Color.HSVToColor(new float[]{i * 60f, 1f, 1f});
        slider(col, "Hue", Prefs.HUE, 360, rainbow, null);
        slider(col, "Strength", Prefs.STRENGTH, 100, null, null);
        slider(col, "Brightness", Prefs.BRIGHTNESS, 100, null, null);

        TextView reset = chip("Reset");
        reset.setContentDescription("Reset color");
        select(reset, false);
        reset.setOnClickListener(v -> {
            prefs.resetColor();
            refresh();
        });
        refreshers.add(() -> {
            reset.setEnabled(prefs.customColor());
            reset.setAlpha(prefs.customColor() ? 1f : 0.4f);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(96), dp(44));
        lp.topMargin = dp(8);
        col.addView(reset, lp);
    }

    /**
     * Saves and repaints on every move, not on letting go: keys and screen readers never "let go".
     * track = colors to show along the bar instead of the usual progress line, or null.
     */
    private void slider(LinearLayout col, String title, String key, int max, int[] track, Runnable letGo) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setContentDescription(title);
        if (track != null) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, track);
            g.setCornerRadius(dp(2));
            LayerDrawable line = new LayerDrawable(new Drawable[]{g}); // a thin line, like the other sliders
            line.setLayerHeight(0, dp(4));
            line.setLayerGravity(0, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL);
            bar.setProgressDrawable(line);
            bar.setSplitTrack(false);
        }
        refreshers.add(() -> {
            bar.setProgress(prefs.get(key));
            ColorStateList c = ColorStateList.valueOf(BoxView.accent);
            bar.setThumbTintList(c);
            if (track == null) bar.setProgressTintList(c);
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (!user) return;
                prefs.put(key, v);
                refresh();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                if (letGo != null) letGo.run();
            }
        });
        row(col, title).addView(bar, new LinearLayout.LayoutParams(0, -2, 2));
    }

    /** The donation section; left out of the Google Play build (see app/build.gradle). */
    private void addSupport(LinearLayout col) {
        heading(col, "Support");
        col.addView(text("Box Breathing is free, with no ads and nothing to buy. If it helps you, "
                + "a donation is welcome but never expected.", 13, BoxView.MUTED));
        TextView donate = chip("Donate with PayPal");
        select(donate, false);
        donate.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(DONATE_URL)));
            } catch (ActivityNotFoundException e) {
                // no browser installed; nothing sensible to do
            }
        });
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, dp(48));
        dl.topMargin = dp(12);
        col.addView(donate, dl);
    }

    private void refresh() {
        BoxView.accent = prefs.accent();
        for (Runnable r : refreshers) r.run();
    }

    private void toggle(LinearLayout col, String title, int below, String key, Runnable turnedOn) {
        Switch s = new Switch(this);
        s.setText(title);
        s.setTextColor(BoxView.TEXT);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        s.setChecked(prefs.on(key));
        s.setOnCheckedChangeListener((b, on) -> {
            prefs.put(key, on);
            if (on && turnedOn != null) turnedOn.run();
        });
        refreshers.add(() -> {
            ColorStateList c = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{BoxView.accent, BoxView.MUTED});
            s.setThumbTintList(c);
            s.setTrackTintList(c); // Android fades the track itself
        });
        s.setPadding(0, dp(14), 0, dp(below));
        col.addView(s);
    }

    private void heading(LinearLayout col, String s) {
        TextView h = text(s, 15, BoxView.TEXT);
        refreshers.add(() -> h.setTextColor(BoxView.accent));
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        h.setPadding(0, dp(28), 0, dp(10));
        col.addView(h);
    }

    private LinearLayout row(LinearLayout col, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.addView(text(title, 16, BoxView.TEXT), new LinearLayout.LayoutParams(0, -2, 1));
        col.addView(row);
        return row;
    }

    private void stepper(LinearLayout col, String title, String key, int min, int max, IntFunction<String> fmt) {
        LinearLayout row = row(col, title);
        TextView minus = round("−"), plus = round("+");
        minus.setContentDescription("Decrease " + title);
        plus.setContentDescription("Increase " + title);
        TextView value = text("", 17, BoxView.TEXT);
        // read the new value aloud after + or −
        value.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        value.setGravity(Gravity.CENTER);
        value.setMinWidth(dp(72));
        minus.setOnClickListener(v -> {
            prefs.put(key, Math.max(min, prefs.get(key) - 1));
            refresh();
        });
        plus.setOnClickListener(v -> {
            prefs.put(key, Math.min(max, prefs.get(key) + 1));
            refresh();
        });
        refreshers.add(() -> {
            int v = prefs.get(key);
            String now = fmt.apply(v);
            // only when it changed, or a screen reader could read every value out after any change
            if (!now.contentEquals(value.getText())) value.setText(now);
            minus.setAlpha(v > min ? 1f : 0.3f);
            plus.setAlpha(v < max ? 1f : 0.3f);
        });
        row.addView(minus, new LinearLayout.LayoutParams(dp(44), dp(44)));
        row.addView(value);
        row.addView(plus, new LinearLayout.LayoutParams(dp(44), dp(44)));
    }

    private void segmented(LinearLayout col, String title, String key, String[] values, String[] labels) {
        TextView t = text(title, 16, BoxView.TEXT);
        t.setPadding(0, dp(12), 0, dp(8));
        col.addView(t);
        LinearLayout seg = new LinearLayout(this);
        for (int i = 0; i < values.length; i++) {
            String val = values[i];
            TextView c = chip(labels[i]);
            c.setOnClickListener(v -> {
                prefs.put(key, val);
                refresh();
                if (key.equals(Prefs.SECOND)) preview();
            });
            refreshers.add(() -> select(c, prefs.str(key).equals(val)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
            if (i > 0) lp.leftMargin = dp(8);
            seg.addView(c, lp);
        }
        col.addView(seg);
    }

    /** Plays the chosen every-second sound; false, and silent, when that is the voice or off. */
    private boolean preview() {
        switch (prefs.str(Prefs.SECOND)) {
            case "tick" -> sounds.play(Sounds.TICK_ACCENT, prefs.gain());
            case "beep" -> sounds.play(Sounds.CLOCK_TICK, prefs.gain());
            default -> { return false; }
        }
        return true;
    }

    private TextView chip(String s) {
        TextView c = text(s, 14, BoxView.TEXT);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(4), dp(10), dp(4), dp(10));
        asButton(c);
        return c;
    }

    private void select(TextView c, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(on ? BoxView.accent : BoxView.SURFACE);
        c.setBackground(bg);
        c.setTextColor(on ? BoxView.onAccent() : BoxView.TEXT);
        c.setSelected(on); // screen readers say "selected"
    }

    private TextView round(String s) {
        TextView b = text(s, 22, BoxView.TEXT);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(BoxView.SURFACE);
        b.setBackground(bg);
        asButton(b);
        return b;
    }
}
