package com.crucibleworks.earnings;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.*;
import java.net.*;

final class Api {
    static final String PREFS = "earnings";
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    static JSONObject cached(Context c) {
        String s = prefs(c).getString("json", null);
        if (s == null) return null;
        try { return new JSONObject(s); } catch (Exception e) { return null; }
    }

    /** Fetches fresh data from the backend. Throws on failure; keeps the last good copy. */
    static JSONObject fetch(Context c, boolean force) throws Exception {
        URL url = new URL(BuildConfig.BACKEND_URL + (force ? "?refresh=1" : ""));
        HttpURLConnection h = (HttpURLConnection) url.openConnection();
        h.setConnectTimeout(20000);
        h.setReadTimeout(45000); // Fly machine may be waking from auto-stop
        h.setRequestProperty("X-Api-Key", BuildConfig.API_KEY);
        h.setRequestProperty("Accept", "application/json");
        try {
            int code = h.getResponseCode();
            InputStream in = code >= 400 ? h.getErrorStream() : h.getInputStream();
            String body = read(in);
            if (code != 200) throw new IOException("HTTP " + code);
            JSONObject j = new JSONObject(body);
            if (!j.has("totals")) throw new IOException("bad response");
            prefs(c).edit().putString("json", body).putLong("fetched_at", System.currentTimeMillis()).remove("error").apply();
            return j;
        } finally { h.disconnect(); }
    }

    static void noteError(Context c, String msg) {
        prefs(c).edit().putString("error", msg).putLong("error_at", System.currentTimeMillis()).apply();
    }

    static String read(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        return b.toString("UTF-8");
    }
}
