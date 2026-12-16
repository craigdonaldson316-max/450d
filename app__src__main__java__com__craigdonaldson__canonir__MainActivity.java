package com.craigdonaldson.canonir;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Canon EOS 450D (Rebel XSi) IR remote.
 *
 * Emulates the Canon RC-1 remote: two bursts of 16 carrier pulses (about 32.7 kHz)
 * separated by a gap. A 7.33 ms gap means "shoot now"; a 5.36 ms gap means "shoot
 * after 2 seconds".
 */
public class MainActivity extends Activity {

    private static final int DEFAULT_CARRIER_HZ = 32768;
    private static final int PULSES_PER_BURST = 16;
    private static final int GAP_IMMEDIATE_US = 7330;
    private static final int GAP_DELAYED_US = 5360;
    private static final int TRAILING_GAP_US = 2000;
    private static final long HINT_RESTORE_MS = 2500;

    private ConsumerIrManager ir;

    private TextView chipText;
    private View statusDot;
    private TextView statusText;
    private TextView intervalStatus;
    private TextView advancedToggle;
    private View advancedGroup;
    private TextView carrierInfo;
    private Button fireButton;
    private Button intervalButton;
    private RadioGroup modeGroup;
    private RadioButton modeImmediate;
    private RadioButton modeDelay;
    private CheckBox volumeCheck;
    private EditText carrierEdit;
    private EditText intervalEdit;
    private EditText shotsEdit;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running;
    private int shotsTaken;
    private int shotsTotal;
    private long intervalMs;

    private final Runnable restoreHint = new Runnable() {
        @Override
        public void run() {
            statusText.setText(R.string.hint);
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) {
                return;
            }
            if (!fire()) {
                stopInterval(getString(R.string.send_failed));
                return;
            }
            shotsTaken++;
            if (shotsTotal > 0 && shotsTaken >= shotsTotal) {
                stopInterval(getString(R.string.finished, shotsTaken));
                return;
            }
            if (shotsTotal > 0) {
                intervalStatus.setText(getString(R.string.progress_total, shotsTaken, shotsTotal));
            } else {
                intervalStatus.setText(getString(R.string.progress, shotsTaken));
            }
            handler.postDelayed(this, intervalMs);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        chipText = findViewById(R.id.chipText);
        statusDot = findViewById(R.id.statusDot);
        statusText = findViewById(R.id.statusText);
        intervalStatus = findViewById(R.id.intervalStatus);
        advancedToggle = findViewById(R.id.advancedToggle);
        advancedGroup = findViewById(R.id.advancedGroup);
        carrierInfo = findViewById(R.id.carrierInfo);
        fireButton = findViewById(R.id.fireButton);
        intervalButton = findViewById(R.id.intervalButton);
        modeGroup = findViewById(R.id.modeGroup);
        modeImmediate = findViewById(R.id.modeImmediate);
        modeDelay = findViewById(R.id.modeDelay);
        volumeCheck = findViewById(R.id.volumeCheck);
        carrierEdit = findViewById(R.id.carrierEdit);
        intervalEdit = findViewById(R.id.intervalEdit);
        shotsEdit = findViewById(R.id.shotsEdit);
        Button testLabButton = findViewById(R.id.testLabButton);
        testLabButton.setOnClickListener(v -> startActivity(new Intent(this, TestActivity.class)));

        ir = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);
        carrierEdit.setText(String.valueOf(IrCore.savedFreq(this)));
        showHardwareStatus();

        modeGroup.setOnCheckedChangeListener((group, checkedId) -> updateModeStyle());
        updateModeStyle();

        advancedToggle.setOnClickListener(v -> {
            boolean show = advancedGroup.getVisibility() != View.VISIBLE;
            advancedGroup.setVisibility(show ? View.VISIBLE : View.GONE);
            advancedToggle.setText(show ? R.string.advanced_hide : R.string.advanced_show);
        });

        fireButton.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            fire();
        });

        intervalButton.setOnClickListener(v -> {
            if (running) {
                stopInterval(getString(R.string.stopped));
            } else {
                startInterval();
            }
        });
    }

    private void updateModeStyle() {
        int dark = getColor(R.color.on_light);
        int muted = getColor(R.color.muted);
        modeImmediate.setTextColor(modeImmediate.isChecked() ? dark : muted);
        modeDelay.setTextColor(modeDelay.isChecked() ? dark : muted);
    }

    private boolean hasIr() {
        return ir != null && ir.hasIrEmitter();
    }

    private void showHardwareStatus() {
        statusText.setText(R.string.hint);
        if (!hasIr()) {
            chipText.setText(R.string.chip_missing);
            statusDot.setBackgroundTintList(ColorStateList.valueOf(0xFFEF5350));
            carrierInfo.setText(R.string.carrier_unknown);
            fireButton.setEnabled(false);
            fireButton.setAlpha(0.4f);
            intervalButton.setEnabled(false);
            intervalButton.setAlpha(0.4f);
            return;
        }
        chipText.setText(R.string.chip_ready);
        StringBuilder sb = new StringBuilder();
        ConsumerIrManager.CarrierFrequencyRange[] ranges = ir.getCarrierFrequencies();
        if (ranges != null) {
            for (ConsumerIrManager.CarrierFrequencyRange r : ranges) {
                if (sb.length() > 0) {
                    sb.append(", ");
                }
                sb.append(r.getMinFrequency()).append("-").append(r.getMaxFrequency()).append(" Hz");
            }
        }
        if (sb.length() == 0) {
            carrierInfo.setText(R.string.carrier_unknown);
        } else {
            carrierInfo.setText(getString(R.string.carrier_supported, sb.toString()));
        }
    }

    private static int parseInt(EditText e, int fallback) {
        try {
            return Integer.parseInt(e.getText().toString().trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** Clamp the requested carrier into whatever range the phone's IR blaster supports. */
    private int resolveCarrier() {
        int requested = parseInt(carrierEdit, DEFAULT_CARRIER_HZ);
        if (requested <= 0) {
            requested = DEFAULT_CARRIER_HZ;
        }
        ConsumerIrManager.CarrierFrequencyRange[] ranges = ir.getCarrierFrequencies();
        if (ranges == null || ranges.length == 0) {
            return requested;
        }
        int best = requested;
        long bestDistance = Long.MAX_VALUE;
        for (ConsumerIrManager.CarrierFrequencyRange r : ranges) {
            int min = r.getMinFrequency();
            int max = r.getMaxFrequency();
            if (requested >= min && requested <= max) {
                return requested;
            }
            int clamped = requested < min ? min : max;
            long distance = Math.abs((long) clamped - requested);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = clamped;
            }
        }
        return best;
    }

    /** Sends one Canon RC-1 style shutter command. Returns true if it was handed to the IR driver. */
    private boolean fire() {
        if (!hasIr()) {
            Toast.makeText(this, R.string.no_ir, Toast.LENGTH_SHORT).show();
            return false;
        }
        int carrier = resolveCarrier();
        int gap = modeDelay.isChecked() ? GAP_DELAYED_US : GAP_IMMEDIATE_US;
        // Pattern style and carrier come from the Test lab (defaults match the original signal).
        int[] pattern = IrCore.pattern(carrier, IrCore.savedStyle(this), modeDelay.isChecked());
        try {
            ir.transmit(carrier, pattern);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.send_failed, Toast.LENGTH_SHORT).show();
            return false;
        }
        statusText.setText(getString(R.string.sent_info, carrier, gap));
        handler.removeCallbacks(restoreHint);
        handler.postDelayed(restoreHint, HINT_RESTORE_MS);
        return true;
    }

    private void startInterval() {
        int seconds = Math.max(1, parseInt(intervalEdit, 5));
        shotsTotal = Math.max(0, parseInt(shotsEdit, 0));
        intervalMs = seconds * 1000L;
        shotsTaken = 0;
        running = true;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        intervalButton.setText(R.string.stop_interval);
        intervalButton.setBackgroundResource(R.drawable.btn_stop);
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private void stopInterval(String message) {
        running = false;
        handler.removeCallbacks(tick);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        intervalButton.setText(R.string.start_interval);
        intervalButton.setBackgroundResource(R.drawable.btn_start);
        intervalStatus.setText(message);
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (volumeCheck.isChecked()
                && (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (event.getRepeatCount() == 0) {
                fire();
            }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        carrierEdit.setText(String.valueOf(IrCore.savedFreq(this)));
    }

    @Override
    protected void onStop() {
        if (running) {
            stopInterval(getString(R.string.stopped));
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
