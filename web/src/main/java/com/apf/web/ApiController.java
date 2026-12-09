package com.apf.web;

import com.apf.parser.*;
import com.apf.policy.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private Ledger ledger() { return SessionFilter.current(); }

    public record PayReq(String vpa, double amount, int hour, String category, boolean paid, boolean emergency) {}
    public record SmsReq(String sms) {}
    public record Settings(double budget, List<String> essentials, boolean emergency) {}

    private static final LocalTime EOD = LocalTime.of(23, 59);
    private LocalDateTime endOfToday() { return LocalDate.now().atTime(EOD); }

    private Category cat(PayReq r) {
        return r.category() == null || r.category().isBlank() ? Categorizer.categorize(r.vpa()) : Category.valueOf(r.category());
    }

    private Decision decide(PayReq r, Category c) {
        if (ledger().emergencyMode) return new Decision(0, FrictionLevel.NONE, List.of("Emergency mode is on - restrictions paused"));
        var now = LocalDate.now().atTime(r.hour(), 0);
        Decision d = RiskScorer.decide(new PaymentContext(r.amount(), c, r.hour(), ledger().recent(now), ledger().period(now), ledger().budget, ledger().isEssential(c)));
        return adapt(d, c, ledger().period(now) + r.amount() > ledger().budget);
    }

    /** Simple adaptation: if the user has proceeded through 4+ prompts of this level without ever cancelling, ease it by one step. */
    private Decision adapt(Decision d, Category c, boolean overBudget) {
        if (d.level() == FrictionLevel.NONE || ledger().isEssential(c) || overBudget) return d;
        long seen = 0, cancelled = 0;
        for (var e : ledger().entries) {
            if (e.why().equals("seeded") || !e.level().equals(d.level().name())) continue;
            seen++; if (!e.paid()) cancelled++;
        }
        if (seen < 4 || cancelled > 0) return d;
        List<String> why = new ArrayList<>(d.reasons());
        FrictionLevel lower = FrictionLevel.values()[d.level().ordinal() - 1];
        why.add("Eased from " + d.level() + ": you proceeded through " + seen + " similar prompts");
        return new Decision(d.score(), lower, why);
    }

    @PostMapping("/preview")
    public Map<String, Object> preview(@RequestBody PayReq r) {
        Category c = cat(r);
        Decision d = decide(r, c);
        return Map.of("score", d.score(), "level", d.level().name(), "reasons", d.reasons(), "category", c.name());
    }

    @PostMapping("/pay")
    public Map<String, Object> pay(@RequestBody PayReq r) {
        Category c = cat(r);
        Decision d = decide(r, c);
        boolean em = r.paid() && (r.emergency() || ledger().emergencyMode);
        ledger().add(LocalDate.now().atTime(r.hour(), 0), r.vpa(), c, r.amount(), em ? "EMERGENCY" : d.level().name(), r.paid(),
                em ? "Emergency - restrictions paused, not counted against budget" : d.explain(), em);
        return state();
    }

    @PostMapping("/parse")
    public Map<String, Object> parse(@RequestBody SmsReq r) {
        var p = SmsParser.parse(r.sms());
        if (p.isEmpty()) return Map.of("ok", false);
        var t = p.get();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", true); m.put("direction", t.direction().name()); m.put("amount", t.amount());
        m.put("merchant", t.merchant()); m.put("vpa", t.vpa()); m.put("category", t.category().name());
        return m;
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        var n = endOfToday();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("emergencyMode", ledger().emergencyMode); m.put("budget", ledger().budget); m.put("today", ledger().today(n)); m.put("week", ledger().week(n));
        m.put("used", ledger().period(n)); m.put("left", ledger().budget - ledger().period(n));
        m.put("essentials", ledger().essentials.stream().map(Enum::name).toList());
        List<Ledger.Entry> rev = new ArrayList<>(ledger().entries); Collections.reverse(rev);
        m.put("entries", rev);
        return m;
    }

    @PostMapping("/settings")
    public Map<String, Object> settings(@RequestBody Settings s) {
        if (s.budget() > 0) ledger().budget = s.budget();
        ledger().emergencyMode = s.emergency();
        ledger().essentials.clear();
        s.essentials().forEach(e -> ledger().essentials.add(Category.valueOf(e)));
        return state();
    }

    @PostMapping("/reset")
    public Map<String, Object> reset() { ledger().clear(); ledger().emergencyMode = false; return state(); }

    /** Preloads history for a demo scenario and returns the form values to fill in. */
    @PostMapping("/scenario/{n}")
    public Map<String, Object> scenario(@PathVariable int n) {
        ledger().clear(); ledger().budget = 6000; ledger().emergencyMode = false;
        LocalDateTime old = LocalDate.now().minusDays(10).atTime(12, 0);
        LocalDate today = LocalDate.now();
        String vpa; double amt; int hour;
        switch (n) {
            case 0 -> {
                ledger().add(old, "shopping-history@x", Category.SHOPPING, 3800, "NONE", true, "seeded", false);
                ledger().add(today.atTime(22, 0), "swiggy@icici", Category.FOOD, 320, "NONE", true, "seeded", false);
                ledger().add(today.atTime(22, 0), "zomato@hdfcbank", Category.FOOD, 280, "NONE", true, "seeded", false);
                vpa = "swiggy@icici"; amt = 650; hour = 23;
            }
            case 1 -> {
                ledger().add(old, "shopping-history@x", Category.SHOPPING, 5900, "NONE", true, "seeded", false);
                vpa = "landlord@okaxis"; amt = 7500; hour = 10;
            }
            default -> {
                ledger().add(old, "shopping-history@x", Category.SHOPPING, 5000, "NONE", true, "seeded", false);
                for (int i = 0; i < 4; i++) ledger().add(today.atTime(10 + i, 0), "meesho@ybl", Category.SHOPPING, 99, "NONE", true, "seeded", false);
                vpa = "meesho@ybl"; amt = 199; hour = 15;
            }
        }
        return Map.of("vpa", vpa, "amount", amt, "hour", hour, "state", state());
    }

    /** Simulation results (synthetic users) for the Insights chart. */
    @GetMapping("/simulation")
    public List<double[]> simulation() throws IOException {
        List<double[]> rows = new ArrayList<>();
        try (var r = new BufferedReader(new InputStreamReader(getClass().getResourceAsStream("/simulation_results.csv"), StandardCharsets.UTF_8))) {
            r.readLine();
            String l;
            while ((l = r.readLine()) != null) rows.add(Arrays.stream(l.split(",")).mapToDouble(Double::parseDouble).toArray());
        }
        return rows;
    }
}
