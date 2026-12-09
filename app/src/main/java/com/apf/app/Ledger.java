package com.apf.app;

import com.apf.parser.Category;
import com.apf.policy.FrictionLevel;
import java.time.*;
import java.util.*;

/** In-memory payment log + settings. No persistence by design (prototype). */
final class Ledger {
    record Entry(LocalDateTime time, String vpa, Category category, double amount, FrictionLevel level, boolean paid, String why) {}

    double budget = 6000;
    final Set<Category> essentials = EnumSet.of(Category.ESSENTIALS, Category.BILLS);
    final List<Entry> entries = new ArrayList<>();

    boolean isEssential(Category c) { return essentials.contains(c); }

    private double discretionarySince(LocalDateTime from, LocalDateTime to) {
        return entries.stream().filter(e -> e.paid() && !isEssential(e.category())
                && !e.time().isBefore(from) && !e.time().isAfter(to)).mapToDouble(Entry::amount).sum();
    }

    double spentToday(LocalDateTime now) { return discretionarySince(now.toLocalDate().atStartOfDay(), now); }
    double spentWeek(LocalDateTime now) { return discretionarySince(now.minusDays(7), now); }
    double spentPeriod(LocalDateTime now) { return discretionarySince(now.minusDays(30), now); }
    double budgetLeft(LocalDateTime now) { return budget - spentPeriod(now); }

    int recentCount(LocalDateTime now) {
        return (int) entries.stream().filter(e -> e.paid() && !isEssential(e.category())
                && !e.time().isBefore(now.minusHours(24)) && !e.time().isAfter(now)).count();
    }
}
