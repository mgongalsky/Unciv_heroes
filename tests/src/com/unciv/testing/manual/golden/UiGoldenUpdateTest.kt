package com.unciv.testing.manual.golden

import com.unciv.app.desktop.UiGoldenTestRunner
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestName

/** Explicitly regenerates platform-specific UI golden baselines. Run intentionally, never as regression verification. */
class UiGoldenUpdateTest {
    @get:Rule
    val updateTarget = TestName()

    @Test
    fun battleTroops() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-troops"))
    }

    @Test
    fun battleTurnQueue() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-turn-queue"))
    }

    @Test
    fun battleTroopInfo() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-troop-info"))
    }

    @Test
    fun battleThreatPreview() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-threat-preview"))
    }

    @Test
    fun battleResultAttackerVictory() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-result-attacker-victory"))
    }

    @Test
    fun battleTileHighlights() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-tile-highlights"))
    }

    @Test
    fun splitTroopEmpty() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=split-troop-empty"))
    }

    @Test
    fun splitTroopOccupied() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=split-troop-occupied"))
    }

    @Test
    fun armyTroopInfo() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=army-troop-info"))
    }

    @Test
    fun arena() {
        UiGoldenTestRunner.main(
            arrayOf(
                "--update",
                "--scenario=arena-start",
                "--scenario=arena-retry",
                "--scenario=arena-complete"
            )
        )
    }

    @Test
    fun battleFlanking() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=battle-flanking"))
    }

    @Test
    fun networkBattle() {
        UiGoldenTestRunner.main(
            arrayOf(
                "--update",
                "--scenario=network-room",
                "--scenario=network-battle"
            )
        )
    }

    /** Явно перезаписывает платформенный эталон формы города; запускать после просмотра снимка, не для проверки регрессий. */
    @Test
    fun cityEditor() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=city-editor"))
    }

    /** Явное создание эталона новой формы побед; не используется вместо проверки регрессии. */
    @Test
    fun victoryEditor() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=victory-editor"))
    }

    /** Создаёт эталон только после просмотра фактического изображения. */
    @Test
    fun terrainPlayground() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=terrain-playground"))
    }

    /** Создаёт эталон дополнительных настроек после просмотра кадра. */
    @Test
    fun terrainParameters() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=terrain-parameters"))
    }

    /** Создаёт эталон сюжетного диалога после просмотра фактического кадра. */
    @Test
    fun storyDialogue() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=story-dialogue"))
    }

    /** Утверждает эталоны форм только после просмотра фактических кадров. */
    @Test
    fun storyEditors() {
        UiGoldenTestRunner.main(
            arrayOf(
                "--update",
                "--scenario=hero-editor",
                "--scenario=story-editor"
            )
        )
    }

    /** Обновляет эталон автономного города только после отдельного просмотра и принятия изображения. */
    @Test
    fun citySandbox() {
        UiGoldenTestRunner.main(arrayOf("--update", "--scenario=city-sandbox"))
    }

    /** Разрешает запись эталонов только для явно выбранного метода текущего запуска JUnit. */
    @Before
    fun requireExplicitUpdateTarget() {
        val method = updateTarget.methodName
        Assume.assumeTrue(
            "Для обновления после просмотра снимков укажите -Dgolden.updateMethod=$method",
            !method.isNullOrBlank() && method == System.getProperty("golden.updateMethod")
        )
    }
}
