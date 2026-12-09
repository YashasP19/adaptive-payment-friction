package com.apf.policy;

import com.apf.parser.Category;

/**
 * @param amount          this payment (INR)
 * @param category        categorizer result
 * @param hour            hour of day 0-23
 * @param recentCount     discretionary payments in the last 24h
 * @param spentInPeriod   discretionary spend so far in the budget period
 * @param budget          discretionary budget for the period
 * @param essential       true if the user marked this category essential
 */
public record PaymentContext(double amount, Category category, int hour, int recentCount,
                             double spentInPeriod, double budget, boolean essential) {}
