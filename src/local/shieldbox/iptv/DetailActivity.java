package local.shieldbox.iptv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/** The slide under the loupe: big poster, facts, plot, then Play (film) or the episode list (series). */
public class DetailActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Api api;
    private String type, id, title, img, ext, tmdb;
    private boolean adult;
    private ImageView poster;
    private TextView tMeta, tPlot;
    private LinearLayout right;
    private ListView epList;
    private final List<String[]> episodes = new ArrayList<>(); // {label, id, ext}

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        type = getIntent().getStringExtra("type");
        id = getIntent().getStringExtra("id");
        title = getIntent().getStringExtra("title");
        img = getIntent().getStringExtra("img");
        ext = getIntent().getStringExtra("ext");
        tmdb = getIntent().getStringExtra("tmdb");
        if (tmdb == null) tmdb = "";
        adult = getIntent().getBooleanExtra("adult", false);
        try {
            api = Api.load(this);
        } catch (Exception e) {
            finish();
            return;
        }
        build();
        new Thread(this::loadInfo).start();
    }

    private int px(float dp) {
        return Ui.px(this, dp);
    }

    private void build() {
        final boolean compact = Ui.compact(this);
        // phone in portrait stacks poster+title above the facts; in landscape it keeps the TV side-by-side layout
        final boolean stack = compact && Ui.portrait(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        root.setBackground(Ui.room());
        if (compact) root.setPadding(px(14), px(12), px(14), px(10));
        else root.setPadding(px(72), px(48), px(72), px(40));
        final int pillSp = compact ? 15 : 24;

        // the slide
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int w = compact && !stack ? Math.round(dm.heightPixels * 0.62f / 1.5f)
                : Math.round(dm.widthPixels * (compact ? 0.30f : 0.26f));
        int pad = px(8);
        LinearLayout mount = new LinearLayout(this);
        mount.setBackground(Ui.shape(Ui.MOUNT, px(8), px(2), Ui.LIGHT));
        mount.setPadding(pad, pad, pad, pad);
        poster = new ImageView(this);
        poster.setBackgroundColor(Ui.WELL);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        mount.addView(poster, new LinearLayout.LayoutParams(w, Math.round(w * 1.5f)));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.rightMargin = compact ? px(14) : px(56);
        // phone: poster + title side by side on top, the rest below; TV: poster left, everything right
        LinearLayout header = null;
        if (stack) {
            header = new LinearLayout(this);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.addView(mount, mlp);
        } else {
            root.addView(mount, mlp);
        }
        ImageLoader.load(img, poster, w);

        // the facts
        right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleBox = stack ? new LinearLayout(this) : right;
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView tTitle = new TextView(this);
        tTitle.setText(MainActivity.cleanTitle(title));
        tTitle.setTextSize(compact ? 22 : 38);
        tTitle.setTypeface(Ui.medium());
        tTitle.setTextColor(Ui.INK);
        tTitle.setMaxLines(3);
        tTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(tTitle);

        tMeta = new TextView(this);
        tMeta.setTextSize(compact ? 14 : 20);
        tMeta.setTypeface(Ui.condensed());
        tMeta.setTextColor(Ui.INK_DIM);
        tMeta.setPadding(0, px(8), 0, compact ? px(8) : px(18));
        titleBox.addView(tMeta);
        if (stack) header.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tPlot = new TextView(this);
        tPlot.setTextSize(compact ? 15 : 21);
        tPlot.setTypeface(Ui.light());
        tPlot.setTextColor(Ui.INK);
        tPlot.setLineSpacing(0, 1.18f);
        tPlot.setMaxLines(type.equals("series") ? (compact ? 3 : 4) : (compact ? 6 : 8));
        tPlot.setEllipsize(TextUtils.TruncateAt.END);
        tPlot.setText("Chargement de la fiche…");
        right.addView(tPlot, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (type.equals("series")) {
            LinearLayout srow = new LinearLayout(this);
            srow.setOrientation(LinearLayout.HORIZONTAL);
            srow.setGravity(Gravity.CENTER_VERTICAL);
            srow.addView(infoPill());
            LinearLayout.LayoutParams sfp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sfp.leftMargin = px(14);
            srow.addView(favPill(), sfp);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.topMargin = px(14);
            right.addView(srow, flp);
            epList = new ListView(this);
            epList.setSelector(new ColorDrawable(Ui.alpha(Ui.MARKER, 0.22f)));
            epList.setDivider(null);
            epList.setVerticalScrollBarEnabled(false);
            epList.setOnItemClickListener((p, v, pos, i) -> {
                String[] e = episodes.get(pos);
                Seen.mark(this, id, e[1]);
                ((ArrayAdapter<?>) epList.getAdapter()).notifyDataSetChanged();
                updateSeenMeta();
                play(api.episodeUrl(e[1], e[2]), title + " — " + e[0]);
            });
            epList.setOnItemLongClickListener((p, v, pos, i) -> {
                boolean now = Seen.toggle(this, id, episodes.get(pos)[1]);
                ((ArrayAdapter<?>) epList.getAdapter()).notifyDataSetChanged();
                updateSeenMeta();
                Toast.makeText(this, now ? "Marqué comme vu" : "Marqué comme non vu", Toast.LENGTH_SHORT).show();
                return true;
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            elp.topMargin = px(18);
            right.addView(epList, elp);
        } else {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView play = Ui.pill(this, "Lire le film", pillSp);
            play.setOnClickListener(v -> play(api.movieUrl(id, ext), title));
            row.addView(play);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ip.leftMargin = px(16);
            row.addView(infoPill(), ip);
            LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fp.leftMargin = px(16);
            row.addView(favPill(), fp);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.topMargin = px(28);
            right.addView(row, plp);
            play.requestFocus();
        }
        if (stack) {
            root.addView(header, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        } else {
            root.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        setContentView(root);
    }

    // ---- Infos: full pitch, credits and facts -------------------------------------------------

    private String resolvedTid = "";
    private String plotText = "";
    private String metaText = "";
    private Info infoFr;

    /** French synopsis and credits from TMDB, fetched once (null without token, id or network). */
    private Info tmdbInfo(String t, String tid) {
        if (infoFr != null) return infoFr;
        if (api.tmdbToken.isEmpty() || tid == null || tid.isEmpty() || tid.equals("0")) return null;
        try {
            infoFr = Info.fetch(api, t, tid);
        } catch (Exception ignored) {
            // offline: the provider's plot is used
        }
        return infoFr;
    }

    private TextView infoPill() {
        TextView t = Ui.pill(this, "Infos", Ui.compact(this) ? 14 : type.equals("series") ? 18 : 20);
        t.setOnClickListener(v -> {
            Toast.makeText(this, "Chargement…", Toast.LENGTH_SHORT).show();
            new Thread(() -> {
                String tid = resolvedTid.isEmpty() ? tmdb : resolvedTid;
                Info i = tmdbInfo(type, tid);
                ui.post(() -> showInfo(i));
            }).start();
        });
        return t;
    }

    private void addSection(LinearLayout col, String label, String value) {
        if (value == null || value.trim().isEmpty()) return;
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(16);
        l.setTypeface(Ui.condensed());
        l.setTextColor(Ui.MARKER);
        l.setPadding(0, px(18), 0, px(2));
        col.addView(l);
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(21);
        v.setTypeface(Ui.light());
        v.setTextColor(Ui.INK);
        v.setLineSpacing(0, 1.18f);
        col.addView(v);
    }

    private void showInfo(Info i) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(36), px(30), px(36), px(34));

        TextView head = new TextView(this);
        head.setText(MainActivity.cleanTitle(title));
        head.setTextSize(30);
        head.setTypeface(Ui.medium());
        head.setTextColor(Ui.INK);
        col.addView(head);
        if (i != null && !i.tagline.isEmpty()) {
            TextView tg = new TextView(this);
            tg.setText(i.tagline);
            tg.setTextSize(19);
            tg.setTypeface(Typeface.create("sans-serif-light", Typeface.ITALIC));
            tg.setTextColor(Ui.INK_DIM);
            tg.setPadding(0, px(4), 0, 0);
            col.addView(tg);
        }
        String facts = i != null && !i.facts.isEmpty() ? i.facts : metaText;
        if (!facts.isEmpty()) {
            TextView f = new TextView(this);
            f.setText(facts);
            f.setTextSize(18);
            f.setTypeface(Ui.condensed());
            f.setTextColor(Ui.INK_DIM);
            f.setPadding(0, px(8), 0, 0);
            col.addView(f);
        }
        String pitch = i != null && !i.overview.isEmpty() ? i.overview : plotText;
        addSection(col, "Synopsis", pitch.isEmpty() ? "Aucun synopsis disponible pour ce titre." : pitch);
        if (i != null) {
            addSection(col, i.directorLabel, i.director);
            addSection(col, "Avec", i.cast);
            addSection(col, "Genres", i.genres);
        }

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setFocusable(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);

        android.app.Dialog d = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        d.setContentView(sv);
        android.view.Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(Ui.shape(0xFF14161B, px(18), px(2), Ui.MOUNT_EDGE));
            w.setLayout(Math.round(getResources().getDisplayMetrics().widthPixels * (Ui.compact(this) ? 0.94f : 0.62f)),
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.82f));
        }
        d.show();
        sv.requestFocus();
    }

    private TextView favPill() {
        final MainActivity.Card card = new MainActivity.Card(title, id, img, ext, type, tmdb);
        card.adult = adult;
        TextView t = Ui.pill(this, "", Ui.compact(this) ? 14 : type.equals("series") ? 18 : 20);
        t.setText(favLabel());
        t.setOnClickListener(v -> {
            boolean now = Favorites.toggle(this, card);
            ((TextView) v).setText(favLabel());
            Toast.makeText(this, now ? "Ajouté aux favoris" : "Retiré des favoris", Toast.LENGTH_SHORT).show();
        });
        return t;
    }

    private String favLabel() {
        return Favorites.has(this, type, id) ? "★  En favori" : "☆  Favori";
    }

    private void play(String url, String label) {
        if (!adult) History.add(this, new MainActivity.Card(title, id, img, ext, type, tmdb));
        Launch.play(this, url, label);
    }

    private void loadInfo() {
        try {
            if (type.equals("series")) loadSeries();
            else loadMovie();
        } catch (Exception e) {
            ui.post(() -> tPlot.setText("Fiche indisponible. La lecture reste possible."));
        }
    }

    private static String meta(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p == null) continue;
            p = p.trim();
            if (p.isEmpty() || p.equals("0") || p.equals("0.0") || p.equalsIgnoreCase("null")) continue;
            if (sb.length() > 0) sb.append("   ");
            sb.append(p);
        }
        return sb.toString();
    }

    /** "Sortie en France 4 mai 2011" from TMDB when available, else the fallback (provider year). */
    private String when(String t, String tid, String fallback) {
        if (api.tmdbToken.isEmpty() || tid == null || tid.isEmpty() || tid.equals("0")) return fallback;
        try {
            String d = Dates.cached(this, t, tid);
            if (d == null && !Dates.known(this, t, tid)) {
                d = Dates.lookup(this, api, t, tid);
                Dates.persist(this);
            }
            if (d != null) {
                java.util.Date dt = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).parse(d);
                String f = new java.text.SimpleDateFormat("d MMMM yyyy", java.util.Locale.FRANCE).format(dt);
                return (t.equals("series") ? "1re diffusion " : "Sortie en France ") + f;
            }
        } catch (Exception ignored) {
            // offline or TMDB down: keep the provider's year
        }
        return fallback;
    }

    /** "01:51:00" -> "1 h 51" */
    private static String duration(String d) {
        if (d == null || !d.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return d;
        String[] p = d.split(":");
        int h = Integer.parseInt(p[0]);
        int m = Integer.parseInt(p[1]);
        if (h == 0 && m == 0) return null;
        if (h == 0) return m + " min";
        return h + " h " + String.format("%02d", m);
    }

    private static String year(String date) {
        return date != null && date.length() >= 4 ? date.substring(0, 4) : null;
    }

    private void loadMovie() throws Exception {
        JSONObject o = api.object("get_vod_info", "vod_id=" + id);
        JSONObject info = o.optJSONObject("info");
        JSONObject md = o.optJSONObject("movie_data");
        if (md != null && md.optString("container_extension").length() > 0) {
            ext = md.optString("container_extension");
        }
        if (info == null) throw new Exception("no info");
        String plot0 = info.optString("plot", info.optString("description", ""));
        String rating = info.optString("rating", "");
        String tid = tmdb.isEmpty() ? info.optString("tmdb_id", "") : tmdb;
        resolvedTid = tid;
        // French synopsis from TMDB first, the provider's plot (often English or empty) as a fallback
        Info fi = tmdbInfo("vod", tid);
        String plot = fi != null && !fi.overview.isEmpty() ? fi.overview : plot0;
        plotText = plot;
        String m = meta(when("vod", tid, year(info.optString("releasedate", info.optString("release_date", "")))),
                rating.isEmpty() || rating.equals("0") ? null : "★ " + rating,
                duration(info.optString("duration", "")), info.optString("genre", ""));
        String cover = info.optString("movie_image", "");
        metaText = m;
        ui.post(() -> {
            tMeta.setText(m);
            tPlot.setText(plot.isEmpty() ? "Pas de résumé pour ce film." : plot);
            if ((img == null || img.isEmpty()) && !cover.isEmpty()) ImageLoader.load(cover, poster, 600);
        });
    }

    private void loadSeries() throws Exception {
        JSONObject o = api.object("get_series_info", "series_id=" + id);
        JSONObject info = o.optJSONObject("info");
        String plot0 = info == null ? "" : info.optString("plot", "");
        String rating = info == null ? "" : info.optString("rating", "");
        String tid = tmdb.isEmpty() && info != null ? info.optString("tmdb", "") : tmdb;
        resolvedTid = tid;
        Info fi = tmdbInfo("series", tid);
        String plot = fi != null && !fi.overview.isEmpty() ? fi.overview : plot0;
        plotText = plot;
        String m = info == null ? "" : meta(when("series", tid, year(info.optString("releaseDate", info.optString("release_date", "")))),
                rating.isEmpty() || rating.equals("0") ? null : "★ " + rating,
                info.optString("genre", ""));
        JSONObject eps = o.optJSONObject("episodes");
        List<int[]> order = new ArrayList<>();
        List<String[]> all = new ArrayList<>();
        if (eps != null) {
            Iterator<String> seasons = eps.keys();
            while (seasons.hasNext()) {
                JSONArray arr = eps.getJSONArray(seasons.next());
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject e = arr.getJSONObject(i);
                    int s = e.optInt("season");
                    int n = e.optInt("episode_num");
                    String label = String.format("S%02d E%02d   %s", s, n, e.optString("title"));
                    order.add(new int[]{s, n, all.size()});
                    all.add(new String[]{label, e.optString("id"), e.optString("container_extension")});
                }
            }
        }
        Collections.sort(order, (x, y) -> x[0] != y[0] ? Integer.compare(x[0], y[0]) : Integer.compare(x[1], y[1]));
        final List<String[]> sorted = new ArrayList<>();
        for (int[] k : order) sorted.add(all.get(k[2]));
        metaText = m;
        baseMeta = m;
        ui.post(() -> {
            tMeta.setText(m);
            tPlot.setText(plot.isEmpty() ? "Pas de résumé pour cette série." : plot);
            episodes.addAll(sorted);
            epList.setAdapter(new ArrayAdapter<String[]>(this, 0, episodes) {
                @Override
                public View getView(int pos, View convert, ViewGroup parent) {
                    TextView t = convert instanceof TextView ? (TextView) convert : new TextView(getContext());
                    t.setTextSize(Ui.compact(getContext()) ? 16 : 20);
                    t.setTypeface(Ui.condensed());
                    boolean seen = Seen.has(getContext(), id, getItem(pos)[1]);
                    t.setTextColor(seen ? Ui.INK_DIM : Ui.INK);
                    t.setSingleLine(true);
                    t.setEllipsize(TextUtils.TruncateAt.END);
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    t.setPadding(px(16), px(11), px(16), px(11));
                    t.setText((seen ? "✓  " : "     ") + getItem(pos)[0]);
                    return t;
                }
            });
            epList.requestFocus();
            // land on the episode after the last one seen (or the first one)
            int next = 0;
            for (int i = 0; i < episodes.size(); i++) {
                if (Seen.has(this, id, episodes.get(i)[1])) next = Math.min(i + 1, episodes.size() - 1);
            }
            epList.setSelection(next);
            updateSeenMeta();
        });
    }

    private String baseMeta = "";

    /** Appends "n / total vus" to the facts line of a series. */
    private void updateSeenMeta() {
        if (episodes.isEmpty()) return;
        int n = 0;
        for (String[] e : episodes) if (Seen.has(this, id, e[1])) n++;
        tMeta.setText(baseMeta + (baseMeta.isEmpty() ? "" : "   ") + n + " / " + episodes.size() + " vus");
    }
}
