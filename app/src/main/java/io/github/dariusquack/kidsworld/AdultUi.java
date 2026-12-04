package io.github.dariusquack.kidsworld;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

/** Shared adult-facing surfaces. Child-world artwork and controls are deliberately separate. */
public final class AdultUi {
    public static final int CANVAS = 0xFF101318, SURFACE = 0xFF1B2028, RAISED = 0xFF2A313D;
    public static final int TEXT = 0xFFF3F5F8, SECONDARY = 0xFFBBC4D2, FOCUS = 0xFFF3F5F8;
    private AdultUi() {}
    public static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
    private static GradientDrawable shape(Context context, int color, int radius, boolean focus) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(context, radius));
        if (focus) shape.setStroke(dp(context, 2), FOCUS);
        return shape;
    }
    public static StateListDrawable surface(Context context, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled}, shape(context, SURFACE, radius, false));
        states.addState(new int[]{android.R.attr.state_pressed}, shape(context, 0xFF394250, radius, true));
        states.addState(new int[]{android.R.attr.state_focused}, shape(context, RAISED, radius, true));
        states.addState(new int[]{}, shape(context, SURFACE, radius, false));
        return states;
    }
    public static StateListDrawable outline(Context context, int radius) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_pressed}, shape(context, 0x182A313D, radius, true));
        states.addState(new int[]{android.R.attr.state_focused}, shape(context, 0x00000000, radius, true));
        states.addState(new int[]{}, shape(context, 0x00000000, radius, false));
        return states;
    }
    public static void buttonSemantics(View view) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
            }
        });
    }
}
