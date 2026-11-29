package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * French release dates from TMDB, cached on the device.
 * Films: theatrical release in France (type 3), else limited theatrical, else digital, else the original date.
 * Series: first air date (TMDB has no per-country date for series).
 * Only the TMDB id is sent, never anything about the user.
 */
final class Dates {
    private static final Map<String, String> MEM = new ConcurrentHashMap<>();
    private static boolean loaded;

    private Dates() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("dates", Context.MODE_PRIVATE);
    }

    private static String key(String type, String tmdb) {
        return (type.equals("series") ? "t" : "m") + tmdb;
    }

    private static synchronized void load(Context c) {
        if (loaded) return;
        loaded = true;
        try {
            JSONObject o = new JSONObject(prefs(c).getString("map", "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                MEM.put(k, o.getString(k));
            }
        } catch (Exception ignored) {
        }
    }

    /** "2011-05-04" or null when unknown / not found. */
    static String cached(Context c, String type, String tmdb) {
        if (tmdb == null || tmdb.isEmpty()) return null;
        load(c);
        String v = MEM.get(key(type, tmdb));
        return v == null || v.equals("-") ? null : v;
    }

    /** True when a lookup was already done (even if TMDB had no date). */
    static boolean known(Context c, String type, String tmdb) {
        load(c);
        return MEM.containsKey(key(type, tmdb));
    }

    static synchronized void persist(Context c) {
        prefs(c).edit().putString("map", new JSONObject(MEM).toString()).apply();
    }

    /** Network lookup; stores and returns the date, or null when TMDB has none. */
    static String lookup(Context c, Api api, String type, String tmdb) throws Exception {
        load(c);
        String best = null;
        if (type.equals("series")) {
            JSONObject t = get(api, "/tv/" + tmdb);
            if (t != null) best = t.optString("first_air_date", "");
        } else {
            JSONObject r = get(api, "/movie/" + tmdb + "/release_dates");
            if (r != null) best = frenchDate(r.optJSONArray("results"));
            if (best == null || best.isEmpty()) {
                JSONObject m = get(api, "/movie/" + tmdb);
                if (m != null) best = m.optString("release_date", "");
            }
        }
        String v = best != null && best.length() >= 10 ? best.substring(0, 10) : "-";
        MEM.put(key(type, tmdb), v);
        return v.equals("-") ? null : v;
    }

    private static String frenchDate(JSONArray results) {
        if (results == null) return null;
        for (int i = 0; i < results.length(); i++) {
            JSONObject c = results.optJSONObject(i);
            if (c == null || !"FR".equals(c.optString("iso_3166_1"))) continue;
            JSONArray ds = c.optJSONArray("release_dates");
            if (ds == null) return null;
            for (int pref : new int[]{3, 2, 4, 5, 1, 6}) {
                String min = null;
                for (int j = 0; j < ds.length(); j++) {
                    JSONObject d = ds.optJSONObject(j);
                    if (d == null || d.optInt("type") != pref) continue;
                    String s = d.optString("release_date", "");
                    if (s.length() >= 10 && (min == null || s.compareTo(min) < 0)) min = s;
                }
                if (min != null) return min;
            }
        }
        return null;
    }

    /** GET on the TMDB v3 API with the read token; null on 404. */
    static JSONObject get(Api api, String path) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL("https://api.themoviedb.org/3" + path).openConnection();
        c.setRequestProperty("Authorization", "Bearer " + api.tmdbToken);
        c.setRequestProperty("Accept", "application/json");
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try {
            int code = c.getResponseCode();
            if (code == 404) return null;
            if (code != 200) throw new Exception("TMDB " + code);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return new JSONObject(new String(out.toByteArray(), "UTF-8"));
            }
        } finally {
            c.disconnect();
        }
    }
}
