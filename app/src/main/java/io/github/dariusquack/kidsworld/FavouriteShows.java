package io.github.dariusquack.kidsworld;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Adult-only, manually curated links. Separate from child restrictions and app visibility. */
public final class FavouriteShows {
    static final String ABC = "au.net.abc.iview", NINE = "au.com.ninenow.ctv";
    public static final class Show {
        final String title, pkg, link, art;
        Show(String title, String pkg, String link, String art) {
            this.title = title; this.pkg = pkg; this.link = link; this.art = art;
        }
    }
    static synchronized List<Show> load(Context context) {
        String saved = context.getSharedPreferences("adult_home", 0).getString("favourite_shows", null);
        List<Show> shows = new ArrayList<>();
        if (saved == null) {
            shows.add(new Show("Elementary", ABC, "iview://show/elementary", "asset:elementary.jpg"));
            shows.add(new Show("LEGO Masters", NINE, "https://www.9now.com.au/lego-masters", "asset:lego.jpg"));
            shows.add(new Show("Spicks and Specks", ABC, "iview://show/spicks-and-specks", "asset:spicks.jpg"));
            shows.add(new Show("Stuff the British Stole", ABC, "iview://show/stuff-the-british-stole", "asset:stole.jpg"));
            shows.add(new Show("Portrait Artist of the Year Australia", ABC, "iview://show/portrait-artist-of-the-year", "asset:portrait.jpg"));
            return shows;
        }
        try {
            JSONArray array = new JSONArray(saved);
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                shows.add(new Show(item.getString("title"), item.getString("package"),
                        item.getString("link"), item.optString("art")));
            }
        } catch (org.json.JSONException ignored) { /* Preserve saved data; editor can repair it. */ }
        return shows;
    }
    static synchronized void save(Context context, List<Show> shows) {
        context.getSharedPreferences("adult_home", 0).edit().putString("favourite_shows", json(shows).toString()).apply();
    }
    private static JSONArray json(List<Show> shows) {
        JSONArray array = new JSONArray();
        try {
            for (Show show : shows) {
                JSONObject item = new JSONObject();
                item.put("title", show.title); item.put("package", show.pkg);
                item.put("link", show.link); item.put("art", show.art); array.put(item);
            }
        } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
        return array;
    }
    public static synchronized String remoteState(Context context) {
        return json(load(context)).toString();
    }
    public static synchronized String change(Context context, java.util.Map<String, String> values) {
        List<Show> shows = load(context);
        String revision = Integer.toString(json(shows).toString().hashCode());
        if (!revision.equals(values.get("revision"))) return "Favourites changed. Refresh the page and try again.";
        int index;
        try { index = Integer.parseInt(values.get("index")); }
        catch (Exception invalid) { return "Invalid favourite."; }
        String operation = values.get("operation");
        if ("save".equals(operation)) {
            if (index < -1 || index >= shows.size()) return "Favourite no longer exists.";
            if (index == -1 && shows.size() >= 20) return "You can save up to 20 favourites.";
            String title = value(values, "title"), pkg = value(values, "package"), link = value(values, "link"), art = value(values, "art");
            if (title.isEmpty() || title.length() > 100) return "Enter a show name (up to 100 characters).";
            if (pkg.length() > 200 || !pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+")) return "Choose an app or enter its package name.";
            android.net.Uri uri = android.net.Uri.parse(link);
            String scheme = uri.getScheme();
            if (link.length() > 1200 || uri.getHost() == null || !("https".equals(scheme) || "iview".equals(scheme) || "ninenow".equals(scheme))) return "Enter an HTTPS, iview or ninenow show link.";
            if (art.length() > 1600 || (!art.isEmpty() && !art.matches("asset:(elementary|lego|spicks|stole|portrait)\\.jpg")
                    && !("https".equals(android.net.Uri.parse(art).getScheme()) && android.net.Uri.parse(art).getHost() != null))) return "Artwork must be an HTTPS image URL, or left empty.";
            Show updated = new Show(title, pkg, link, art);
            if (index == -1) shows.add(updated); else shows.set(index, updated);
        } else {
            if (index < 0 || index >= shows.size()) return "Favourite no longer exists.";
            if ("remove".equals(operation)) shows.remove(index);
            else if ("left".equals(operation) || "right".equals(operation)) {
                int target = index + ("left".equals(operation) ? -1 : 1);
                if (target >= 0 && target < shows.size()) java.util.Collections.swap(shows, index, target);
            } else return "Unknown favourites action.";
        }
        save(context, shows);
        return null;
    }
    private static String value(java.util.Map<String, String> values, String key) {
        String value = values.get(key); return value == null ? "" : value.trim();
    }
}
