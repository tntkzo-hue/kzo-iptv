package local.shieldbox.iptv;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which categories are listed. Default = French + adult (the previous fixed behaviour).
 * Rule order: per-category override, then adult switch, then language list.
 */
final class Filters {
    private static final Pattern PREFIX = Pattern.compile("^\\|?([A-Za-z]{2,5})\\|");

    /** Set by the filter screen; MainActivity reloads its lists when it sees it. */
    static volatile boolean dirty;

    private Filters() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("filters", Context.MODE_PRIVATE);
    }

    static String langOf(String name) {
        Matcher m = PREFIX.matcher(name.trim());
        if (m.find()) return m.group(1).toUpperCase();
        String n = name.toUpperCase();
        if (n.matches(".*\\bFR\\b.*") || n.contains("FRAN")) return "FR";
        return "?";
    }

    static boolean isAdult(String name) {
        return name.toUpperCase().matches(".*(ADULT|XXX|18\\+).*");
    }

    static Set<String> langs(Context c) {
        Set<String> s = prefs(c).getStringSet("langs", null);
        if (s == null) {
            Set<String> d = new HashSet<>();
            d.add("FR");
            return d;
        }
        return new HashSet<>(s);
    }

    static void toggleLang(Context c, String lang) {
        Set<String> s = langs(c);
        if (!s.add(lang)) s.remove(lang);
        prefs(c).edit().putStringSet("langs", s).apply();
    }

    static boolean adultOn(Context c) {
        return prefs(c).getBoolean("adult", true);
    }

    static void setAdult(Context c, boolean on) {
        prefs(c).edit().putBoolean("adult", on).apply();
    }

    /** What the rules say without any per-category override. */
    static boolean byRules(Context c, String type, String name) {
        boolean adult = isAdult(name);
        if (adult && !adultOn(c)) return false;
        if (adult && !type.equals("series")) return true;
        return langs(c).contains(langOf(name));
    }

    static boolean visible(Context c, String type, String id, String name) {
        String k = type + ":" + id;
        if (prefs(c).getStringSet("show", new HashSet<String>()).contains(k)) return true;
        if (prefs(c).getStringSet("hide", new HashSet<String>()).contains(k)) return false;
        return byRules(c, type, name);
    }

    /** Flips a category; the override is dropped when it matches what the rules already give. */
    static boolean toggleCat(Context c, String type, String id, String name) {
        boolean now = !visible(c, type, id, name);
        String k = type + ":" + id;
        Set<String> show = new HashSet<>(prefs(c).getStringSet("show", new HashSet<String>()));
        Set<String> hide = new HashSet<>(prefs(c).getStringSet("hide", new HashSet<String>()));
        show.remove(k);
        hide.remove(k);
        if (now != byRules(c, type, name)) (now ? show : hide).add(k);
        prefs(c).edit().putStringSet("show", show).putStringSet("hide", hide).apply();
        return now;
    }

    static void reset(Context c) {
        prefs(c).edit().clear().apply();
    }

    static String langLabel(String l) {
        switch (l) {
            case "FR": return "FR · Français";
            case "EN": return "EN · Anglais";
            case "UK": return "UK · Royaume-Uni";
            case "US": return "US · États-Unis";
            case "ES": return "ES · Espagnol";
            case "DE": return "DE · Allemand";
            case "IT": return "IT · Italien";
            case "PT": return "PT · Portugais";
            case "NL": return "NL · Néerlandais";
            case "AR": return "AR · Arabe";
            case "BE": return "BE · Belgique";
            case "CA": return "CA · Canada";
            case "QC": return "QC · Québec";
            case "TR": return "TR · Turc";
            case "PL": return "PL · Polonais";
            case "?": return "Autres (sans code)";
            default: return l;
        }
    }
}
