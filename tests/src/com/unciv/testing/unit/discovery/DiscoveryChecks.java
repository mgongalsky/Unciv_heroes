package com.unciv.testing.unit.discovery;

import com.unciv.testing.pure.CityTestSuite;
import com.unciv.testing.suites.FastRegressionSuite;
import com.unciv.testing.suites.TestClassFilter;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Проверки отбора классов JUnit без привязки к языку и суффиксу имени. */
public class DiscoveryChecks {
    /** Класс с методами JUnit подходит и без суффикса Test. */
    @Test public void acceptsAnnotatedMethodsRegardlessOfClassName() {
        assertTrue(TestClassFilter.INSTANCE.accepts(DiscoveryChecks.class));
    }

    /** Вложенные наборы не должны запускать одни и те же тесты второй раз. */
    @Test public void excludesSuitesAndHelpers() {
        assertFalse(TestClassFilter.INSTANCE.accepts(CityTestSuite.class));
        assertFalse(TestClassFilter.INSTANCE.accepts(FastRegressionSuite.class));
        assertFalse(TestClassFilter.INSTANCE.accepts(TestClassFilter.class));
    }
}
