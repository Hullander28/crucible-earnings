package com.crucibleworks.earnings;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.*;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

public class EarningsWidget extends AppWidgetProvider {
    static final String ACTION_REFRESH = "com.crucibleworks.earnings.REFRESH";

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c, m, id));
        RefreshWorker.schedule(c);
        if (stale(c)) RefreshWorker.refreshNow(c, false);
    }

    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle opts) {
        m.updateAppWidget(id, build(c, m, id));
    }

    @Override public void onEnabled(Context c) { RefreshWorker.schedule(c); RefreshWorker.refreshNow(c, false); }

    @Override public void onDisabled(Context c) { RefreshWorker.cancel(c); }

    @Override public void onReceive(Context c, Intent i) {
        if (ACTION_REFRESH.equals(i.getAction())) {
            RefreshWorker.refreshNow(c, true);
            return;
        }
        super.onReceive(c, i);
    }

    static boolean stale(Context c) {
        return System.currentTimeMillis() - Api.prefs(c).getLong("fetched_at", 0) > 10 * 60 * 1000;
    }

    static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, EarningsWidget.class));
        for (int id : ids) m.updateAppWidget(id, build(c, m, id));
    }

    /** 0 = small, 1 = medium, 2 = large, from the launcher-reported size in dp. */
    static int sizeClass(AppWidgetManager m, int id, boolean portrait) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return 1;
        Bundle o = m.getAppWidgetOptions(id);
        int w = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH : AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
        int h = o.getInt(portrait ? AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT : AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        return sizeClass(w, h);
    }

    static int sizeClass(int w, int h) {
        if (w <= 0 || h <= 0) return 1;
        if (w < 240 || h < 100) return 0;
        if (h >= 250 && w >= 240) return 2;
        return 1;
    }

    static double earn(JSONObject totals, String k) {
        JSONObject t = totals == null ? null : totals.optJSONObject(k);
        return t == null ? 0 : t.optDouble("earnings", 0);
    }

    static String status(Context c) {
        long at = Api.prefs(c).getLong("fetched_at", 0);
        String err = Api.prefs(c).getString("error", null);
        if (at == 0) return err != null ? "can't reach server" : "loading…";
        String s = Fmt.ago(at);
        return err != null && Api.prefs(c).getLong("error_at", 0) > at ? s + " · offline" : s;
    }

    static RemoteViews build(Context c, AppWidgetManager m, int id) {
        boolean portrait = c.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT;
        return build(c, sizeClass(m, id, portrait), Api.cached(c));
    }

    static RemoteViews build(Context c, int size, JSONObject data) {
        JSONObject totals = data == null ? null : data.optJSONObject("totals");
        String dash = "--";
        RemoteViews rv;
        PendingIntent open = PendingIntent.getActivity(c, 0,
            new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent refresh = PendingIntent.getBroadcast(c, 1,
            new Intent(c, EarningsWidget.class).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (size == 0) {
            rv = new RemoteViews(c.getPackageName(), R.layout.widget_small);
            rv.setTextViewText(R.id.s_today, totals == null ? dash : Fmt.money(earn(totals, "today")));
            rv.setTextViewText(R.id.s_month, totals == null ? dash : Fmt.money(earn(totals, "thisMonth")));
            rv.setTextViewText(R.id.s_updated, status(c));
        } else if (size == 1) {
            rv = new RemoteViews(c.getPackageName(), R.layout.widget_medium);
            rv.setTextViewText(R.id.m_today, totals == null ? dash : Fmt.money(earn(totals, "today")));
            rv.setTextViewText(R.id.m_yesterday, totals == null ? dash : Fmt.money(earn(totals, "yesterday")));
            rv.setTextViewText(R.id.m_week, totals == null ? dash : Fmt.money(earn(totals, "last7Days")));
            rv.setTextViewText(R.id.m_month, totals == null ? dash : Fmt.money(earn(totals, "thisMonth")));
            rv.setTextViewText(R.id.m_updated, status(c));
            rv.setOnClickPendingIntent(R.id.m_refresh, refresh);
            games(rv, data, "m", 3);
        } else {
            rv = new RemoteViews(c.getPackageName(), R.layout.widget_large);
            rv.setTextViewText(R.id.l_today, totals == null ? dash : Fmt.money(earn(totals, "today")));
            rv.setTextViewText(R.id.l_month, totals == null ? dash : Fmt.money(earn(totals, "thisMonth")));
            rv.setTextViewText(R.id.l_yesterday, totals == null ? dash : Fmt.money(earn(totals, "yesterday")));
            rv.setTextViewText(R.id.l_week, totals == null ? dash : Fmt.money(earn(totals, "last7Days")));
            rv.setTextViewText(R.id.l_lastmonth, totals == null ? dash : Fmt.money(earn(totals, "lastMonth")));
            rv.setTextViewText(R.id.l_updated, status(c));
            rv.setOnClickPendingIntent(R.id.l_refresh, refresh);
            games(rv, data, "l", 6);
        }
        rv.setOnClickPendingIntent(R.id.widget_root, open);
        return rv;
    }

    static int rid(Context c, String name) { return c.getResources().getIdentifier(name, "id", c.getPackageName()); }

    static void games(RemoteViews rv, JSONObject data, String p, int n) {
        Context c = null;
        JSONArray apps = null;
        if (data != null) {
            JSONObject a = data.optJSONObject("apps");
            if (a != null) apps = a.optJSONArray("thisMonth");
        }
        // ids resolved by name through the RemoteViews package; use R directly via switch instead
        int[] rows = rows(p), names = names(p), vals = vals(p);
        int count = apps == null ? 0 : apps.length();
        for (int i = 0; i < n; i++) {
            if (i < count) {
                JSONObject g = apps.optJSONObject(i);
                rv.setViewVisibility(rows[i], View.VISIBLE);
                rv.setTextViewText(names[i], g.optString("app", "Unknown"));
                int imp = g.optInt("impressions", 0);
                rv.setTextViewText(vals[i], Fmt.money(g.optDouble("earnings", 0)) + "  ·  " + imp + (imp == 1 ? " imp" : " imps"));
            } else if (i == 0) {
                rv.setViewVisibility(rows[i], View.VISIBLE);
                rv.setTextViewText(names[i], data == null ? "Loading…" : "No ad earnings yet this month");
                rv.setTextViewText(vals[i], "");
            } else {
                rv.setViewVisibility(rows[i], View.INVISIBLE);
            }
        }
    }

    static int[] rows(String p) {
        return p.equals("m") ? new int[]{R.id.m_row1, R.id.m_row2, R.id.m_row3}
            : new int[]{R.id.l_row1, R.id.l_row2, R.id.l_row3, R.id.l_row4, R.id.l_row5, R.id.l_row6};
    }
    static int[] names(String p) {
        return p.equals("m") ? new int[]{R.id.m_name1, R.id.m_name2, R.id.m_name3}
            : new int[]{R.id.l_name1, R.id.l_name2, R.id.l_name3, R.id.l_name4, R.id.l_name5, R.id.l_name6};
    }
    static int[] vals(String p) {
        return p.equals("m") ? new int[]{R.id.m_val1, R.id.m_val2, R.id.m_val3}
            : new int[]{R.id.l_val1, R.id.l_val2, R.id.l_val3, R.id.l_val4, R.id.l_val5, R.id.l_val6};
    }
}
