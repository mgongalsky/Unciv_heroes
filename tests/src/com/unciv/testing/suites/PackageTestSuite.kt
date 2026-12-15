package com.unciv.testing.suites

import org.junit.Test
import org.junit.runners.Suite
import java.io.File
import java.lang.reflect.Modifier
import java.net.JarURLConnection

/** Корневые пакеты задаёт точка запуска. Подпакеты включаются автоматически. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
internal annotation class TestPackages(vararg val value: String)

/** Сохраняет стандартный запуск и фильтрацию JUnit 4, заменяя только перечень классов. */
class PackageTestSuite(suite: Class<*>) : Suite(suite, discoverTests(suite))

/** Наборы запускаются отдельно. Вспомогательные классы без тестовых методов пропускаем. */
internal object TestClassFilter {
    fun accepts(type: Class<*>): Boolean {
        if (type.isSynthetic || type.isAnonymousClass || type.isLocalClass ||
            Modifier.isAbstract(type.modifiers) || type.isAnnotationPresent(Suite.SuiteClasses::class.java) ||
            type.isAnnotationPresent(TestPackages::class.java)) return false
        // Учитываем тесты базового класса. Некорректную видимость метода диагностирует JUnit.
        return generateSequence(type) { it.superclass }.any { owner ->
            owner.declaredMethods.any { it.isAnnotationPresent(Test::class.java) }
        }
    }
}

private fun discoverTests(suite: Class<*>): Array<Class<*>> {
    val loader = suite.classLoader
    val packages = requireNotNull(suite.getAnnotation(TestPackages::class.java)).value
    require(packages.isNotEmpty()) { "Для ${suite.name} не заданы пакеты тестов" }
    val tests = sortedMapOf<String, Class<*>>()
    for (pkg in packages) {
        val prefix = pkg.replace('.', '/')
        val names = sortedSetOf<String>()
        // Один пакет может быть одновременно в каталогах компиляции Java и Kotlin.
        for (url in loader.getResources(prefix).asSequence()) {
            when (url.protocol) {
                "file" -> {
                    val root = File(url.toURI())
                    root.walkTopDown().onFail { _, error -> throw error }
                        .filter { it.isFile && it.extension == "class" }
                        .forEach { names.add(prefix + "/" + it.relativeTo(root).invariantSeparatorsPath) }
                }
                "jar" -> {
                    val connection = url.openConnection() as JarURLConnection
                    connection.useCaches = false
                    connection.jarFile.use { jar ->
                        jar.entries().asSequence().map { it.name }
                            .filter { it.startsWith("$prefix/") && it.endsWith(".class") }
                            .forEach { names.add(it) }
                    }
                }
                else -> error("Неподдерживаемый источник тестов $url")
            }
        }
        var found = false
        for (path in names) {
            val name = path.removeSuffix(".class").replace('/', '.')
            val type = Class.forName(name, false, loader)
            if (TestClassFilter.accepts(type)) {
                tests[name] = type
                found = true
            }
        }
        check(found) { "В пакете $pkg и его подпакетах не найдено тестов JUnit 4" }
    }
    return tests.values.toTypedArray()
}
