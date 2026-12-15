package com.unciv.testing.suites

import org.junit.runner.RunWith

/** Быстрые проверки вне чистого ядра. Состав определяется по пакету при запуске. */
@RunWith(PackageTestSuite::class)
@TestPackages("com.unciv.testing.unit")
class UnitTestSuite
