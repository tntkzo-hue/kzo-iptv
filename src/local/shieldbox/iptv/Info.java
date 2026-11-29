package local.shieldbox.iptv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** French synopsis and credits of a film or series from TMDB (language fr-FR). */
final class Info {
    String title = "";
    String tagline = "";
    String overview = "";
    String director = "";   // "Réalisation" for a film, "Création" for a series
    String directorLabel = "Réalisation";
    String cast = "";
    String genres = "";
    String facts = "";      // duration, seasons, rating

    /** @return null when TMDB does not know this id. */
    static Info fetch(Api api, String type, String tmdb) throws Exception {
        boolean tv = type.equals("series");
        JSONObject o = Dates.get(api, (tv ? "/tv/" : "/movie/") + tmdb + "?language=fr-FR&append_to_response=credits");
        if (o == null) return null;
        Info i = new Info();
        i.title = o.optString(tv ? "name" : "title", "");
        i.tagline = o.optString("tagline", "");
        i.overview = o.optString("overview", "");
        i.genres = names(o.optJSONArray("genres"), 4);

        JSONObject credits = o.optJSONObject("credits");
        if (credits != null) i.cast = names(credits.optJSONArray("cast"), 8);
        if (tv) {
            i.directorLabel = "Création";
            i.director = names(o.optJSONArray("created_by"), 3);
        } else if (credits != null) {
            JSONArray crew = credits.optJSONArray("crew");
            List<String> dirs = new ArrayList<>();
            for (int k = 0; crew != null && k < crew.length(); k++) {
                JSONObject c = crew.optJSONObject(k);
                if (c != null && "Director".equals(c.optString("job"))) dirs.add(c.optString("name"));
            }
            i.director = join(dirs, 3);
        }

        List<String> f = new ArrayList<>();
        if (tv) {
            int s = o.optInt("number_of_seasons");
            int e = o.optInt("number_of_episodes");
            if (s > 0) f.add(s + (s > 1 ? " saisons" : " saison"));
            if (e > 0) f.add(e + " épisodes");
        } else {
            int rt = o.optInt("runtime");
            if (rt > 0) f.add(rt / 60 + " h " + String.format(Locale.FRANCE, "%02d", rt % 60));
        }
        double v = o.optDouble("vote_average", 0);
        if (v > 0) f.add(String.format(Locale.FRANCE, "★ %.1f (TMDB)", v));
        i.facts = join(f, 5, "   ");
        return i;
    }

    private static String names(JSONArray a, int max) {
        List<String> l = new ArrayList<>();
        for (int k = 0; a != null && k < a.length() && l.size() < max; k++) {
            JSONObject o = a.optJSONObject(k);
            if (o != null && !o.optString("name").isEmpty()) l.add(o.optString("name"));
        }
        return join(l, max);
    }

    private static String join(List<String> l, int max) {
        return join(l, max, ", ");
    }

    private static String join(List<String> l, int max, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int k = 0; k < l.size() && k < max; k++) {
            if (k > 0) sb.append(sep);
            sb.append(l.get(k));
        }
        return sb.toString();
    }
}
