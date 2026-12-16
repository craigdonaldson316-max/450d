package com.example.canon450dremote;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/** Sends the Canon RC-1 infrared shutter signal through the phone's IR blaster. */
public class MainActivity extends Activity {
    private static final int[] TIMER_SECONDS = {0, 3, 5, 10};

    private ConsumerIrManager ir;
    private Button capture;
    private TextView status;
    private boolean twoSecondMode = false;
    private int timerIndex = 0;
    private int remaining = 0;
    private boolean counting = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!counting) return;
            if (remaining <= 0) {
                counting = false;
                capture.setText("CAPTURE");
                fire();
                return;
            }
            capture.setText(String.valueOf(remaining));
            remaining--;
            handler.postDelayed(this, 1000);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ir = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackgroundColor(Color.parseColor("#0B1220"));
        root.setPadding(Ui.dp(this, 24), Ui.dp(this, 40), Ui.dp(this, 24), Ui.dp(this, 24));

        root.addView(Ui.label(this, "Canon 450D Remote", 26, Color.WHITE, true));
        boolean hasIr = ir != null && ir.hasIrEmitter();
        root.addView(Ui.label(this, hasIr
                ? "IR blaster found. Point the top edge of the phone at the front of the camera (grip side), within about 20-30 cm to start with."
                : "This phone reports no IR blaster, so this app cannot work on it.",
                14, hasIr ? Color.parseColor("#A9BCD0") : Color.parseColor("#FF4D6D"), false));

        root.addView(Ui.label(this, "Camera mode (match the button on a Canon RC-1)", 13, Color.parseColor("#62B8DC"), true));
        root.addView(Ui.group(this, new String[]{"Instant", "2 s delay"}, 0, RadioGroup.HORIZONTAL, i -> twoSecondMode = (i == 1)));

        root.addView(Ui.label(this, "Phone countdown before sending", 13, Color.parseColor("#62B8DC"), true));
        root.addView(Ui.group(this, new String[]{"Off", "3 s", "5 s", "10 s"}, 0, RadioGroup.HORIZONTAL, i -> timerIndex = i));

        capture = new Button(this);
        capture.setText("CAPTURE");
        capture.setTextSize(24);
        capture.setTextColor(Color.WHITE);
        GradientDrawable disc = new GradientDrawable();
        disc.setShape(GradientDrawable.OVAL);
        disc.setColor(Color.parseColor("#D0002F"));
        capture.setBackground(disc);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 200), Ui.dp(this, 200));
        lp.setMargins(0, Ui.dp(this, 24), 0, Ui.dp(this, 16));
        capture.setLayoutParams(lp);
        capture.setOnClickListener(v -> onCaptureClicked());
        root.addView(capture);

        status = Ui.label(this, "Ready. On the camera, set the drive mode to the remote-control icon.", 14, Color.parseColor("#A9BCD0"), false);
        root.addView(status);

        Button test = Ui.button(this, "Test lab (find a signal that works)", Color.parseColor("#1F3A58"),
                v -> startActivity(new Intent(this, TestActivity.class)));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tp.setMargins(0, Ui.dp(this, 16), 0, 0);
        test.setLayoutParams(tp);
        root.addView(test);

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setBackgroundColor(Color.parseColor("#0B1220"));
        sv.addView(root);
        setContentView(sv);
    }

    private void onCaptureClicked() {
        if (counting) { // second tap cancels
            counting = false;
            handler.removeCallbacks(tick);
            capture.setText("CAPTURE");
            status.setText("Countdown cancelled.");
            return;
        }
        int secs = TIMER_SECONDS[timerIndex];
        if (secs == 0) { fire(); return; }
        counting = true;
        remaining = secs;
        status.setText("Sending in " + secs + " s. Tap again to cancel.");
        handler.post(tick);
    }

    private void fire() {
        if (ir == null || !ir.hasIrEmitter()) {
            status.setText("No IR blaster available on this phone.");
            return;
        }
        int style = IrCore.savedStyle(this);
        int freq = IrCore.nearestSupported(ir, IrCore.savedFreq(this));
        try {
            ir.transmit(freq, IrCore.pattern(freq, style, twoSecondMode));
            status.setText("Signal sent: " + freq + " Hz, " + IrCore.STYLE_NAMES[style] + ", "
                    + (twoSecondMode ? "2 s delay" : "instant") + ".");
        } catch (Exception e) {
            status.setText("Send failed: " + e.getMessage());
        }
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
