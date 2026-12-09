package com.apf.policy;

import static org.junit.jupiter.api.Assertions.*;

import com.apf.parser.Category;
import org.junit.jupiter.api.Test;

class RiskScorerTest {
    @Test void essentialRentIsZeroFriction() {
        var d = RiskScorer.decide(new PaymentContext(7500, Category.ESSENTIALS, 10, 0, 5900, 6000, true));
        assertEquals(FrictionLevel.NONE, d.level());
    }
    @Test void lateNightFoodOrderIsReflect() {
        var d = RiskScorer.decide(new PaymentContext(650, Category.FOOD, 23, 2, 3800, 6000, false));
        assertEquals(FrictionLevel.REFLECT, d.level());
        assertTrue(d.reasons().stream().anyMatch(s -> s.contains("Late-night")));
    }
    @Test void repeatedSmallBuysGetPause() {
        var d = RiskScorer.decide(new PaymentContext(199, Category.SHOPPING, 15, 4, 5500, 6000, false));
        assertEquals(FrictionLevel.PAUSE, d.level());
    }
    @Test void smallDaytimeTravelIsNone() {
        var d = RiskScorer.decide(new PaymentContext(80, Category.TRAVEL, 14, 0, 500, 6000, false));
        assertEquals(FrictionLevel.NONE, d.level());
    }
    @Test void banditLearnsToAvoidAnnoyingArm() {
        var b = new FrictionBandit(0.0, 1);
        for (int i = 0; i < 20; i++) b.update(0, FrictionLevel.NONE, 0.0);
        for (int i = 0; i < 20; i++) b.update(0, FrictionLevel.REFLECT, -0.15);
        assertEquals(FrictionLevel.NONE, b.choose(0));
    }
}
