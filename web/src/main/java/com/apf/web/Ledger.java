package com.apf.web;

import com.apf.parser.Category;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Component;

/** In-memory payment log + settings for the single demo user. */
@Component
public class Ledger {
    public record Entry(String time, String vpa, Category category, double amount, String level, boolean paid, String why, boolean emergency) {}

    public double budget = 6000;
    public boolean emergencyMode = false;
    public final Set<Category> essentials = EnumSet.of(Category.ESSENTIALS, Category.BILLS);
    public final List<Entry> entries = new ArrayList<>();
    private final List<LocalDateTime> times = new ArrayList<>();

    public boolean isEssential(Category c) { return essentials.contains(c); }

    public void add(LocalDateTime t, String vpa, Category c, double amt, String level, boolean paid, String why, boolean emergency) {
        entries.add(new Entry(t.toString(), vpa, c, amt, level, paid, why, emergency));
        times.add(t);
    }

    public void clear() { entries.clear(); times.clear(); }

    private double sum(LocalDateTime from, LocalDateTime to) {
        double s = 0;
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i); var t = times.get(i);
            if (e.paid() && !e.emergency() && !isEssential(e.category()) && !t.isBefore(from) && !t.isAfter(to)) s += e.amount();
        }
        return s;
    }
    public double today(LocalDateTime n) { return sum(n.toLocalDate().atStartOfDay(), n); }
    public double week(LocalDateTime n) { return sum(n.minusDays(7), n); }
    public double period(LocalDateTime n) { return sum(n.minusDays(30), n); }

    public int recent(LocalDateTime n) {
        int c = 0;
        for (int i = 0; i < entries.size(); i++) {
            var e = entries.get(i); var t = times.get(i);
            if (e.paid() && !e.emergency() && !isEssential(e.category()) && !t.isBefore(n.minusHours(24)) && !t.isAfter(n)) c++;
        }
        return c;
    }
}
