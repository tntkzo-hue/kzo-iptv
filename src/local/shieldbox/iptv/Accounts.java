package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Several IPTV accounts. The active one is mirrored into config.json (what {@link Api#load} reads),
 * so the rest of the app stays unaware of the list. The TMDB token is shared by all accounts.
 */
final class Accounts {
    static final class Acc {
        String name, server, user, pass;
        String m3u = ""; // playlist address; when set, server/user/pass are unused

        Acc(String name, String server, String user, String pass) {
            this.name = name;
            this.server = server;
            this.user = user;
            this.pass = pass;
        }

        static Acc playlist(String name, String m3u) {
            Acc a = new Acc(name, "", "", "");
            a.m3u = m3u;
            return a;
        }

        String label() {
            if (name != null && !name.isEmpty()) return name;
            if (!m3u.isEmpty()) return "M3U · " + m3u.replaceFirst("^https?://", "").replaceAll("[/?].*$", "");
            return server.replaceFirst("^https?://", "") + " · " + user;
        }

        Api api(Context c) {
            return m3u.isEmpty() ? Api.of(server, user, pass, tmdb(c)) : Api.ofM3u(m3u, tmdb(c));
        }
    }

    private Accounts() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("accounts", Context.MODE_PRIVATE);
    }

    static String tmdb(Context c) {
        return prefs(c).getString("tmdb", "");
    }

    static void setTmdb(Context c, String t) {
        prefs(c).edit().putString("tmdb", t.trim()).apply();
    }

    static int active(Context c) {
        return prefs(c).getInt("active", 0);
    }

    /** All accounts; imports the legacy config.json the first time. */
    static List<Acc> list(Context c) {
        List<Acc> out = new ArrayList<>();
        SharedPreferences p = prefs(c);
        if (!p.contains("items")) {
            try {
                File f = Api.configFile(c);
                if (f.exists()) {
                    byte[] buf = new byte[(int) f.length()];
                    try (FileInputStream in = new FileInputStream(f)) {
                        int n = 0;
                        while (n < buf.length) {
                            int r = in.read(buf, n, buf.length - n);
                            if (r < 0) break;
                            n += r;
                        }
                    }
                    JSONObject o = new JSONObject(new String(buf, "UTF-8"));
                    Acc k = new Acc("", o.optString("server"), o.optString("username"), o.optString("password"));
                    k.m3u = o.optString("m3u");
                    out.add(k);
                    p.edit().putString("tmdb", o.optString("tmdb_token")).apply();
                    save(c, out, 0);
                }
            } catch (Exception ignored) {
                // no usable config: empty list
            }
            return out;
        }
        try {
            JSONArray a = new JSONArray(p.getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Acc k = new Acc(o.optString("name"), o.optString("server"), o.optString("user"), o.optString("pass"));
                k.m3u = o.optString("m3u");
                out.add(k);
            }
        } catch (Exception ignored) {
            out.clear();
        }
        return out;
    }

    static void save(Context c, List<Acc> list, int active) {
        try {
            JSONArray a = new JSONArray();
            for (Acc k : list) {
                JSONObject o = new JSONObject();
                o.put("name", k.name);
                o.put("server", k.server);
                o.put("user", k.user);
                o.put("pass", k.pass);
                o.put("m3u", k.m3u);
                a.put(o);
            }
            prefs(c).edit().putString("items", a.toString()).putInt("active", active).apply();
        } catch (Exception ignored) {
        }
    }

    /** Makes account i the one the app uses: rewrites config.json (MainActivity reloads on resume). */
    static void activate(Context c, int i) throws Exception {
        List<Acc> l = list(c);
        if (i < 0 || i >= l.size()) return;
        save(c, l, i);
        l.get(i).api(c).save(c);
    }
}
