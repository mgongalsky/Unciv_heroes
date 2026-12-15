package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.BattleWorldOutcomeHandler
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.battle.NeutralCityBattleSession
import com.unciv.logic.city.CityInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapUnit
import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.testing.city.CityTestFixture
import com.unciv.testing.integration.support.FakeCivilizationInfo
import org.junit.Assert.*
import org.junit.Test

/** Фиксирует последствия столкновений на мировой карте до объединения боевых путей. */
class WorldBattleTest {
    /** Два знакомых воюющих участника с соседними героями и разной численностью армий. */
    private fun withHeroes(check: (MapUnit, MapUnit) -> Unit) {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val rome = fixture.civilization
            rome.playerType = PlayerType.AI
            game.turnPhase = TurnPhase.ACTIVE
            val greece = FakeCivilizationInfo().apply {
                civName = "Greece"
                nation = fixture.ruleset.nations.getValue(civName)
                gameInfo = game
                playerType = PlayerType.AI
                tech.techsResearched.addAll(rome.tech.techsResearched)
            }
            game.civilizations.add(greece)
            greece.setTransients()
            // Знакомство уже состоялось до боя. Обнаружение соседа не должно запускать обучение.
            for ((owner, enemy) in listOf(rome to greece, greece to rome)) {
                owner.diplomacy[enemy.civName] =
                        com.unciv.logic.civilization.diplomacy.DiplomacyManager(
                            owner, enemy.civName
                        ).apply {
                            diplomaticStatus =
                                    com.unciv.logic.civilization.diplomacy.DiplomaticStatus.War
                        }
            }
            val attacker = requireNotNull(rome.placeUnitNearTile(Vector2.Zero, "Warrior"))
            val defender = requireNotNull(greece.placeUnitNearTile(Vector2(1f, 0f), "Warrior"))
            attacker.army = ArmyInfo(rome, 2).apply { addUnits("Spearman", 50) }
            defender.army = ArmyInfo(greece, 2).apply { addUnits("Spearman", 1) }
            assertEquals(1, attacker.currentTile.aerialDistanceTo(defender.currentTile))
            assertTrue(rome.isAtWarWith(greece))
            check(attacker, defender)
        }
    }

    /** Вход ИИ решает дуэль тактическими отрядами. Здоровье на карте больше не служит шкалой боя. */
    @Test
    fun automatedDuelUsesTroopsAndConsumesOneAttack() {
        withHeroes { attacker, defender ->
            val origin = attacker.currentTile
            val target = defender.currentTile
            val attacks = attacker.attacksThisTurn
            val memories = attacker.attacksSinceTurnStart.size
            val attackerHealth = attacker.health
            val defenderHealth = defender.health
            val first = MapUnitCombatant(attacker)
            val second = MapUnitCombatant(defender)
            Battle.attack(first, second)
            assertEquals(attackerHealth, attacker.health)
            assertEquals(defenderHealth, defender.health)
            assertTrue(defender.army.getAllTroops().all { it == null })
            assertFalse(defender in defender.civInfo.getCivUnits())
            val survivors = attacker.army.getTroopAt(0)!!.currentAmount
            assertTrue(survivors in 1..50)
            assertSame(attacker, origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertEquals(attacks + 1, attacker.attacksThisTurn)
            assertEquals(memories + 1, attacker.attacksSinceTurnStart.size)
            assertEquals(target.position, attacker.attacksSinceTurnStart.last())
            assertEquals(0f, attacker.currentMovement, 0f)
            Battle.attack(first, second)
            assertEquals(survivors, attacker.army.getTroopAt(0)!!.currentAmount)
            assertEquals(attacks + 1, attacker.attacksThisTurn)
            assertEquals(memories + 1, attacker.attacksSinceTurnStart.size)
        }
    }

    /** Взаимное уничтожение завершает жизнь обоих героев и не затрагивает занявшего клетку преемника. */
    @Test
    fun mutualDefeatRemovesBothHeroes() {
        withHeroes { attacker, defender ->
            val origin = attacker.currentTile
            val target = defender.currentTile
            val owner = attacker.civInfo
            assertTrue(attacker in owner.getCivUnits())
            assertTrue(defender in defender.civInfo.getCivUnits())
            val outcome = BattleWorldOutcomeHandler(
                MapUnitCombatant(attacker),
                MapUnitCombatant(defender)
            )
            outcome.apply(null)
            assertTrue(attacker.isDestroyed)
            assertTrue(defender.isDestroyed)
            assertEquals(0f, attacker.currentMovement, 0f)
            assertEquals(0f, defender.currentMovement, 0f)
            assertNull(origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertFalse(attacker in owner.getCivUnits())
            assertFalse(defender in defender.civInfo.getCivUnits())
            val replacement = requireNotNull(owner.placeUnitNearTile(origin.position, "Warrior"))
            assertSame(replacement, origin.militaryUnit)
            outcome.apply(null)
            assertSame(replacement, origin.militaryUnit)
            assertTrue(replacement in owner.getCivUnits())
            assertFalse(replacement.isDestroyed)
        }
    }

    /** Лимит первого действия останавливает тактику до определения победителя и передачи города. */
    @Test
    fun tacticalTurnLimitLeavesBothSidesInPlay() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val city = CityInfo().apply {
                state.ownership = CityOwnership.Neutral
                location = Vector2(4f, 0f)
                tiles.add(location)
                garrisonInfo = ArmyInfo(null, 2).apply { addUnits("Spearman", 10) }
                bindNeutralWorld(fixture.game)
                fixture.game.cityRegistry.register(this)
                setTransients()
            }
            val hero = requireNotNull(fixture.civilization.placeUnitNearTile(Vector2(3f, 0f), "Warrior"))
            hero.army = ArmyInfo(fixture.civilization, 2).apply { addUnits("Spearman", 10) }
            val origin = hero.currentTile
            val movement = hero.currentMovement
            val attacks = hero.attacksThisTurn
            val session = NeutralCityBattleSession.create(hero, city, seed = 42L)
            val result = session.runAutomated(maxTurns = 1)
            assertEquals(BattleTermination.MAX_TURNS, result.termination)
            assertEquals(1, result.turns)
            assertNull(result.winnerIsAttacker)
            assertTrue(session.manager.isBattleOn())
            assertSame(hero, origin.militaryUnit)
            assertTrue(hero in fixture.civilization.getCivUnits())
            assertNull(city.ownerOrNull)
            assertNull(city.getCenterTile().militaryUnit)
            assertTrue(city.garrisonInfo.getTroopAt(0)!!.currentAmount > 0)
            assertTrue(hero.army.getTroopAt(0)!!.currentAmount > 0)
            assertEquals(movement, hero.currentMovement, 0f)
            assertEquals(attacks, hero.attacksThisTurn)
        }
    }

    /** Повторное завершение дуэли и закрытие экрана не списывают вторую атаку. */
    @Test
    fun tacticalDuelAppliesVictoryOnlyOnce() {
        withHeroes { attacker, defender ->
            val origin = attacker.currentTile
            val target = defender.currentTile
            val attacks = attacker.attacksThisTurn
            val memories = attacker.attacksSinceTurnStart.size
            val session = com.unciv.logic.battle.WorldBattleSession.create(
                MapUnitCombatant(attacker), MapUnitCombatant(defender), seed = 42L
            )
            assertSame(attacker.army, session.manager.getAttackerArmy())
            assertSame(defender.army, session.manager.getDefenderArmy())
            val result = session.resolveAutomated(maxTurns = 200)
            assertEquals(BattleTermination.VICTORY, result.termination)
            assertEquals(true, result.winnerIsAttacker)
            val survivors = attacker.army.getTroopAt(0)!!.currentAmount
            assertTrue(survivors in 1..50)
            assertTrue(defender.army.getAllTroops().all { it == null })
            assertFalse(session.finish(result.termination))
            session.consumeWorldAttack()
            assertSame(attacker, origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertFalse(defender in defender.civInfo.getCivUnits())
            assertEquals(survivors, attacker.army.getTroopAt(0)!!.currentAmount)
            assertEquals(attacks + 1, attacker.attacksThisTurn)
            assertEquals(memories + 1, attacker.attacksSinceTurnStart.size)
            assertEquals(target.position, attacker.attacksSinceTurnStart.last())
            assertEquals(0f, attacker.currentMovement, 0f)
        }
    }

    /** ИИ сравнивает живые армии. Слабая сторона сохраняет ход, сильная вступает в бой. */
    @Test
    fun automationChoosesDuelByArmyStrength() {
        withHeroes { strong, weak ->
            strong.civInfo.updateViewableTiles()
            weak.civInfo.updateViewableTiles()
            val movement = weak.currentMovement
            val attacks = weak.attacksThisTurn
            assertTrue(strong.currentTile in weak.civInfo.viewableTiles)
            assertTrue(weak.currentTile in strong.civInfo.viewableTiles)
            assertFalse(
                com.unciv.logic.battle.WorldBattleThreat.shouldAttack(
                    weak,
                    strong.currentTile
                )
            )
            assertFalse(
                com.unciv.logic.automation.unit.BattleHelper.tryAttackNearbyEnemy(
                    weak,
                    stayOnTile = true
                )
            )
            assertEquals(movement, weak.currentMovement, 0f)
            assertEquals(attacks, weak.attacksThisTurn)
            assertEquals(1, weak.army.getTroopAt(0)!!.currentAmount)
            assertTrue(
                com.unciv.logic.battle.WorldBattleThreat.shouldAttack(
                    strong,
                    weak.currentTile
                )
            )
            assertTrue(
                com.unciv.logic.automation.unit.BattleHelper.tryAttackNearbyEnemy(
                    strong,
                    stayOnTile = true
                )
            )
            assertFalse(weak in weak.civInfo.getCivUnits())
            assertEquals(0f, strong.currentMovement, 0f)
        }
    }

    /** Герой подходит к слабому гарнизону без расхода атаки, а перед сильным сохраняет движение. */
    @Test
    fun cityApproachDependsOnGarrisonAndStopsOutsideCenter() {
        val previousInput = com.badlogic.gdx.Gdx.input
        com.badlogic.gdx.Gdx.input = com.badlogic.gdx.backends.headless.mock.input.MockInput()
        try {
            withHeroes { hero, defender ->
                val owner = defender.civInfo
                val founder = MapUnit().apply {
                    civInfo = owner
                    this.owner = owner.civName
                    army.setTransients(owner, this)
                }
                val city = CityInfo(owner, Vector2(-2f, 0f), founder)
                val center = city.getCenterTile()
                city.garrisonInfo = ArmyInfo(owner, 2).apply { addUnits("Spearman", 100) }
                hero.civInfo.updateViewableTiles()
                val origin = hero.currentTile
                val movement = hero.currentMovement
                val attacks = hero.attacksThisTurn
                assertEquals(2, origin.aerialDistanceTo(center))
                assertTrue(center in hero.civInfo.viewableTiles)
                assertFalse(com.unciv.logic.battle.CityCombatant(city).canAttack())
                assertFalse(
                    com.unciv.logic.automation.unit.UnitAutomation.tryHeadTowardsEnemyCity(
                        hero
                    )
                )
                assertSame(origin, hero.currentTile)
                assertEquals(movement, hero.currentMovement, 0f)
                city.garrisonInfo = ArmyInfo(owner, 2).apply { addUnits("Spearman", 1) }
                assertTrue(
                    com.unciv.logic.automation.unit.UnitAutomation.tryHeadTowardsEnemyCity(
                        hero
                    )
                )
                assertEquals(1, hero.currentTile.aerialDistanceTo(center))
                assertTrue(hero.currentMovement < movement)
                assertEquals(attacks, hero.attacksThisTurn)
                assertSame(owner, city.ownerOrNull)
                assertEquals(1, city.garrisonInfo.getTroopAt(0)!!.currentAmount)
            }
        } finally {
            com.badlogic.gdx.Gdx.input = previousInput
        }
    }

    /** Прямой вызов не позволяет начать тактическую дуэль через одну клетку. */
    @Test
    fun distantDuelDoesNotConsumeMovementOrTroops() {
        withHeroes { hero, defender ->
            val enemy =
                    requireNotNull(defender.civInfo.placeUnitNearTile(Vector2(-2f, 0f), "Warrior"))
            enemy.army = ArmyInfo(defender.civInfo, 2).apply { addUnits("Spearman", 1) }
            hero.civInfo.updateViewableTiles()
            val origin = hero.currentTile
            val target = enemy.currentTile
            assertEquals(2, origin.aerialDistanceTo(target))
            assertTrue(target in hero.civInfo.viewableTiles)
            val movement = hero.currentMovement
            val attacks = hero.attacksThisTurn
            Battle.attack(MapUnitCombatant(hero), MapUnitCombatant(enemy))
            assertSame(hero, origin.militaryUnit)
            assertSame(enemy, target.militaryUnit)
            assertEquals(movement, hero.currentMovement, 0f)
            assertEquals(attacks, hero.attacksThisTurn)
            assertEquals(50, hero.army.getTroopAt(0)!!.currentAmount)
            assertEquals(1, enemy.army.getTroopAt(0)!!.currentAmount)
        }
    }

    /** Восстановление снимает прежние специальные режимы и сохраняет обычное действие и армию. */
    @Test
    fun restoringLegacyActionsPreservesArmyAndMovement() {
        CityTestFixture().use { fixture ->
            val hero =
                    requireNotNull(fixture.civilization.placeUnitNearTile(Vector2.Zero, "Warrior"))
            hero.army = ArmyInfo(fixture.civilization, 4).apply {
                addUnits("Archer", 7)
                addUnits("Spearman", 11)
            }
            val troops = hero.army.getAllTroops().filterNotNull()
                .map { Triple(it.id, it.unitName, it.currentAmount) }
            assertEquals(2, troops.size)
            val origin = hero.currentTile
            val movement = hero.currentMovement
            val attacks = hero.attacksThisTurn
            val obsolete = listOf(
                com.unciv.models.UnitActionType.Paradrop, com.unciv.models.UnitActionType.AirSweep,
                com.unciv.models.UnitActionType.SetUp
            )
            for (mode in obsolete) {
                hero.action = mode.value
                hero.setTransients(fixture.ruleset)
                assertNull(mode.name, hero.action)
                assertSame(origin, hero.currentTile)
                assertSame(hero, origin.militaryUnit)
                assertEquals(movement, hero.currentMovement, 0f)
                assertEquals(attacks, hero.attacksThisTurn)
                assertEquals(
                    troops,
                    hero.army.getAllTroops().filterNotNull()
                        .map { Triple(it.id, it.unitName, it.currentAmount) })
            }
            hero.action = com.unciv.models.UnitActionType.Explore.value
            hero.setTransients(fixture.ruleset)
            assertTrue(hero.isExploring())
        }
    }

    /** Старое значение действия не позволяет перескочить за пределы маршрута текущего хода. */
    @Test
    fun legacyParadropCannotBypassMovementRange() {
        CityTestFixture().use { fixture ->
            val hero =
                    requireNotNull(fixture.civilization.placeUnitNearTile(Vector2.Zero, "Warrior"))
            hero.currentMovement = 1f
            val origin = hero.currentTile
            val destination = fixture.game.tileMap[4, 0]
            val attacks = hero.attacksThisTurn
            val reachable = hero.movement.getReachableTilesInCurrentTurn().toSet()
            assertFalse(destination in reachable)
            hero.action = com.unciv.models.UnitActionType.Paradrop.value
            assertEquals(reachable, hero.movement.getReachableTilesInCurrentTurn().toSet())
            hero.movement.moveToTile(destination)
            assertSame(origin, hero.currentTile)
            assertSame(hero, origin.militaryUnit)
            assertNull(destination.militaryUnit)
            assertEquals(1f, hero.currentMovement, 0f)
            assertEquals(attacks, hero.attacksThisTurn)
        }
    }

    /** Переподключение возвращает тактику только сторонам боя. Повтор начала и хода не списывает вторую атаку. */
    @Test(timeout = 60000)
    fun networkBattleResumesWithoutRepeatingWorldAttack() = withHeroes { attacker, defender ->
        attacker.civInfo.playerType = PlayerType.Human
        defender.civInfo.playerType = PlayerType.Human
        val game = attacker.civInfo.gameInfo
        val room = com.unciv.logic.multiplayer.ScenarioGameSession(game)
        val position = defender.currentTile.position
        val start = com.unciv.scenario.protocol.ScenarioRequest(
            1, 1, 0,
            com.unciv.scenario.protocol.ScenarioAction.Attack(
                attacker.id,
                com.unciv.scenario.protocol.ScenarioPoint(position.x.toInt(), position.y.toInt())
            )
        )
        val attacks = attacker.attacksThisTurn
        val reply = room.submit(attacker.owner, start)
        assertNull(reply.rejection)
        assertEquals(reply, room.submit(attacker.owner, start))
        assertEquals(attacks + 1, attacker.attacksThisTurn)
        assertNull(room.read(null).battle)
        assertNotNull(room.read(defender.owner).battle)
        val active = requireNotNull(room.read(attacker.owner).activePlayer)
        val waiting = if (active == attacker.owner) defender.owner else attacker.owner
        assertTrue(requireNotNull(room.read(waiting).battle).options.isEmpty())
        val before = room.read(active)
        assertEquals(before, room.read(active))
        val battle = requireNotNull(before.battle)
        val next = (before.cursor.lastReply?.sequence ?: 0L) + 1L
        val skip = battle.options.indexOfFirst { it.kind == "SKIP" }
        assertTrue(skip >= 0)
        val request = start.copy(
            sequence = next, expectedRevision = before.cursor.revision,
            action = com.unciv.scenario.protocol.ScenarioAction.Tactic(battle.currentTroop, skip)
        )
        val accepted = room.submit(active, request)
        assertNull(accepted.rejection)
        val after = room.read(active)
        assertEquals(1L, requireNotNull(after.battle).revision)
        assertEquals(accepted, room.submit(active, request))
        assertEquals(after, room.read(active))
        assertEquals(attacks + 1, attacker.attacksThisTurn)
    }

    /** Защитник ИИ отвечает сам. Повтор последнего запроса после победы не меняет карту и потери. */
    @Test(timeout = 60000)
    fun networkDuelAgainstAiAppliesFinalResultOnce() = withHeroes { attacker, defender ->
        attacker.civInfo.playerType = PlayerType.Human
        val game = attacker.civInfo.gameInfo
        val room = com.unciv.logic.multiplayer.ScenarioGameSession(game)
        val player = attacker.owner
        val target = defender.currentTile
        val attacks = attacker.attacksThisTurn
        val memories = attacker.attacksSinceTurnStart.size
        val start = com.unciv.scenario.protocol.ScenarioRequest(
            com.unciv.scenario.protocol.ScenarioProtocol.VERSION, 1, 0,
            com.unciv.scenario.protocol.ScenarioAction.Attack(
                attacker.id,
                com.unciv.scenario.protocol.ScenarioPoint(
                    target.position.x.toInt(),
                    target.position.y.toInt()
                )
            )
        )
        assertNull(room.submit(player, start).rejection)
        val initial = room.read(player)
        assertNotNull(initial.battle)
        val endTurn = start.copy(
            sequence = 2, expectedRevision = initial.cursor.revision,
            action = com.unciv.scenario.protocol.ScenarioAction.EndTurn
        )
        assertEquals(
            com.unciv.scenario.protocol.ScenarioRejection.INVALID_ACTION,
            room.submit(player, endTurn).rejection
        )
        assertEquals(initial.battle, room.read(player).battle)
        assertEquals(initial.cursor.revision, room.read(player).cursor.revision)
        var steps = 0
        while (true) {
            val view = room.read(player)
            val battle = view.battle ?: break
            assertTrue("Дуэль не завершилась за 40 решений человека", ++steps <= 40)
            assertEquals(player, view.activePlayer)
            val enemy =
                    requireNotNull(battle.troops.first { !it.attacker && it.amount > 0 }.position)
            val attack = battle.options.indexOfFirst { it.kind == "ATTACK" || it.kind == "SHOOT" }
            val option = if (attack >= 0) attack else battle.options.indices
                .filter { battle.options[it].kind == "MOVE" }
                .minByOrNull { index ->
                    val point = requireNotNull(battle.options[index].target)
                    com.unciv.logic.HexMath.getDistance(
                        Vector2(point.x.toFloat(), point.y.toFloat()),
                        Vector2(enemy.x.toFloat(), enemy.y.toFloat())
                    )
                } ?: battle.options.indexOfFirst { it.kind == "SKIP" }
            assertTrue(option >= 0)
            val request = start.copy(
                sequence = requireNotNull(view.cursor.lastReply).sequence + 1,
                expectedRevision = view.cursor.revision,
                action = com.unciv.scenario.protocol.ScenarioAction.Tactic(
                    battle.currentTroop,
                    option
                )
            )
            val reply = room.submit(player, request)
            assertNull(reply.rejection)
            val after = room.read(player)
            val survivors = attacker.army.getTroopAt(0)?.currentAmount
            assertEquals(reply, room.submit(player, request))
            assertEquals(after, room.read(player))
            assertEquals(survivors, attacker.army.getTroopAt(0)?.currentAmount)
        }
        assertTrue(steps > 0)
        assertTrue(defender.isDestroyed)
        assertNull(target.militaryUnit)
        assertFalse(attacker.isDestroyed)
        assertTrue(requireNotNull(attacker.army.getTroopAt(0)).currentAmount in 1..50)
        assertEquals(attacks + 1, attacker.attacksThisTurn)
        assertEquals(memories + 1, attacker.attacksSinceTurnStart.size)
        assertEquals(0f, attacker.currentMovement, 0f)
    }

    /** Слабый герой проходит с расстояния двух клеток на соседнюю с городом. Проверяем состояние до любого приказа на бой. */
    private fun withCityApproach(
        humanApproaches: Boolean,
        check: (MapUnit, MapUnit, CityInfo, FakeCivilizationInfo) -> Unit
    ) {
        val previousInput = com.badlogic.gdx.Gdx.input
        com.badlogic.gdx.Gdx.input = com.badlogic.gdx.backends.headless.mock.input.MockInput()
        try {
            withHeroes { strong, weak ->
                val owner = strong.civInfo
                val human = (if (humanApproaches) weak.civInfo else owner) as FakeCivilizationInfo
                val founder = MapUnit().apply {
                    civInfo = strong.civInfo
                    this.owner = strong.civInfo.civName
                    army.setTransients(strong.civInfo, this)
                }
                val city = CityInfo(owner, Vector2(0f, 1f), founder)
                city.garrisonInfo = ArmyInfo(owner, 2).apply { addUnits("Spearman", 100) }
                human.playerType = PlayerType.Human
                val origin = weak.currentTile
                val center = city.getCenterTile()
                val step = owner.gameInfo.tileMap[1, 1]
                assertEquals(2, origin.aerialDistanceTo(center))
                assertEquals(1, step.aerialDistanceTo(center))
                val attacks = weak.attacksThisTurn
                weak.civInfo.updateViewableTiles()
                weak.movement.moveToTile(step)
                owner.updateViewableTiles()
                weak.civInfo.updateViewableTiles()
                println("Подход ${weak.owner} #${weak.id} ${origin.position} -> ${step.position}, город ${center.position}, защитник #${strong.id} ${strong.currentTile.position}")
                assertNull(origin.militaryUnit)
                assertSame(weak, step.militaryUnit)
                assertSame(step, weak.currentTile)
                assertTrue(weak in weak.civInfo.getCivUnits())
                assertFalse(weak.isDestroyed)
                assertEquals(attacks, weak.attacksThisTurn)
                assertEquals(1, weak.army.getTroopAt(0)!!.currentAmount)
                assertEquals(100, city.garrisonInfo.getTroopAt(0)!!.currentAmount)
                assertFalse(com.unciv.logic.battle.CityCombatant(city).canAttack())
                human.capturedNotifications.clear()
                check(strong, weak, city, human)
            }
        } finally {
            com.badlogic.gdx.Gdx.input = previousInput
        }
    }

    /** Проверяем последствия явного штурма сильного гарнизона отдельно от решения ИИ о выгодности атаки. */
    @Test
    fun aiHeroSurvivesApproachButLosesExplicitAssaultOnHumanCity() {
        withCityApproach(false) { strong, weak, city, human ->
            val step = weak.currentTile
            val center = city.getCenterTile()
            assertFalse(com.unciv.logic.battle.WorldBattleThreat.shouldAttack(weak, center))
            // Даём возможность атаковать независимо от стоимости предыдущего шага.
            weak.currentMovement = weak.getMaxMovement().toFloat()
            val attacks = weak.attacksThisTurn
            Battle.attack(MapUnitCombatant(weak), com.unciv.logic.battle.CityCombatant(city))
            println("Штурм #${weak.id} -> ${center.position}, удалён=${weak.isDestroyed}, уведомления=${human.capturedNotifications}")
            assertEquals(attacks + 1, weak.attacksThisTurn)
            assertTrue(weak.isDestroyed)
            assertNull(step.militaryUnit)
            assertFalse(weak in weak.civInfo.getCivUnits())
            assertSame(human, city.ownerOrNull)
            assertTrue(city.garrisonInfo.getTroopAt(0)!!.currentAmount > 0)
            assertSame(strong, strong.currentTile.militaryUnit)
            assertEquals(0, strong.attacksThisTurn)
        }
    }

    /** Герой переживает соседство с городом. Полевая армия выбирает подход и цель как при обычном ходе ИИ. */
    @Test
    fun humanHeroSurvivesCityAdjacencyUntilAiFieldArmyAttacks() {
        withCityApproach(true) { strong, weak, city, human ->
            val step = weak.currentTile
            weak.endTurn()
            assertFalse(weak.isDestroyed)
            assertSame(weak, step.militaryUnit)
            assertTrue(weak in human.getCivUnits())
            val origin = strong.currentTile
            val attacks = strong.attacksThisTurn
            val notificationsBefore = human.capturedNotifications.size
            val helper = com.unciv.logic.automation.unit.BattleHelper
            assertTrue(step in strong.civInfo.viewableTiles)
            assertTrue(helper.containsAttackableEnemy(step, MapUnitCombatant(strong)))
            val paths = strong.movement.getDistanceToTiles()
            val stationary = helper.getAttackableEnemies(strong, paths, stayOnTile = true)
            val approaches = helper.getAttackableEnemies(strong, paths)
                .filter { it.tileToAttack === step }.map { it.tileToAttackFrom }
            val trace =
                    "ИИ #${strong.id} ${origin.position} -> человек #${weak.id} ${step.position}, расстояние=${
                        origin.aerialDistanceTo(step)
                    }, кольцо=${
                        origin.getTilesInDistance(1).map { it.position }.toList()
                    }, с места=${stationary.any { it.tileToAttack === step }}, подходы=${approaches.map { it.position }}"
            println(trace)
            assertTrue(trace, approaches.isNotEmpty())
            assertTrue(trace, helper.tryAttackNearbyEnemy(strong))
            val messages = human.capturedNotifications.drop(notificationsBefore)
            println("Полевая атака #${strong.id} с ${strong.currentTile.position} -> #${weak.id} ${step.position}, удалён=${weak.isDestroyed}, уведомления=$messages")
            assertTrue(strong.currentTile in approaches)
            assertEquals(attacks + 1, strong.attacksThisTurn)
            assertEquals(step.position, strong.attacksSinceTurnStart.last())
            assertTrue(weak.isDestroyed)
            assertFalse(weak in human.getCivUnits())
            assertNull(step.militaryUnit)
            assertSame(strong, strong.currentTile.militaryUnit)
            assertEquals(100, city.garrisonInfo.getTroopAt(0)!!.currentAmount)
            assertFalse(city.attackedThisTurn)
        }
    }

    /** ИИ выбирает цель сам. До закрытия защиты расчёт не возвращается к следующему действию. */
    @Test(timeout = 60000)
    fun localHeroDefenseWaitsForClosureAndContinuesOnce() {
        withCityApproach(true) { strong, weak, _, human ->
            val game = human.gameInfo
            val tile = weak.currentTile
            val attacks = strong.attacksThisTurn
            val queue = java.util.concurrent.LinkedBlockingQueue<() -> Unit>()
            val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
            var close: ((Boolean) -> Unit)? = null
            var session: com.unciv.logic.battle.WorldBattleSession? = null
            val defense =
                    com.unciv.ui.worldscreen.LocalDefense({ queue.add(it) }) { attacker, defender, done ->
                        assertSame(strong, attacker.unit)
                        assertSame(weak, (defender as MapUnitCombatant).unit)
                        session =
                                com.unciv.logic.battle.WorldBattleSession.create(attacker, defender)
                                    .also { it.start() }
                        close = done
                    }
            try {
                val result = worker.submit<Boolean> {
                    defense.duringTurn(game) {
                        com.unciv.logic.automation.unit.BattleHelper.tryAttackNearbyEnemy(strong)
                    }
                }
                requireNotNull(queue.poll(10, java.util.concurrent.TimeUnit.SECONDS)).invoke()
                assertFalse(result.isDone)
                assertSame(weak, tile.militaryUnit)
                assertTrue(weak in human.getCivUnits())
                assertEquals(1, weak.army.getTroopAt(0)!!.currentAmount)
                assertEquals(attacks, strong.attacksThisTurn)
                assertTrue(requireNotNull(session).interrupt())
                assertFalse(result.isDone)
                requireNotNull(close).invoke(true)
                requireNotNull(close).invoke(true)
                assertTrue(result.get(10, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals(attacks + 1, strong.attacksThisTurn)
                assertEquals(0f, strong.currentMovement, 0f)
                assertSame(weak, tile.militaryUnit)
                assertFalse(weak.isDestroyed)
                assertTrue(queue.isEmpty())
            } finally {
                defense.dispose()
                worker.shutdownNow()
                worker.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }

    /** Штурм передаёт экрану живой гарнизон человека. Для проверки возврата тест доводит ту же сессию до победы защиты. */
    @Test(timeout = 60000)
    fun localCityDefenseReceivesGarrisonBeforeAnyLosses() {
        withCityApproach(false) { _, weak, city, human ->
            weak.currentMovement = weak.getMaxMovement().toFloat()
            val attacks = weak.attacksThisTurn
            var opened = 0
            val defense =
                    com.unciv.ui.worldscreen.LocalDefense({ it() }) { attacker, defender, done ->
                        opened++
                        assertSame(city, (defender as com.unciv.logic.battle.CityCombatant).city)
                        assertSame(weak, attacker.unit)
                        assertFalse(weak.isDestroyed)
                        assertEquals(attacks, weak.attacksThisTurn)
                        assertEquals(100, city.garrisonInfo.getTroopAt(0)!!.currentAmount)
                        val session =
                                com.unciv.logic.battle.WorldBattleSession.create(attacker, defender)
                        assertSame(city.garrisonInfo, session.manager.getDefenderArmy())
                        val result = session.resolveAutomated()
                        assertEquals(BattleTermination.VICTORY, result.termination)
                        assertEquals(false, result.winnerIsAttacker)
                        done(true)
                    }
            try {
                defense.duringTurn(human.gameInfo) {
                    Battle.attack(
                        MapUnitCombatant(weak),
                        com.unciv.logic.battle.CityCombatant(city)
                    )
                }
                assertEquals(1, opened)
                assertEquals(attacks + 1, weak.attacksThisTurn)
                assertTrue(weak.isDestroyed)
                assertSame(human, city.ownerOrNull)
            } finally {
                defense.dispose()
            }
        }
    }

    /** Выгрузка мира отменяет ожидающий запрос. Запоздалый кадр не открывает бой, обработчик снимается. */
    @Test(timeout = 60000)
    fun unloadingWorldCancelsQueuedDefenseAndDetachesHandler() {
        withHeroes { strong, weak ->
            weak.civInfo.playerType = PlayerType.Human
            strong.civInfo.updateViewableTiles()
            val game = strong.civInfo.gameInfo
            val attacks = strong.attacksThisTurn
            var frame: (() -> Unit)? = null
            var opened = false
            lateinit var defense: com.unciv.ui.worldscreen.LocalDefense
            defense = com.unciv.ui.worldscreen.LocalDefense({ action ->
                frame = action
                defense.dispose()
            }) { _, _, _ -> opened = true }
            fun attack() = Battle.attack(MapUnitCombatant(strong), MapUnitCombatant(weak))
            val failure = runCatching { defense.duringTurn(game) { attack() } }.exceptionOrNull()
            assertTrue(failure is java.util.concurrent.CancellationException)
            requireNotNull(frame).invoke()
            assertFalse(opened)
            assertFalse(weak.isDestroyed)
            assertEquals(attacks, strong.attacksThisTurn)
            // Без локального обработчика прежний путь симуляции доступен на том же мире.
            attack()
            assertTrue(weak.isDestroyed)
            assertEquals(attacks + 1, strong.attacksThisTurn)
        }
    }
}
