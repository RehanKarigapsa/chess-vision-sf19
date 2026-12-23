package com.chessvision.sf19;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

/**
 * Material 3 Expressive design tokens supporting Dark & Light themes,
 * tonal surfaces, and ripple helpers.
 */
public final class M3Expressive {
    private M3Expressive() {}

    public static volatile boolean darkMode = true;

    // Dark Defaults
    public static final int SURFACE_BASE = Color.parseColor("#0E1117");
    public static final int SURFACE_CONTAINER_LOW = Color.parseColor("#151923");
    public static final int SURFACE_CONTAINER = Color.parseColor("#1C212E");
    public static final int SURFACE_CONTAINER_HIGH = Color.parseColor("#252B3B");
    public static final int SURFACE_CONTAINER_HIGHEST = Color.parseColor("#2E364A");

    public static final int PRIMARY = Color.parseColor("#A8C7FA");
    public static final int ON_PRIMARY = Color.parseColor("#062E6F");
    public static final int PRIMARY_CONTAINER = Color.parseColor("#1D3A6E");
    public static final int ON_PRIMARY_CONTAINER = Color.parseColor("#D3E3FD");

    public static final int SECONDARY = Color.parseColor("#6DD58C");
    public static final int ON_SECONDARY = Color.parseColor("#073819");
    public static final int SECONDARY_CONTAINER = Color.parseColor("#154326");

    public static final int TERTIARY = Color.parseColor("#FFD580");
    public static final int ERROR = Color.parseColor("#F2B8B5");
    public static final int ERROR_CONTAINER = Color.parseColor("#5C1B1B");

    public static final int ON_SURFACE = Color.parseColor("#E6E9F0");
    public static final int ON_SURFACE_VARIANT = Color.parseColor("#9DA7BC");
    public static final int OUTLINE_VARIANT = Color.parseColor("#2F3647");

    // Dynamic Theme Accessors (Dark + Light)
    public static int surfaceBase() { return darkMode ? Color.parseColor("#0E1117") : Color.parseColor("#F6F8FC"); }
    public static int surfaceLow() { return darkMode ? Color.parseColor("#151923") : Color.parseColor("#EEF2F9"); }
    public static int surfaceContainer() { return darkMode ? Color.parseColor("#1C212E") : Color.parseColor("#FFFFFF"); }
    public static int surfaceHigh() { return darkMode ? Color.parseColor("#252B3B") : Color.parseColor("#E4E9F4"); }
    public static int primary() { return darkMode ? Color.parseColor("#A8C7FA") : Color.parseColor("#1B5EC4"); }
    public static int onPrimary() { return darkMode ? Color.parseColor("#062E6F") : Color.parseColor("#FFFFFF"); }
    public static int primaryContainer() { return darkMode ? Color.parseColor("#1D3A6E") : Color.parseColor("#D6E4FF"); }
    public static int onPrimaryContainer() { return darkMode ? Color.parseColor("#D3E3FD") : Color.parseColor("#0B2E6B"); }
    public static int secondary() { return darkMode ? Color.parseColor("#6DD58C") : Color.parseColor("#147D44"); }
    public static int onSecondary() { return darkMode ? Color.parseColor("#073819") : Color.parseColor("#FFFFFF"); }
    public static int secondaryContainer() { return darkMode ? Color.parseColor("#154326") : Color.parseColor("#D4F4DF"); }
    public static int tertiary() { return darkMode ? Color.parseColor("#FFD580") : Color.parseColor("#9C5D00"); }
    public static int error() { return darkMode ? Color.parseColor("#F2B8B5") : Color.parseColor("#B3261E"); }
    public static int onSurface() { return darkMode ? Color.parseColor("#E6E9F0") : Color.parseColor("#181C24"); }
    public static int onSurfaceVariant() { return darkMode ? Color.parseColor("#9DA7BC") : Color.parseColor("#576074"); }
    public static int outlineVariant() { return darkMode ? Color.parseColor("#2F3647") : Color.parseColor("#D2D8E4"); }

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static Drawable roundedSurface(Context ctx, int fillColor, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        return gd;
    }

    public static Drawable roundedSurfaceWithStroke(Context ctx, int fillColor, int strokeColor, float strokeDp, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setStroke(dp(ctx, strokeDp), strokeColor);
        gd.setCornerRadius(dp(ctx, radiusDp));
        return gd;
    }

    public static Drawable rippleSurface(Context ctx, int fillColor, int rippleColor, float radiusDp) {
        Drawable content = roundedSurface(ctx, fillColor, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, content);
    }

    public static Drawable ripplePill(Context ctx, int fillColor, int rippleColor) {
        return rippleSurface(ctx, fillColor, rippleColor, 999f);
    }

    public static Drawable gradientIconBg(Context ctx, int startColor, int endColor, float radiusDp) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{startColor, endColor});
        gd.setCornerRadius(dp(ctx, radiusDp));
        return gd;
    }
}
