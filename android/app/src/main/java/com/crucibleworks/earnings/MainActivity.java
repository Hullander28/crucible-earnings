package com.crucibleworks.earnings;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
    static final String ACTION_DATA = "com.crucibleworks.earnings.DATA";
    LinearLayout root;
    TextView status;
    boolean busy = false;

    static void notifyData(Context c) { c.sendBroadcast(new Intent(ACTION_DATA).setPackage(c.getPackageName())); }

    final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { busy = false; render(); }
    };

    int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    GradientDrawable bg(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }

    TextView tv(String text, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0A0C12);
        sv.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(28), dp(18), dp(28));
        sv.addView(root);
        sv.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
            return insets;
        });
        setContentView(sv);
        RefreshWorker.schedule(this);
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(ACTION_DATA);
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(rx, f);
        render();
        if (EarningsWidget.stale(this)) refresh(false);
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(rx); } catch (Exception ignored) {}
    }

    void refresh(boolean force) {
        busy = true;
        if (status != null) status.setText("Refreshing…");
        RefreshWorker.refreshNow(this, force);
    }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(bg(0xFF151515, 20));
        l.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        l.setLayoutParams(lp);
        return l;
    }

    View stat(String label, JSONObject t, float valueSize) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(bg(0xFF1F1F1F, 14));
        l.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView lab = tv(label, 10, 0xFF9AA3B5, false);
        lab.setLetterSpacing(0.08f);
        l.addView(lab);
        l.addView(tv(t == null ? "--" : Fmt.money(t.optDouble("earnings", 0)), valueSize, Color.WHITE, true));
        if (t != null) {
            int imp = t.optInt("impressions", 0);
            l.addView(tv(imp + (imp == 1 ? " impression" : " impressions"), 11, 0xFF9AA3B5, false));
            l.addView(tv("eCPM " + Fmt.money(t.optDouble("ecpm", 0)), 11, 0xFF9AA3B5, false));
        }
        return l;
    }

    LinearLayout row2(View a, View b) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.rightMargin = dp(4);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp2.leftMargin = dp(4);
        r.addView(a, lp); r.addView(b, lp2);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.topMargin = dp(8);
        r.setLayoutParams(rp);
        return r;
    }

    void render() {
        root.removeAllViews();
        JSONObject d = Api.cached(this);
        JSONObject totals = d == null ? null : d.optJSONObject("totals");

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView brand = tv("CRUCIBLE WORKS", 11, 0xFFFF8A3D, true);
        brand.setLetterSpacing(0.12f);
        titles.addView(brand);
        titles.addView(tv("Ad Earnings", 26, Color.WHITE, true));
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView btn = tv("Refresh", 14, Color.WHITE, true);
        btn.setBackground(bg(0xFF2A2A2A, 14));
        btn.setPadding(dp(16), dp(10), dp(16), dp(10));
        btn.setOnClickListener(v -> refresh(true));
        head.addView(btn);
        root.addView(head);

        long at = Api.prefs(this).getLong("fetched_at", 0);
        String err = Api.prefs(this).getString("error", null);
        String s = at == 0 ? "No data yet" : "Updated " + Fmt.ago(at) + " · AdMob, US Eastern dates";
        if (err != null && Api.prefs(this).getLong("error_at", 0) > at) s += " · last refresh failed (" + err + ")";
        status = tv(busy ? "Refreshing…" : s, 12, 0xFF9AA3B5, false);
        status.setPadding(0, dp(4), 0, 0);
        root.addView(status);

        LinearLayout c1 = card();
        c1.addView(row2(stat("TODAY", totals == null ? null : totals.optJSONObject("today"), 30),
                        stat("THIS MONTH", totals == null ? null : totals.optJSONObject("thisMonth"), 30)));
        c1.addView(row2(stat("YESTERDAY", totals == null ? null : totals.optJSONObject("yesterday"), 22),
                        stat("LAST 7 DAYS", totals == null ? null : totals.optJSONObject("last7Days"), 22)));
        c1.addView(row2(stat("LAST MONTH", totals == null ? null : totals.optJSONObject("lastMonth"), 22),
                        new View(this)));
        root.addView(c1);

        JSONObject apps = d == null ? null : d.optJSONObject("apps");
        root.addView(gamesCard("Games today", apps == null ? null : apps.optJSONArray("today")));
        root.addView(gamesCard("Games yesterday", apps == null ? null : apps.optJSONArray("yesterday")));
        root.addView(gamesCard("Games this month", apps == null ? null : apps.optJSONArray("thisMonth")));

        JSONArray daily = d == null ? null : d.optJSONArray("daily");
        if (daily != null) {
            LinearLayout c = card();
            TextView h = tv("LAST 7 DAYS BY DAY", 11, 0xFF9AA3B5, true);
            h.setLetterSpacing(0.08f);
            c.addView(h);
            double max = 0;
            for (int i = 0; i < daily.length(); i++) max = Math.max(max, daily.optJSONObject(i).optDouble("earnings", 0));
            for (int i = 0; i < daily.length(); i++) {
                JSONObject day = daily.optJSONObject(i);
                LinearLayout r = new LinearLayout(this);
                r.setOrientation(LinearLayout.HORIZONTAL);
                r.setGravity(Gravity.CENTER_VERTICAL);
                r.setPadding(0, dp(6), 0, 0);
                TextView dt = tv(day.optString("date").substring(5), 13, 0xFFE6E9F0, false);
                r.addView(dt, new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
                FrameLayout track = new FrameLayout(this);
                double e = day.optDouble("earnings", 0);
                View bar = new View(this);
                bar.setBackground(bg(0xFFFF8A3D, 3));
                int w = max > 0 ? (int) Math.round(dp(180) * e / max) : 0;
                track.addView(bar, new FrameLayout.LayoutParams(Math.max(w, e > 0 ? dp(4) : 0), dp(8)));
                r.addView(track, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                r.addView(tv(Fmt.money(e), 13, Color.WHITE, true));
                c.addView(r);
            }
            root.addView(c);
        }

        TextView foot = tv("Estimated earnings from AdMob. Widgets refresh about every 30 minutes; tap ↻ on the widget to refresh now.", 11, 0xFF6F7788, false);
        foot.setPadding(dp(4), dp(16), dp(4), 0);
        root.addView(foot);
    }

    LinearLayout gamesCard(String title, JSONArray apps) {
        LinearLayout c = card();
        TextView h = tv(title.toUpperCase(), 11, 0xFF9AA3B5, true);
        h.setLetterSpacing(0.08f);
        c.addView(h);
        if (apps == null || apps.length() == 0) {
            TextView none = tv(apps == null ? "Loading…" : "No ad earnings", 14, 0xFF9AA3B5, false);
            none.setPadding(0, dp(8), 0, 0);
            c.addView(none);
            return c;
        }
        double total = 0;
        for (int i = 0; i < apps.length(); i++) total += apps.optJSONObject(i).optDouble("earnings", 0);
        for (int i = 0; i < apps.length(); i++) {
            JSONObject g = apps.optJSONObject(i);
            double e = g.optDouble("earnings", 0);
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.VERTICAL);
            line.setPadding(0, dp(10), 0, 0);
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            TextView name = tv(g.optString("app", "Unknown"), 15, 0xFFE6E9F0, false);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            top.addView(tv(Fmt.money(e), 15, Color.WHITE, true));
            line.addView(top);
            FrameLayout track = new FrameLayout(this);
            track.setBackground(bg(0xFF2A2A2A, 3));
            View bar = new View(this);
            bar.setBackground(bg(0xFFFF8A3D, 3));
            track.addView(bar, new FrameLayout.LayoutParams(0, dp(6)));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(6));
            tp.topMargin = dp(5);
            line.addView(track, tp);
            final double share = total > 0 ? e / total : 0;
            track.post(() -> {
                ViewGroup.LayoutParams p = bar.getLayoutParams();
                p.width = (int) Math.round(track.getWidth() * share);
                bar.setLayoutParams(p);
            });
            int imp = g.optInt("impressions", 0);
            line.addView(tv(imp + (imp == 1 ? " impression" : " impressions") + " · eCPM " + Fmt.money(g.optDouble("ecpm", 0)), 11, 0xFF9AA3B5, false));
            c.addView(line);
        }
        return c;
    }
}
