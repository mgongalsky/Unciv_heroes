package com.unciv.testing.manual.support

import org.junit.Assume
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * Разрешает ручной запуск через параметр JVM -Dunciv.manual=полное.ИмяКласса#метод.
 * Без списка методов защищает весь класс. Проверка выполняется до @Before.
 */
class ManualRunRule(private vararg val methods: String) : TestRule {
    override fun apply(base: Statement, description: Description): Statement {
        val method = description.methodName
        if (methods.isNotEmpty() && methods.none { it == method }) return base
        val target = "${description.className}#$method"
        return object : Statement() {
            override fun evaluate() {
                Assume.assumeTrue(
                    "Для ручного запуска укажите -Dunciv.manual=$target",
                    !method.isNullOrBlank() && target == System.getProperty("unciv.manual")
                )
                base.evaluate()
            }
        }
    }
}
