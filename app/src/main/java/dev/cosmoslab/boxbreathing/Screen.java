package dev.cosmoslab.boxbreathing;

import android.app.Activity;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

/** What the two screens share: settings, sounds, drawing edge to edge, and small view helpers. */
abstract class Screen extends Activity {
    Prefs prefs;
    Sounds sounds;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        // draw edge to edge on every version, as targetSdk 35 forces on Android 15; setRoot pads the content
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs = new Prefs(this);
        sounds = new Sounds(this);
        BoxView.accent = prefs.accent();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sounds.release();
    }

    /** Shows root as the whole screen, its content kept clear of the system bars. */
    void setRoot(View root) {
        root.setBackgroundColor(BoxView.BG);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(),
                    in.getSystemWindowInsetRight(), in.getSystemWindowInsetBottom());
            return in;
        });
        setContentView(root);
    }

    TextView text(String s, float sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        return t;
    }

    ImageView icon(int image, String name, View.OnClickListener click) {
        ImageView i = new ImageView(this);
        i.setImageResource(image);
        i.setScaleType(ImageView.ScaleType.CENTER);
        i.setContentDescription(name);
        asButton(i);
        i.setOnClickListener(click);
        return i;
    }

    /** Clickable, and announced by screen readers as a button (TextView alone reads as plain text). */
    static void asButton(View v) {
        v.setClickable(true);
        v.setFocusable(true);
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(Button.class.getName());
            }
        });
    }

    int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }
}
