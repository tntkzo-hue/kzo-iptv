package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Favourites persisted in SharedPreferences as a JSON array, newest first. */
final class Favorites {
    private static List<MainActivity.Card> cache;

    private Favorites() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fav", Context.MODE_PRIVATE);
    }

    static synchronized List<MainActivity.Card> all(Context c) {
        if (cache == null) {
            cache = new ArrayList<>();
            try {
                JSONArray a = new JSONArray(prefs(c).getString("items", "[]"));
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    MainActivity.Card k = new MainActivity.Card(o.optString("title"), o.optString("id"),
                            o.optString("img"), o.optString("ext"), o.optString("type"), o.optString("tmdb"));
                    k.adult = o.optBoolean("adult", false);
                    cache.add(k);
                }
            } catch (Exception ignored) {
                cache.clear();
            }
        }
        return cache;
    }

    static synchronized boolean has(Context c, String type, String id) {
        for (MainActivity.Card k : all(c)) {
            if (k.type.equals(type) && k.id.equals(id)) return true;
        }
        return false;
    }

    /** Adds or removes the item; returns true when it is a favourite afterwards. */
    static synchronized boolean toggle(Context c, MainActivity.Card card) {
        List<MainActivity.Card> list = all(c);
        for (int i = 0; i < list.size(); i++) {
            MainActivity.Card k = list.get(i);
            if (k.type.equals(card.type) && k.id.equals(card.id)) {
                list.remove(i);
                save(c);
                return false;
            }
        }
        list.add(0, card);
        save(c);
        return true;
    }

    private static void save(Context c) {
        try {
            JSONArray a = new JSONArray();
            for (MainActivity.Card k : cache) {
                JSONObject o = new JSONObject();
                o.put("type", k.type);
                o.put("id", k.id);
                o.put("title", k.title);
                o.put("img", k.img == null ? "" : k.img);
                o.put("ext", k.ext == null ? "" : k.ext);
                o.put("tmdb", k.tmdb);
                o.put("adult", k.adult);
                a.put(o);
            }
            prefs(c).edit().putString("items", a.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
