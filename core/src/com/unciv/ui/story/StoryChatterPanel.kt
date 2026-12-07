package com.unciv.ui.story

import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.unciv.pure.domain.story.StoryDialogueNode
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.onActivation
import com.unciv.ui.utils.extensions.toLabel
import com.unciv.ui.worldscreen.commandPanelWidth
import com.unciv.models.translations.tr

/** Немодальная реплика: принимает ввод только внутри панели, оставляя карту доступной. */
class StoryChatterPanel(screen: BaseScreen, node: StoryDialogueNode, onContinue: () -> Unit) : Table() {
    private var submitted = false

    init {
        name = "story-chatter"
        touchable = Touchable.enabled
        val world = screen as? com.unciv.ui.worldscreen.WorldScreen
        val inDock = world != null && screen.game.settings.skin == "Minimal"
        val areaWidth = if (inDock) world!!.commandPanelWidth() - 20f else minOf(
            620f,
            screen.stage.width * 0.6f
        )
        val inset = if (inDock) 4f else 12f
        val textWidth = (areaWidth - 2f * inset).coerceAtLeast(40f)
        val ink =
                if (inDock) com.badlogic.gdx.graphics.Color.valueOf("45594D") else com.badlogic.gdx.graphics.Color.WHITE
        background =
                if (inDock) com.unciv.ui.worldscreen.worldParchment() else BaseScreen.skinStrings.getUiBackground(
                    "WorldScreen/UnitTable"
                )
        pad(inset)
        val text = Table().apply { top().left() }
        if (inDock) {
            val header = Table()
            val portrait =
                    if (node.portrait.isNotBlank() && com.unciv.ui.images.ImageGetter.imageExists(
                                node.portrait
                            )
                    )
                        com.unciv.ui.images.ImageGetter.getImage(node.portrait)
                            .apply { setScaling(com.badlogic.gdx.utils.Scaling.fit) }
                    else com.unciv.ui.worldscreen.WorldDockArt.image("adviser-isolde")
            header.add(portrait).size(32f).padRight(5f)
            header.add(node.speaker.toLabel(ink, 17).apply { wrap = true })
                .width((textWidth - 37f).coerceAtLeast(1f)).left()
            text.add(header).width(textWidth).left().row()
        } else if (node.speaker.isNotBlank()) {
            text.add(node.speaker.toLabel().apply { wrap = true }).width(textWidth).left().row()
        }
        val line = if (inDock) node.text.toLabel(ink, 15) else node.text.toLabel()
        line.wrap = true
        text.add(line).width(textWidth).padTop(if (inDock) 3f else 8f).left().row()
        val scroll = ScrollPane(text, BaseScreen.skin).apply { setScrollingDisabled(true, false) }
        val maxTextHeight = if (inDock) (minOf(
            world!!.commandPanelWidth() - 12f,
            world.topBar.y * 0.2f
        ) - 42f).coerceAtLeast(22f) else screen.stage.height * 0.25f
        add(scroll).width(textWidth).height(minOf(text.prefHeight, maxTextHeight)).row()
        val next = TextButton("Continue".tr(), BaseScreen.skin)
        next.name = "story-chatter-continue"
        if (inDock) {
            next.style = TextButton.TextButtonStyle(next.style).apply {
                up = com.unciv.ui.worldscreen.WorldDockArt.action(false)
                down = up
                over = up
                fontColor = com.badlogic.gdx.graphics.Color.valueOf("FFF0CB")
            }
            next.label.setFontScale(14f / com.unciv.ui.utils.Fonts.ORIGINAL_FONT_SIZE)
            next.label.wrap = true
            next.pad(2f, 12f, 2f, 12f)
        }
        next.onActivation {
            if (!submitted && parent != null) {
                submitted = true
                try {
                    onContinue()
                } catch (failure: Exception) {
                    submitted = false
                    throw failure
                }
            }
        }
        add(next).right().maxWidth(textWidth).minHeight(if (inDock) 28f else 44f)
            .padTop(if (inDock) 2f else 8f).row()
        pack()
        setPosition(
            (screen.stage.width - width) / 2f,
            (screen.stage.height - height - 100f).coerceAtLeast(0f)
        )
    }
}
