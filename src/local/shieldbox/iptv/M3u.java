package local.shieldbox.iptv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * M3U / M3U8 playlist source. The playlist is parsed once (streamed, cached 15 min) and answered in the shape of the
 * Xtream API (categories, streams, series info), so the rest of the app does not know which kind of account it uses.
 * Ids are a hash of the stream URL, stable across reloads so favourites and watched episodes survive.
 */
final class M3u {
    static final int LIVE = 0, VOD = 1, SERIES = 2;

    static final class Item {
        String name, logo = "", group = "", tvgId = "", url, id, show = "", ext = "";
        int kind, season, ep;
    }

    private static final Pattern ATTR = Pattern.compile("([A-Za-z0-9_-]+)=\"([^\"]*)\"");
    private static final Pattern SXE = Pattern.compile("^(.*?)[\\s._-]*[Ss](\\d{1,2})\\s*[Ee](\\d{1,3})\\b[\\s._:-]*(.*)$");
    private static final long TTL = 15 * 60 * 1000L;

    private static String cachedUrl;
    private static long cachedAt;
    private static List<Item> cachedItems;
    private static Map<String, Item> byId;

    final List<Item> items;
    private final Map<String, Item> ids;

    private M3u(List<Item> items, Map<String, Item> ids) {
        this.items = items;
        this.ids = ids;
    }

    static synchronized void drop() {
        cachedUrl = null;
        cachedItems = null;
        byId = null;
    }

    static synchronized M3u get(String url) throws Exception {
        if (cachedItems != null && url.equals(cachedUrl) && System.currentTimeMillis() - cachedAt < TTL) {
            return new M3u(cachedItems, byId);
        }
        List<Item> l = download(url);
        Map<String, Item> m = new HashMap<>();
        for (Item it : l) m.put(it.id, it);
        cachedUrl = url;
        cachedAt = System.currentTimeMillis();
        cachedItems = l;
        byId = m;
        return new M3u(l, m);
    }

    private static List<Item> download(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestProperty("User-Agent", "okhttp/3.12.1");
        c.setConnectTimeout(15000);
        c.setReadTimeout(120000);
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("Le serveur répond HTTP " + code);
            List<Item> out = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"), 65536)) {
                String line = r.readLine();
                if (line == null || !line.trim().replace("﻿", "").startsWith("#EXTM3U")) {
                    throw new Exception("Ce n'est pas une liste M3U (pas de #EXTM3U)");
                }
                Item cur = null;
                while ((line = r.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    if (line.startsWith("#EXTINF")) {
                        cur = new Item();
                        Matcher m = ATTR.matcher(line);
                        while (m.find()) {
                            switch (m.group(1).toLowerCase(java.util.Locale.ROOT)) {
                                case "tvg-logo": cur.logo = m.group(2); break;
                                case "group-title": cur.group = m.group(2).trim(); break;
                                case "tvg-id": cur.tvgId = m.group(2); break;
                                default: break;
                            }
                        }
                        int comma = line.lastIndexOf(',');
                        cur.name = comma >= 0 ? line.substring(comma + 1).trim() : "";
                    } else if (line.startsWith("#EXTGRP:") && cur != null && cur.group.isEmpty()) {
                        cur.group = line.substring(8).trim();
                    } else if (!line.startsWith("#")) {
                        if (cur == null) continue;
                        cur.url = line;
                        if (cur.name.isEmpty()) cur.name = line;
                        if (cur.group.isEmpty()) cur.group = "Sans catégorie";
                        classify(cur);
                        cur.id = Integer.toString((cur.url.hashCode() & 0x7fffffff));
                        out.add(cur);
                        cur = null;
                    }
                }
            }
            if (out.isEmpty()) throw new Exception("La liste M3U est vide");
            return out;
        } finally {
            c.disconnect();
        }
    }

    private static void classify(Item it) {
        String u = it.url.toLowerCase(java.util.Locale.ROOT);
        String path = u.replaceAll("[?#].*$", "");
        int dot = path.lastIndexOf('.');
        it.ext = dot > path.lastIndexOf('/') && path.length() - dot <= 5 ? path.substring(dot + 1) : "";
        Matcher m = SXE.matcher(it.name);
        boolean looksSeries = m.matches();
        if (u.contains("/series/") || (looksSeries && !u.contains("/live/") && !it.ext.equals("m3u8") && !it.ext.equals("ts"))) {
            it.kind = SERIES;
            if (looksSeries) {
                it.show = m.group(1).trim();
                it.season = Integer.parseInt(m.group(2));
                it.ep = Integer.parseInt(m.group(3));
                if (!m.group(4).trim().isEmpty()) it.name = m.group(4).trim();
            } else {
                it.show = it.name;
                it.season = 1;
                it.ep = 1;
            }
            if (it.show.isEmpty()) it.show = it.name;
        } else if (u.contains("/movie/") || it.ext.equals("mp4") || it.ext.equals("mkv") || it.ext.equals("avi")) {
            it.kind = VOD;
        } else {
            it.kind = LIVE;
        }
    }

    static int kindOf(String type) {
        return type.equals("vod") ? VOD : type.equals("series") ? SERIES : LIVE;
    }

    /** "Xx films, Yy séries, Zz chaînes" for the test button. */
    String summary() {
        int[] n = new int[3];
        for (Item it : items) n[it.kind]++;
        java.util.Set<String> shows = new java.util.HashSet<>();
        for (Item it : items) if (it.kind == SERIES) shows.add(it.group + "|" + it.show);
        return n[LIVE] + " chaînes, " + n[VOD] + " films, " + shows.size() + " séries (" + n[SERIES] + " épisodes)";
    }

    Item byId(String id) {
        return ids.get(id);
    }

    private static String showId(Item it) {
        return Integer.toString(("show:" + it.group + "|" + it.show).hashCode() & 0x7fffffff);
    }

    // ---- Xtream-shaped answers ----------------------------------------------------------------

    JSONArray categories(int kind) throws Exception {
        LinkedHashMap<String, Boolean> seen = new LinkedHashMap<>();
        for (Item it : items) if (it.kind == kind) seen.put(it.group, true);
        JSONArray a = new JSONArray();
        for (String g : seen.keySet()) {
            a.put(new JSONObject().put("category_id", g).put("category_name", g));
        }
        return a;
    }

    /** Streams of a kind in one group (null / empty group = everything). Series are one row per show. */
    JSONArray streams(int kind, String group) throws Exception {
        JSONArray a = new JSONArray();
        LinkedHashMap<String, Boolean> shows = new LinkedHashMap<>();
        for (Item it : items) {
            if (it.kind != kind) continue;
            if (group != null && !group.isEmpty() && !it.group.equals(group)) continue;
            if (kind == SERIES) {
                if (shows.put(showId(it), true) != null) continue;
                a.put(new JSONObject().put("name", it.show).put("series_id", showId(it)).put("cover", it.logo)
                        .put("last_modified", "0").put("tmdb", ""));
            } else if (kind == VOD) {
                a.put(new JSONObject().put("name", it.name).put("stream_id", it.id).put("stream_icon", it.logo)
                        .put("container_extension", it.ext).put("added", "0").put("tmdb", ""));
            } else {
                a.put(new JSONObject().put("name", it.name).put("stream_id", it.id).put("stream_icon", it.logo)
                        .put("epg_channel_id", "").put("added", "0"));
            }
        }
        return a;
    }

    JSONObject vodInfo(String id) throws Exception {
        Item it = byId(id);
        JSONObject info = new JSONObject();
        if (it != null) info.put("movie_image", it.logo);
        JSONObject md = new JSONObject();
        if (it != null) md.put("container_extension", it.ext);
        return new JSONObject().put("info", info).put("movie_data", md);
    }

    JSONObject seriesInfo(String id) throws Exception {
        JSONObject seasons = new JSONObject();
        String cover = "";
        for (Item it : items) {
            if (it.kind != SERIES || !showId(it).equals(id)) continue;
            if (cover.isEmpty()) cover = it.logo;
            String key = Integer.toString(it.season);
            JSONArray arr = seasons.optJSONArray(key);
            if (arr == null) {
                arr = new JSONArray();
                seasons.put(key, arr);
            }
            arr.put(new JSONObject().put("season", it.season).put("episode_num", it.ep).put("title", it.name)
                    .put("id", it.id).put("container_extension", it.ext));
        }
        return new JSONObject().put("info", new JSONObject().put("cover", cover)).put("episodes", seasons);
    }
}
