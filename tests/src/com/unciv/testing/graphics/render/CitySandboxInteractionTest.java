package com.unciv.testing.graphics.render;

import com.unciv.app.desktop.UiGoldenTestRunner;
import org.junit.Test;

/** Проверяет действия гарнизона и снабжения в городской песочнице без обновления эталонов. */
public class CitySandboxInteractionTest {
    @Test
    public void garrisonSupplyActionsInCitySandbox() {
        UiGoldenTestRunner.main(new String[] { "--scenario=city-sandbox", "--capture-only" });
    }
}
