package com.archos.mediacenter.video.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.TextView;

final class HomeViews {
    static final int BACKGROUND = Color.rgb(17, 17, 17);
    static final int CARD = Color.rgb(45, 42, 58);
    static final int ACCENT = Color.rgb(229, 9, 20);
    static final int MUTED = Color.rgb(190, 190, 190);

    private HomeViews() {}

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context context, CharSequence value, int sp, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(bold ? Color.WHITE : MUTED);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }
}
