package com.unciv.testing.graphics.golden

import com.unciv.app.desktop.UiGoldenTestRunner
import org.junit.Test

/** Сравнивает кадры с платформенными эталонами. Отсутствие эталона считается ошибкой. */
class UiGoldenTest {
    private fun verify(vararg scenarios: String) {
        UiGoldenTestRunner.main(scenarios.map { "--scenario=$it" }.toTypedArray())
    }

    @Test fun battleTroops() = verify("battle-troops")
    @Test fun battleTurnQueue() = verify("battle-turn-queue")
    @Test fun battleTroopInfo() = verify("battle-troop-info")
    @Test fun battleThreatPreview() = verify("battle-threat-preview")
    @Test fun battleResultAttackerVictory() = verify("battle-result-attacker-victory")
    @Test fun battleTileHighlights() = verify("battle-tile-highlights")
    @Test fun splitTroopEmpty() = verify("split-troop-empty")
    @Test fun splitTroopOccupied() = verify("split-troop-occupied")
    @Test fun armyTroopInfo() = verify("army-troop-info")
    @Test fun arena() = verify("arena-start", "arena-retry", "arena-complete")
    @Test fun battleFlanking() = verify("battle-flanking")
    @Test fun networkBattle() = verify("network-room", "network-battle")
    @Test fun armySetupLaptop() = verify("army-setup-laptop")
    @Test fun cityEditor() = verify("city-editor")
    @Test fun victoryEditor() = verify("victory-editor")
    @Test fun terrainPlayground() = verify("terrain-playground")
    @Test fun terrainParameters() = verify("terrain-parameters")
    @Test fun storyDialogue() = verify("story-dialogue")
    @Test fun storyEditors() = verify("hero-editor", "story-editor")
    @Test fun citySandbox() = verify("city-sandbox")
}
