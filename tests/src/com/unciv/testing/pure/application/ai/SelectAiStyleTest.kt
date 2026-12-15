package com.unciv.testing.pure.application.ai

import com.unciv.pure.application.ai.SelectAiStyle
import com.unciv.pure.domain.ai.AiPlayStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Профиль зависит от роли и назначения в конкретной партии. */
class SelectAiStyleTest {
    /** Стандартная партия не требует явной настройки стратегии. */
    @Test fun computerDefaultsToScout() {
        assertEquals(AiPlayStyle.SCOUT, SelectAiStyle.resolve(true, true))
    }

    /** Переопределение для сравнения не меняет следующий выбор по умолчанию. */
    @Test fun overrideIsLocal() {
        assertEquals(AiPlayStyle.EXPAND, SelectAiStyle.resolve(true, true, AiPlayStyle.EXPAND))
        assertEquals(AiPlayStyle.SCOUT, SelectAiStyle.resolve(true, true))
    }

    /** Даже явное назначение не передаёт управление человеком и особыми сторонами. */
    @Test fun excludedRolesStayOutsideStrategy() {
        for (style in listOf(null, AiPlayStyle.SCOUT, AiPlayStyle.EXPAND)) {
            assertNull(SelectAiStyle.resolve(false, true, style))
            assertNull(SelectAiStyle.resolve(true, false, style))
            assertNull(SelectAiStyle.resolve(false, false, style))
        }
    }
}
