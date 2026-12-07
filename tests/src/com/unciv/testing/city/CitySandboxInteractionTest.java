package com.unciv.testing.city;

import com.unciv.app.desktop.UiGoldenTestRunner;
import org.junit.Test;

public class CitySandboxInteractionTest {
    @Test
    public void garrisonSupplyActionsInCitySandbox() {
        UiGoldenTestRunner.main(new String[] { "--scenario=city-sandbox", "--capture-only" });
    }
}
