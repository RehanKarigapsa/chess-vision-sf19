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

    public static final int PRIMARY = Color.parseColor("#4C8DF6");
    public static final int ON_PRIMARY = Color.parseColor("#FFFFFF");
    public static final int PRIMARY_CONTAINER = Color.parseColor("#1B2D4B");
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

    // Unified Dark Theme Accessors
    public static int surfaceBase() { return SURFACE_BASE; }
    public static int surfaceLow() { return SURFACE_CONTAINER_LOW; }
    public static int surfaceContainer() { return SURFACE_CONTAINER; }
    public static int surfaceHigh() { return SURFACE_CONTAINER_HIGH; }
    public static int primary() { return PRIMARY; }
    public static int onPrimary() { return ON_PRIMARY; }
    public static int primaryContainer() { return PRIMARY_CONTAINER; }
    public static int onPrimaryContainer() { return ON_PRIMARY_CONTAINER; }
    public static int secondary() { return SECONDARY; }
    public static int onSecondary() { return ON_SECONDARY; }
    public static int secondaryContainer() { return SECONDARY_CONTAINER; }
    public static int tertiary() { return TERTIARY; }
    public static int error() { return ERROR; }
    public static int onSurface() { return ON_SURFACE; }
    public static int onSurfaceVariant() { return ON_SURFACE_VARIANT; }
    public static int outlineVariant() { return OUTLINE_VARIANT; }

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
