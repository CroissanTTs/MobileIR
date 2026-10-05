package com.zane.cb360;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;

/** Shared neutral instrument colours; thermal image colours are independent. */
public final class UiTheme {
    public static final int BACKGROUND=0xff101315;
    public static final int SURFACE=0xff1b2023;
    public static final int PANEL=0xff1b2023;
    public static final int CONTROL=0xff252c2f;
    public static final int STROKE=0xff363e44;
    public static final int TEXT=0xfff3f5f6;
    public static final int MUTED=0xffa0a8ae;
    public static final int ACCENT=0xffa6e6ce;
    public static final int SELECTED=0xff293e37;
    public static final int RIPPLE=0x33a6e6ce;

    private UiTheme() {}

    public static int dp(Context context,int value) {
        return Math.round(value*context.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable background(Context context,int color,int radiusDp) {
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(context,radiusDp));
        return shape;
    }
}
