package com.vesper.home;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/** A plain gradient view (the shade over a backdrop). The cards, pills and buttons that were here went unused. */
final class Ui {
    private Ui() {}

    static View gradient(Context c, GradientDrawable.Orientation o, int... colors) {
        View v = new View(c);
        v.setBackground(new GradientDrawable(o, colors));
        return v;
    }
}
