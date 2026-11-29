package local.shieldbox.iptv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.TextView;

/** Design tokens + small view factories: a slide-sorting light table in a dark room. */
final class Ui {
    static final int ROOM = 0xFF0C0D10;       // the dark room
    static final int ROOM_LOW = 0xFF08090B;
    static final int MOUNT = 0xFF08080A;      // slide mount (black cardboard)
    static final int MOUNT_EDGE = 0xFF2C2F36;
    static final int WELL = 0xFF1A1C21;       // empty image well behind a poster
    static final int INK = 0xFFECE8DF;        // film-white text
    static final int INK_DIM = 0xFF9A9AA3;
    static final int LIGHT = 0xFFF2F6FF;      // light-table glow on the lit slide
    static final int MARKER = 0xFFF6D44D;     // archivist's china marker
    static final int MARKER_INK = 0xFF1A1503;

    private Ui() {}

    private static Boolean tv;

    /** Android TV / Shield: remote-driven setup (leanback or television UI mode). */
    static boolean tv(Context c) {
        if (tv == null) {
            android.content.pm.PackageManager pm = c.getPackageManager();
            android.app.UiModeManager um = (android.app.UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
            tv = pm.hasSystemFeature("android.software.leanback") || pm.hasSystemFeature("android.hardware.type.television")
                    || (um != null && um.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION);
        }
        return tv;
    }

    /** Phone-sized touch screen (not a TV, smallest width under 600 dp): compact layouts. */
    static boolean compact(Context c) {
        if (tv(c)) return false;
        android.util.DisplayMetrics m = c.getResources().getDisplayMetrics();
        float swDp = Math.min(m.widthPixels, m.heightPixels) / m.density;
        return swDp < 600;
    }

    static boolean portrait(Context c) {
        return c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
    }

    static int px(Context c, float dp) {
        return Math.round(dp * c.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(int fill, float radiusPx, int strokePx, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(strokePx, stroke);
        return g;
    }

    static GradientDrawable room() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF14161B, ROOM, ROOM_LOW});
        return g;
    }

    /** Slide mount: lit state draws a light-table halo. */
    static StateListDrawable mount(Context c) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_selected}, shape(MOUNT, px(c, 6), px(c, 3), LIGHT));
        s.addState(new int[]{}, shape(MOUNT, px(c, 6), px(c, 1), MOUNT_EDGE));
        return s;
    }

    /** Pill: focused = solid marker, selected = circled in marker, idle = faint. */
    static TextView pill(Context c, String text, float sp) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(px(c, sp * 1.1f), px(c, sp * 0.45f), px(c, sp * 1.1f), px(c, sp * 0.45f));
        t.setFocusable(true);
        t.setClickable(true);
        t.setTextColor(new ColorStateList(
                new int[][]{{android.R.attr.state_focused}, {}},
                new int[]{MARKER_INK, INK}));
        float r = px(c, 60);
        StateListDrawable bg = new StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused}, shape(MARKER, r, 0, 0));
        bg.addState(new int[]{android.R.attr.state_selected}, shape(0x00000000, r, px(c, 2), MARKER));
        bg.addState(new int[]{}, shape(0x14FFFFFF, r, 0, 0));
        t.setBackground(bg);
        return t;
    }

    static Typeface light() {
        return Typeface.create("sans-serif-light", Typeface.NORMAL);
    }

    static Typeface medium() {
        return Typeface.create("sans-serif-medium", Typeface.NORMAL);
    }

    static Typeface condensed() {
        return Typeface.create("sans-serif-condensed", Typeface.NORMAL);
    }

    static int alpha(int color, float a) {
        return Color.argb(Math.round(a * 255), Color.red(color), Color.green(color), Color.blue(color));
    }
}
