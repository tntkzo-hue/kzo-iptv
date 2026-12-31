package local.shieldbox.iptv;

import android.os.Bundle;
import android.view.ViewGroup;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Everything the provider offers, with a language filter and a per-category switch. */
public class FiltersActivity extends BasePrefs {
    private static final String[] TYPES = {"vod", "series", "live"};
    private static final String[] NAMES = {"Films", "Séries", "En direct"};

    private final Map<String, List<String[]>> cats = new HashMap<>(); // type -> {id, name}
    private final TextView[] tabs = new TextView[4];
    private int tab; // 0 = langues, 1..3 = categories of TYPES[tab - 1]
    private boolean loaded;
    private List<String[]> shown = new ArrayList<>(); // category rows currently listed

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build("Filtrage");
        bar.setVisibility(View.VISIBLE);
        String[] labels = {"Langues", NAMES[0], NAMES[1], NAMES[2]};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            TextView t = Ui.pill(this, labels[i], Ui.compact(this) ? 13 : 17);
            t.setOnClickListener(v -> select(idx));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = Ui.px(this, 8);
            bar.addView(t, lp);
            tabs[i] = t;
        }
        note.setText("Chargement du catalogue…");
        new Thread(this::load).start();
        select(0);
        tabs[0].requestFocus();
    }

    private void load() {
        try {
            Api api = Api.load(this);
            for (String t : TYPES) {
                JSONArray a = api.array("get_" + t + "_categories", null);
                List<String[]> l = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    l.add(new String[]{o.optString("category_id"), o.optString("category_name")});
                }
                cats.put(t, l);
            }
            loaded = true;
            ui.post(() -> select(tab));
        } catch (Exception e) {
            ui.post(() -> note.setText("Catalogue indisponible : " + Net.safe(e.getMessage())));
        }
    }

    private void select(int i) {
        tab = i;
        for (int k = 0; k < 4; k++) tabs[k].setSelected(k == i);
        rows.clear();
        shown.clear();
        if (!loaded) {
            refreshRows();
            return;
        }
        if (i == 0) {
            note.setText("OK : cocher / décocher. Les langues cochées sont listées dans l'appli.");
            rows.add(new String[]{"Catégories adultes", "(films et chaînes)", Filters.adultOn(this) ? "1" : "0"});
            Map<String, Integer> count = new HashMap<>();
            for (List<String[]> l : cats.values()) {
                for (String[] c : l) count.merge(Filters.langOf(c[1]), 1, Integer::sum);
            }
            List<String> langs = new ArrayList<>(count.keySet());
            Collections.sort(langs, (x, y) -> {
                if (x.equals("FR") != y.equals("FR")) return x.equals("FR") ? -1 : 1;
                return Integer.compare(count.get(y), count.get(x));
            });
            java.util.Set<String> on = Filters.langs(this);
            for (String l : langs) {
                rows.add(new String[]{Filters.langLabel(l), count.get(l) + " catégories", on.contains(l) ? "1" : "0", l});
            }
            rows.add(new String[]{"Réinitialiser (français + adulte)", ""});
        } else {
            String t = TYPES[i - 1];
            List<String[]> l = new ArrayList<>(cats.get(t));
            Collections.sort(l, (x, y) -> {
                String lx = Filters.langOf(x[1]), ly = Filters.langOf(y[1]);
                if (lx.equals("FR") != ly.equals("FR")) return lx.equals("FR") ? -1 : 1;
                int c = lx.compareTo(ly);
                return c != 0 ? c : x[1].compareToIgnoreCase(y[1]);
            });
            shown = l;
            int vis = 0;
            for (String[] c : l) {
                boolean v = Filters.visible(this, t, c[0], c[1]);
                if (v) vis++;
                rows.add(new String[]{MainActivity.cleanCat(c[1]), Filters.langOf(c[1]), v ? "1" : "0"});
            }
            note.setText(NAMES[i - 1] + " : " + vis + " / " + l.size() + " catégories affichées. OK : afficher / masquer.");
        }
        refreshRows();
    }

    @Override
    protected void onRow(int pos) {
        if (!loaded || pos >= rows.size()) return;
        Filters.dirty = true;
        if (tab == 0) {
            if (pos == 0) {
                Filters.setAdult(this, !Filters.adultOn(this));
            } else if (pos == rows.size() - 1) {
                Filters.reset(this);
            } else {
                Filters.toggleLang(this, rows.get(pos)[3]);
            }
            int keep = list.getFirstVisiblePosition();
            select(0);
            list.setSelection(pos);
            return;
        }
        String[] c = shown.get(pos);
        Filters.toggleCat(this, TYPES[tab - 1], c[0], c[1]);
        int first = list.getFirstVisiblePosition();
        select(tab);
        list.setSelection(pos);
    }
}
