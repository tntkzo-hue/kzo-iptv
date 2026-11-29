package local.shieldbox.iptv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Minimal Xtream Codes client. Credentials come from config.json in the app's external files dir. */
final class Api {
    private static final String UA = "okhttp/3.12.1";

    final String base;
    final String user;
    final String pass;
    final String tmdbToken; // optional TMDB read token ("" = release dates from titles only)
    final String m3u;       // playlist address ("" = Xtream account); then base = m3u and user/pass are empty

    private Api(String base, String user, String pass, String tmdbToken, String m3u) {
        this.base = base;
        this.user = user;
        this.pass = pass;
        this.tmdbToken = tmdbToken;
        this.m3u = m3u;
    }

    boolean isM3u() {
        return !m3u.isEmpty();
    }

    private static String cleanUrl(String s) {
        s = s.trim();
        if (!s.isEmpty() && !s.contains("://")) s = "http://" + s;
        return s;
    }

    /** Client for an M3U playlist address. */
    static Api ofM3u(String url, String tmdbToken) {
        String u = cleanUrl(url);
        return new Api(u, "", "", tmdbToken.trim(), u);
    }

    private M3u playlist() throws Exception {
        return M3u.get(m3u);
    }

    static File configFile(Context c) {
        return new File(c.getExternalFilesDir(null), "config.json");
    }

    static Api load(Context c) throws Exception {
        File f = configFile(c);
        if (!f.exists()) throw new Exception("Missing " + f.getAbsolutePath());
        String s = new String(readAll(new FileInputStream(f)), "UTF-8");
        JSONObject o = new JSONObject(s);
        if (!o.optString("m3u", "").isEmpty()) return ofM3u(o.getString("m3u"), o.optString("tmdb_token", ""));
        String server = o.getString("server");
        while (server.endsWith("/")) server = server.substring(0, server.length() - 1);
        return new Api(server, o.getString("username"), o.getString("password"), o.optString("tmdb_token", ""), "");
    }

    /** Builds a client from typed values: adds http:// when missing, trims spaces and trailing slashes. */
    static Api of(String server, String user, String pass, String tmdbToken) {
        String s = cleanUrl(server);
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return new Api(s, user.trim(), pass.trim(), tmdbToken.trim(), "");
    }

    void save(Context c) throws Exception {
        JSONObject o = new JSONObject();
        o.put("server", isM3u() ? "" : base);
        o.put("username", user);
        o.put("password", pass);
        o.put("m3u", m3u);
        o.put("tmdb_token", tmdbToken);
        File f = configFile(c);
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(o.toString(2).getBytes("UTF-8"));
        }
    }

    /** Asks the provider for the account: returns a one-line summary, throws when it does not answer or refuses. */
    String check() throws Exception {
        if (isM3u()) {
            M3u.drop();
            return "Liste M3U lue : " + playlist().summary();
        }
        String s = get(null, null).trim();
        if (!s.startsWith("{")) throw new Exception("L'adresse ne répond pas comme un serveur IPTV");
        JSONObject u = new JSONObject(s).optJSONObject("user_info");
        if (u == null || !"1".equals(u.optString("auth"))) throw new Exception("Identifiant ou mot de passe refusé");
        String exp = u.optString("exp_date", "");
        String when = "sans date d'expiration";
        if (exp.matches("\\d+")) {
            when = "expire le " + new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.FRANCE)
                    .format(new java.util.Date(Long.parseLong(exp) * 1000L));
        }
        return "Compte " + u.optString("status", "").toLowerCase(java.util.Locale.ROOT) + ", " + when
                + ", " + u.optString("max_connections", "?") + " connexion(s)";
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    private String get(String action, String extra) throws Exception {
        String u = base + "/player_api.php?username=" + URLEncoder.encode(user, "UTF-8")
                + "&password=" + URLEncoder.encode(pass, "UTF-8")
                + (action == null ? "" : "&action=" + action) + (extra == null ? "" : "&" + extra);
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setRequestProperty("User-Agent", UA);
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        try {
            return new String(readAll(c.getInputStream()), "UTF-8");
        } finally {
            c.disconnect();
        }
    }

    /** Value of "name=" in a query-like extra string (everything after it), "" when absent. */
    private static String param(String extra, String name) {
        if (extra == null) return "";
        int i = extra.indexOf(name + "=");
        return i < 0 ? "" : extra.substring(i + name.length() + 1);
    }

    JSONArray array(String action, String extra) throws Exception {
        if (isM3u()) {
            M3u p = playlist();
            switch (action) {
                case "get_live_categories": return p.categories(M3u.LIVE);
                case "get_vod_categories": return p.categories(M3u.VOD);
                case "get_series_categories": return p.categories(M3u.SERIES);
                case "get_live_streams": return p.streams(M3u.LIVE, param(extra, "category_id"));
                case "get_vod_streams": return p.streams(M3u.VOD, param(extra, "category_id"));
                case "get_series": return p.streams(M3u.SERIES, param(extra, "category_id"));
                default: return new JSONArray();
            }
        }
        String s = get(action, extra).trim();
        if (!s.startsWith("[")) return new JSONArray();
        return new JSONArray(s);
    }

    JSONObject object(String action, String extra) throws Exception {
        if (isM3u()) {
            switch (action) {
                case "get_vod_info": return playlist().vodInfo(param(extra, "vod_id"));
                case "get_series_info": return playlist().seriesInfo(param(extra, "series_id"));
                default: return new JSONObject().put("epg_listings", new JSONArray()); // no guide from a playlist
            }
        }
        return new JSONObject(get(action, extra));
    }

    private String direct(String id) {
        try {
            M3u.Item it = playlist().byId(id);
            if (it != null) return it.url;
        } catch (Exception ignored) {
        }
        return "";
    }

    String liveUrl(String id) {
        if (isM3u()) return direct(id);
        return base + "/live/" + user + "/" + pass + "/" + id + ".m3u8";
    }

    String movieUrl(String id, String ext) {
        if (isM3u()) return direct(id);
        return base + "/movie/" + user + "/" + pass + "/" + id + "." + (ext == null || ext.isEmpty() ? "mp4" : ext);
    }

    String episodeUrl(String id, String ext) {
        if (isM3u()) return direct(id);
        return base + "/series/" + user + "/" + pass + "/" + id + "." + (ext == null || ext.isEmpty() ? "mp4" : ext);
    }
}
