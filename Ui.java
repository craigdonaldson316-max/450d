package com.example.canon450dremote;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import java.util.function.IntConsumer;

/** Small helpers for building the screens in code. */
final class Ui {
    private Ui() {}

    static int dp(Context c, int v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    static TextView label(Context c, String text, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setPadding(0, dp(c, 12), 0, dp(c, 4));
        return t;
    }

    static RadioGroup group(Context c, String[] labels, int selected, int orientation, IntConsumer onSelect) {
        RadioGroup g = new RadioGroup(c);
        g.setOrientation(orientation);
        g.setGravity(Gravity.CENTER);
        for (int i = 0; i < labels.length; i++) {
            RadioButton b = new RadioButton(c);
            b.setText(labels[i]);
            b.setTextColor(Color.WHITE);
            b.setId(View.generateViewId());
            b.setTag(i);
            g.addView(b);
            if (i == selected) b.setChecked(true);
        }
        g.setOnCheckedChangeListener((grp, id) -> {
            View v = grp.findViewById(id);
            if (v != null) onSelect.accept((Integer) v.getTag());
        });
        return g;
    }

    static Button button(Context c, String text, int color, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, 12));
        g.setColor(color);
        b.setBackground(g);
        b.setOnClickListener(l);
        return b;
    }
}
