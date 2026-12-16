package com.example.canon450dremote;

import android.content.Context;
import android.hardware.ConsumerIrManager;

/** Builds the Canon RC-1 style infrared patterns and stores the settings that work. */
final class IrCore {
    private IrCore() {}

    static final int DEFAULT_FREQ = 32700;
    static final int GAP_INSTANT_US = 7330;
    static final int GAP_DELAY_US = 5360;

    // Each "style" is a variation of the signal, so we can find one the camera accepts.
    static final String[] STYLE_NAMES = {
        "16 cycles (standard)",
        "16 cycles + trailing pause",
        "8 cycles (short burst)",
        "24 cycles (long burst)",
        "32 cycles (longer burst)",
        "16 cycles, sent twice"
    };
    static final int[] STYLE_CYCLES = {16, 16, 8, 24, 32, 16};
    static final boolean[] STYLE_PAD = {false, true, false, false, false, false};
    static final int[] STYLE_REPEAT = {1, 1, 1, 1, 1, 2};

    /** Pattern in microseconds, alternating on/off, starting with on. */
    static int[] pattern(int freq, int style, boolean twoSecond) {
        int burst = Math.round(STYLE_CYCLES[style] * 1000000f / freq);
        int gap = twoSecond ? GAP_DELAY_US : GAP_INSTANT_US;
        int frames = STYLE_REPEAT[style];
        int len = frames * 3 + (frames - 1) + (STYLE_PAD[style] ? 1 : 0);
        int[] p = new int[len];
        int k = 0;
        for (int f = 0; f < frames; f++) {
            if (f > 0) p[k++] = 150000;
            p[k++] = burst;
            p[k++] = gap;
            p[k++] = burst;
        }
        if (STYLE_PAD[style]) p[k++] = 20000;
        return p;
    }

    static boolean supports(ConsumerIrManager ir, int f) {
        ConsumerIrManager.CarrierFrequencyRange[] r = ir.getCarrierFrequencies();
        if (r == null || r.length == 0) return true;
        for (ConsumerIrManager.CarrierFrequencyRange x : r) {
            if (f >= x.getMinFrequency() && f <= x.getMaxFrequency()) return true;
        }
        return false;
    }

    static int nearestSupported(ConsumerIrManager ir, int f) {
        ConsumerIrManager.CarrierFrequencyRange[] r = ir.getCarrierFrequencies();
        if (r == null || r.length == 0 || supports(ir, f)) return f;
        int best = f;
        int bestDist = Integer.MAX_VALUE;
        for (ConsumerIrManager.CarrierFrequencyRange x : r) {
            int d1 = Math.abs(x.getMinFrequency() - f);
            int d2 = Math.abs(x.getMaxFrequency() - f);
            if (d1 < bestDist) { bestDist = d1; best = x.getMinFrequency(); }
            if (d2 < bestDist) { bestDist = d2; best = x.getMaxFrequency(); }
        }
        return best;
    }

    static String ranges(ConsumerIrManager ir) {
        ConsumerIrManager.CarrierFrequencyRange[] r = ir.getCarrierFrequencies();
        if (r == null || r.length == 0) return "unknown";
        StringBuilder sb = new StringBuilder();
        for (ConsumerIrManager.CarrierFrequencyRange x : r) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(x.getMinFrequency()).append("-").append(x.getMaxFrequency()).append(" Hz");
        }
        return sb.toString();
    }

    private static final String PREFS = "ircfg";

    static int savedFreq(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("freq", DEFAULT_FREQ);
    }

    static int savedStyle(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("style", 0);
    }

    static void save(Context c, int freq, int style) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("freq", freq).putInt("style", style).apply();
    }

    static void reset(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply();
    }
}
