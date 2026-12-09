package com.apf.policy;

import com.apf.parser.Category;
import java.util.ArrayList;
import java.util.List;

/** Rule-based risk score in [0,1] and its mapping to a friction level. Essentials always get zero friction. */
public final class RiskScorer {
    private RiskScorer() {}

    public static Decision decide(PaymentContext c) {
        List<String> why = new ArrayList<>();
        if (c.essential()) {
            why.add("Essential category (" + c.category() + ") - no friction");
            return new Decision(0, FrictionLevel.NONE, why);
        }
        double s = 0;
        double share = c.amount() / Math.max(c.budget(), 1);
        double a = Math.min(0.35, share * 2.0);
        if (a >= 0.05) { s += a; why.add(String.format("Amount is %.0f%% of your budget", share * 100)); }

        double after = c.spentInPeriod() + c.amount();
        boolean over = after > c.budget();
        if (over) { s += 0.25; why.add(String.format("This puts you \u20B9%.0f over your budget", after - c.budget())); }
        else if (after > 0.8 * c.budget()) { s += 0.10; why.add("Budget would be over 80% used"); }

        if (c.hour() >= 23 || c.hour() < 5) { s += 0.25; why.add("Late-night payment"); }
        if (c.recentCount() >= 3) { s += 0.20; why.add(c.recentCount() + " payments in the last 24h"); }
        else if (c.recentCount() == 2) { s += 0.10; why.add("2 payments in the last 24h"); }

        if (c.category() == Category.FOOD || c.category() == Category.SHOPPING) { s += 0.10; why.add("Discretionary category (" + c.category() + ")"); }
        s = Math.min(1.0, s);
        if (why.isEmpty()) why.add("Low-risk payment");
        FrictionLevel lvl = levelFor(s);
        if (over && lvl.ordinal() < FrictionLevel.PAUSE.ordinal()) lvl = FrictionLevel.PAUSE; // never let an over-budget payment through silently
        return new Decision(s, lvl, why);
    }

    public static FrictionLevel levelFor(double score) {
        if (score < 0.20) return FrictionLevel.NONE;
        if (score < 0.40) return FrictionLevel.NUDGE;
        if (score < 0.60) return FrictionLevel.PAUSE;
        return FrictionLevel.REFLECT;
    }

    /** Risk bucket 0..3, used as the bandit's state. */
    public static int bucket(double score) { return levelFor(score).ordinal(); }
}
