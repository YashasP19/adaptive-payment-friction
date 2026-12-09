package com.apf.parser;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regex-based parser for UPI SMS / notification text (English + a little Hinglish). */
public final class SmsParser {
    private static final Pattern AMOUNT = Pattern.compile("(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern VPA = Pattern.compile("([a-zA-Z0-9._\\-]+@[a-zA-Z]+)");
    private static final Pattern DEBIT = Pattern.compile("debited|debit hue|debit ho|\\bsent\\b|\\bpaid\\b|\\bspent\\b|withdrawn|bhej(?:a|e)|payment of", Pattern.CASE_INSENSITIVE);
    private static final Pattern CREDIT = Pattern.compile("credited|credit hue|credit ho|received|\\brecd\\b|mile|mila|refund", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAYEE = Pattern.compile(
            "(?:\\bto\\b|\\bat\\b|payee:?|\\bko\\b)\\s+(?!VPA\\b|A/c\\b|your\\b|a/c\\b)([A-Za-z][A-Za-z0-9&.'\\- ]*?)(?=\\s+(?:on|via|ref|upi|using|from|se|ke|bank)\\b|[.,;(]|\\s*$)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SENDER = Pattern.compile(
            "(?:\\bfrom\\b|\\bby\\b)\\s+(?!VPA\\b|A/c\\b|a/c\\b|your\\b)([A-Za-z][A-Za-z0-9&.'\\- ]*?)(?=\\s+(?:on|via|ref|upi|using)\\b|[.,;(]|\\s*$)", Pattern.CASE_INSENSITIVE);

    private SmsParser() {}

    public static Optional<ParsedTxn> parse(String text) {
        if (text == null) return Optional.empty();
        Matcher am = AMOUNT.matcher(text);
        if (!am.find()) return Optional.empty();
        double amount = Double.parseDouble(am.group(1).replace(",", ""));

        Direction dir = direction(text);
        if (dir == null) return Optional.empty();

        String vpa = null;
        Matcher vm = VPA.matcher(text);
        if (vm.find()) vpa = vm.group(1).toLowerCase();

        String merchant = null;
        Matcher pm = (dir == Direction.DEBIT ? PAYEE : SENDER).matcher(text);
        if (pm.find()) merchant = pm.group(1).trim();
        if (merchant == null && vpa != null) merchant = vpa.substring(0, vpa.indexOf('@'));

        Category cat = Categorizer.categorize(merchant != null ? merchant + " " + (vpa == null ? "" : vpa) : vpa);
        return Optional.of(new ParsedTxn(amount, dir, merchant, vpa, cat));
    }

    private static Direction direction(String text) {
        Matcher d = DEBIT.matcher(text), c = CREDIT.matcher(text);
        int di = d.find() ? d.start() : Integer.MAX_VALUE;
        int ci = c.find() ? c.start() : Integer.MAX_VALUE;
        if (di == Integer.MAX_VALUE && ci == Integer.MAX_VALUE) return null;
        return di <= ci ? Direction.DEBIT : Direction.CREDIT;
    }
}
