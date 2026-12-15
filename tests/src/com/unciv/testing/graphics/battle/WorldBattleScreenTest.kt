package com.unciv.testing.graphics.battle

import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.badlogic.gdx.math.Vector2
import com.unciv.UncivGame
import com.unciv.UncivGameParameters
import com.unciv.app.desktop.NativeFontDesktop
import com.unciv.di.gameModule
import com.unciv.logic.GameInfo
import com.unciv.logic.UncivFiles
import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.TileMap
import com.unciv.models.metadata.BaseRuleset
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.tile.TerrainType
import com.unciv.pure.domain.troop.Troop
import com.unciv.ui.audio.SoundPlayer
import com.unciv.ui.battlescreen.BattleScreen
import com.unciv.ui.utils.ApplicationSkinResources
import com.unciv.ui.utils.Fonts
import org.junit.Assert.*
import org.junit.Test
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.util.concurrent.atomic.AtomicReference

/** Проверка входа в тактический бой с карты через настоящий экран Desktop. */
class WorldBattleScreenTest {
    /** Создаёт бой с одной управляемой стороной и отдельными правилами мирового и глобального контекста. */
    private fun createBattle(humanDefends: Boolean): BattleScreen {
        val global = GlobalContext.get().get<Ruleset>()
        val world = GameInfo().apply {
            gameParameters.baseRuleset = BaseRuleset.Civ_V_GnK.fullName
            loadRulesetForMap()
            tileMap = TileMap(6, ruleSet, false)
            tileMap.gameInfo = this
        }
        assertNotSame(global, world.ruleSet)
        fun combatant(nationName: String, type: PlayerType, x: Float): MapUnitCombatant {
            val owner = CivilizationInfo().apply {
                civName = nationName
                gameInfo = world
                nation = world.ruleSet.nations.getValue(nationName)
                playerType = type
            }
            world.civilizations.add(owner)
            val unit = world.ruleSet.units.getValue("Warrior").getMapUnit(owner)
            unit.currentTile = world.tileMap[Vector2(x, 0f)]
            unit.army = ArmyInfo(owner, "Peasant" to 20)
            unit.assignOwner(owner, false)
            unit.currentTile.militaryUnit = unit
            return MapUnitCombatant(unit)
        }

        val attacker = combatant("Rome", if (humanDefends) PlayerType.AI else PlayerType.Human, 0f)
        val defender =
            combatant("Greece", if (humanDefends) PlayerType.Human else PlayerType.AI, 1f)
        world.currentPlayerCiv = attacker.getCivInfo()
        world.currentPlayer = world.currentPlayerCiv.civName
        val land = TerrainType.Land
        assertSame(global, GlobalContext.get().get<Ruleset>())
        assertFalse(
            "Global rules unexpectedly contain land",
            global.terrains.values.any { it.type == land })
        assertTrue(
            "World rules must contain land",
            world.ruleSet.terrains.values.any { it.type == land })
        assertSame(world.ruleSet, attacker.getCivInfo().gameInfo.ruleSet)
        val screen = BattleScreen.fromCombatants(attacker, defender)
        expectedTroop =
            requireNotNull((if (humanDefends) defender else attacker).unit.army.getTroopAt(0))
        assertSame(global, GlobalContext.get().get<Ruleset>())
        assertEquals(14 * 8, screen.battleField.values.size)
        assertTrue(
            "The battlefield must retain the attacking world's rules",
            screen.battleField.values.all { it.ruleset === world.ruleSet })
        return screen
    }

    /** Оба направления атаки используют правила мира и ждут команды именно для отряда человека. */
    @Test
    fun attackFromWorldUsesSessionTerrain() {
        check(GlobalContext.getOrNull() == null)
        val failure = AtomicReference<Throwable?>()
        var verified = 0
        // Наличие обработчика отличает ожидание команды от кадра анимации ИИ.
        val input = BattleScreen::class.java.getDeclaredField("onPlayerActionReceived")
            .apply { isAccessible = true }
        startKoin { modules(gameModule) }
        try {
            val config = Lwjgl3ApplicationConfiguration().apply {
                setWindowedMode(1280, 800)
                setInitialVisible(false)
                disableAudio(true)
            }
            Lwjgl3Application(object : ApplicationAdapter() {
                private lateinit var game: UncivGame
                private val started = System.nanoTime()

                override fun create() {
                    try {
                        val settings = UncivFiles.getSettingsForPlatformLaunchers()
                        game = UncivGame(
                            UncivGameParameters(
                                fontImplementation = NativeFontDesktop(
                                    Fonts.ORIGINAL_FONT_SIZE.toInt(),
                                    settings.fontFamily
                                ),
                                initialScreenFactory = {
                                    try {
                                        createBattle(false)
                                    } catch (error: Throwable) {
                                        failure.compareAndSet(null, error)
                                        throw error
                                    }
                                }
                            ))
                        game.create()
                    } catch (error: Throwable) {
                        failure.compareAndSet(null, error)
                        Gdx.app.exit()
                    }
                }

                override fun render() {
                    try {
                        failure.get()?.let { throw it }
                        check(System.nanoTime() - started < 30_000_000_000L) { "Экран не дождался команды человека, проверено боёв $verified" }
                        Gdx.graphics.isContinuousRendering = true
                        game.render()
                        val screen = game.screen as? BattleScreen ?: return
                        if (input.get(screen) == null || verified >= 2) return
                        assertSame(expectedTroop, screen.getCurrentTroopView()?.getTroopInfo())
                        verified++
                        if (verified == 1) game.pushScreen(createBattle(true)) else Gdx.app.exit()
                    } catch (error: Throwable) {
                        failure.compareAndSet(null, error)
                        Gdx.app.exit()
                    }
                }

                override fun dispose() {
                    // Штатный выход приложения завершает JVM до возврата в JUnit.
                    if (!::game.isInitialized) return
                    Gdx.input.inputProcessor = null
                    game.screenStack.toList().forEach { it.dispose() }
                    game.screenStack.clear()
                    ApplicationSkinResources.dispose()
                    SoundPlayer.clearCache()
                    if (game.isInitialized) game.musicController.gracefulShutdown()
                }
            }, config)
        } finally {
            stopKoin()
        }
        failure.get()?.let { throw it }
        assertEquals("Открытие боя за атакующего и защитника", 2, verified)
    }

    /** Единственный отряд человека в текущем бою. */
    private lateinit var expectedTroop: Troop
}
