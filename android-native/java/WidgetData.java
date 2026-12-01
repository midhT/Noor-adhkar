package com.noor.adhkar;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Reads the bundled quote and dua data (www/data/*.json, shipped inside the APK so the widgets work offline). */
final class WidgetData {
    private WidgetData() {}

    static String readAsset(Context c, String path) {
        try (InputStream in = c.getAssets().open(path)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** Today's quote: {text, author, source}; the index is (day-of-year - 1) % count, the same rule the app uses. */
    static String[] quoteToday(Context c) {
        try {
            JSONArray arr = new JSONObject(readAsset(c, "public/data/quotes.json")).getJSONArray("quotes");
            if (arr.length() == 0) return null;
            int day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR);
            JSONObject q = arr.getJSONObject((day - 1) % arr.length());
            return new String[]{q.optString("t"), q.optString("a"), q.optString("s")};
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The duas for "suhoor" or "iftar" chosen in the app (comma-separated ids). With no choice yet, the items
     * flagged default in duas.json are used. Each entry is {arabic, transliteration, english, source, grade}.
     */
    static List<String[]> duas(Context c, String when, String chosenIds) {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONObject(readAsset(c, "public/data/duas.json")).getJSONArray("duas");
            String ids = "," + (chosenIds == null ? "" : chosenIds) + ",";
            boolean hasChoice = chosenIds != null && !chosenIds.isEmpty();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject d = arr.getJSONObject(i);
                if (!when.equals(d.optString("when"))) continue;
                boolean pick = hasChoice ? ids.contains("," + d.optString("id") + ",") : d.optBoolean("default");
                if (pick) out.add(new String[]{d.optString("ar"), d.optString("tr"), d.optString("en"), d.optString("src"), d.optString("grade")});
            }
        } catch (Exception ignored) { }
        return out;
    }
}
