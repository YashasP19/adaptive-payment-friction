package com.apf.parser;

import java.util.LinkedHashMap;
import java.util.Map;

/** Keyword + merchant lookup. First matching category wins; fallback is OTHER. */
public final class Categorizer {
    private static final Map<Category, String[]> KEYWORDS = new LinkedHashMap<>();
    static {
        KEYWORDS.put(Category.ESSENTIALS, new String[]{"rent", "landlord", "pharmacy", "apollo", "medplus", "medic", "hospital", "clinic",
                "metro", "bmtc", "dmrc", "fuel", "petrol", "irctc", "grocery", "bigbasket", "dmart"});
        KEYWORDS.put(Category.BILLS, new String[]{"electric", "bescom", "airtel", "jio", "vodafone", "recharge", "broadband", "gas", "water", "insurance", "bill"});
        KEYWORDS.put(Category.FOOD, new String[]{"swiggy", "zomato", "dominos", "domino", "mcdonald", "kfc", "pizza", "burger", "cafe", "starbucks",
                "chai", "biryani", "restaurant", "bakery", "eatfit", "blinkit", "zepto"});
        KEYWORDS.put(Category.SHOPPING, new String[]{"amazon", "flipkart", "myntra", "ajio", "meesho", "nykaa", "decathlon", "croma", "store", "mart", "shop"});
        KEYWORDS.put(Category.TRAVEL, new String[]{"uber", "ola", "rapido", "redbus", "makemytrip", "goibibo", "indigo", "cab", "flight", "hotel", "oyo"});
    }

    private Categorizer() {}

    public static Category categorize(String merchantOrVpa) {
        if (merchantOrVpa == null) return Category.OTHER;
        String s = merchantOrVpa.toLowerCase();
        for (var e : KEYWORDS.entrySet())
            for (String k : e.getValue())
                if (s.contains(k)) return e.getKey();
        return Category.OTHER;
    }
}
