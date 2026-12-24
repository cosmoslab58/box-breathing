package dev.cosmoslab.boxbreathing;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * All sounds are synthesized in code, so the APK carries no audio assets and the tones can be tuned
 * here. They are made once, on a background thread, and kept in the cache as WAVs for SoundPool.
 */
final class Sounds {
    static final int TICK = 0, TICK_ACCENT = 1, KNOCK = 2, KNOCK_ACCENT = 3;
    static final int CHIME_IN = 4, CHIME_HOLD = 5, CHIME_OUT = 6, GONG = 7, TOCK = 8;
    private static final String[] NAMES =
            {"tick", "tick_accent", "knock", "knock_accent", "chime_in", "chime_hold", "chime_out", "gong", "tock"};
    private static final String VERSION = "-5.wav"; // raise when any sound changes, so phones make them afresh
    private static final int RATE = 44100;
    private static final int TAKES = 4; // of each knock, so that no two in a row are the same

    private final SoundPool pool;
    private final int[][] ids = new int[NAMES.length][TAKES]; // 0 until loaded; guarded by this
    private int take; // guarded by this
    private boolean released;

    Sounds(Context c) {
        AudioAttributes aa = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(aa).build();
        File dir = new File(c.getCacheDir(), "sounds");
        new Thread(() -> loadAll(dir), "sounds").start();
    }

    synchronized void play(int sound, float gain) {
        if (gain <= 0 || released) return;
        take = (take + 1 + (int) (Math.random() * (TAKES - 1))) % TAKES; // any but the last one
        int id = ids[sound][take % takes(sound)];
        if (id != 0) pool.play(id, gain, gain, 1, 0, 1f);
    }

    synchronized void release() {
        released = true;
        pool.release();
    }

    private static int takes(int sound) {
        return sound == KNOCK || sound == KNOCK_ACCENT ? TAKES : 1;
    }

    private void loadAll(File dir) {
        dir.mkdirs();
        File[] old = dir.listFiles((d, name) -> name.endsWith(".wav") && !name.endsWith(VERSION));
        if (old != null) for (File f : old) f.delete();
        for (int i = 0; i < NAMES.length; i++) {
            for (int t = 0; t < takes(i); t++) {
                File f = new File(dir, NAMES[i] + t + VERSION);
                if (!f.exists() && !write(f, make(i, t))) continue;
                synchronized (this) {
                    if (released) return;
                    ids[i][t] = pool.load(f.getPath(), 1);
                }
            }
        }
    }

    // ---- synthesis ----

    private static short[] make(int sound, int take) {
        return switch (sound) {
            case TICK -> pcm(clock(1), 0.34);
            case TICK_ACCENT -> pcm(clock(1), 0.42);
            case TOCK -> pcm(clock(0.86), 0.306);
            case KNOCK -> pcm(room(knock(800, take), 0.18, 0.12), 0.55);
            case KNOCK_ACCENT -> pcm(room(knock(960, take), 0.18, 0.12), 0.66);
            case CHIME_IN -> pcm(room(bowl(392, 1.9, 1), 0.35, 0.5), 0.9);     // G4: rising on the in-breath
            case CHIME_HOLD -> pcm(room(bowl(329.6, 1.9, 1), 0.35, 0.5), 0.9); // E4
            case CHIME_OUT -> pcm(room(bowl(261.6, 1.9, 1), 0.35, 0.5), 0.9);  // C4: falling on the out-breath
            default -> {
                double[] low = bowl(196, 2.9, 1.6), main = bowl(261.6, 2.9, 1.6);
                for (int i = 0; i < main.length; i++) main[i] += 0.4 * low[i];
                yield pcm(room(main, 0.35, 0.5), 0.95);
            }
        };
    }

    /** 0 to 1 along half a cosine, so a sound swells in and fades out with no edge to hear as a click. */
    private static double smooth(double x) {
        return 0.5 - 0.5 * Math.cos(Math.PI * Math.max(0, Math.min(1, x)));
    }

    /**
     * A mallet on wood: a push under a millisecond long, a little rough, sets five uneven tones ringing, and
     * the higher ones die sooner. Each take is struck slightly differently.
     */
    private static double[] knock(double f, int take) {
        double[] ratio = {0.52, 1, 1.63, 2.71, 4.3}, amp = {0.1, 1, 0.6, 0.5, 0.35}, q = {9, 20, 18, 16, 14};
        java.util.Random r = new java.util.Random(107 + 7 * take); // seeded, so a take is the same on every phone
        int n = (int) (RATE * 0.16), contact = (int) (RATE * 0.0008);
        double[] push = new double[n], s = new double[n];
        double rough = 0;
        for (int i = 0; i < contact; i++) {
            rough += 0.5 * (r.nextGaussian() - rough);
            push[i] = (0.5 - 0.5 * Math.cos(2 * Math.PI * i / contact)) * (1 + 0.9 * rough);
        }
        for (int k = 0; k < ratio.length; k++) {
            double fk = f * ratio[k] * (1 + 0.006 * r.nextGaussian()), gain = amp[k] * (1 + 0.15 * r.nextGaussian());
            double w = 2 * Math.PI * fk / RATE, damp = Math.exp(-Math.PI * fk / (q[k] * RATE)), y1 = 0, y2 = 0;
            for (int i = 0; i < n; i++) {
                double y = push[i] * Math.sin(w) + 2 * damp * Math.cos(w) * y1 - damp * damp * y2;
                y2 = y1;
                y1 = y;
                s[i] += gain * y;
            }
        }
        for (int i = 0; i < n; i++) s[i] *= smooth((n - i) / (RATE * 0.04));
        return s;
    }

    /** A wall clock, cleaned up: one soft tap that rings three short tones, gone in about 40 ms. */
    private static double[] clock(double pitch) {
        double[] f = {1900, 1050, 560}, amp = {0.35, 0.7, 0.6}, decay = {0.005, 0.008, 0.013};
        int n = (int) (RATE * 0.12), tap = (int) (RATE * 0.0007);
        double[] s = new double[n];
        for (int k = 0; k < f.length; k++) {
            double w = 2 * Math.PI * f[k] * pitch / RATE, damp = Math.exp(-1 / (decay[k] * RATE)), y1 = 0, y2 = 0, max = 0;
            double[] tone = new double[n];
            for (int i = 0; i < n; i++) {
                double push = i < tap ? 0.5 - 0.5 * Math.cos(2 * Math.PI * i / tap) : 0;
                tone[i] = push + 2 * damp * Math.cos(w) * y1 - damp * damp * y2;
                y2 = y1;
                y1 = tone[i];
                max = Math.max(max, Math.abs(tone[i]));
            }
            for (int i = 0; i < n; i++) s[i] += amp[k] * tone[i] / max;
        }
        for (int i = 0; i < n; i++) s[i] *= smooth((n - i) / (RATE * 0.03));
        return s;
    }

    /** A singing bowl, struck softly: each low partial is two tones a hair apart, which gives the slow shimmer. */
    private static double[] bowl(double f, double len, double ring) {
        double[] ratio = {1, 2.71, 5.12}, amp = {1, 0.32, 0.07}, decay = {0.75, 0.42, 0.14}, beat = {1.6, 2.3, 0};
        double[] s = new double[(int) (RATE * len)];
        for (int i = 0; i < s.length; i++) {
            double t = (double) i / RATE, v = 0;
            for (int k = 0; k < ratio.length; k++) {
                double w = 2 * Math.PI * f * ratio[k] * t, d = Math.PI * beat[k] * t;
                v += amp[k] * Math.exp(-t / (decay[k] * ring)) * (Math.sin(w - d) + Math.sin(w + d)) / 2;
            }
            s[i] = v * smooth(t / 0.010) * smooth((len - t) / (len * 0.3));
        }
        return s;
    }

    /** A little room around a sound: four damped echoes in parallel, then two all-pass filters to blur them. */
    private static double[] room(double[] x, double mix, double tail) {
        int n = x.length + (int) (RATE * tail);
        double[] in = java.util.Arrays.copyOf(x, n), wet = new double[n];
        for (int size : new int[]{1557, 1617, 1491, 1422}) {
            double[] buf = new double[size];
            double low = 0;
            for (int i = 0; i < n; i++) {
                double y = buf[i % size];
                low = y * 0.55 + low * 0.45;
                buf[i % size] = in[i] + low * 0.72;
                wet[i] += y * 0.25;
            }
        }
        for (int size : new int[]{556, 225}) {
            double[] buf = new double[size];
            for (int i = 0; i < n; i++) {
                double y = buf[i % size], v = wet[i];
                buf[i % size] = v + y * 0.5;
                wet[i] = y - v * 0.5;
            }
        }
        double fade = RATE * Math.min(0.25, tail);
        for (int i = 0; i < n; i++) in[i] = (in[i] + mix * wet[i]) * smooth((n - i) / fade);
        return in;
    }

    /** To 16-bit, scaled so the loudest point is at peak (0 to 1). */
    private static short[] pcm(double[] x, double peak) {
        double max = 0;
        for (double v : x) max = Math.max(max, Math.abs(v));
        short[] s = new short[x.length];
        for (int i = 0; i < x.length; i++) s[i] = (short) (x[i] / max * peak * Short.MAX_VALUE);
        return s;
    }

    /** Writes to a temporary file first, so a half-written sound is never mistaken for a finished one. */
    private static boolean write(File f, short[] pcm) {
        ByteBuffer b = ByteBuffer.allocate(44 + pcm.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length * 2).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16);
        b.put("data".getBytes()).putInt(pcm.length * 2);
        for (short v : pcm) b.putShort(v);
        try {
            File tmp = File.createTempFile("new", ".tmp", f.getParentFile());
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(b.array());
            }
            return tmp.renameTo(f);
        } catch (IOException e) {
            return false;
        }
    }
}
