package com.chessvision.sf19;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

/**
 * Unified Lichess-inspired warm-dark palette for Chess Vision Revamp v3.0.0.
 */
public final class M3Expressive {
    public static boolean darkMode = true;

    public static final int PRIMARY = 0xFF3692E7;
    public static final int PRIMARY_CONTAINER = 0xFF1B3A5C;
    public static final int SECONDARY = 0xFF629924;
    public static final int SECONDARY_CONTAINER = 0xFF263B14;
    public static final int SURFACE_CONTAINER = 0xFF201E1B;
    public static final int SURFACE_CONTAINER_HIGH = 0xFF302E2C;
    public static final int ON_SURFACE = 0xFFECEAE6;
    public static final int ERROR = 0xFFEF5350;
    public static final int ERROR_CONTAINER = 0xFF421C1C;

    private M3Expressive() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static int surfaceBase() { return 0xFF161512; }
    public static int surfaceContainer() { return 0xFF201E1B; }
    public static int surfaceLow() { return 0xFF262421; }
    public static int surfaceHigh() { return 0xFF302E2C; }
    public static int surfaceHighest() { return 0xFF3D3A36; }
    public static int outlineVariant() { return 0xFF3D3A36; }

    public static int onSurface() { return 0xFFECEAE6; }
    public static int onSurfaceVariant() { return 0xFF9F9C96; }

    public static int primary() { return 0xFF3692E7; }
    public static int onPrimary() { return 0xFFFFFFFF; }
    public static int primaryContainer() { return 0xFF1B3A5C; }
    public static int onPrimaryContainer() { return 0xFFD6E9FF; }

    public static int secondary() { return 0xFF629924; }
    public static int onSecondary() { return 0xFFFFFFFF; }
    public static int secondaryContainer() { return 0xFF263B14; }
    public static int onSecondaryContainer() { return 0xFFD5F0B0; }

    public static int error() { return 0xFFEF5350; }
    public static int errorContainer() { return 0xFF421C1C; }
    public static int warn() { return 0xFFE6A23C; }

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
