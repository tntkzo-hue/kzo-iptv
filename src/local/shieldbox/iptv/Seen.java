package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** Episodes already watched, stored as "seriesId:episodeId" in SharedPreferences. */
final class Seen {
    private static Set<String> cache;

    private Seen() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("seen", Context.MODE_PRIVATE);
    }

    private static synchronized Set<String> all(Context c) {
        if (cache == null) cache = new HashSet<>(prefs(c).getStringSet("eps", new HashSet<String>()));
        return cache;
    }

    static synchronized boolean has(Context c, String series, String episode) {
        return all(c).contains(series + ":" + episode);
    }

    static synchronized void mark(Context c, String series, String episode) {
        if (all(c).add(series + ":" + episode)) save(c);
    }

    /** Flips the flag; returns true when the episode is seen afterwards. */
    static synchronized boolean toggle(Context c, String series, String episode) {
        String k = series + ":" + episode;
        boolean now = all(c).add(k);
        if (!now) all(c).remove(k);
        save(c);
        return now;
    }

    private static void save(Context c) {
        prefs(c).edit().putStringSet("eps", new HashSet<>(cache)).apply();
    }
}
