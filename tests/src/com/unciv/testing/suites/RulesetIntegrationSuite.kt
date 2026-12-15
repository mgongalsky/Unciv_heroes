package com.unciv.testing.suites

import com.unciv.testing.integration.ruleset.AntiCavalryRulesetTest
import com.unciv.testing.integration.ruleset.FlankingRulesetTest
import com.unciv.testing.integration.ruleset.MovementFormationRulesetTest
import com.unciv.testing.integration.ruleset.RangedShotRulesetTest
import com.unciv.testing.integration.ruleset.TroopFormationParametersTest
import com.unciv.testing.integration.ruleset.TroopSupportParametersTest
import com.unciv.testing.integration.serialization.TroopFormationSerializationTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Проверяет применение игровых правил к отрядам и сохранение их состояния в JSON. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    AntiCavalryRulesetTest::class,
    FlankingRulesetTest::class,
    MovementFormationRulesetTest::class,
    RangedShotRulesetTest::class,
    TroopFormationParametersTest::class,
    TroopSupportParametersTest::class,
    TroopFormationSerializationTest::class
)
class RulesetIntegrationSuite
