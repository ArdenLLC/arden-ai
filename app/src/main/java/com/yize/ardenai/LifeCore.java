package com.yize.ardenai;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Local life-tool calculations (v1.3.0): ledger, habit streaks, countdowns,
 * focus chart data. Pure Java, JVM-testable. Dates are "yyyy-MM-dd" strings.
 */
public final class LifeCore {
    private LifeCore() {}

    public static String dateKey(long millis) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                .format(new java.util.Date(millis));
    }

    /** Whole days from todayKey to targetKey (negative if past). NaN-safe: bad input -> Long.MIN_VALUE. */
    public static long daysUntil(String todayKey, String targetKey) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            fmt.setLenient(false);
            long a = fmt.parse(todayKey.trim()).getTime();
            long b = fmt.parse(targetKey.trim()).getTime();
            return Math.round((b - a) / 86400000.0);
        } catch (Exception e) {
            return Long.MIN_VALUE;
        }
    }

    public static String shiftDate(String key, int days) {
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
            Calendar c = Calendar.getInstance();
            c.setTime(fmt.parse(key.trim()));
            c.add(Calendar.DAY_OF_MONTH, days);
            return fmt.format(c.getTime());
        } catch (Exception e) {
            return key;
        }
    }

    // ------------------------------------------------------------ ledger
    public static final class LedgerEntry {
        public long id;
        public boolean income; // true=收入 false=支出
        public String category;
        public double amount;
        public String note;
        public String date;

        public LedgerEntry(long id, boolean income, String category,
                           double amount, String note, String date) {
            this.id = id;
            this.income = income;
            this.category = category == null || category.isEmpty() ? "其他" : category;
            this.amount = Math.abs(amount);
            this.note = note == null ? "" : note;
            this.date = date == null ? "" : date;
        }
    }

    /** Returns {totalIncome, totalExpense, balance}. */
    public static double[] ledgerTotals(List<LedgerEntry> entries) {
        double in = 0, out = 0;
        if (entries != null) {
            for (LedgerEntry e : entries) {
                if (e.income) in += e.amount; else out += e.amount;
            }
        }
        return new double[]{round2(in), round2(out), round2(in - out)};
    }

    /** Expense totals grouped by category, insertion order. */
    public static Map<String, Double> expenseByCategory(List<LedgerEntry> entries) {
        Map<String, Double> map = new LinkedHashMap<>();
        if (entries != null) {
            for (LedgerEntry e : entries) {
                if (!e.income) map.put(e.category, round2(map.getOrDefault(e.category, 0.0) + e.amount));
            }
        }
        return map;
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    // ------------------------------------------------------------ habits
    /**
     * Current streak in days. Counting back from today; if today is not yet
     * checked in, the streak ending yesterday still counts (not broken yet).
     */
    public static int habitStreak(Set<String> checkedDays, String todayKey) {
        if (checkedDays == null || checkedDays.isEmpty()) return 0;
        String cursor = todayKey;
        if (!checkedDays.contains(cursor)) {
            cursor = shiftDate(todayKey, -1);
            if (!checkedDays.contains(cursor)) return 0;
        }
        int streak = 0;
        while (checkedDays.contains(cursor)) {
            streak++;
            cursor = shiftDate(cursor, -1);
        }
        return streak;
    }

    /** Toggle a check-in day; returns true if now checked. */
    public static boolean toggleHabitDay(Set<String> checkedDays, String dayKey) {
        if (checkedDays.contains(dayKey)) { checkedDays.remove(dayKey); return false; }
        checkedDays.add(dayKey);
        return true;
    }

    // ------------------------------------------------------------ focus chart
    /**
     * Last N days of focus minutes ending today, oldest first.
     * focusByDay maps "yyyy-MM-dd" -> minutes. Returns parallel arrays via
     * a small holder: labels[i] is "MM-dd", values[i] minutes.
     */
    public static final class ChartData {
        public final List<String> labels = new ArrayList<>();
        public final List<Integer> values = new ArrayList<>();
        public int max = 0;
        public int total = 0;
    }

    public static ChartData focusChart(Map<String, Integer> focusByDay, String todayKey, int days) {
        ChartData d = new ChartData();
        for (int i = days - 1; i >= 0; i--) {
            String key = shiftDate(todayKey, -i);
            int v = focusByDay == null ? 0 : focusByDay.getOrDefault(key, 0);
            d.labels.add(key.length() >= 10 ? key.substring(5) : key);
            d.values.add(v);
            d.total += v;
            if (v > d.max) d.max = v;
        }
        return d;
    }

    public static Set<String> toSet(List<String> list) {
        return list == null ? new HashSet<>() : new HashSet<>(list);
    }
}
