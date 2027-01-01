package com.crucibleworks.earnings;

import java.text.NumberFormat;
import java.util.Locale;

final class Fmt {
    /** Money: 2 decimals normally; 4 decimals for tiny non-zero amounts so $0.0003 doesn't show as $0.00. */
    static String money(double v) {
        NumberFormat f = NumberFormat.getCurrencyInstance(Locale.US);
        if (v > 0 && v < 0.01) { f.setMinimumFractionDigits(4); f.setMaximumFractionDigits(4); }
        return f.format(v);
    }
    static String ago(long ts) {
        if (ts <= 0) return "";
        long sec = Math.max(0, (System.currentTimeMillis() - ts) / 1000);
        if (sec < 60) return "just now";
        if (sec < 3600) return (sec / 60) + " min ago";
        if (sec < 86400) return (sec / 3600) + " hr ago";
        long d = sec / 86400;
        return d + (d == 1 ? " day ago" : " days ago");
    }
}
