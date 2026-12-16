package com.craigdonaldson.canonir;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;

/** Test lab: send single signals, or sweep frequencies and signal styles, then save the one that works. */
public class TestActivity extends Activity {
    // {start Hz, end Hz, step Hz}. Each range contains 32768 Hz exactly.
    private static final int[][] RANGES = {{31268, 34768, 250}, {28268, 40268, 500}, {20768, 60768, 2000}};
    private static final int[] PAUSES_MS = {2000, 3000, 5000, 8000};

    private ConsumerIrManager ir;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean twoSec = false;
    private int style = 0;
    private int freq = IrCore.DEFAULT_FREQ;
    private int rangeIdx = 1, scopeIdx = 0, pauseIdx = 1;
    private TextView freqText, status, logView;
    private Button startBtn, firedBtn, resendBtn;
    private int[] lastSent = null;
    private boolean running = false;
    private final ArrayList<int[]> steps = new ArrayList<>();
    private int idx = 0;
    private final StringBuilder log = new StringBuilder();

    private final Runnable stepRunner = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (idx >= steps.size()) { finishSweep("Sweep finished. Nothing saved."); return; }
            int[] s = steps.get(idx);
            idx++;
            int r = transmit(s[0], s[1]);
            if (r == 2) { finishSweep(status.getText().toString()); return; }
            if (r == 1) { handler.post(this); return; } // frequency not supported: skip straight on
            status.setText("Step " + idx + "/" + steps.size() + ": " + s[0] + " Hz | " + IrCore.STYLE_NAMES[s[1]]
                    + " | " + (twoSec ? "2 s delay" : "instant")
                    + "\nWatch the camera. Tap IT FIRED if it reacted.");
            handler.postDelayed(this, PAUSES_MS[pauseIdx]);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ir = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);
        freq = IrCore.savedFreq(this);
        int blue = Color.parseColor("#EF5350");
        int mute = Color.parseColor("#B4B9C6");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0B0C10"));
        root.setPadding(Ui.dp(this, 20), Ui.dp(this, 32), Ui.dp(this, 20), Ui.dp(this, 32));

        root.addView(Ui.label(this, "IR test lab", 24, Color.WHITE, true));
        boolean hasIr = ir != null && ir.hasIrEmitter();
        root.addView(Ui.label(this, hasIr
                ? "IR blaster found. Supported carrier frequencies: " + IrCore.ranges(ir)
                : "No IR blaster reported by this phone.", 13, hasIr ? mute : Color.parseColor("#EF5350"), false));
        root.addView(Ui.label(this, "Hold the phone's top edge 20-30 cm from the front of the camera grip. Camera on, drive mode set to remote control.", 13, mute, false));

        root.addView(Ui.label(this, "Camera mode", 13, blue, true));
        root.addView(Ui.group(this, new String[]{"Immediate", "2 s delay"}, 0, RadioGroup.HORIZONTAL, i -> twoSec = (i == 1)));

        root.addView(Ui.label(this, "Signal style", 13, blue, true));
        root.addView(Ui.group(this, IrCore.STYLE_NAMES, 0, RadioGroup.VERTICAL, i -> style = i));

        root.addView(Ui.label(this, "MANUAL: carrier frequency", 13, blue, true));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(adj("-1k", -1000));
        row.addView(adj("-100", -100));
        freqText = Ui.label(this, freq + " Hz", 18, Color.WHITE, true);
        freqText.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 2f));
        row.addView(freqText);
        row.addView(adj("+100", 100));
        row.addView(adj("+1k", 1000));
        root.addView(row);
        root.addView(Ui.button(this, "Send once", Color.parseColor("#C62828"), v -> {
            int r = transmit(freq, style);
            if (r == 0) status.setText("Sent " + lastSent[0] + " Hz (asked for " + freq + ") | " + IrCore.STYLE_NAMES[style] + " | " + (twoSec ? "2 s delay" : "instant"));
            else if (r == 1) status.setText("That frequency is outside what this phone supports.");
        }));

        root.addView(Ui.label(this, "AUTO SWEEP", 13, blue, true));
        root.addView(Ui.group(this, new String[]{"Fine 31.3-34.8 kHz (250 Hz steps)", "Standard 28.3-40.3 kHz (500 Hz steps)", "Wide 20.8-60.8 kHz (2 kHz steps)"},
                1, RadioGroup.VERTICAL, i -> rangeIdx = i));
        root.addView(Ui.group(this, new String[]{"Selected style only", "All styles"}, 0, RadioGroup.HORIZONTAL, i -> scopeIdx = i));
        root.addView(Ui.label(this, "Pause between steps", 12, mute, false));
        root.addView(Ui.group(this, new String[]{"2 s", "3 s", "5 s", "8 s"}, 1, RadioGroup.HORIZONTAL, i -> pauseIdx = i));
        startBtn = Ui.button(this, "Start sweep", Color.parseColor("#3A3D47"), v -> toggleSweep());
        root.addView(startBtn);

        firedBtn = Ui.button(this, "IT FIRED! Save this setting", Color.parseColor("#2E7D32"), v -> onFired());
        firedBtn.setEnabled(false);
        root.addView(firedBtn);
        resendBtn = Ui.button(this, "Resend last signal (to confirm)", Color.parseColor("#3A3D47"), v -> {
            if (lastSent != null && transmit(lastSent[0], lastSent[1]) == 0) status.setText("Resent " + lastSent[0] + " Hz | " + IrCore.STYLE_NAMES[lastSent[1]]);
        });
        root.addView(resendBtn);

        status = Ui.label(this, "Pick a style and frequency and tap Send once, or start a sweep.", 15, Color.WHITE, false);
        root.addView(status);
        root.addView(Ui.label(this, "Recent signals sent (newest first):", 12, mute, false));
        logView = new TextView(this);
        logView.setTextColor(mute);
        logView.setTextSize(12);
        root.addView(logView);

        root.addView(Ui.button(this, "Reset saved setting to default", Color.parseColor("#3A3D47"), v -> {
            IrCore.reset(this);
            status.setText("Saved setting reset to 32768 Hz, original style.");
        }));
        root.addView(Ui.label(this, "Tip: look at the phone's top edge through another phone's FRONT camera while sending. Many show the IR light as a faint purple flicker. If you see it, the phone is transmitting and the problem is frequency, style, distance or aim.", 12, mute, false));

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.parseColor("#0B0C10"));
        sv.setFitsSystemWindows(true);
        sv.addView(root);
        setContentView(sv);
    }

    private Button adj(String text, int delta) {
        Button b = Ui.button(this, text, Color.parseColor("#3A3D47"), v -> {
            freq = Math.max(10000, Math.min(80000, freq + delta));
            freqText.setText(freq + " Hz");
        });
        b.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    /** Returns 0 = sent, 1 = skipped (frequency unsupported), 2 = fatal error. */
    private int transmit(int f, int st) {
        if (ir == null || !ir.hasIrEmitter()) { status.setText("No IR blaster on this phone."); return 2; }
        int actual = IrCore.nearestSupported(ir, f); // phone may only offer fixed frequencies
        try {
            ir.transmit(actual, IrCore.pattern(actual, st, twoSec));
        } catch (Exception e) {
            status.setText("Send failed: " + e.getMessage());
            return 2;
        }
        lastSent = new int[]{actual, st};
        log.insert(0, (actual == f ? String.valueOf(f) : f + " -> " + actual) + " Hz | " + IrCore.STYLE_NAMES[st] + " | " + (twoSec ? "2 s" : "instant") + "\n");
        if (log.length() > 500) log.setLength(500);
        logView.setText(log.toString());
        firedBtn.setEnabled(true);
        return 0;
    }

    private void buildSteps() {
        steps.clear();
        int[] r = RANGES[rangeIdx];
        ArrayList<Integer> styles = new ArrayList<>();
        if (scopeIdx == 0) styles.add(style);
        else for (int i = 0; i < IrCore.STYLE_NAMES.length; i++) styles.add(i);
        ArrayList<Integer> freqs = (ir == null || !ir.hasIrEmitter())
                ? new ArrayList<Integer>() : IrCore.sweepFrequencies(ir, r[0], r[1], r[2]);
        for (int st : styles) {
            for (int f : freqs) steps.add(new int[]{f, st});
        }
    }

    private void toggleSweep() {
        if (running) { finishSweep("Sweep stopped."); return; }
        buildSteps();
        if (steps.isEmpty()) {
            status.setText(ir == null || !ir.hasIrEmitter()
                    ? "No IR blaster on this phone."
                    : "This phone has no supported carrier frequency in that range. Try the Wide range. Supported: " + IrCore.ranges(ir));
            return;
        }
        running = true;
        idx = 0;
        startBtn.setText("Stop sweep");
        status.setText("Starting in 2 s (" + steps.size() + " steps). Hold the phone 20-30 cm from the camera's front grip.");
        handler.postDelayed(stepRunner, 2000);
    }

    private void finishSweep(String msg) {
        running = false;
        handler.removeCallbacks(stepRunner);
        startBtn.setText("Start sweep");
        status.setText(msg);
    }

    private void onFired() {
        if (lastSent == null) return;
        if (running) finishSweep("");
        IrCore.save(this, lastSent[0], lastSent[1]);
        status.setText("Saved! The main screen (Advanced > carrier box) now uses " + lastSent[0] + " Hz with '" + IrCore.STYLE_NAMES[lastSent[1]]
                + "'. It fired in " + (twoSec ? "2 s delay" : "instant") + " mode, so pick that mode on the main screen. Tap Resend last signal to confirm.");
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
