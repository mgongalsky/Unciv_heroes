package com.unciv.testing.integration.support

import com.unciv.testing.manual.support.ManualRunRule
import org.junit.Assert.assertEquals
import org.junit.AssumptionViolatedException
import org.junit.Test
import org.junit.runner.Description
import org.junit.runners.model.Statement

/** Проверяет отбор ручных запусков JUnit без обращения к генераторам и файлам. */
class ManualRunRuleTest {
    private fun checkRun(rule: ManualRunRule, target: String?, expectedCalls: Int) {
        val key = "unciv.manual"
        val previous = System.getProperty(key)
        val description = Description.createTestDescription(javaClass, "generate")
        var calls = 0
        val operation = object : Statement() {
            override fun evaluate() { calls++ }
        }
        try {
            if (target == null) System.clearProperty(key) else System.setProperty(key, target)
            var skipped = false
            try {
                rule.apply(operation, description).evaluate()
            } catch (_: AssumptionViolatedException) {
                skipped = true
            }
            assertEquals(expectedCalls == 0, skipped)
            assertEquals(expectedCalls, calls)
        } finally {
            if (previous == null) System.clearProperty(key) else System.setProperty(key, previous)
        }
    }

    @Test fun wholeClassRequiresExplicitTarget() = checkRun(ManualRunRule(), null, 0)

    @Test fun matchingMethodInAnotherClassIsSkipped() =
        checkRun(ManualRunRule(), "other.Generator#generate", 0)

    @Test fun anotherMethodInSameClassIsSkipped() =
        checkRun(ManualRunRule("generate"), "${javaClass.name}#other", 0)

    @Test fun exactTargetRunsOnce() =
        checkRun(ManualRunRule("generate"), "${javaClass.name}#generate", 1)

    @Test fun ordinaryMethodsRunWithoutTarget() = checkRun(ManualRunRule("other"), null, 1)
}
