package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** "Reprendre": the last titles the user started, newest first (series are stored as the series, not the episode). */
final class History {
    private static final int MAX = 40;
    private static List<MainActivity.Card> cache;

    private History() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("hist", Context.MODE_PRIVATE);
    }

    static synchronized List<MainActivity.Card> all(Context c) {
        if (cache == null) {
            cache = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(prefs(c).getString("items", "[]"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    cache.add(new MainActivity.Card(o.optString("title"), o.optString("id"),
                            o.optString("img"), o.optString("ext"), o.optString("type"), o.optString("tmdb")));
                }
            } catch (Exception ignored) {
                cache.clear();
            }
        }
        return cache;
    }

    static synchronized void clear(Context c) {
        all(c).clear();
        prefs(c).edit().remove("items").apply();
    }

    static synchronized void add(Context c, MainActivity.Card card) {
        List<MainActivity.Card> list = all(c);
        for (int i = list.size() - 1; i >= 0; i--) {
            MainActivity.Card k = list.get(i);
            if (k.type.equals(card.type) && k.id.equals(card.id)) list.remove(i);
        }
        list.add(0, card);
        while (list.size() > MAX) list.remove(list.size() - 1);
        try {
            JSONArray a = new JSONArray();
            for (MainActivity.Card k : list) {
                JSONObject o = new JSONObject();
                o.put("type", k.type);
                o.put("id", k.id);
                o.put("title", k.title);
                o.put("img", k.img == null ? "" : k.img);
                o.put("ext", k.ext == null ? "" : k.ext);
                o.put("tmdb", k.tmdb);
                a.put(o);
            }
            prefs(c).edit().putString("items", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
