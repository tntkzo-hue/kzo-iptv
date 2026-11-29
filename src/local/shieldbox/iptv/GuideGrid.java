package local.shieldbox.iptv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** TV guide grid drawn on a canvas: channels on the left, one block per programme, remote-friendly selection. */
final class GuideGrid extends View {
    static final class Row {
        final MainActivity.Card card;
        final boolean hasEpg;
        volatile List<Epg.Prog> progs; // null = not loaded yet
        volatile boolean loading;
        List<Epg.Prog> day = new ArrayList<>(); // programmes overlapping the displayed day

        Row(MainActivity.Card card, boolean hasEpg) {
            this.card = card;
            this.hasEpg = hasEpg;
        }
    }

    interface Host {
        void need(Row r); // start loading this row's guide

        void changed(Row r, Epg.Prog p); // selection moved

        void play(Row r);

        void favorite(Row r);
    }

    private static final int PANEL = 0xFF101217;
    private static final int CELL = 0xFF1A1D24;
    private static final int CELL_NOW = 0xFF26231A;
    private static final int EDGE = 0xFF2C2F36;

    private final float d;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint title = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint small = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint chanName = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint logoText = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    private List<Row> rows = new ArrayList<>();
    private Host host;
    private long dayStart, dayEnd;
    private float hours = 4f;
    private float scrollX; // px inside the day
    private int firstRow;
    private int selRow, selIdx = -1;
    private long anchor; // time the selection tries to keep when moving between channels
    private boolean pressedCenter;

    GuideGrid(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setFocusable(true);
        title.setColor(Ui.INK);
        title.setTypeface(Ui.medium());
        title.setTextSize(15 * d);
        small.setColor(Ui.INK_DIM);
        small.setTypeface(Ui.condensed());
        small.setTextSize(12.5f * d);
        chanName.setColor(Ui.INK);
        chanName.setTypeface(Ui.medium());
        chanName.setTextSize(15 * d);
        logoText.setColor(0xFFFFFFFF);
        logoText.setTypeface(Ui.medium());
        logoText.setTextAlign(Paint.Align.CENTER);
        line.setStrokeWidth(d);
    }

    // ---- model ----------------------------------------------------------------------------------

    void setHost(Host h) {
        host = h;
    }

    void setRows(List<Row> r) {
        rows = r;
        firstRow = 0;
        selRow = 0;
        selIdx = -1;
        scrollX = 0;
        for (Row x : rows) refreshDay(x);
        invalidate();
    }

    void setDay(long start) {
        dayStart = start;
        dayEnd = start + 24L * 3600 * 1000;
        for (Row x : rows) refreshDay(x);
        selIdx = -1;
        invalidate();
    }

    void setHours(float h) {
        float leftMin = ppm() > 0 ? scrollX / ppm() : 0;
        hours = h;
        scrollX = leftMin * ppm();
        clampScroll();
        invalidate();
    }

    float getHours() {
        return hours;
    }

    private void refreshDay(Row r) {
        List<Epg.Prog> src = r.progs;
        List<Epg.Prog> out = new ArrayList<>();
        if (src != null) for (Epg.Prog p : src) if (p.e > dayStart && p.s < dayEnd) out.add(p);
        r.day = out;
    }

    /** Called on the UI thread once a row's guide has arrived. */
    void rowLoaded(Row r) {
        refreshDay(r);
        int ri = rows.indexOf(r);
        if (ri == selRow && selIdx < 0) pickAt(ri, anchor > 0 ? anchor : System.currentTimeMillis());
        invalidate();
    }

    Row selectedRow() {
        return selRow >= 0 && selRow < rows.size() ? rows.get(selRow) : null;
    }

    Epg.Prog selectedProg() {
        Row r = selectedRow();
        return r != null && selIdx >= 0 && selIdx < r.day.size() ? r.day.get(selIdx) : null;
    }

    /** Scrolls so that time t sits near the left edge. */
    void scrollToTime(long t) {
        scrollX = (t - dayStart) / 60000f * ppm() - 10 * d;
        clampScroll();
        invalidate();
    }

    /** Selects what airs at time t on the current channel and brings it into view. */
    void jump(long t) {
        if (selectedRow() == null) return;
        anchor = t;
        pickAt(selRow, t);
        invalidate();
    }

    // ---- geometry -------------------------------------------------------------------------------

    private float chanW() {
        return 190 * d;
    }

    private float rulerH() {
        return 44 * d;
    }

    private float rowH() {
        return 64 * d;
    }

    private float ppm() { // pixels per minute
        float w = getWidth() - chanW();
        return w <= 0 ? 4 * d : w / (hours * 60f);
    }

    private int visibleRows() {
        return Math.max(1, (int) ((getHeight() - rulerH()) / rowH()));
    }

    private void clampScroll() {
        float max = Math.max(0, 1440 * ppm() - (getWidth() - chanW()));
        scrollX = Math.max(0, Math.min(max, scrollX));
    }

    private float xOf(long t) {
        return chanW() + (t - dayStart) / 60000f * ppm() - scrollX;
    }

    // ---- selection ------------------------------------------------------------------------------

    private void pickAt(int ri, long t) {
        Row r = rows.get(ri);
        selRow = ri;
        int idx = -1;
        for (int i = 0; i < r.day.size(); i++) {
            Epg.Prog p = r.day.get(i);
            if (p.s <= t && t < p.e) {
                idx = i;
                break;
            }
        }
        if (idx < 0 && !r.day.isEmpty()) { // nothing airs at t: the next programme, else the last one
            idx = r.day.size() - 1;
            for (int i = 0; i < r.day.size(); i++) {
                if (r.day.get(i).s >= t) {
                    idx = i;
                    break;
                }
            }
        }
        select(ri, idx);
    }

    private void select(int ri, int idx) {
        selRow = ri;
        selIdx = idx;
        Row r = rows.get(ri);
        if (idx >= 0 && idx < r.day.size()) anchor = Math.max(r.day.get(idx).s, dayStart);
        ensureVisible();
        if (r.progs == null && r.hasEpg && host != null) host.need(r);
        if (host != null) host.changed(r, selectedProg());
        invalidate();
    }

    private void ensureVisible() {
        int vr = visibleRows();
        if (selRow < firstRow) firstRow = selRow;
        else if (selRow >= firstRow + vr) firstRow = selRow - vr + 1;
        Row r = selectedRow();
        if (r != null && selIdx >= 0 && selIdx < r.day.size()) {
            Epg.Prog p = r.day.get(selIdx);
            float c1 = Math.max(0, (p.s - dayStart) / 60000f * ppm());
            float c2 = (Math.min(p.e, dayEnd) - dayStart) / 60000f * ppm();
            float vw = getWidth() - chanW();
            if (c1 < scrollX) scrollX = c1 - 12 * d;
            else if (c2 > scrollX + vw) scrollX = Math.min(c2 - vw + 12 * d, c1 - 12 * d);
            clampScroll();
        }
    }

    // ---- input ----------------------------------------------------------------------------------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        if (rows.isEmpty()) return super.onKeyDown(keyCode, e);
        Row r = rows.get(selRow);
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (selIdx > 0) select(selRow, selIdx - 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (selIdx >= 0 && selIdx < r.day.size() - 1) select(selRow, selIdx + 1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (selRow == 0) return super.onKeyDown(keyCode, e); // focus goes back to the top bar
                moveRow(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (selRow < rows.size() - 1) moveRow(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                e.startTracking();
                return true;
            default:
                return super.onKeyDown(keyCode, e);
        }
    }

    private void moveRow(int step) {
        long left = dayStart + (long) (scrollX / ppm() * 60000f);
        long t = Math.max(anchor, left + 60000L);
        int ri = selRow + step;
        long keep = anchor;
        selRow = ri;
        selIdx = -1;
        pickAt(ri, t);
        anchor = keep; // moving between channels does not change the time we are looking at
    }

    @Override
    public boolean onKeyLongPress(int keyCode, KeyEvent e) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
            Row r = selectedRow();
            if (r != null && host != null) host.favorite(r);
            return true;
        }
        return super.onKeyLongPress(keyCode, e);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent e) {
        if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) && e.isTracking() && !e.isCanceled()) {
            Row r = selectedRow();
            if (r != null && host != null) host.play(r);
            return true;
        }
        return super.onKeyUp(keyCode, e);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (ev.getAction() == MotionEvent.ACTION_UP) { // tablet: tap = select, tap again = play
            int ri = firstRow + (int) ((ev.getY() - rulerH()) / rowH());
            if (ev.getY() > rulerH() && ri >= 0 && ri < rows.size()) {
                long t = dayStart + (long) ((ev.getX() - chanW() + scrollX) / ppm() * 60000f);
                boolean same = ri == selRow;
                int before = selIdx;
                pickAt(ri, t);
                if (same && before == selIdx && host != null) host.play(rows.get(ri));
            }
            return true;
        }
        return true;
    }

    // ---- drawing --------------------------------------------------------------------------------

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        clampScroll();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), cw = chanW(), rh = rowH(), top0 = rulerH();
        long now = System.currentTimeMillis();
        boolean today = now >= dayStart && now < dayEnd;
        int vr = visibleRows() + 1;

        // rows: programmes first (clipped to the grid area), then the fixed channel column on top
        for (int i = 0; i < vr; i++) {
            int ri = firstRow + i;
            if (ri >= rows.size()) break;
            Row r = rows.get(ri);
            float top = top0 + i * rh;
            if (r.progs == null && r.hasEpg && !r.loading && host != null) {
                final Row rr = r;
                post(() -> host.need(rr));
            }
            c.save();
            c.clipRect(cw, top, w, Math.min(h, top + rh));
            line.setColor(0x0DFFFFFF);
            c.drawLine(cw, top + rh - 1, w, top + rh - 1, line);
            if (r.day.isEmpty()) {
                small.setTextSize(14 * d);
                String msg = !r.hasEpg ? "Pas de guide pour cette chaîne" : r.progs == null ? "Chargement…" : "Aucun programme ce jour";
                c.drawText(msg, cw + 16 * d, top + rh / 2 + 5 * d, small);
                small.setTextSize(12.5f * d);
            }
            for (int k = 0; k < r.day.size(); k++) drawProg(c, r.day.get(k), top, now, ri == selRow && k == selIdx);
            c.restore();
            drawChannel(c, r, top, ri == selRow);
        }

        // ruler
        fill.setColor(0xFF0C0D10);
        c.drawRect(0, 0, w, top0, fill);
        c.save();
        c.clipRect(cw, 0, w, top0);
        float ppm = ppm();
        int startMin = ((int) (scrollX / ppm) / 30) * 30;
        for (int m = startMin; m <= 1440; m += 30) {
            float x = cw + m * ppm - scrollX;
            if (x > w) break;
            boolean hour = m % 60 == 0;
            line.setColor(hour ? EDGE : 0xFF1F2128);
            c.drawLine(x, 0, x, top0, line);
            small.setColor(hour ? Ui.INK_DIM : 0xFF6D6F78);
            small.setTextSize(15 * d);
            c.drawText(String.format("%02d:%02d", (m / 60) % 24, m % 60), x + 8 * d, 19 * d, small);
        }
        small.setColor(Ui.INK_DIM);
        small.setTextSize(12.5f * d);
        c.restore();
        fill.setColor(0xFF0C0D10);
        c.drawRect(0, 0, cw, top0, fill);

        // now line + tag
        if (today) {
            float x = xOf(now);
            if (x > cw && x < w) {
                line.setColor(Ui.alpha(Ui.MARKER, 0.85f));
                line.setStrokeWidth(2 * d);
                c.drawLine(x, top0, x, h, line);
                line.setStrokeWidth(d);
                rect.set(x - 26 * d, 24 * d, x + 26 * d, 41 * d);
                fill.setColor(Ui.MARKER);
                c.drawRoundRect(rect, 9 * d, 9 * d, fill);
                logoText.setColor(Ui.MARKER_INK);
                logoText.setTextSize(12 * d);
                java.util.Calendar cal = java.util.Calendar.getInstance();
                c.drawText(String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE)),
                        x, 37 * d, logoText);
                logoText.setColor(0xFFFFFFFF);
            }
        }
    }

    private void drawProg(Canvas c, Epg.Prog p, float top, long now, boolean selected) {
        float x1 = xOf(Math.max(p.s, dayStart)), x2 = xOf(Math.min(p.e, dayEnd)) - 4 * d;
        if (x2 < chanW() || x1 > getWidth()) return;
        boolean past = p.e <= now, live = p.s <= now && now < p.e;
        rect.set(x1, top + 5 * d, x2, top + rowH() - 5 * d);
        fill.setColor(live ? CELL_NOW : CELL);
        fill.setAlpha(past ? 130 : 255);
        c.drawRoundRect(rect, 10 * d, 10 * d, fill);
        fill.setAlpha(255);
        if (live) {
            fill.setColor(Ui.MARKER);
            float pw = (x2 - x1) * (now - p.s) / (float) (p.e - p.s);
            c.save();
            c.clipRect(x1, rect.bottom - 3 * d, x1 + pw, rect.bottom);
            c.drawRoundRect(rect, 10 * d, 10 * d, fill);
            c.restore();
        }
        if (selected) {
            line.setColor(Ui.MARKER);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(3 * d);
            c.drawRoundRect(rect, 10 * d, 10 * d, line);
            line.setStyle(Paint.Style.FILL);
            line.setStrokeWidth(d);
        }
        float tx = Math.max(x1, chanW()) + 12 * d;
        float avail = x2 - tx - 8 * d;
        if (avail > 36 * d) {
            title.setAlpha(past && !selected ? 150 : 255);
            c.drawText(TextUtils.ellipsize(p.title.isEmpty() ? "Sans titre" : p.title, title, avail, TextUtils.TruncateAt.END).toString(),
                    tx, top + 27 * d, title);
            c.drawText(TextUtils.ellipsize(hm(p.s) + " – " + hm(p.e), small, avail, TextUtils.TruncateAt.END).toString(),
                    tx, top + 45 * d, small);
        }
    }

    private void drawChannel(Canvas c, Row r, float top, boolean selected) {
        float cw = chanW(), rh = rowH();
        fill.setColor(PANEL);
        c.drawRect(0, top, cw, top + rh, fill);
        line.setColor(EDGE);
        c.drawLine(cw - 1, top, cw - 1, top + rh, line);
        String name = r.card.title;
        rect.set(14 * d, top + 12 * d, 54 * d, top + 52 * d);
        fill.setColor(Epg.color(name));
        c.drawRoundRect(rect, 10 * d, 10 * d, fill);
        String ini = Epg.initials(name);
        logoText.setTextSize((ini.length() > 3 ? 10 : 13) * d);
        c.drawText(ini, rect.centerX(), rect.centerY() + 4.5f * d, logoText);
        boolean fav = Favorites.has(getContext(), "live", r.card.id);
        float tx = 66 * d, avail = cw - tx - (fav ? 26 : 10) * d;
        chanName.setColor(selected ? Ui.MARKER : Ui.INK);
        c.drawText(TextUtils.ellipsize(Epg.shortName(name), chanName, avail, TextUtils.TruncateAt.END).toString(),
                tx, top + rh / 2 + 5 * d, chanName);
        if (fav) {
            fill.setColor(Ui.MARKER);
            small.setColor(Ui.MARKER);
            small.setTextSize(15 * d);
            c.drawText("★", cw - 24 * d, top + rh / 2 + 5 * d, small);
            small.setColor(Ui.INK_DIM);
            small.setTextSize(12.5f * d);
        }
        line.setColor(0x0DFFFFFF);
        c.drawLine(0, top + rh - 1, cw, top + rh - 1, line);
    }

    static String hm(long t) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(t);
        return String.format("%02d:%02d", cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE));
    }
}
