/*
 * DIRECTION CONTRACT (impeccable, seed 6c257f7c, candidate 7 of 7) - layout revised 2026-11-27
 * THESIS: the catalogue is a slide-sorting light table in a dark room; browsing = looking at slides.
 * LAYOUT (borrowed from XCIPTV, style kept): tabs on top, category column on the left (Favoris / Reprendre first),
 *   mounted posters on the right, sort + search + refresh in the top bar.
 * OWN-WORLD: room #0C0D10, black slide mounts, film-white text, china-marker yellow for chosen (ring) / focused (fill).
 * FINISH: unreviewed and undocumented is unfinished; see DESIGN.md.
 */
package local.shieldbox.iptv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.AbsListView;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
    private static final String[] TYPES = {"vod", "series", "live"};
    private static final String[] LABELS = {"Films", "Séries", "En direct"};
    private static final String[] SORTS = {"Tri : défaut", "Tri : A–Z", "Tri : ajout", "Tri : sortie"};
    private static final float DIM = 0.62f;
    private static final Map<String, List<Card>> INDEX = new HashMap<>();

    static final class Card {
        final String title, id, img, ext, type;
        final String tmdb; // TMDB id given by the provider, "" when absent
        final long added;
        final int year; // release year from the data or the title, 0 when unknown
        boolean adult; // comes from an adult category: never stored in "Reprendre"

        Card(String title, String id, String img, String ext, String type) {
            this(title, id, img, ext, type, 0, 0, "");
        }

        Card(String title, String id, String img, String ext, String type, String tmdb) {
            this(title, id, img, ext, type, 0, 0, tmdb);
        }

        Card(String title, String id, String img, String ext, String type, long added, int year, String tmdb) {
            this.title = title;
            this.id = id;
            this.img = img;
            this.ext = ext;
            this.type = type;
            this.added = added;
            this.year = year > 1900 ? year : yearFromTitle(title);
            this.tmdb = tmdb == null || tmdb.equals("0") ? "" : tmdb;
        }
    }

    /** "Dune (2021)" -> 2021, else 0. The provider gives no release date for films, only the title. */
    static int yearFromTitle(String t) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\((19|20)\\d{2}\\)").matcher(t);
        int y = 0;
        while (m.find()) y = Integer.parseInt(m.group().substring(1, 5));
        return y;
    }

    private static int yearOf(JSONObject o) {
        for (String k : new String[]{"releaseDate", "release_date", "releasedate", "year"}) {
            String v = o.optString(k, "");
            if (v.length() >= 4 && v.substring(0, 4).matches("(19|20)\\d{2}")) return Integer.parseInt(v.substring(0, 4));
        }
        return 0;
    }

    static final class Cat {
        final String name, id;

        Cat(String name, String id) {
            this.name = name;
            this.id = id;
        }
    }

    /** One row of the left column. */
    static final class Entry {
        final String label, kind, id;
        int count = -1;
        boolean adult; // adult category
        List<Card> results; // for kind "search"

        Entry(String label, String kind, String id) {
            this.label = label;
            this.kind = kind;
            this.id = id;
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final TextView[] tabs = new TextView[TYPES.length];
    private final List<Entry> entries = new ArrayList<>();
    private final List<Card> raw = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private Api api;
    private String type = "vod";
    private int tabIndex;
    private int sortMode;
    private int chosen = -1;
    private String currentCatId;
    private String keepCatId;
    private int gen;
    private int selPos;
    private int cols = 5;
    private int colW;
    private float ratio = 1.5f;
    private boolean favHandled;

    private ListView catList;
    private TextView counter;
    private TextView status; // "Mis à jour …" or the running step
    private ProgressBar bar; // thin bar under the top bar, hidden when idle
    private boolean refreshing;
    private long cfgStamp; // config.json mtime: changes when the account is edited
    private TextView sortPill;
    private TextView empty;
    private GridView grid;
    private BaseAdapter adapter;
    private BaseAdapter entryAdapter;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // adb: am start -n local.shieldbox.iptv/.MainActivity --ez clear_history true (favourites are kept)
        if (getIntent().getBooleanExtra("clear_history", false)) History.clear(this);
        try {
            api = Api.load(this);
        } catch (Exception e) {
            // no usable account yet: ask for it, SettingsActivity reopens this screen once saved
            startActivity(new Intent(this, SettingsActivity.class));
            finish();
            return;
        }
        cfgStamp = Api.configFile(this).lastModified();
        buildUi();
        selectTab(0);
        tabs[0].requestFocus();
    }

    private int px(float dp) {
        return Ui.px(this, dp);
    }

    private int screenW() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int leftW() {
        return Math.round(screenW() * 0.25f);
    }

    private TextView catPill; // phone only: opens the category list

    private void buildUi() {
        final boolean compact = Ui.compact(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.room());
        if (compact) root.setPadding(px(12), px(10), px(12), px(8));
        else root.setPadding(px(56), px(26), px(56), px(10));

        // masthead + tabs + tools
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = new TextView(this);
        logo.setText("Kzo IPTV");
        logo.setTextSize(compact ? 26 : 22);
        logo.setTypeface(Ui.light());
        logo.setLetterSpacing(0.04f);
        logo.setTextColor(Ui.INK);
        logo.setPadding(0, 0, px(compact ? 24 : 16), 0);
        top.addView(logo);
        for (int i = 0; i < TYPES.length; i++) {
            final int idx = i;
            TextView t = Ui.pill(this, LABELS[i], compact ? 13.5f : 16);
            t.setOnClickListener(v -> selectTab(idx));
            top.addView(t, margins(0, 8));
            tabs[i] = t;
        }
        // 4th tab: the TV guide opens its own screen
        TextView guidePill = Ui.pill(this, "Guide", compact ? 13.5f : 16);
        guidePill.setOnClickListener(v -> startActivity(new Intent(this, GuideActivity.class)));
        if (!compact) top.addView(guidePill, margins(0, 8));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        counter = new TextView(this);
        counter.setTextSize(17);
        counter.setTypeface(Ui.condensed());
        counter.setTextColor(Ui.INK_DIM);
        counter.setPadding(px(6), px(4), px(12), 0);
        sortPill = Ui.pill(this, SORTS[0], 12);
        sortPill.setOnClickListener(v -> cycleSort());
        top.addView(sortPill, margins(0, 6));
        TextView search = Ui.pill(this, "Rechercher", 12);
        search.setOnClickListener(v -> promptSearch());
        top.addView(search, margins(0, 6));
        TextView refresh = Ui.pill(this, "Actualiser", 12);
        refresh.setOnClickListener(v -> refresh());
        top.addView(refresh, margins(0, 6));
        TextView account = Ui.pill(this, "Préférences", 12);
        account.setOnClickListener(v -> startActivity(new Intent(this, PrefsActivity.class)));
        top.addView(account);
        if (compact) {
            // phone: tabs share a full row, the tools scroll sideways underneath
            top.removeAllViews();
            LinearLayout tabRow = new LinearLayout(this);
            tabRow.setOrientation(LinearLayout.HORIZONTAL);
            for (TextView t : tabs) {
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tl.rightMargin = px(6);
                tabRow.addView(t, tl);
            }
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tabRow.addView(guidePill, gl);
            root.addView(tabRow);
            catPill = Ui.pill(this, "Catégories ▾", 13);
            catPill.setMaxWidth(px(210));
            catPill.setEllipsize(TextUtils.TruncateAt.END);
            catPill.setOnClickListener(v -> pickCategory());
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout tools = new LinearLayout(this);
            tools.setOrientation(LinearLayout.HORIZONTAL);
            tools.addView(catPill, margins(0, 6));
            tools.addView(sortPill, margins(0, 6));
            tools.addView(search, margins(0, 6));
            tools.addView(refresh, margins(0, 6));
            tools.addView(account);
            hs.addView(tools);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = px(8);
            root.addView(hs, hlp);
        } else {
            root.addView(top);
        }

        status = new TextView(this);
        status.setTextSize(14);
        status.setTypeface(Ui.condensed());
        status.setTextColor(Ui.INK_DIM);
        status.setSingleLine();
        status.setGravity(Gravity.END);
        status.setPadding(0, px(4), px(6), 0);
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.HORIZONTAL);
        info.addView(counter);
        info.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(info, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        android.content.res.ColorStateList marker = android.content.res.ColorStateList.valueOf(Ui.MARKER);
        bar.setProgressTintList(marker);
        bar.setIndeterminateTintList(marker);
        bar.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(4));
        barLp.topMargin = px(4);
        root.addView(bar, barLp);

        // left column + grid
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setPadding(0, px(14), 0, 0);

        catList = new ListView(this);
        android.graphics.drawable.StateListDrawable sel = new android.graphics.drawable.StateListDrawable();
        sel.addState(new int[]{android.R.attr.state_focused}, Ui.shape(Ui.alpha(Ui.MARKER, 0.28f), px(10), 0, 0));
        sel.addState(new int[]{}, new ColorDrawable(Color.TRANSPARENT));
        catList.setSelector(sel);
        catList.setDivider(null);
        catList.setVerticalScrollBarEnabled(false);
        catList.setClipToPadding(false);
        catList.setPadding(0, px(6), px(10), px(24));
        entryAdapter = new EntryAdapter();
        catList.setAdapter(entryAdapter);
        catList.setOnItemClickListener((p, v, pos, id) -> chooseEntry(pos));
        if (!compact) body.addView(catList, new LinearLayout.LayoutParams(leftW(), ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout holder = new FrameLayout(this);
        grid = new GridView(this);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        grid.setVerticalScrollBarEnabled(false);
        if (compact) {
            grid.setPadding(px(2), px(6), px(2), px(10));
            grid.setHorizontalSpacing(px(8));
        } else {
            grid.setClipToPadding(true); // hides the sliver of the next row under the 2 visible ones
            grid.setPadding(px(12), px(14), px(12), px(14)); // room for the 1.06 focus scale
            grid.setHorizontalSpacing(px(14));
        }
        grid.setVerticalSpacing(px(10));
        if (!Ui.tv(this)) { // touch: long press = favourite (the remote uses held OK instead)
            grid.setOnItemLongClickListener((p, v, pos, id) -> {
                if (pos < cards.size()) toggleFavorite(cards.get(pos));
                return true;
            });
        }
        grid.setStretchMode(GridView.NO_STRETCH);
        grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                selPos = pos;
                applyAll();
                updateCounter();
            }

            @Override
            public void onNothingSelected(AdapterView<?> p) {}
        });
        grid.setOnFocusChangeListener((v, has) -> applyAll());
        grid.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!compact && b - t != lastFitH && adapter != null && type != null) { // real height known: refit the rows
                lastFitH = b - t;
                grid.post(() -> {
                    fitGrid();
                    adapter = new SlideAdapter();
                    grid.setAdapter(adapter);
                    grid.setSelection(Math.max(0, Math.min(selPos, cards.size() - 1)));
                });
            }
        });
        grid.setOnItemClickListener((p, v, pos, id) -> openCard(cards.get(pos)));
        holder.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        empty = new TextView(this);
        empty.setTextColor(Ui.INK_DIM);
        empty.setTextSize(22);
        empty.setTypeface(Ui.light());
        empty.setGravity(Gravity.CENTER);
        holder.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        body.addView(holder, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private LinearLayout.LayoutParams margins(int left, int right) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px(left);
        lp.rightMargin = px(right);
        return lp;
    }

    // ---- navigation -------------------------------------------------------------------------

    private void selectTab(int i) {
        tabIndex = i;
        type = TYPES[i];
        for (int j = 0; j < TYPES.length; j++) tabs[j].setSelected(j == i);
        configureGrid();
        raw.clear();
        cards.clear();
        adapter.notifyDataSetChanged();
        entries.clear();
        chosen = -1;
        entryAdapter.notifyDataSetChanged();
        setCounter("");
        empty.setText("Chargement…");
        busy(-1);
        final int g = ++gen;
        final String t = type;
        new Thread(() -> {
            try {
                List<Cat> cs = categories(t);
                ui.post(() -> {
                    if (g == gen) {
                        stamp(t);
                        buildEntries(cs);
                    }
                });
            } catch (Exception e) {
                ui.post(() -> fail(g, e));
            }
        }).start();
    }

    private void buildEntries(List<Cat> cs) {
        entries.clear();
        entries.add(new Entry("★  Favoris", "fav", null));
        if (!type.equals("live")) entries.add(new Entry("↺  Reprendre", "hist", null));
        int firstCat = -1;
        int keep = -1;
        for (Cat c : cs) {
            if (firstCat < 0) firstCat = entries.size();
            if (c.id.equals(keepCatId)) keep = entries.size();
            Entry ce = new Entry(cleanCat(c.name), "cat", c.id);
            ce.adult = isAdult(c.name);
            entries.add(ce);
        }
        keepCatId = null;
        entryAdapter.notifyDataSetChanged();
        if (keep >= 0) chooseEntry(keep);
        else if (firstCat >= 0) chooseEntry(firstCat);
        else chooseEntry(0);
    }

    /** Phone: the left column becomes a pick-list dialog. */
    private void pickCategory() {
        if (entries.isEmpty()) return;
        String[] labels = new String[entries.size()];
        for (int i = 0; i < labels.length; i++) {
            Entry e = entries.get(i);
            labels[i] = e.count >= 0 ? e.label + "   " + e.count : e.label;
        }
        new AlertDialog.Builder(this).setTitle("Catégories").setItems(labels, (d, w) -> chooseEntry(w)).show();
    }

    private void chooseEntry(int pos) {
        if (pos < 0 || pos >= entries.size()) return;
        chosen = pos;
        Entry e = entries.get(pos);
        if (catPill != null) catPill.setText(e.label + " ▾");
        entryAdapter.notifyDataSetChanged();
        final int g = ++gen;
        if (!e.kind.equals("cat")) idle(true);
        switch (e.kind) {
            case "fav":
                setCards(ofType(Favorites.all(this)), "Aucun favori ici.\nMaintiens OK sur une affiche pour en ajouter.");
                break;
            case "hist":
                setCards(ofType(History.all(this)), "Rien à reprendre pour l'instant.\nLes titres que tu lances apparaissent ici.");
                break;
            case "search":
                setCards(e.results == null ? new ArrayList<>() : e.results, "Aucun résultat.");
                break;
            default:
                currentCatId = e.id;
                raw.clear();
                cards.clear();
                adapter.notifyDataSetChanged();
                empty.setText("Chargement…");
                setCounter("");
                busy(-1);
                final String t = type;
                new Thread(() -> {
                    try {
                        List<Card> loaded = cards(t, e.id, e.adult);
                        ui.post(() -> {
                            if (g != gen) return;
                            stamp(t);
                            idle(true);
                            e.count = loaded.size();
                            entryAdapter.notifyDataSetChanged();
                            setCards(loaded, "Aucun titre dans cette catégorie.");
                        });
                    } catch (Exception ex) {
                        ui.post(() -> fail(g, ex));
                    }
                }).start();
                break;
        }
    }

    private List<Card> ofType(List<Card> all) {
        List<Card> out = new ArrayList<>();
        for (Card c : all) if (c.type.equals(type)) out.add(c);
        return out;
    }

    private void setCards(List<Card> list, String emptyText) {
        raw.clear();
        raw.addAll(list);
        selPos = 0;
        dateGen++;
        sortPill.setText(SORTS[sortMode]);
        applySort();
        empty.setText(raw.isEmpty() ? emptyText : "");
        if (!cards.isEmpty()) grid.setSelection(0);
        updateCounter();
        if (sortMode == 3) fetchDates();
    }

    private void cycleSort() {
        sortMode = (sortMode + 1) % SORTS.length;
        dateGen++; // cancels any running date lookup
        sortPill.setText(SORTS[sortMode]);
        selPos = 0;
        applySort();
        if (!cards.isEmpty()) grid.setSelection(0);
        updateCounter();
        if (sortMode == 3) fetchDates();
    }

    /** yyyymmdd of the French release if known, else the title year as mid-year, else 0. */
    private int sortKey(Card c) {
        String d = Dates.cached(this, c.type, c.tmdb);
        if (d != null && d.length() >= 10) {
            try {
                return Integer.parseInt(d.substring(0, 4) + d.substring(5, 7) + d.substring(8, 10));
            } catch (NumberFormatException ignored) {
            }
        }
        return c.year > 0 ? c.year * 10000 + 630 : 0;
    }

    private int dateGen;

    /** Looks up the TMDB release dates of the current list in the background, then re-sorts. */
    private void fetchDates() {
        if (api.tmdbToken.isEmpty()) return;
        final int dg = ++dateGen;
        final List<Card> todo = new ArrayList<>();
        for (Card c : raw) {
            if (!c.type.equals("live") && !c.tmdb.isEmpty() && !Dates.known(this, c.type, c.tmdb)) todo.add(c);
        }
        if (todo.isEmpty()) return;
        final int total = todo.size();
        final AtomicInteger done = new AtomicInteger();
        sortPill.setText("Dates 0 %");
        busy("Dates de sortie 0 %", 0);
        ExecutorService pool = Executors.newFixedThreadPool(6);
        for (final Card c : todo) {
            pool.execute(() -> {
                if (dg != dateGen) return;
                try {
                    Dates.lookup(this, api, c.type, c.tmdb);
                } catch (Exception ignored) {
                    // network hiccup: the title year is used for this one
                }
                final int n = done.incrementAndGet();
                if (n % 25 == 0 || n == total) {
                    ui.post(() -> {
                        if (dg != dateGen) return;
                        if (n == total) {
                            Dates.persist(this);
                            sortPill.setText(SORTS[3]);
                            idle(true);
                            applySort();
                        } else {
                            sortPill.setText("Dates " + (n * 100 / total) + " %");
                            busy("Dates de sortie " + (n * 100 / total) + " %", n * 100 / total);
                        }
                    });
                }
            });
        }
        pool.shutdown();
    }

    private void applySort() {
        cards.clear();
        cards.addAll(raw);
        if (sortMode == 1) {
            Collections.sort(cards, (a, b) -> cleanTitle(a.title).compareToIgnoreCase(cleanTitle(b.title)));
        } else if (sortMode == 2) {
            Collections.sort(cards, (a, b) -> Long.compare(b.added, a.added));
        } else if (sortMode == 3) {
            // newest release first: real TMDB date when cached, else the title year (mid-year);
            // titles without any date go last, ties keep the provider order
            Collections.sort(cards, (a, b) -> {
                int ka = sortKey(a);
                int kb = sortKey(b);
                if (ka == 0 && kb == 0) return 0;
                if (ka == 0) return 1;
                if (kb == 0) return -1;
                return Integer.compare(kb, ka);
            });
        }
        adapter.notifyDataSetChanged();
    }

    private void configureGrid() {
        fitGrid();
        adapter = new SlideAdapter();
        grid.setAdapter(adapter);
        selPos = 0;
    }

    /** Films and series: exactly 2 rows of posters fill the grid height; live keeps its 4 logo columns. */
    private void fitGrid() {
        if (Ui.compact(this)) { // phone: columns of ~120 dp posters, any number of rows, scrolls
            int gw = screenW() - 2 * px(12) - 2 * px(2);
            int sp = px(8);
            cols = Math.max(2, Math.round(gw / (float) px(120)));
            colW = (gw - (cols - 1) * sp) / cols;
            ratio = type.equals("live") ? 0.75f : 1.5f;
            grid.setNumColumns(cols);
            grid.setColumnWidth(colW);
            return;
        }
        int gridW = screenW() - 2 * px(56) - leftW() - 2 * px(12);
        int hSp = px(14);
        if (type.equals("live")) {
            cols = 4;
            ratio = 0.7f;
            colW = (gridW - (cols - 1) * hSp) / cols;
        } else {
            int pad = px(6);
            int titleH = px(TITLE_SP * 2 * 1.25f + 10);
            int h = grid.getHeight() > 0 ? grid.getHeight() : getResources().getDisplayMetrics().heightPixels - px(190);
            int availH = h - 2 * px(14) - px(10); // grid padding top/bottom, 1 gap between 2 rows
            int imgH = Math.max(px(40), availH / 2 - titleH - 2 * pad - px(4));
            int w0 = Math.round(imgH / 1.5f) + 2 * pad;
            cols = Math.max(3, (gridW + hSp) / (w0 + hSp));
            colW = (gridW - (cols - 1) * hSp) / cols;
            ratio = imgH / (float) (colW - 2 * pad);
        }
        grid.setNumColumns(cols);
        grid.setColumnWidth(colW);
    }

    private static final float TITLE_SP = 12;
    private int lastFitH;

    /** Reload categories and titles from the provider, staying on the current category. */
    private void refresh() {
        keepCatId = currentCatId;
        M3u.drop(); // an M3U account downloads its playlist again
        ImageLoader.clear();
        synchronized (INDEX) {
            INDEX.clear();
        }
        refreshing = true;
        selectTab(tabIndex);
    }

    // ---- update status (bar + "Mis à jour …") ---------------------------------------------------

    /** Shows the running step; pct < 0 = indeterminate. */
    private void busy(int pct) {
        busy(refreshing ? "Actualisation…" : "Chargement…", pct);
    }

    private void busy(String label, int pct) {
        status.setText(label);
        bar.setVisibility(View.VISIBLE);
        bar.setIndeterminate(pct < 0);
        if (pct >= 0) bar.setProgress(pct);
    }

    private void idle(boolean ok) {
        refreshing = false;
        bar.setVisibility(View.INVISIBLE);
        status.setText(ok ? updatedLabel() : "Échec de la mise à jour");
    }

    private void stamp(String t) {
        getSharedPreferences("meta", MODE_PRIVATE).edit().putLong("upd_" + t, System.currentTimeMillis()).apply();
    }

    private String updatedLabel() {
        long ts = getSharedPreferences("meta", MODE_PRIVATE).getLong("upd_" + type, 0);
        if (ts == 0) return "Jamais mis à jour";
        java.util.Calendar a = java.util.Calendar.getInstance();
        java.util.Calendar b = java.util.Calendar.getInstance();
        b.setTimeInMillis(ts);
        boolean today = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR)
                && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
        String f = today ? "HH:mm" : "dd/MM HH:mm";
        return "Mis à jour " + (today ? "aujourd'hui " : "") + new java.text.SimpleDateFormat(f, Locale.FRANCE).format(new java.util.Date(ts));
    }

    // ---- data ---------------------------------------------------------------------------------

    private List<Cat> categories(String t) throws Exception {
        JSONArray a = api.array("get_" + t + "_categories", null);
        List<Cat> list = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            list.add(new Cat(o.optString("category_name"), o.optString("category_id")));
        }
        List<Cat> kept = new ArrayList<>();
        for (Cat c : list) {
            if (Filters.visible(this, t, c.id, c.name)) kept.add(c);
        }
        list = kept;
        Collections.sort(list, (x, y) -> Boolean.compare(isFrench(y.name), isFrench(x.name)));
        return list;
    }

    private List<Card> cards(String t, String catId, boolean adult) throws Exception {
        String action = t.equals("series") ? "get_series" : "get_" + t + "_streams";
        JSONArray a = api.array(action, "category_id=" + catId);
        List<Card> list = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            String name = o.optString("name");
            switch (t) {
                case "series":
                    list.add(new Card(name, o.optString("series_id"), o.optString("cover"), null, "series",
                            num(o.optString("last_modified")), yearOf(o), o.optString("tmdb")));
                    break;
                case "vod":
                    list.add(new Card(name, o.optString("stream_id"), o.optString("stream_icon"),
                            o.optString("container_extension"), "vod", num(o.optString("added")), yearOf(o),
                            o.optString("tmdb")));
                    break;
                default:
                    list.add(new Card(name, o.optString("stream_id"), o.optString("stream_icon"), null, "live",
                            num(o.optString("added")), 0, ""));
                    break;
            }
        }
        if (adult) for (Card k : list) k.adult = true;
        return list;
    }

    private static long num(String s) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean isFrench(String name) {
        String n = name.toUpperCase();
        return n.matches(".*\\bFR\\b.*") || n.contains("FRAN");
    }

    private static boolean isAdult(String name) {
        return name.toUpperCase().matches(".*(ADULT|XXX|18\\+).*");
    }

    static String cleanCat(String name) {
        // "|FR| FILMS UHD" -> "Films UHD"
        String s = name.replaceFirst("^\\|[A-Z]{2}\\|\\s*", "").trim();
        if (s.isEmpty()) return name;
        // Title-case words, but keep acronyms (UHD, SF, 4K/3D, TV+) as the provider wrote them
        StringBuilder out = new StringBuilder();
        for (String tok : s.split("(?<=[\\s/|])|(?=[\\s/|])")) {
            String t = tok.trim();
            boolean small = t.equals("DE") || t.equals("DU") || t.equals("LA") || t.equals("LE")
                    || t.equals("ET") || t.equals("DES") || t.equals("EN");
            boolean keep = !small && (t.length() <= 3 || t.matches(".*[0-9+].*")) && t.equals(t.toUpperCase());
            if (t.isEmpty() || keep || !t.equals(t.toUpperCase())) {
                out.append(tok);
            } else {
                String low = tok.toLowerCase();
                out.append(Character.toUpperCase(low.charAt(0))).append(low.substring(1));
            }
        }
        return out.toString();
    }

    static String cleanTitle(String t) {
        // "FR - Madden (2026)" -> "Madden (2026)"
        return t.replaceFirst("^(?:[A-Z]{2}|4K|UHD|FHD)\\s*[-–]\\s*", "");
    }

    private static String norm(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private void fail(int g, Exception e) {
        if (g != gen) return;
        idle(false);
        empty.setText("Impossible de charger : " + Net.safe(e.getMessage()) + "\nVérifie la connexion puis rouvre l'onglet.");
    }

    // ---- search -------------------------------------------------------------------------------

    private void promptSearch() {
        final EditText et = new EditText(this);
        et.setSingleLine();
        et.setTextSize(24);
        et.setInputType(InputType.TYPE_CLASS_TEXT);
        et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Rechercher dans " + LABELS[tabIndex].toLowerCase(Locale.FRENCH))
                .setView(et)
                .setPositiveButton("Chercher", (d, w) -> runSearch(et.getText().toString()))
                .setNegativeButton("Annuler", null)
                .show();
        // The loupe key of the on-screen keyboard runs the search directly
        et.setOnEditorActionListener((v, action, ev) -> {
            if (action == EditorInfo.IME_ACTION_SEARCH) {
                dlg.dismiss();
                runSearch(et.getText().toString());
                return true;
            }
            return false;
        });
    }

    private void runSearch(String query) {
        final String q = norm(query.trim());
        if (q.isEmpty()) return;
        final String t = type;
        final int g = ++gen;
        raw.clear();
        cards.clear();
        adapter.notifyDataSetChanged();
        setCounter("");
        empty.setText("Recherche…");
        new Thread(() -> {
            try {
                List<Card> idx = index(t, g);
                List<Card> found = new ArrayList<>();
                for (Card c : idx) {
                    if (norm(c.title).contains(q)) {
                        found.add(c);
                        if (found.size() >= 600) break;
                    }
                }
                ui.post(() -> {
                    if (g != gen) return;
                    for (int i = entries.size() - 1; i >= 0; i--) {
                        if (entries.get(i).kind.equals("search")) entries.remove(i);
                    }
                    Entry e = new Entry("🔍  « " + query.trim() + " »", "search", null);
                    e.results = found;
                    e.count = found.size();
                    entries.add(0, e);
                    entryAdapter.notifyDataSetChanged();
                    chooseEntry(0);
                    catList.setSelection(0);
                });
            } catch (Exception ex) {
                ui.post(() -> fail(g, ex));
            }
        }).start();
    }

    /** All titles of the visible categories, fetched once per tab (3 parallel requests). */
    private List<Card> index(String t, int g) throws Exception {
        final String key = t;
        synchronized (INDEX) {
            List<Card> hit = INDEX.get(key);
            if (hit != null) return hit;
        }
        List<Cat> cs = categories(t);
        final int total = cs.size();
        final AtomicInteger done = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(3);
        List<Future<List<Card>>> fs = new ArrayList<>();
        for (Cat c : cs) {
            fs.add(pool.submit(() -> {
                List<Card> l = cards(t, c.id, isAdult(c.name));
                int n = done.incrementAndGet();
                ui.post(() -> {
                    if (g == gen) {
                        empty.setText("Indexation du catalogue… " + n + " / " + total);
                        busy("Indexation " + n + " / " + total, total == 0 ? 0 : n * 100 / total);
                    }
                });
                return l;
            }));
        }
        List<Card> all = new ArrayList<>();
        try {
            for (Future<List<Card>> f : fs) all.addAll(f.get());
        } finally {
            pool.shutdown();
        }
        synchronized (INDEX) {
            INDEX.put(key, all);
        }
        return all;
    }

    // ---- actions ------------------------------------------------------------------------------

    private void openCard(Card c) {
        if (c.type.equals("live")) {
            if (!c.adult) History.add(this, c);
            int at = cards.indexOf(c);
            if (at < 0) {
                List<Card> one = new ArrayList<>();
                one.add(c);
                Launch.playLive(this, one, 0, api.liveUrl(c.id), cleanTitle(c.title));
            } else {
                Launch.playLive(this, cards, at, api.liveUrl(c.id), cleanTitle(c.title));
            }
            return;
        }
        Intent i = new Intent(this, DetailActivity.class);
        i.putExtra("type", c.type);
        i.putExtra("id", c.id);
        i.putExtra("title", c.title);
        i.putExtra("img", c.img);
        i.putExtra("ext", c.ext);
        i.putExtra("tmdb", c.tmdb);
        i.putExtra("adult", c.adult);
        startActivity(i);
    }

    private void toggleFavorite(Card c) {
        boolean now = Favorites.toggle(this, c);
        Toast.makeText(this, now ? "Ajouté aux favoris" : "Retiré des favoris", Toast.LENGTH_SHORT).show();
        if (chosen >= 0 && entries.get(chosen).kind.equals("fav")) chooseEntry(chosen);
        else adapter.notifyDataSetChanged();
    }

    private void updateCounter() {
        setCounter(cards.isEmpty() ? "" : (selPos + 1) + " / " + cards.size());
    }

    private void setCounter(String s) {
        counter.setText(s);
        counter.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** Rotation (phone): the activity is not recreated, only the poster grid is refitted to the new width. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        if (grid == null || adapter == null || type == null) return;
        int keep = selPos;
        fitGrid();
        adapter = new SlideAdapter();
        grid.setAdapter(adapter);
        if (!cards.isEmpty()) grid.setSelection(Math.min(keep, cards.size() - 1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Filters.dirty && adapter != null) { // filters changed in Préférences: relist
            Filters.dirty = false;
            synchronized (INDEX) {
                INDEX.clear();
            }
            keepCatId = null;
            selectTab(tabIndex);
            return;
        }
        long stamp = Api.configFile(this).lastModified();
        if (adapter != null && stamp != cfgStamp) { // account edited in Compte: reload everything
            cfgStamp = stamp;
            try {
                api = Api.load(this);
                ImageLoader.clear();
                synchronized (INDEX) {
                    INDEX.clear();
                }
                refreshing = true;
                keepCatId = null;
                selectTab(tabIndex);
            } catch (Exception e) {
                startActivity(new Intent(this, SettingsActivity.class));
            }
            return;
        }
        if (adapter == null || chosen < 0 || chosen >= entries.size()) return;
        String k = entries.get(chosen).kind;
        if (k.equals("fav") || k.equals("hist")) chooseEntry(chosen);
        else adapter.notifyDataSetChanged();
    }

    /** Holding OK on a slide toggles its favourite and swallows the click that would open it. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER && grid != null && grid.hasFocus()) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() >= 1) {
                if (!favHandled && selPos < cards.size()) {
                    favHandled = true;
                    toggleFavorite(cards.get(selPos));
                }
                return true;
            }
            if (e.getAction() == KeyEvent.ACTION_UP && favHandled) {
                favHandled = false;
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    // ---- the lit slide ------------------------------------------------------------------------

    private void applyState(View v, boolean lit, boolean browsing, boolean animate) {
        v.setSelected(lit && browsing);
        float alpha = browsing && !lit ? DIM : 1f;
        float scale = lit && browsing ? 1.06f : 1f;
        v.setTranslationZ(lit && browsing ? px(12) : 0);
        if (animate) {
            v.animate().alpha(alpha).scaleX(scale).scaleY(scale).setDuration(130).start();
        } else {
            v.animate().cancel();
            v.setAlpha(alpha);
            v.setScaleX(scale);
            v.setScaleY(scale);
        }
    }

    private void applyAll() {
        boolean browsing = grid.hasFocus();
        int first = grid.getFirstVisiblePosition();
        for (int i = 0; i < grid.getChildCount(); i++) {
            applyState(grid.getChildAt(i), first + i == selPos, browsing, true);
        }
    }

    private final class EntryAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return entries.size();
        }

        @Override
        public Object getItem(int p) {
            return entries.get(p);
        }

        @Override
        public long getItemId(int p) {
            return p;
        }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            TextView t = convert instanceof TextView ? (TextView) convert : new TextView(MainActivity.this);
            Entry e = entries.get(pos);
            boolean on = pos == chosen;
            t.setText(e.count >= 0 ? e.label + "   " + e.count : e.label);
            t.setTextSize(19);
            t.setTypeface(on ? Ui.medium() : Ui.condensed());
            t.setTextColor(on ? Ui.MARKER : Ui.INK);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(px(18), px(13), px(12), px(13));
            if (on) t.setBackground(Ui.shape(Ui.alpha(Ui.MARKER, 0.10f), px(10), 0, 0));
            else t.setBackground(null);
            return t;
        }
    }

    private final class SlideAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return cards.size();
        }

        @Override
        public Object getItem(int p) {
            return cards.get(p);
        }

        @Override
        public long getItemId(int p) {
            return p;
        }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout v;
            ImageView iv;
            TextView tv;
            TextView star;
            int pad = px(6);
            int imgW = colW - 2 * pad;
            int imgH = Math.round(imgW * ratio);
            if (convert == null) {
                v = new LinearLayout(MainActivity.this);
                v.setOrientation(LinearLayout.VERTICAL);
                v.setBackground(Ui.mount(MainActivity.this));
                v.setPadding(pad, pad, pad, pad);
                FrameLayout frame = new FrameLayout(MainActivity.this);
                iv = new ImageView(MainActivity.this);
                iv.setId(1);
                iv.setBackgroundColor(Ui.WELL);
                frame.addView(iv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                star = new TextView(MainActivity.this);
                star.setId(3);
                star.setText("★");
                star.setTextSize(16);
                star.setGravity(Gravity.CENTER);
                star.setTextColor(Ui.MARKER_INK);
                star.setBackground(Ui.shape(Ui.MARKER, px(60), 0, 0));
                FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(px(30), px(30), Gravity.TOP | Gravity.END);
                slp.setMargins(0, px(8), px(8), 0);
                frame.addView(star, slp);
                frame.setId(4);
                tv = new TextView(MainActivity.this);
                tv.setId(2);
                tv.setTextColor(Ui.INK);
                tv.setTextSize(TITLE_SP);
                tv.setTypeface(Ui.condensed());
                tv.setMaxLines(2);
                tv.setMinLines(2);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setPadding(px(4), px(7), px(4), px(3));
                v.addView(frame);
                v.addView(tv);
            } else {
                v = (LinearLayout) convert;
                iv = v.findViewById(1);
                tv = v.findViewById(2);
                star = v.findViewById(3);
            }
            Card c = cards.get(pos);
            boolean live = c.type.equals("live");
            iv.setScaleType(live ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            int ip = live ? px(14) : 0;
            iv.setPadding(ip, ip, ip, ip);
            v.findViewById(4).setLayoutParams(new LinearLayout.LayoutParams(imgW, imgH));
            int titleH = px(TITLE_SP * 2 * 1.25f + 10);
            v.setLayoutParams(new AbsListView.LayoutParams(colW, imgH + titleH + 2 * pad + px(4)));
            tv.setText(cleanTitle(c.title));
            star.setVisibility(Favorites.has(MainActivity.this, c.type, c.id) ? View.VISIBLE : View.GONE);
            ImageLoader.load(c.img, iv, imgW);
            applyState(v, pos == selPos, grid.hasFocus(), false);
            return v;
        }
    }
}
