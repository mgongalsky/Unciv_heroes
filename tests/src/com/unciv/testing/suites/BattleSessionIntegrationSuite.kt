package com.unciv.testing.suites

import com.unciv.testing.integration.battle.session.BattleAvailableCommandsReaderTest
import com.unciv.testing.integration.battle.session.BattleManagerSessionEngineTest
import com.unciv.testing.integration.battle.session.BattleSessionSetupTest
import com.unciv.testing.integration.battle.session.BattleStateSnapshotReaderTest
import org.junit.runner.RunWith
import org.junit.runners.Suite

/** Проверяет создание боевых сессий, выполнение команд и чтение снимков состояния. */
@RunWith(Suite::class)
@Suite.SuiteClasses(
    BattleAvailableCommandsReaderTest::class,
    BattleManagerSessionEngineTest::class,
    BattleSessionSetupTest::class,
    BattleStateSnapshotReaderTest::class
)
class BattleSessionIntegrationSuite
