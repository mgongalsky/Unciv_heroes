package com.unciv.ui.worldscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.models.UncivSound
import com.unciv.models.translations.tr
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.overviewscreen.EspionageOverviewScreen
import com.unciv.ui.pickerscreens.PolicyPickerScreen
import com.unciv.ui.pickerscreens.TechButton
import com.unciv.ui.pickerscreens.TechPickerScreen
import com.unciv.ui.trade.DiplomacyScreen
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.Fonts
import com.unciv.ui.utils.extensions.colorFromRGB
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel


/** A holder for Tech, Policies and Diplomacy buttons going in the top left of the WorldScreen just under WorldScreenTopBar */
class TechPolicyDiplomacyButtons(val worldScreen: WorldScreen) : Table(BaseScreen.skin) {
    private val techButtonHolder = Container<Table?>()
    private val pickTechButton = Table(skin)
    private val pickTechLabel = "".toLabel(Color.WHITE, 30)

    private val policyButtonHolder = Container<Button?>()
    private val policyScreenButton = Button(skin)
    private val diplomacyButtonHolder = Container<Button?>()
    private val diplomacyButton = Button(skin)
    private val espionageButtonHolder = Container<Button?>()
    private val espionageButton = Button(skin)

    private val viewingCiv = worldScreen.viewingCiv
    private val game = worldScreen.game

    init {
        defaults().left()
        add(techButtonHolder).colspan(4).row()
        add(policyButtonHolder).padTop(10f).padRight(10f)
        add(diplomacyButtonHolder).padTop(10f).padRight(10f)
        add(espionageButtonHolder).padTop(10f)
        add().growX()  // Allows Policy and Diplo buttons to keep to the left

        pickTechButton.background = BaseScreen.skinStrings.getUiBackground("WorldScreen/PickTechButton", BaseScreen.skinStrings.roundedEdgeRectangleShape, colorFromRGB(7, 46, 43))
        pickTechButton.defaults().pad(20f)
        pickTechButton.add(pickTechLabel)
        techButtonHolder.onClick(UncivSound.Paper) {
            game.pushScreen(TechPickerScreen(viewingCiv))
        }

        policyScreenButton.add(ImageGetter.getImage("PolicyIcons/Constitution")).size(30f).pad(15f)
        policyButtonHolder.onClick {
            game.pushScreen(PolicyPickerScreen(worldScreen))
        }

        diplomacyButton.add(ImageGetter.getImage("OtherIcons/DiplomacyW")).size(30f).pad(15f)
        diplomacyButtonHolder.onClick {
            game.pushScreen(DiplomacyScreen(viewingCiv))
        }
        if (game.gameInfo!!.isEspionageEnabled()) {
            espionageButton.add(ImageGetter.getImage("OtherIcons/Spy_White")).size(30f).pad(15f)
            espionageButtonHolder.onClick {
                game.pushScreen(EspionageOverviewScreen(viewingCiv))
            }
        }
    }

    fun update(): Boolean {
        updateTechButton()
        updatePolicyButton()
        val result = updateDiplomacyButton()
        if (game.gameInfo!!.isEspionageEnabled()) updateEspionageButton()
        if (game.settings.skin == "Minimal") {
            getCell(techButtonHolder).minWidth(0f).growX()
            techButtonHolder.fillX()
            for (holder in listOf(
                policyButtonHolder,
                diplomacyButtonHolder,
                espionageButtonHolder
            )) {
                getCell(holder).padTop(if (holder.actor == null) 0f else 1f)
            }
            invalidateHierarchy()
        }
        if (parent == null || parent === worldScreen.stage.root) {
            pack()
            setPosition(10f, worldScreen.topBar.y - height - 15f)
        }
        return result
    }

    private fun updateTechButton() {
        techButtonHolder.touchable = Touchable.disabled
        techButtonHolder.actor = null
        if (worldScreen.gameInfo.ruleSet.technologies.isEmpty() || viewingCiv.cities.isEmpty()) return
        val tech = viewingCiv.tech
        val current = tech.currentTechnologyName()
        val canResearch = tech.canResearchTech()
        if (current == null && !canResearch && tech.researchedTechnologies.isEmpty()) return
        techButtonHolder.touchable = Touchable.enabled
        val caption = if (canResearch) "{Pick a tech}!" else "Technologies"
        techButtonHolder.actor = when {
            game.settings.skin == "Minimal" && current != null -> dockTechnology(current)
            game.settings.skin == "Minimal" -> researchCard(null, caption)
            current != null -> TechButton(current, tech).apply {
                setButtonColor(colorFromRGB(7, 46, 43))
                text.setText(current.tr())
                turns.setText(tech.turnsToTech(current) + Fonts.turn)
            }

            else -> pickTechButton.also { pickTechLabel.setText(caption.tr()) }
        }
    }

    private fun updatePolicyButton() {
        // Don't show policies until they become relevant
        if (viewingCiv.policies.adoptedPolicies.isNotEmpty() || viewingCiv.policies.canAdoptPolicy()) {
            policyButtonHolder.touchable = Touchable.enabled
            policyButtonHolder.actor = policyScreenButton
        } else {
            policyButtonHolder.touchable = Touchable.disabled
            policyButtonHolder.actor = null
        }
    }

    private fun updateDiplomacyButton(): Boolean {
        return if (viewingCiv.isDefeated() || viewingCiv.isSpectator()
                || viewingCiv.getKnownCivs().filterNot { it == viewingCiv || it.isBarbarian() }.none()
        ) {
            diplomacyButtonHolder.touchable = Touchable.disabled
            diplomacyButtonHolder.actor = null
            false
        } else {
            diplomacyButtonHolder.touchable = Touchable.enabled
            diplomacyButtonHolder.actor = diplomacyButton
            true
        }
    }

    private fun updateEspionageButton() {
        if (viewingCiv.espionageManager.spyCount == 0) {
            espionageButtonHolder.touchable = Touchable.disabled
            espionageButtonHolder.actor = null
        } else {
            espionageButtonHolder.touchable = Touchable.enabled
            espionageButtonHolder.actor = espionageButton
        }
    }

    private fun dockTechnology(name: String): Table = researchCard(name, name)

    /** Одна геометрия для пустого исследования и для технологии с накопленной наукой. */
    private fun researchCard(technology: String?, caption: String): Table {
        val tech = viewingCiv.tech
        val width = (worldScreen.commandPanelWidth() - 16f).coerceAtLeast(92f)
        val ink = Color.valueOf("425F66")
        val cost = technology?.let { tech.costOfTech(it) } ?: 0
        val fraction =
                if (technology != null && cost > 0) ((cost - tech.remainingScienceToTech(technology)) / cost.toFloat()).coerceIn(
                    0f,
                    1f
                ) else 0f
        val details = Table().apply {
            add("Research".toLabel(Color.valueOf("796744"), 12)).left().row()
            add(caption.toLabel(ink, 17).apply { wrap = true }).growX().left().row()
            add(
                ImageGetter.ProgressBar((width - 86f).coerceAtLeast(12f), 3f, false)
                    .setBackground(Color.valueOf("C4B78F"))
                    .setProgress(Color.valueOf("577B83"), fraction)
            ).left().padTop(2f)
        }
        return Table().apply {
            background = worldParchment()
            pad(4f)
            add(WorldDockArt.image("yield-science")).size(25f).padRight(4f)
            add(details).width((width - 82f).coerceAtLeast(12f)).left()
            add((technology?.let { tech.turnsToTech(it).toString() } ?: "–").toLabel(
                ink,
                15
            )).padLeft(3f)
            add(WorldDockArt.image("hourglass")).size(14f, 18f)
        }
    }
}
