package com.unciv.testing.suites

import org.junit.runner.RunWith

/** Все быстрые проверки чистого ядра и изолированных утилит, включая новые подпакеты. */
@RunWith(PackageTestSuite::class)
@TestPackages("com.unciv.testing.pure", "com.unciv.testing.unit")
class FastRegressionSuite
