package dev.cosmoslab.boxbreathing;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

/** Every change saves immediately; the main screen reloads on return. */
public class SettingsActivity extends Activity {
    static final String DONATE_URL =
            "https://www.paypal.com/donate/?business=nathancrosty%40gmail.com&item_name=Box+Breathing&currency_code=USD";
    private static final int[][] PRESETS = {{4, 4, 4, 4}, {6, 6, 6, 6}, {4, 7, 8, 0}, {5, 0, 5, 0}};
    private static final String[] PRESET_NAMES = {"Box", "Long box", "4-7-8", "Coherent"};

    private Prefs prefs;
    private Sounds sounds;
    private final List<Runnable> refreshers = new ArrayList<>();

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // draw edge to edge on every version, as targetSdk 35 forces on Android 15; insets pad the content
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs = new Prefs(this);
        BoxView.ACCENT = prefs.accent();
        sounds = new Sounds(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MainActivity.BG);
        scroll.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(8), dp(20), dp(32));
        scroll.addView(col);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setContentDescription("Back");
        MainActivity.asButton(back);
        back.setOnClickListener(v -> finish());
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
            refreshers.add(() -> {
                boolean on = java.util.Arrays.equals(prefs.phases(), p);
                select(chip, on);
            });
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
        Switch bg = new Switch(this);
        bg.setText("Keep running with the screen off");
        bg.setTextColor(BoxView.TEXT);
        bg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        bg.setChecked(prefs.background());
        bg.setOnCheckedChangeListener((b, on) -> {
            prefs.putBackground(on);
            // Android 13+ needs permission to show the session notification; asked only when turned on
            if (on && Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        });
        bg.setPadding(0, dp(14), 0, dp(4));
        col.addView(bg);
        TextView bgNote = text("Ticks and cues continue when the screen turns off or you switch apps. "
                + "Shows a notification while a session runs.", 13, BoxView.MUTED);
        col.addView(bgNote);
        Switch hide = new Switch(this);
        hide.setText("Hide buttons during a session");
        hide.setTextColor(BoxView.TEXT);
        hide.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hide.setChecked(prefs.hideButtons());
        hide.setOnCheckedChangeListener((b, on) -> prefs.putHideButtons(on));
        hide.setPadding(0, dp(14), 0, dp(4));
        col.addView(hide);
        col.addView(text("Only the square and the round stay on screen. Tap to show the buttons.", 13, BoxView.MUTED));

        heading(col, "Sound");
        segmented(col, "Every second", Prefs.SECOND,
                new String[]{"tick", "beep", "voice", "off"}, new String[]{"Tick", "Clock", "Voice", "Off"});
        segmented(col, "Phase change", Prefs.CUE,
                new String[]{"chime", "voice", "off"}, new String[]{"Chime", "Voice", "Off"});
        volume(col);
        Switch vib = new Switch(this);
        vib.setText("Vibrate on phase change");
        vib.setTextColor(BoxView.TEXT);
        vib.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        vib.setChecked(prefs.vibrate());
        vib.setOnCheckedChangeListener((b, on) -> prefs.putVibrate(on));
        vib.setPadding(0, dp(14), 0, dp(14));
        col.addView(vib);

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

        setContentView(scroll);
        tintControls(col);
        refresh();
        // reopened after a color pick: stay where the color row is, not back at the top
        int y = getIntent().getIntExtra("scrollY", 0);
        if (y > 0) scroll.post(() -> scroll.scrollTo(0, y));
    }

    /**
     * Quick-pick swatches, then Hue / Strength / Brightness sliders for any other color.
     * The preview moves live; letting go saves and reopens Settings so every control repaints.
     */
    private void colors(LinearLayout col) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(4), 0, dp(4));
        for (int i = 0; i < Prefs.COLORS.length; i++) {
            int c = Prefs.COLORS[i];
            boolean on = c == BoxView.ACCENT;
            View sw = swatch(c, on);
            sw.setContentDescription(Prefs.COLOR_NAMES[i]);
            MainActivity.asButton(sw);
            sw.setSelected(on); // screen readers say "selected"
            sw.setOnClickListener(v -> pick(c, col));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(40), dp(40));
            if (i > 0) lp.leftMargin = dp(12);
            row.addView(sw, lp);
        }
        col.addView(row);

        float[] hsv = new float[3];
        android.graphics.Color.colorToHSV(BoxView.ACCENT, hsv);
        LinearLayout head = row(col, "Any color");
        View preview = swatch(BoxView.ACCENT, false);
        preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(preview, new LinearLayout.LayoutParams(dp(32), dp(32)));
        Runnable live = () -> ((GradientDrawable) preview.getBackground()).setColor(android.graphics.Color.HSVToColor(hsv));
        int[] rainbow = new int[7];
        for (int i = 0; i < 7; i++) rainbow[i] = android.graphics.Color.HSVToColor(new float[]{i * 60f, 1f, 1f});
        slider(col, "Hue", 360, Math.round(hsv[0]), rainbow, v -> { hsv[0] = v; live.run(); }, () -> pick(android.graphics.Color.HSVToColor(hsv), col));
        slider(col, "Strength", 100, Math.round(hsv[1] * 100), null, v -> { hsv[1] = v / 100f; live.run(); }, () -> pick(android.graphics.Color.HSVToColor(hsv), col));
        // never fully dark: the square has to show on the dark background
        slider(col, "Brightness", 75, Math.round(hsv[2] * 100) - 25, null, v -> { hsv[2] = (v + 25) / 100f; live.run(); }, () -> pick(android.graphics.Color.HSVToColor(hsv), col));
    }

    private View swatch(int color, boolean ring) {
        View sw = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        if (ring) d.setStroke(dp(3), BoxView.TEXT);
        sw.setBackground(d);
        return sw;
    }

    private void slider(LinearLayout col, String title, int max, int value, int[] track,
                        java.util.function.IntConsumer onMove, Runnable onDone) {
        TextView t = text(title, 14, BoxView.MUTED);
        t.setPadding(0, dp(8), 0, 0);
        col.addView(t);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(Math.max(0, Math.min(max, value)));
        bar.setContentDescription(title);
        if (track != null) { // the hue bar shows the rainbow instead of the accent
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, track);
            g.setCornerRadius(dp(4));
            g.setSize(0, dp(8));
            bar.setProgressDrawable(g);
            bar.setTag("rainbow");
        }
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) onMove.accept(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {}

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                onDone.run();
            }
        });
        col.addView(bar, new LinearLayout.LayoutParams(-1, dp(40)));
    }

    private void pick(int color, LinearLayout col) {
        if (color == BoxView.ACCENT) return;
        prefs.putAccent(color);
        getIntent().putExtra("scrollY", ((View) col.getParent()).getScrollY());
        recreate();
    }

    /** Switches and the volume slider follow the chosen color, not the theme's fixed one. */
    private void tintControls(View v) {
        ColorStateList on = new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{BoxView.ACCENT, BoxView.MUTED});
        if (v instanceof Switch s) {
            s.setThumbTintList(on);
            s.setTrackTintList(on);
        } else if (v instanceof SeekBar b) {
            if (!"rainbow".equals(b.getTag())) b.setProgressTintList(ColorStateList.valueOf(BoxView.ACCENT));
            b.setThumbTintList(ColorStateList.valueOf(BoxView.ACCENT));
        } else if (v instanceof android.view.ViewGroup g) {
            for (int i = 0; i < g.getChildCount(); i++) tintControls(g.getChildAt(i));
        }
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

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sounds.release();
    }

    private void refresh() {
        for (Runnable r : refreshers) r.run();
    }

    private void heading(LinearLayout col, String s) {
        TextView h = text(s, 15, BoxView.ACCENT);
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
            value.setText(fmt.apply(v));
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

    private void volume(LinearLayout col) {
        LinearLayout row = row(col, "Volume");
        SeekBar bar = new SeekBar(this);
        bar.setMax(100);
        bar.setProgress(prefs.get(Prefs.VOLUME));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int v, boolean user) {
                if (user) prefs.put(Prefs.VOLUME, v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                // with no tick or clock chosen, let the chime show how loud this is
                if (!preview()) sounds.play(Sounds.CHIME_HOLD, prefs.gain());
            }
        });
        row.addView(bar, new LinearLayout.LayoutParams(0, -2, 1.6f));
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
        MainActivity.asButton(c);
        return c;
    }

    private void select(TextView c, boolean on) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(on ? BoxView.ACCENT : MainActivity.SURFACE);
        c.setBackground(bg);
        c.setTextColor(on ? BoxView.onAccent() : BoxView.TEXT);
        c.setSelected(on); // screen readers say "selected"
    }

    private TextView round(String s) {
        TextView b = text(s, 22, BoxView.TEXT);
        b.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(MainActivity.SURFACE);
        b.setBackground(bg);
        MainActivity.asButton(b);
        return b;
    }

    private TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
