package com.unciv.testing.suites

import com.unciv.testing.integration.battle.*
import com.unciv.testing.integration.battle.simulation.BattleSimulationAIIntegrationTest
import com.unciv.testing.integration.battle.simulation.BattleSimulationDeterminismTest
import com.unciv.testing.integration.battle.simulation.BattleSimulationRunnerTest
import com.unciv.testing.integration.battle.simulation.MovementImmunitySimulationTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Проверяет боевой движок, расстановку, ИИ, команды, события, очередь ходов, прогнозы, сессии и короткие симуляции. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    AIBattleCharTest::class,
    AIBattlePolicyTest::class,
    AIBattleRetaliationPolicyTest::class,
    ActiveTroopDeathTurnTest::class,
    AntiCavalryPreviewIntegrationTest::class,
    BattleAttackPreviewTest::class,
    BattleEventCharTest::class,
    BattleManagerCharTest::class,
    BattleManagerCommandFacadeTest::class,
    BattleManagerPerformTurnCharTest::class,
    BattleManagerRealisticFieldCharTest::class,
    BattleRangedPreviewTest::class,
    BattleStartingPositionsTest::class,
    BattleStateIsolationTest::class,
    DirectIndirectShotIntegrationTest::class,
    FlankingIntegrationTest::class,
    FlankingPolicyTest::class,
    FormationCommandIntegrationTest::class,
    FormationRecoveryCommandTest::class,
    MoveAndShootIntegrationTest::class,
    PerformTurnCharTest::class,
    RangedCombatIntegrationTest::class,
    SimultaneousMeleeCommandTest::class,
    SmartInitiativeIntegrationTest::class,
    TroopSupportIntegrationTest::class,
    TurnQueueCharTest::class,
    TwoTierZoneOfControlIntegrationTest::class,
    BattleSessionIntegrationSuite::class,
    BattleSimulationAIIntegrationTest::class,
    BattleSimulationDeterminismTest::class,
    BattleSimulationRunnerTest::class,
    MovementImmunitySimulationTest::class
)
class BattleIntegrationSuite
