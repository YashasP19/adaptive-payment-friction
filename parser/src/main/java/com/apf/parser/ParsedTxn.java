package com.apf.parser;

/** Result of parsing one UPI SMS/notification. merchant and vpa may be null. */
public record ParsedTxn(double amount, Direction direction, String merchant, String vpa, Category category) {}
