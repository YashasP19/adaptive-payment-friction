package com.apf.policy;

public enum FrictionLevel {
    NONE(0.0), NUDGE(0.3), PAUSE(0.6), REFLECT(1.0);
    /** Relative annoyance cost to the user. */
    public final double annoyance;
    FrictionLevel(double a) { annoyance = a; }
}
