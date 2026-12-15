package com.unciv.testing.suites

import com.unciv.testing.integration.migration.ArmyAntiCavalryMigrationTest
import com.unciv.testing.integration.migration.ArmyFlankingMigrationTest
import com.unciv.testing.integration.migration.ArmyMovementImmunityMigrationTest
import com.unciv.testing.integration.migration.ArmyRangedShotMigrationTest
import com.unciv.testing.integration.migration.ArmySupportMigrationTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Интеграционные проверки загрузки старых снимков армии с применением правил карты. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    ArmyAntiCavalryMigrationTest::class,
    ArmyFlankingMigrationTest::class,
    ArmyMovementImmunityMigrationTest::class,
    ArmyRangedShotMigrationTest::class,
    ArmySupportMigrationTest::class
)
class ArmyMigrationSuite
