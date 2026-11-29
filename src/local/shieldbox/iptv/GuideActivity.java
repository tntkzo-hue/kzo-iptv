package local.shieldbox.iptv;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The TV guide: a time grid on TV (remote), a now/next list on phones (touch). Reads the provider's guide per channel. */
public class GuideActivity extends android.app.Activity implements GuideGrid.Host {
    private static final float[] ZOOMS = {6f, 4f, 3f};

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final List<String[]> cats = new ArrayList<>(); // {id, name}
    private final List<GuideGrid.Row> rows = new ArrayList<>();
    private Api api;
    private boolean compact;
    private int catIdx = -1;
    private int dayOffset;
    private long dayStart;
    private int gen;
    private int zoomIdx = 1; // 4 h

    private TextView catPill, zoomPill;
    private final TextView[] dayPills = new TextView[3];
    private GuideGrid grid;
    private ListView list;
    private BaseAdapter listAdapter;
    private TextView dTitle, dMeta, dDesc, note;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        compact = Ui.compact(this);
        try {
            api = Api.load(this);
        } catch (Exception e) {
            finish();
            return;
        }
        build();
        setDay(0);
        loadCategories();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }

    private int px(float dp) {
        return Ui.px(this, dp);
    }

    // ---- layout ---------------------------------------------------------------------------------

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.room());
        if (compact) root.setPadding(px(12), px(10), px(12), px(6));
        else root.setPadding(px(40), px(20), px(40), px(10));

        TextView head = new TextView(this);
        head.setText("Guide");
        head.setTextSize(compact ? 22 : 28);
        head.setTypeface(Ui.light());
        head.setTextColor(Ui.INK);
        head.setLetterSpacing(0.03f);

        catPill = Ui.pill(this, "Chargement…", compact ? 13 : 15);
        catPill.setMaxWidth(px(compact ? 190 : 320));
        catPill.setEllipsize(TextUtils.TruncateAt.END);
        catPill.setOnClickListener(v -> pickCategory());
        String[] dl = {"Hier", "Aujourd'hui", "Demain"};
        for (int i = 0; i < 3; i++) {
            final int off = i - 1;
            dayPills[i] = Ui.pill(this, dl[i], compact ? 13 : 15);
            dayPills[i].setOnClickListener(v -> setDay(off));
        }

        if (compact) {
            root.addView(head);
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout bar = new LinearLayout(this);
            bar.addView(catPill, lp(0, 6));
            for (TextView p : dayPills) bar.addView(p, lp(0, 6));
            hs.addView(bar);
            LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hl.topMargin = px(8);
            root.addView(hs, hl);

            note = new TextView(this);
            note.setTextSize(13);
            note.setTypeface(Ui.condensed());
            note.setTextColor(Ui.INK_DIM);
            note.setPadding(px(4), px(8), 0, px(4));
            root.addView(note);

            list = new ListView(this);
            list.setDivider(null);
            list.setSelector(new android.graphics.drawable.ColorDrawable(Ui.alpha(Ui.MARKER, 0.15f)));
            list.setVerticalScrollBarEnabled(false);
            listAdapter = new RowAdapter();
            list.setAdapter(listAdapter);
            list.setOnItemClickListener((p, v, pos, id) -> showChannel(rows.get(pos)));
            root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(0, 0, px(20), 0);
            top.addView(head);
            top.addView(catPill, lp(0, 10));
            for (TextView p : dayPills) top.addView(p, lp(0, 8));
            top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            TextView now = Ui.pill(this, "Maintenant", 14);
            now.setOnClickListener(v -> {
                if (dayOffset != 0) setDay(0);
                long t = System.currentTimeMillis();
                grid.scrollToTime(t - 40 * 60000L);
                grid.jump(t);
            });
            TextView eve = Ui.pill(this, "Ce soir", 14);
            eve.setOnClickListener(v -> {
                long t = dayStart + (20 * 60 + 50) * 60000L;
                grid.scrollToTime(t - 30 * 60000L);
                grid.jump(t);
            });
            zoomPill = Ui.pill(this, "Zoom 4 h", 14);
            zoomPill.setOnClickListener(v -> {
                zoomIdx = (zoomIdx + 1) % ZOOMS.length;
                grid.setHours(ZOOMS[zoomIdx]);
                zoomPill.setText("Zoom " + (int) ZOOMS[zoomIdx] + " h");
            });
            top.addView(now, lp(0, 8));
            top.addView(eve, lp(0, 8));
            top.addView(zoomPill);
            root.addView(top);

            grid = new GuideGrid(this);
            grid.setHost(this);
            grid.setHours(ZOOMS[zoomIdx]);
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            gl.topMargin = px(10);
            root.addView(grid, gl);

            LinearLayout detail = new LinearLayout(this);
            detail.setOrientation(LinearLayout.VERTICAL);
            detail.setBackground(Ui.shape(0xFF101217, px(14), px(1), Ui.MOUNT_EDGE));
            detail.setPadding(px(20), px(12), px(20), px(10));
            dTitle = new TextView(this);
            dTitle.setTextSize(22);
            dTitle.setTypeface(Ui.medium());
            dTitle.setTextColor(Ui.INK);
            dTitle.setSingleLine();
            dTitle.setEllipsize(TextUtils.TruncateAt.END);
            dMeta = new TextView(this);
            dMeta.setTextSize(14);
            dMeta.setTypeface(Ui.condensed());
            dMeta.setTextColor(Ui.INK_DIM);
            dMeta.setPadding(0, px(3), 0, px(3));
            dDesc = new TextView(this);
            dDesc.setTextSize(15);
            dDesc.setTypeface(Ui.light());
            dDesc.setTextColor(Ui.INK);
            dDesc.setMaxLines(3);
            dDesc.setEllipsize(TextUtils.TruncateAt.END);
            TextView hint = new TextView(this);
            hint.setTextSize(12);
            hint.setTypeface(Ui.condensed());
            hint.setTextColor(Ui.INK_DIM);
            hint.setText("◀ ▶ programme    ▲ ▼ chaîne    OK regarder    OK long : chaîne favorite");
            hint.setPadding(0, px(4), 0, 0);
            detail.addView(dTitle);
            detail.addView(dMeta);
            detail.addView(dDesc);
            detail.addView(hint);
            LinearLayout.LayoutParams dl2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl2.topMargin = px(8);
            root.addView(detail, dl2);
        }
        setContentView(root);
    }

    private LinearLayout.LayoutParams lp(int left, int right) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        l.leftMargin = px(left);
        l.rightMargin = px(right);
        return l;
    }

    // ---- days, categories, channels -------------------------------------------------------------

    private void setDay(int off) {
        dayOffset = off;
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_YEAR, off);
        dayStart = c.getTimeInMillis();
        for (int i = 0; i < 3; i++) dayPills[i].setSelected(i - 1 == off);
        if (grid != null) {
            grid.setDay(dayStart);
            long t = off == 0 ? System.currentTimeMillis() : dayStart + (20 * 60 + 50) * 60000L;
            grid.scrollToTime(t - 40 * 60000L);
            grid.jump(t);
        }
        if (listAdapter != null) {
            noteDay();
            listAdapter.notifyDataSetChanged();
        }
    }

    private void noteDay() {
        if (note == null) return;
        note.setText(dayOffset == 0 ? "En ce moment et ensuite · touche une chaîne pour sa journée"
                : "À 20:50 · touche une chaîne pour sa journée");
    }

    private void loadCategories() {
        final int g = ++gen;
        new Thread(() -> {
            try {
                JSONArray a = api.array("get_live_categories", null);
                final List<String[]> found = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    String id = o.optString("category_id"), name = o.optString("category_name");
                    if (Filters.visible(this, "live", id, name)) found.add(new String[]{id, name});
                }
                Collections.sort(found, (x, y) -> Boolean.compare("FR".equals(Filters.langOf(y[1])), "FR".equals(Filters.langOf(x[1]))));
                ui.post(() -> {
                    if (g != gen) return;
                    cats.clear();
                    cats.add(new String[]{"fav", "★ Favoris"});
                    cats.addAll(found);
                    SharedPreferences p = getSharedPreferences("guide", MODE_PRIVATE);
                    String saved = p.getString("cat", "");
                    int idx = cats.size() > 1 ? 1 : 0;
                    for (int i = 0; i < cats.size(); i++) if (cats.get(i)[0].equals(saved)) idx = i;
                    selectCat(idx);
                });
            } catch (Exception e) {
                ui.post(() -> catPill.setText("Hors ligne"));
            }
        }).start();
    }

    private void pickCategory() {
        if (cats.isEmpty()) return;
        String[] names = new String[cats.size()];
        for (int i = 0; i < names.length; i++) names[i] = MainActivity.cleanCat(cats.get(i)[1]);
        new AlertDialog.Builder(this).setTitle("Chaînes").setItems(names, (d, w) -> selectCat(w)).show();
    }

    private void selectCat(int i) {
        catIdx = i;
        final String[] cat = cats.get(i);
        getSharedPreferences("guide", MODE_PRIVATE).edit().putString("cat", cat[0]).apply();
        catPill.setText(MainActivity.cleanCat(cat[1]) + " ▾");
        final int g = ++gen;
        rows.clear();
        applyRows();
        if (cat[0].equals("fav")) {
            List<GuideGrid.Row> r = new ArrayList<>();
            for (MainActivity.Card c : Favorites.all(this)) if (c.type.equals("live")) r.add(new GuideGrid.Row(c, true));
            rows.addAll(r);
            applyRows();
            if (r.isEmpty()) Toast.makeText(this, "Aucune chaîne favorite : maintiens OK sur une chaîne du guide", Toast.LENGTH_LONG).show();
            return;
        }
        new Thread(() -> {
            try {
                JSONArray a = api.array("get_live_streams", "category_id=" + cat[0]);
                final boolean adult = Filters.isAdult(cat[1]);
                final List<GuideGrid.Row> r = new ArrayList<>();
                for (int k = 0; k < a.length(); k++) {
                    JSONObject o = a.getJSONObject(k);
                    if (o.optString("name").matches("^\\s*[#*=\\-_~]{3,}.*")) continue; // provider's separator rows
                    MainActivity.Card c = new MainActivity.Card(o.optString("name"), o.optString("stream_id"),
                            o.optString("stream_icon"), null, "live", "");
                    c.adult = adult;
                    r.add(new GuideGrid.Row(c, !o.optString("epg_channel_id").isEmpty()));
                }
                ui.post(() -> {
                    if (g != gen) return;
                    rows.clear();
                    rows.addAll(r);
                    applyRows();
                });
            } catch (Exception e) {
                ui.post(() -> {
                    if (g == gen) catPill.setText("Chaînes indisponibles");
                });
            }
        }).start();
    }

    private void applyRows() {
        if (grid != null) {
            grid.setRows(new ArrayList<>(rows));
            if (!rows.isEmpty()) {
                grid.jump(dayOffset == 0 ? System.currentTimeMillis() : dayStart + (20 * 60 + 50) * 60000L);
                grid.scrollToTime(dayOffset == 0 ? System.currentTimeMillis() - 40 * 60000L : dayStart + (20 * 60 + 10) * 60000L);
                grid.requestFocus();
            } else {
                dTitle.setText("");
                dMeta.setText("");
                dDesc.setText("");
            }
        }
        if (listAdapter != null) {
            noteDay();
            listAdapter.notifyDataSetChanged();
        }
    }

    // ---- GuideGrid.Host -------------------------------------------------------------------------

    @Override
    public void need(final GuideGrid.Row r) {
        if (r.loading || r.progs != null || !r.hasEpg) return;
        r.loading = true;
        pool.execute(() -> {
            List<Epg.Prog> l;
            try {
                l = Epg.load(api, r.card.id);
            } catch (Exception e) {
                l = new ArrayList<>(); // shown as "no programme": a retry happens on the next refresh of the list
            }
            final List<Epg.Prog> res = l;
            ui.post(() -> {
                r.progs = res;
                r.loading = false;
                if (grid != null) grid.rowLoaded(r);
                if (listAdapter != null) listAdapter.notifyDataSetChanged();
            });
        });
    }

    @Override
    public void changed(GuideGrid.Row r, Epg.Prog p) {
        if (dTitle == null) return;
        String name = Epg.shortName(r.card.title);
        if (p == null) {
            dTitle.setText(name);
            dMeta.setText(!r.hasEpg ? "Pas de guide pour cette chaîne" : r.progs == null ? "Chargement du guide…" : "Aucun programme ce jour");
            dDesc.setText("OK pour regarder la chaîne en direct.");
            return;
        }
        dTitle.setText(p.title.isEmpty() ? "Sans titre" : p.title);
        dMeta.setText(meta(name, p));
        dDesc.setText(p.desc.isEmpty() ? "Pas de description pour ce programme." : p.desc);
    }

    private String meta(String channel, Epg.Prog p) {
        long now = System.currentTimeMillis();
        String st = p.e <= now ? "Terminé" : p.s <= now ? "En cours · reste " + ((p.e - now) / 60000) + " min" : "À venir";
        return channel + " · " + GuideGrid.hm(p.s) + " → " + GuideGrid.hm(p.e) + " · " + ((p.e - p.s) / 60000) + " min · " + st;
    }

    @Override
    public void play(GuideGrid.Row r) {
        List<MainActivity.Card> zap = new ArrayList<>();
        for (GuideGrid.Row x : rows) zap.add(x.card);
        int idx = Math.max(0, rows.indexOf(r));
        if (!r.card.adult) History.add(this, r.card);
        Launch.playLive(this, zap, idx, api.liveUrl(r.card.id), MainActivity.cleanTitle(r.card.title));
    }

    @Override
    public void favorite(GuideGrid.Row r) {
        boolean now = Favorites.toggle(this, r.card);
        Toast.makeText(this, now ? "Chaîne ajoutée aux favoris" : "Chaîne retirée des favoris", Toast.LENGTH_SHORT).show();
        if (grid != null) grid.invalidate();
        if (listAdapter != null) listAdapter.notifyDataSetChanged();
    }

    // ---- phone list -----------------------------------------------------------------------------

    private long refTime() {
        return dayOffset == 0 ? System.currentTimeMillis() : dayStart + (20 * 60 + 50) * 60000L;
    }

    private final class RowAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Object getItem(int i) {
            return rows.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int pos, View v, ViewGroup parent) {
            GuideGrid.Row r = rows.get(pos);
            LinearLayout item = new LinearLayout(GuideActivity.this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(px(8), px(10), px(8), px(10));
            item.addView(logo(r, 46), new LinearLayout.LayoutParams(px(46), px(46)));
            LinearLayout body = new LinearLayout(GuideActivity.this);
            body.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            bl.leftMargin = px(12);
            item.addView(body, bl);

            long ref = refTime();
            List<Epg.Prog> pr = r.progs;
            int ni = Epg.at(pr, ref);
            if (pr != null && ni < 0) { // between two programmes: take the next one
                for (int i = 0; i < pr.size(); i++) if (pr.get(i).s >= ref) {
                    ni = i;
                    break;
                }
            }
            boolean fav = Favorites.has(GuideActivity.this, "live", r.card.id);
            TextView ch = text(Epg.shortName(r.card.title) + (fav ? "  ★" : ""), 12.5f, Ui.INK_DIM, Ui.condensed());
            body.addView(ch);
            if (!r.hasEpg) {
                body.addView(text("Pas de guide pour cette chaîne", 15, Ui.INK_DIM, Ui.condensed()));
            } else if (pr == null) {
                need(r);
                body.addView(text("Chargement…", 15, Ui.INK_DIM, Ui.condensed()));
            } else if (ni < 0) {
                body.addView(text("Aucun programme", 15, Ui.INK_DIM, Ui.condensed()));
            } else {
                Epg.Prog p = pr.get(ni);
                TextView t = text(p.title.isEmpty() ? "Sans titre" : p.title, 16, Ui.INK, Ui.medium());
                body.addView(t);
                LinearLayout bar = new LinearLayout(GuideActivity.this);
                bar.setBackground(Ui.shape(0x1FFFFFFF, px(3), 0, 0));
                View fillv = new View(GuideActivity.this);
                fillv.setBackground(Ui.shape(Ui.MARKER, px(3), 0, 0));
                float frac = dayOffset == 0 ? Math.max(0f, Math.min(1f, (ref - p.s) / (float) (p.e - p.s))) : 0f;
                bar.addView(fillv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, frac));
                bar.addView(new View(GuideActivity.this), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - frac));
                LinearLayout.LayoutParams barl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(3));
                barl.topMargin = px(6);
                barl.bottomMargin = px(5);
                body.addView(bar, barl);
                String nx = ni + 1 < pr.size() ? "Ensuite · " + GuideGrid.hm(pr.get(ni + 1).s) + " " + pr.get(ni + 1).title : "Jusqu'à " + GuideGrid.hm(p.e);
                body.addView(text(GuideGrid.hm(p.s) + " → " + GuideGrid.hm(p.e) + "   " + nx, 12.5f, Ui.INK_DIM, Ui.condensed()));
            }
            return item;
        }
    }

    private TextView text(String s, float sp, int color, android.graphics.Typeface tf) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private TextView logo(GuideGrid.Row r, int dp) {
        TextView l = new TextView(this);
        String ini = Epg.initials(r.card.title);
        l.setText(ini);
        l.setGravity(Gravity.CENTER);
        l.setTextColor(Color.WHITE);
        l.setTypeface(Ui.medium());
        l.setTextSize(ini.length() > 3 ? 10 : 13);
        l.setBackground(Ui.shape(Epg.color(r.card.title), px(10), 0, 0));
        return l;
    }

    // ---- phone: the day of one channel ----------------------------------------------------------

    private void showChannel(final GuideGrid.Row r) {
        if (r.hasEpg && r.progs == null) {
            Toast.makeText(this, "Chargement du guide…", Toast.LENGTH_SHORT).show();
            need(r);
            return;
        }
        final List<Epg.Prog> day = new ArrayList<>();
        if (r.progs != null) {
            for (Epg.Prog p : r.progs) if (p.e > dayStart && p.s < dayStart + 24L * 3600 * 1000) day.add(p);
        }
        final Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(16), px(14), px(16), px(12));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(logo(r, 40), new LinearLayout.LayoutParams(px(40), px(40)));
        TextView nm = text(Epg.shortName(r.card.title), 19, Ui.INK, Ui.medium());
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.leftMargin = px(12);
        head.addView(nm, nl);
        col.addView(head);

        final TextView tt = new TextView(this), tm = new TextView(this), td = new TextView(this);
        tt.setTextSize(18);
        tt.setTypeface(Ui.medium());
        tt.setTextColor(Ui.INK);
        tt.setPadding(0, px(12), 0, 0);
        tm.setTextSize(13);
        tm.setTypeface(Ui.condensed());
        tm.setTextColor(Ui.INK_DIM);
        tm.setPadding(0, px(3), 0, px(4));
        td.setTextSize(14);
        td.setTypeface(Ui.light());
        td.setTextColor(Ui.INK);
        td.setMaxLines(4);
        td.setEllipsize(TextUtils.TruncateAt.END);
        col.addView(tt);
        col.addView(tm);
        col.addView(td);

        LinearLayout acts = new LinearLayout(this);
        acts.setPadding(0, px(10), 0, px(6));
        TextView watch = Ui.pill(this, "▶ Regarder", 14);
        watch.setOnClickListener(v -> {
            dlg.dismiss();
            play(r);
        });
        final TextView fav = Ui.pill(this, "", 14);
        fav.setText(Favorites.has(this, "live", r.card.id) ? "★ Chaîne favorite" : "☆ Ajouter la chaîne");
        fav.setOnClickListener(v -> {
            boolean now = Favorites.toggle(this, r.card);
            fav.setText(now ? "★ Chaîne favorite" : "☆ Ajouter la chaîne");
            listAdapter.notifyDataSetChanged();
        });
        acts.addView(watch, lp(0, 8));
        acts.addView(fav);
        col.addView(acts);

        final String chName = Epg.shortName(r.card.title);
        final java.util.concurrent.atomic.AtomicInteger cur = new java.util.concurrent.atomic.AtomicInteger(-1);
        final Runnable show = () -> {
            int i = cur.get();
            if (i < 0 || i >= day.size()) {
                tt.setText("Pas de guide");
                tm.setText(chName);
                td.setText(r.hasEpg ? "Aucun programme ce jour." : "Le fournisseur ne publie pas de guide pour cette chaîne.");
                return;
            }
            Epg.Prog p = day.get(i);
            tt.setText(p.title.isEmpty() ? "Sans titre" : p.title);
            tm.setText(meta(chName, p));
            td.setText(p.desc.isEmpty() ? "Pas de description pour ce programme." : p.desc);
        };
        long ref = refTime();
        int start = Epg.at(day, ref);
        if (start < 0) start = day.isEmpty() ? -1 : 0;
        cur.set(start);
        show.run();

        final ListView lv = new ListView(this);
        lv.setDivider(null);
        lv.setSelector(new android.graphics.drawable.ColorDrawable(Ui.alpha(Ui.MARKER, 0.15f)));
        final long nowT = System.currentTimeMillis();
        ArrayAdapter<Epg.Prog> ad = new ArrayAdapter<Epg.Prog>(this, 0, day) {
            @Override
            public View getView(int pos, View v, ViewGroup parent) {
                Epg.Prog p = getItem(pos);
                TextView t = new TextView(getContext());
                t.setSingleLine();
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setTextSize(15);
                t.setPadding(px(6), px(9), px(6), px(9));
                boolean live = p.s <= nowT && nowT < p.e;
                t.setTextColor(live ? Ui.MARKER : p.e <= nowT && dayOffset == 0 ? Ui.INK_DIM : Ui.INK);
                t.setText(GuideGrid.hm(p.s) + "   " + p.title);
                if (pos == cur.get()) t.setBackground(Ui.shape(Ui.alpha(Ui.MARKER, 0.14f), px(8), 0, 0));
                return t;
            }
        };
        lv.setAdapter(ad);
        lv.setOnItemClickListener((p, v, pos, id) -> {
            cur.set(pos);
            show.run();
            ad.notifyDataSetChanged();
        });
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        ll.topMargin = px(4);
        col.addView(lv, ll);
        if (start > 2) lv.setSelection(start - 2);

        dlg.setContentView(col);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(Ui.shape(0xFF14161B, px(18), px(2), Ui.MOUNT_EDGE));
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            w.setLayout(Math.round(dm.widthPixels * 0.94f), Math.round(dm.heightPixels * 0.86f));
        }
        dlg.show();
    }
}
