package com.apf.policy.sim;

import com.apf.parser.Category;
import com.apf.policy.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Simulates synthetic users for 30 days under three conditions and writes
 * dataset/simulation_results.csv, dataset/synthetic_transactions.csv and docs/simulation_chart.png.
 * Simulated users only: results illustrate the idea, they are not evidence about real people.
 */
public final class SimulationRunner {
    static final int USERS = 40, DAYS = 30;
    static final double BUDGET = 6000;
    static final double[] CANCEL_IMPULSIVE = {0.00, 0.10, 0.25, 0.40};
    static final double[] CANCEL_NEEDED = {0.00, 0.01, 0.03, 0.06};

    record Txn(int day, int hour, Category cat, double amount, boolean impulsive) {}

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args.length > 0 ? args[0] : ".").normalize();
        String[] names = {"Tracking only", "Uniform friction", "Adaptive friction"};
        double[][] cum = new double[3][DAYS];
        double[] annoy = new double[3];
        int[] shown = new int[3];
        List<Txn> sample = null;

        FrictionBandit[] bandits = new FrictionBandit[USERS];
        for (int u = 0; u < USERS; u++) bandits[u] = new FrictionBandit(0.10, 1000 + u);

        for (int u = 0; u < USERS; u++) {
            List<Txn> txns = generate(new Random(42 + u));
            if (u == 0) sample = txns;
            for (int cond = 0; cond < 3; cond++) {
                Random rnd = new Random(7_000 + u); // same user randomness across conditions
                double spent = 0, daily[] = new double[DAYS];
                Deque<Integer> recentHours = new ArrayDeque<>();
                int recent = 0, lastDay = -1;
                for (Txn t : txns) {
                    if (t.day != lastDay) { recent = 0; lastDay = t.day; }
                    boolean essential = t.cat == Category.ESSENTIALS || t.cat == Category.BILLS;
                    PaymentContext ctx = new PaymentContext(t.amount, t.cat, t.hour, recent, spent, BUDGET, essential);
                    Decision d = RiskScorer.decide(ctx);
                    FrictionLevel level = switch (cond) {
                        case 0 -> FrictionLevel.NONE;
                        case 1 -> FrictionLevel.PAUSE;
                        default -> essential ? FrictionLevel.NONE : bandits[u].choose(RiskScorer.bucket(d.score()));
                    };
                    double p = (t.impulsive ? CANCEL_IMPULSIVE : CANCEL_NEEDED)[level.ordinal()];
                    boolean cancelled = rnd.nextDouble() < p;
                    if (level != FrictionLevel.NONE) { shown[cond]++; annoy[cond] += level.annoyance; }
                    if (cond == 2 && !essential)
                        bandits[u].update(RiskScorer.bucket(d.score()), level,
                                FrictionBandit.reward(level, cancelled, t.impulsive, t.amount, BUDGET));
                    if (!cancelled) { spent += t.amount; daily[t.day] += t.amount; if (!essential) recent++; }
                }
                double run = 0;
                for (int day = 0; day < DAYS; day++) { run += daily[day]; cum[cond][day] += run / USERS; }
            }
        }

        Files.createDirectories(root.resolve("dataset"));
        Files.createDirectories(root.resolve("docs"));
        try (PrintWriter w = new PrintWriter(root.resolve("dataset/simulation_results.csv").toFile())) {
            w.println("day,tracking_only,uniform_friction,adaptive_friction");
            for (int d = 0; d < DAYS; d++)
                w.printf("%d,%.2f,%.2f,%.2f%n", d + 1, cum[0][d], cum[1][d], cum[2][d]);
        }
        try (PrintWriter w = new PrintWriter(root.resolve("dataset/synthetic_transactions.csv").toFile())) {
            w.println("day,hour,category,amount,impulsive");
            for (Txn t : sample) w.printf("%d,%d,%s,%.2f,%b%n", t.day + 1, t.hour, t.cat, t.amount, t.impulsive);
        }
        drawChart(root.resolve("docs/simulation_chart.png").toFile(), names, cum);

        System.out.println("Average cumulative spend per user over " + DAYS + " days (simulated):");
        for (int c = 0; c < 3; c++)
            System.out.printf("  %-18s spend=%8.0f  prompts/user=%5.1f  annoyance/user=%6.1f%n",
                    names[c], cum[c][DAYS - 1], shown[c] / (double) USERS, annoy[c] / USERS);
    }

    static List<Txn> generate(Random r) {
        List<Txn> out = new ArrayList<>();
        out.add(new Txn(0, 10, Category.ESSENTIALS, 3000, false)); // rent share
        for (int day = 0; day < DAYS; day++) {
            int n = r.nextInt(5);
            for (int i = 0; i < n; i++) {
                double x = r.nextDouble();
                Category cat = x < 0.35 ? Category.FOOD : x < 0.55 ? Category.SHOPPING : x < 0.70 ? Category.TRAVEL
                        : x < 0.82 ? Category.BILLS : Category.ESSENTIALS;
                int hour = r.nextDouble() < 0.2 ? 23 + r.nextInt(2) - (r.nextBoolean() ? 24 : 0) : 8 + r.nextInt(14);
                hour = ((hour % 24) + 24) % 24;
                double base = switch (cat) { case FOOD -> 150; case SHOPPING -> 600; case TRAVEL -> 200; case BILLS -> 400; default -> 250; };
                double amount = Math.round(base * (0.4 + r.nextDouble() * 1.6));
                boolean late = hour >= 23 || hour < 5;
                double pImp = switch (cat) { case FOOD -> late ? 0.75 : 0.35; case SHOPPING -> late ? 0.65 : 0.45; case TRAVEL -> 0.2; default -> 0.0; };
                out.add(new Txn(day, hour, cat, amount, r.nextDouble() < pImp));
            }
        }
        return out;
    }

    static void drawChart(File f, String[] names, double[][] cum) throws IOException {
        int W = 900, H = 520, L = 80, R = 30, T = 60, B = 70;
        BufferedImage img = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE); g.fillRect(0, 0, W, H);
        double max = 0;
        for (double[] s : cum) for (double v : s) max = Math.max(max, v);
        max = Math.ceil(max / 1000) * 1000;
        g.setFont(new Font("SansSerif", Font.BOLD, 18)); g.setColor(Color.DARK_GRAY);
        g.drawString("Simulated cumulative spend per user (30 days, synthetic users)", L, 30);
        g.setFont(new Font("SansSerif", Font.PLAIN, 12));
        for (int i = 0; i <= 5; i++) {
            int y = H - B - (int) ((H - T - B) * i / 5.0);
            g.setColor(new Color(225, 225, 225)); g.drawLine(L, y, W - R, y);
            g.setColor(Color.DARK_GRAY); g.drawString(String.format("%.0f", max * i / 5), 20, y + 4);
        }
        for (int d = 0; d <= DAYS; d += 5) {
            int x = L + (int) ((W - L - R) * Math.max(d - 1, 0) / (DAYS - 1.0));
            g.drawString(String.valueOf(Math.max(d, 1)), x - 4, H - B + 18);
        }
        g.drawString("Day", W / 2, H - B + 40);
        g.drawString("INR", 20, T - 10);
        Color[] cols = {new Color(0x888888), new Color(0xE07B00), new Color(0x1A73E8)};
        for (int c = 0; c < 3; c++) {
            g.setColor(cols[c]); g.setStroke(new BasicStroke(3f));
            for (int d = 1; d < DAYS; d++) {
                int x1 = L + (int) ((W - L - R) * (d - 1) / (DAYS - 1.0)), x2 = L + (int) ((W - L - R) * d / (DAYS - 1.0));
                int y1 = H - B - (int) ((H - T - B) * cum[c][d - 1] / max), y2 = H - B - (int) ((H - T - B) * cum[c][d] / max);
                g.drawLine(x1, y1, x2, y2);
            }
            g.fillRect(L + c * 200, H - 22, 14, 14);
            g.setColor(Color.DARK_GRAY); g.drawString(names[c], L + c * 200 + 20, H - 10);
        }
        g.dispose();
        ImageIO.write(img, "png", f);
    }
}
