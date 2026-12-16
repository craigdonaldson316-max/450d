package com.craigdonaldson.canonir;

import android.content.Context;
import android.hardware.ConsumerIrManager;

/** Builds the Canon RC-1 style infrared patterns and stores the settings that work. */
final class IrCore {
    private IrCore() {}

    static final int DEFAULT_FREQ = 32768;
    static final int GAP_INSTANT_US = 7330;
    static final int GAP_DELAY_US = 5360;

    // Each "style" is a variation of the signal, so we can find one the camera accepts.
    // Style 0 is exactly what the app sent before the test lab existed.
    static final String[] STYLE_NAMES = {
        "16 cycles + 2 ms tail (original)",
        "16 cycles, no tail",
        "16 cycles + 20 ms tail",
        "8 cycles (short burst)",
        "24 cycles (long burst)",
        "32 cycles (longer burst)",
        "16 cycles, sent twice"
    };
    static final int[] STYLE_CYCLES = {16, 16, 16, 8, 24, 32, 16};
    static final int[] STYLE_TAIL_US = {2000, 0, 20000, 2000, 2000, 2000, 2000};
    static final int[] STYLE_REPEAT = {1, 1, 1, 1, 1, 1, 2};

    /** Pattern in microseconds, alternating on/off, starting with on. */
    static int[] pattern(int freq, int style, boolean twoSecond) {
        int burst = Math.round(STYLE_CYCLES[style] * 1000000f / freq);
        int gap = twoSecond ? GAP_DELAY_US : GAP_INSTANT_US;
        int frames = STYLE_REPEAT[style];
        boolean tail = STYLE_TAIL_US[style] > 0;
        int[] p = new int[frames * 3 + (frames - 1) + (tail ? 1 : 0)];
        int k = 0;
        for (int f = 0; f < frames; f++) {
            if (f > 0) p[k++] = 150000;
            p[k++] = burst;
            p[k++] = gap;
            p[k++] = burst;
        }
        if (tail) p[k++] = STYLE_TAIL_US[style];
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
            if (x.getMinFrequency() == x.getMaxFrequency()) sb.append(x.getMinFrequency()).append(" Hz");
            else sb.append(x.getMinFrequency()).append("-").append(x.getMaxFrequency()).append(" Hz");
        }
        return sb.toString();
    }

    /** Frequencies to sweep: only ones the phone really supports, inside the chosen window. */
    static java.util.ArrayList<Integer> sweepFrequencies(ConsumerIrManager ir, int lo, int hi, int step) {
        java.util.TreeSet<Integer> out = new java.util.TreeSet<>();
        ConsumerIrManager.CarrierFrequencyRange[] r = ir.getCarrierFrequencies();
        if (r == null || r.length == 0) {
            for (int f = lo; f <= hi; f += step) out.add(f);
        } else {
            for (ConsumerIrManager.CarrierFrequencyRange x : r) {
                int a = x.getMinFrequency();
                int b = x.getMaxFrequency();
                if (a == b) { // phone only offers this one fixed frequency
                    if (a >= lo && a <= hi) out.add(a);
                } else {
                    for (int f = lo; f <= hi; f += step) {
                        if (f >= a && f <= b) out.add(f);
                    }
                }
            }
        }
        return new java.util.ArrayList<>(out);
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
