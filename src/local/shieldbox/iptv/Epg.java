package local.shieldbox.iptv;

import android.graphics.Color;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** TV guide data: the provider's full per-channel table (get_simple_data_table, about 4 days back to 6 days ahead). */
final class Epg {
    static final class Prog {
        final long s, e; // epoch millis
        final String title, desc;
        final boolean archive;

        Prog(long s, long e, String title, String desc, boolean archive) {
            this.s = s;
            this.e = e;
            this.title = title;
            this.desc = desc;
            this.archive = archive;
        }
    }

    private static final class Entry {
        final long at = System.currentTimeMillis();
        final List<Prog> progs;

        Entry(List<Prog> p) {
            progs = p;
        }
    }

    private static final long TTL = 30 * 60 * 1000L;
    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();

    private Epg() {}

    /** Cached guide for a channel, or null when not loaded (or older than 30 minutes). */
    static List<Prog> cached(String streamId) {
        Entry e = CACHE.get(streamId);
        return e != null && System.currentTimeMillis() - e.at < TTL ? e.progs : null;
    }

    static void clear() {
        CACHE.clear();
    }

    /** Fetches a channel's guide (blocking). An empty list means the provider has no guide for it. */
    static List<Prog> load(Api api, String streamId) throws Exception {
        List<Prog> hit = cached(streamId);
        if (hit != null) return hit;
        List<Prog> out = new ArrayList<>();
        try {
            JSONObject o = api.object("get_simple_data_table", "stream_id=" + streamId);
            JSONArray a = o.optJSONArray("epg_listings");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject p = a.getJSONObject(i);
                    long s = p.optLong("start_timestamp") * 1000L;
                    long e = p.optLong("stop_timestamp") * 1000L;
                    if (e <= s) continue;
                    String has = p.optString("has_archive", "0");
                    out.add(new Prog(s, e, b64(p.optString("title")), b64(p.optString("description")), "1".equals(has)));
                }
            }
        } catch (org.json.JSONException ignored) {
            // some channels answer with an empty array instead of an object: no guide
        }
        List<Prog> clean = tidy(out);
        CACHE.put(streamId, new Entry(clean));
        return clean;
    }

    /**
     * The provider's tables overlap (ad-break segments, the same show cut in parts, a block plus its sub-segments).
     * Result: one gap-free, non-overlapping timeline. Same title touching or overlapping = one block;
     * a different title fully inside another is dropped; a partial overlap lets the later programme win.
     */
    static List<Prog> tidy(List<Prog> in) {
        List<Prog> src = new ArrayList<>(in);
        Collections.sort(src, (x, y) -> x.s != y.s ? Long.compare(x.s, y.s) : Long.compare(y.e, x.e));
        List<Prog> m = new ArrayList<>();
        for (Prog p : src) {
            if (!m.isEmpty()) {
                Prog q = m.get(m.size() - 1);
                if (q.title.equalsIgnoreCase(p.title) && p.s <= q.e) {
                    m.set(m.size() - 1, new Prog(q.s, Math.max(q.e, p.e), q.title,
                            p.desc.length() > q.desc.length() ? p.desc : q.desc, q.archive || p.archive));
                    continue;
                }
                if (p.s < q.e) {
                    if (p.e <= q.e) continue; // a segment inside the previous programme
                    m.remove(m.size() - 1);
                    if (p.s > q.s) m.add(new Prog(q.s, p.s, q.title, q.desc, q.archive));
                }
            }
            m.add(p);
        }
        return m;
    }

    private static String b64(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return new String(Base64.decode(s, Base64.DEFAULT), "UTF-8").trim();
        } catch (Exception e) {
            return s;
        }
    }

    // ---- channel naming ------------------------------------------------------------------------

    /** "FR| TF1 HD ???" -> "TF1". */
    static String shortName(String name) {
        String s = name.replaceFirst("^\\s*\\|?[A-Za-z]{2,5}\\|\\s*", "");
        String prev;
        do {
            prev = s;
            s = s.replaceFirst("(?i)\\s*(4K|UHD|FHD|HD|SD|LQ|VIP|\\?+|\\(.*\\))\\s*$", "");
        } while (!s.equals(prev));
        s = s.trim();
        return s.isEmpty() ? name : s;
    }

    static String initials(String name) {
        String s = shortName(name).toUpperCase();
        if (s.length() <= 4) return s;
        String[] w = s.split("\\s+");
        if (w.length > 1) {
            StringBuilder sb = new StringBuilder();
            for (String x : w) if (!x.isEmpty() && sb.length() < 3) sb.append(x.charAt(0));
            return sb.toString();
        }
        return s.substring(0, 3);
    }

    /** Stable muted colour per channel name. */
    static int color(String name) {
        int h = (int) ((Math.abs((long) shortName(name).hashCode()) * 137L) % 360); // 137: neighbouring names land far apart
        return Color.HSVToColor(new float[]{h, 0.50f, 0.60f});
    }

    // ---- program helpers -----------------------------------------------------------------------

    /** Index of the programme airing at the given time, or -1. */
    static int at(List<Prog> l, long t) {
        if (l == null) return -1;
        for (int i = 0; i < l.size(); i++) if (l.get(i).s <= t && t < l.get(i).e) return i;
        return -1;
    }
}
