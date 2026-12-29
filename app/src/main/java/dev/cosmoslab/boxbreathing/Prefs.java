package dev.cosmoslab.boxbreathing;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

/** Every user setting, with its default, in one place. */
final class Prefs {
    static final String IN = "in", HOLD_IN = "hold_in", OUT = "out", HOLD_OUT = "hold_out";
    static final String[] PHASE_KEYS = {IN, HOLD_IN, OUT, HOLD_OUT};
    static final String[] PHASE_NAMES = {"Breathe in", "Hold", "Breathe out", "Hold"};
    static final String[] SIDE_LABELS = {"In", "Hold", "Out", "Hold"};

    static final String MINUTES = "minutes", LEAD = "lead", VOLUME = "volume";
    static final String COUNT = "count", SECOND = "second", CUE = "cue";
    static final String VIBRATE = "vibrate", BACKGROUND = "background", HIDE_BUTTONS = "hide_buttons", ACCEPTED = "disclaimer";
    /** The color sliders, 0 to 360, 100 and 100, stored as is so gray doesn't forget its hue. None saved = teal. */
    static final String HUE = "hue", STRENGTH = "strength", BRIGHTNESS = "brightness";
    static final int DEFAULT_ACCENT = 0xFF6FD3C1; // teal

    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences("box", Context.MODE_PRIVATE);
    }

    int get(String k) {
        return sp.getInt(k, switch (k) {
            case MINUTES -> 5;
            case LEAD -> 3;
            case VOLUME -> 70;
            case HUE -> 169; // the sliders' places for the default teal
            case STRENGTH -> 47;
            case BRIGHTNESS -> 83;
            default -> 4;
        });
    }

    String str(String k) {
        return sp.getString(k, switch (k) {
            case COUNT -> "up";
            case SECOND -> "beep"; // shown as Clock
            case CUE -> "off";
            default -> "";
        });
    }

    void resetColor() {
        sp.edit().remove(HUE).remove(STRENGTH).remove(BRIGHTNESS).apply();
    }

    boolean customColor() {
        return sp.contains(HUE) || sp.contains(STRENGTH) || sp.contains(BRIGHTNESS);
    }

    int accent() {
        if (!customColor()) return DEFAULT_ACCENT;
        return BoxView.visible(Color.HSVToColor(new float[]{get(HUE), get(STRENGTH) / 100f, get(BRIGHTNESS) / 100f}));
    }

    /** The on/off settings: all off until turned on, except vibration. */
    boolean on(String k) {
        return sp.getBoolean(k, k.equals(VIBRATE));
    }

    void put(String k, boolean v) {
        sp.edit().putBoolean(k, v).apply();
    }

    void put(String k, int v) {
        sp.edit().putInt(k, v).apply();
    }

    void put(String k, String v) {
        sp.edit().putString(k, v).apply();
    }

    static final String DISCLAIMER = "Box Breathing is a breathing timer for general relaxation. "
            + "It is not medical advice, diagnosis or treatment, and is no substitute for a doctor.\n\n"
            + "Holding your breath can cause dizziness, lightheadedness or fainting. Breathe gently, "
            + "stop at once if you feel unwell, and never use it while driving, operating machinery, "
            + "swimming or anywhere fainting could be dangerous. If you are pregnant or have a heart, "
            + "lung, blood pressure, seizure or other medical condition, ask a doctor first.\n\n"
            + "You use this app at your own risk. It is provided as is, without warranty of any kind, "
            + "and its author accepts no liability for any injury, loss or harm arising from its use.";

    /** Seconds for in, hold, out, hold. */
    int[] phases() {
        int[] p = new int[4];
        for (int i = 0; i < 4; i++) p[i] = get(PHASE_KEYS[i]);
        return p;
    }

    /** Volume as a perceptual 0..1 gain, so the slider's middle sounds like the middle. */
    float gain() {
        return (float) Math.pow(get(VOLUME) / 100.0, 1.6);
    }
}
