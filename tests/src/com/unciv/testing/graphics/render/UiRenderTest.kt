package com.unciv.testing.graphics.render

import com.unciv.app.desktop.UiGoldenTestRunner
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/** Проверяет отрисовку и взаимодействие с интерфейсом без сравнения с платформенными эталонами. */
class UiRenderTest {
    private fun capture(vararg scenarios: String, windowOption: String? = null) {
        val args = mutableListOf("--capture-only")
        scenarios.mapTo(args) { "--scenario=$it" }
        if (windowOption != null) args.add(windowOption)
        UiGoldenTestRunner.main(args.toTypedArray())
    }

    @Test fun victoryEditorRender() = capture("victory-editor")
    @Test fun victorySelectionRender() = capture("victory-selection")
    @Test fun cityEditorRender() = capture("city-editor")
    @Test fun terrainPlaygroundRender() = capture("terrain-playground")
    @Test fun terrainParametersRender() = capture("terrain-parameters")
    @Test fun terrainEditorLayersRender() = capture("terrain-editor-layers")
    @Test fun battleHexFillRender() = capture("battle-flanking", "battle-tile-highlights")
    @Test fun armyDialogsRender() = capture("split-troop-empty", "split-troop-occupied", "army-troop-info")

    /** Повторное создание приложения не должно использовать остановленный GL-диспетчер. */
    @Test
    fun repeatedApplicationRender() {
        repeat(2) { capture("army-troop-info") }
    }

    @Test fun tabbedEditorsRender() = capture("city-editor-tabs", "scenario-player-slots")
    @Test fun battleResultRender() = capture("battle-result-attacker-victory")
    @Test fun battleResultLayoutRender() = capture("battle-result-layout")
    @Test fun battleInformationRender() = capture("battle-troop-info", "battle-threat-preview")
    @Test fun heroOverviewRender() = capture("hero-overview")

    /** Сравнивает размеры и пиксели трёх последовательных запусков с первым кадром. */
    @Test
    fun repeatedLegacyBackgroundRender() {
        val root = File(System.getProperty("golden.projectRoot") ?: "../..")
        val platform = System.getProperty("os.name").lowercase()
            .replace(Regex("[^a-z0-9]+"), "-").trim('-')
        val actual = File(root, "tests/golden/results/$platform/battle-troops-actual.png")
        var firstPixels: IntArray? = null
        var firstWidth = 0
        var firstHeight = 0
        repeat(3) { iteration ->
            capture("battle-troops")
            val image = checkNotNull(ImageIO.read(actual))
            val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            if (iteration == 0) {
                firstPixels = pixels
                firstWidth = image.width
                firstHeight = image.height
            } else {
                check(image.width == firstWidth && image.height == firstHeight)
                check(pixels.contentEquals(checkNotNull(firstPixels))) {
                    "battle-troops pixels changed between application launches 1 and ${iteration + 1}"
                }
            }
        }
    }

    @Test fun confirmPopupRender() = capture("confirm-popup-layout")
    @Test fun askTextPopupRender() = capture("ask-text-popup-layout")
    @Test fun askNumberPopupRender() = capture("ask-number-popup-layout")
    @Test fun cityScreenRender() = capture("city-screen")
    @Test fun toastPopupRender() = capture("toast-popup-layout")
    @Test fun compactCityScreenRender() = capture("city-screen-compact")
    @Test fun compactCityPortraitRender() =
        capture("city-screen-compact", windowOption = "--compact-city-portrait")
    @Test fun empireOverviewStatsRender() = capture("empire-overview-stats")
    @Test fun mainMenuRender() = capture("main-menu")
    @Test fun mainMenuPortraitRender() = capture("main-menu", windowOption = "--main-menu-portrait")
    @Test fun mainMenuWideRender() = capture("main-menu", windowOption = "--main-menu-wide")
    @Test fun nativeFontLifecycleRender() = capture("native-font-lifecycle")
    @Test fun royalCheckBoxRender() = capture("royal-checkbox")
    @Test fun royalSliderRender() = capture("royal-slider")
    @Test fun royalSelectBoxRender() = capture("royal-selectbox")
    @Test fun storyDialogueLayoutRender() = capture("story-dialogue-layout")
    @Test fun citySandboxRender() = capture("city-sandbox")

    /** Проверяет отображение запаса и смену прогноза на настоящей панели карты. */
    @Test
    fun constructionResourcesRender() = capture("construction-resources")

    /** Проверяет дорожный слой на открытой границе и на шве замкнутой карты. */
    @Test
    fun roadEdgesRender() = capture("road-edges")
}
