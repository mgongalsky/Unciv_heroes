package com.unciv.testing.suites

import com.unciv.testing.integration.mapunit.MapUnitCreateCharTest
import com.unciv.testing.integration.mapunit.MapUnitEndTurnUseCaseCharTest
import com.unciv.testing.integration.mapunit.MapUnitFoodCharTest
import com.unciv.testing.integration.mapunit.MapUnitGlobalSeamsCharTest
import com.unciv.testing.integration.mapunit.MapUnitSkillsCharTest
import com.unciv.testing.integration.mapunit.MapUnitStartTurnUseCaseCharTest
import com.unciv.testing.integration.mapunit.MapUnitVisitPlaceTest
import com.unciv.testing.integration.mapunit.WorkOnImprovementUseCaseCharTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Интеграционные проверки игрового юнита с подменой цивилизации и правил через Koin. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    MapUnitCreateCharTest::class,
    MapUnitFoodCharTest::class,
    MapUnitSkillsCharTest::class,
    MapUnitStartTurnUseCaseCharTest::class,
    MapUnitEndTurnUseCaseCharTest::class,
    MapUnitVisitPlaceTest::class,
    WorkOnImprovementUseCaseCharTest::class,
    MapUnitGlobalSeamsCharTest::class
)
class MapUnitIntegrationSuite
