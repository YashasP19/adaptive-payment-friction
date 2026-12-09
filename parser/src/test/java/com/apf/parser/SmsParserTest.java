package com.apf.parser;

import static org.junit.jupiter.api.Assertions.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;

class SmsParserTest {
    @Test
    void parsesWholeTestSet() throws IOException {
        int total = 0, ok = 0;
        List<String> failures = new ArrayList<>();
        try (var in = getClass().getResourceAsStream("/sms_testset.psv");
             var r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] p = line.split("\\|", -1);
                total++;
                var res = SmsParser.parse(p[0]);
                boolean good = res.isPresent()
                        && res.get().amount() == Double.parseDouble(p[1])
                        && res.get().direction().name().equals(p[2])
                        && res.get().merchant() != null && res.get().merchant().equalsIgnoreCase(p[3])
                        && Objects.equals(res.get().vpa(), p[4].isEmpty() ? null : p[4]);
                if (good) ok++; else failures.add(p[0] + " -> " + res);
            }
        }
        System.out.println("Parser accuracy: " + ok + "/" + total);
        assertTrue(failures.isEmpty(), "Failures:\n" + String.join("\n", failures));
        assertTrue(total >= 50);
    }

    @Test
    void ignoresNonPaymentText() {
        assertTrue(SmsParser.parse("Your OTP is 123456. Do not share.").isEmpty());
    }

    @Test
    void categorizes() {
        assertEquals(Category.FOOD, Categorizer.categorize("swiggy"));
        assertEquals(Category.ESSENTIALS, Categorizer.categorize("landlord"));
        assertEquals(Category.SHOPPING, Categorizer.categorize("amazon@apl"));
        assertEquals(Category.BILLS, Categorizer.categorize("bescom"));
        assertEquals(Category.OTHER, Categorizer.categorize("xyz"));
    }
}
