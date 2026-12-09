package com.apf.policy;

import java.util.List;

/** A friction decision plus the reasons, so the UI can explain why a prompt appeared. */
public record Decision(double score, FrictionLevel level, List<String> reasons) {
    public String explain() {
        return level + " (risk " + String.format("%.2f", score) + "): " + String.join("; ", reasons);
    }
}
