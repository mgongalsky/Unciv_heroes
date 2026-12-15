package com.unciv.testing.suites

import com.unciv.testing.integration.army.ArcherAttackTest
import com.unciv.testing.integration.army.ArcherRangedStrengthTest
import com.unciv.testing.integration.army.ArmyInfoCharTest
import com.unciv.testing.integration.army.ArmyInfoContainsTest
import com.unciv.testing.integration.army.ArmyInfoFinishBattleTest
import com.unciv.testing.integration.army.CalculateArmyFoodMaintenanceUseCaseCharTest
import com.unciv.testing.integration.army.FillArmyCharTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Проверяет работу ArmyInfo с игровыми правилами, цивилизацией и боевым движком. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    ArmyInfoCharTest::class,
    ArmyInfoContainsTest::class,
    ArmyInfoFinishBattleTest::class,
    FillArmyCharTest::class,
    CalculateArmyFoodMaintenanceUseCaseCharTest::class,
    ArcherRangedStrengthTest::class,
    ArcherAttackTest::class
)
class ArmyIntegrationSuite
