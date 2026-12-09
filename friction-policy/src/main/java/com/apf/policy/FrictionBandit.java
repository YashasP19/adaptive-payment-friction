package com.apf.policy;

import java.util.Random;

/**
 * Toy epsilon-greedy bandit. State = risk bucket, arm = friction level.
 * Starts with a small prior for the rule-based level, then learns from rewards
 * (simulated users only - not a real study).
 */
public final class FrictionBandit {
    private final double[][] q = new double[4][4];
    private final int[][] n = new int[4][4];
    private final double epsilon;
    private final Random rnd;

    public FrictionBandit(double epsilon, long seed) {
        this.epsilon = epsilon;
        this.rnd = new Random(seed);
        for (int b = 0; b < 4; b++) q[b][b] = 0.05; // prior: trust the rule-based level initially
    }

    public FrictionLevel choose(int bucket) {
        if (rnd.nextDouble() < epsilon) return FrictionLevel.values()[rnd.nextInt(4)];
        int best = 0;
        for (int a = 1; a < 4; a++) if (q[bucket][a] > q[bucket][best]) best = a;
        return FrictionLevel.values()[best];
    }

    public void update(int bucket, FrictionLevel level, double reward) {
        int a = level.ordinal();
        n[bucket][a]++;
        q[bucket][a] += (reward - q[bucket][a]) / n[bucket][a];
    }

    /** Reward: value of spend avoided on an impulsive cancel, minus annoyance, minus regret for cancelling a needed purchase. */
    public static double reward(FrictionLevel level, boolean cancelled, boolean impulsive, double amount, double budget) {
        double r = -0.15 * level.annoyance;
        double scaled = Math.min(1.0, amount / Math.max(budget * 0.05, 1));
        if (cancelled) r += impulsive ? 0.5 * scaled : -0.5 * scaled;
        return r;
    }
}
