package de.pdfgrep;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kleine Helfer für die Oberfläche. */
final class V {
    static final int BLUE = 0xFF0D47A1, GREEN = 0xFF2E7D32, RED = 0xFFC62828;
    private V() { }

    static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    static boolean night(Context c) {
        return android.os.Build.VERSION.SDK_INT >= 29 && (c.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    static LinearLayout box(Context c, boolean vertical, int pad) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        int p = dp(c, pad);
        l.setPadding(p, p, p, p);
        return l;
    }

    static TextView text(Context c, String s, float sp) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        return t;
    }

    static TextView bold(Context c, String s, float sp) {
        TextView t = text(c, s, sp);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static LinearLayout.LayoutParams top(Context c, int dp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, dp);
        return p;
    }

    static void ripple(View v) {
        TypedValue tv = new TypedValue();
        v.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        v.setBackgroundResource(tv.resourceId);
    }

    /** Fenster mit blauer Titelleiste. */
    static LinearLayout page(Activity a, String title, boolean back) {
        LinearLayout r = box(a, true, 0), bar = box(a, false, 0);
        r.setFitsSystemWindows(true);
        a.getWindow().setStatusBarColor(BLUE);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(BLUE);
        if (back) bar.addView(symbol(a, "‹", "Zurück", v -> a.finish()), dp(a, 48), dp(a, 52));
        TextView t = bold(a, title, back ? 16 : 20);
        t.setTextColor(Color.WHITE);
        t.setMaxLines(2);
        t.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(back ? 0 : dp(a, 16), 0, dp(a, 8), 0);
        bar.addView(t, new LinearLayout.LayoutParams(0, dp(a, 52), 1));
        r.addView(bar, -1, -2);
        a.setContentView(r);
        return r;
    }

    static TextView symbol(Context c, String s, String desc, View.OnClickListener l) {
        TextView b = text(c, s, 32);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setPadding(0, 0, 0, dp(c, 5));
        b.setContentDescription(desc);
        ripple(b);
        b.setOnClickListener(l);
        return b;
    }

    static GradientDrawable shape(Context c, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 10));
        return g;
    }

    static void color(Button b, int color) {
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF), shape(b.getContext(), color), null));
    }

    static Button button(Context c, String s, int color, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(Color.WHITE);
        b.setStateListAnimator(null);
        color(b, color);
        b.setOnClickListener(l);
        return b;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = box(c, true, 12);
        GradientDrawable g = shape(c, night(c) ? 0xFF23282E : 0xFFF1F5FA);
        g.setStroke(dp(c, 1), night(c) ? 0xFF3A424B : 0xFFD3DDE8);
        l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x331565C0), g, null));
        return l;
    }
}
