package com.unciv.ui.cityscreen

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.utils.Align
import com.unciv.logic.city.CityFocus
import com.unciv.logic.city.INonPerpetualConstruction
import com.unciv.models.stats.Stat
import com.unciv.models.translations.tr
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.popup.AskTextPopup
import com.unciv.ui.utils.UncivTooltip.Companion.addTooltip
import com.unciv.ui.utils.BaseScreen
import com.unciv.ui.utils.extensions.onClick
import com.unciv.ui.utils.extensions.toLabel
import kotlin.math.roundToInt

/** Компактная сводка общего городского экрана; игровое состояние остаётся в CityInfo. */
internal class CityCompactHeader(
    private val screen: CityScreen,
    private val exitButton: TextButton,
    private val contentWidth: Float
) : Table() {
    private val ink = Color.valueOf("453925")
    private val incomes = Table()

    /** Перечитывает доходы, население и прогресс после существующих игровых команд. */
    fun update() {
        val city = screen.city
        clearChildren()
        top().left()
        val title = Table().apply { left() }
        fun arrow(direction: Int) {
            if (city.civInfo.cities.size <= 1) return
            val button = Table()
            val image = ImageGetter.getImage("OtherIcons/BackArrow").apply {
                color = ink
                setSize(18f, 18f)
                setOrigin(Align.center)
                if (direction > 0) rotation = 180f
            }
            button.add(image).size(18f).pad(5f)
            button.touchable = Touchable.enabled
            button.onClick { screen.page(direction) }
            title.add(button).size(28f)
        }
        arrow(-1)
        val name = city.name.toLabel(fontSize = 22, fontColor = ink).apply {
            val displayFont = BaseScreen.skin.optional("royal-display", com.badlogic.gdx.graphics.g2d.BitmapFont::class.java)
            if (displayFont != null && text.all { it.isWhitespace() || displayFont.data.getGlyph(it) != null }) {
                style = com.badlogic.gdx.scenes.scene2d.ui.Label.LabelStyle(style).apply { font = displayFont }
            }
            setEllipsis(true)
            setAlignment(Align.left)
        }
        if (screen.canChangeState) name.addListener(object :
            com.badlogic.gdx.scenes.scene2d.utils.ClickListener() {
            override fun clicked(
                event: com.badlogic.gdx.scenes.scene2d.InputEvent,
                x: Float,
                y: Float
            ) {
                if (tapCount != 2) return
                AskTextPopup(
                    screen,
                    label = "Please enter a new name for your city",
                    defaultText = city.name,
                    validate = { it.isNotBlank() },
                    actionOnOk = {
                        city.name = it
                        screen.game.replaceCurrentScreen(screen.createCityScreen())
                    }).open()
            }
        })
        title.add(name).minWidth(0f).growX()
        title.add(ImageGetter.getStatIcon("Population")).size(18f).padLeft(5f)
        title.add(city.population.population.toString().toLabel(fontSize = 18, fontColor = ink))
            .padRight(5f)
        fun status(path: String) {
            title.add(ImageGetter.getImage(path)).size(16f).padRight(3f)
        }
        if (city.isCapital()) status("OtherIcons/Star")
        if (city.isBeingRazed) status("OtherIcons/Fire")
        if (city.isPuppet) status("OtherIcons/Puppet")
        if (city.isInResistance()) status("StatIcons/Resistance")
        arrow(1)
        HeroicCityStyle.applyCompactStyle(exitButton)
        title.add(exitButton).width(104f).height(32f).padLeft(6f)
        add(title).width(contentWidth).height(44f).row()
        updateIncomes()
        add(incomes).width(contentWidth).left().row()
        val construction = city.cityConstructions
        val currentName = construction.currentConstructionFromQueue
        val project = Table().apply { left() }
        if (currentName.isEmpty()) {
            project.add("Pick a construction".toLabel(fontSize = 17, fontColor = ink)).left()
        } else {
            val item = construction.getConstruction(currentName)
            val details = Table().apply { left() }
            val blue = Color.valueOf("41638A")
            val remaining = Table()
            val portraitSize = 32f
            val portraitGap = 6f
            project.add(CityConstructionVisuals.portrait(currentName, portraitSize)).size(portraitSize).padRight(portraitGap)
            val projectName = currentName.toLabel(fontSize = 20, fontColor = ink).apply { setWrap(true) }
            details.add(projectName).minWidth(0f).growX().left()
            if (item is INonPerpetualConstruction) {
                val work = construction.getWorkDone(currentName)
                val cost = item.getProductionCost(city.civInfo)
                val turns = construction.turnsToConstruction(currentName)
                // При нулевой выработке расчёт срока может вернуть максимальный Int.
                val time = if (turns in 0 until Int.MAX_VALUE) turns.toString() else "—"
                val count = time.toLabel(fontSize = 31, fontColor = blue)
                count.setAlignment(Align.bottomRight)
                // Компенсируем нижние поля шрифта и спрайта, чтобы видимые контуры стояли на линии шкалы.
                remaining.add(count).bottom().padRight(3f).padBottom(-9f)
                remaining.add(ImageGetter.getImage("EmojiIcons/Turn")).size(25f).bottom()
                details.add("$work/$cost".toLabel(fontSize = 15, fontColor = ink)).padLeft(4f).right().row()
                val barWidth = (contentWidth - portraitSize - portraitGap - remaining.prefWidth - 8f).coerceAtLeast(1f)
                val progress = ImageGetter.ProgressBar(barWidth, 3f, false)
                progress.setBackground(Color.valueOf("CEC6AB"))
                progress.setProgress(blue, if (cost > 0) (work.toFloat() / cost).coerceIn(0f, 1f) else 0f)
                details.add(progress).colspan(2).width(barWidth).height(3f).padTop(2f)
                project.add(details).width(barWidth).bottom()
                project.add(remaining).bottom().padLeft(8f)
            } else {
                project.add(details).minWidth(0f).growX()
            }
        }
        add(project).width(contentWidth).minHeight(44f).padTop(3f).padBottom(4f).row()
        invalidateHierarchy()
    }

    private fun updateIncomes() {
        val city = screen.city
        incomes.clearChildren()
        incomes.left()
        var line = Table().apply { left() }
        var used = 0f
        incomes.add(line).width(contentWidth).left()
        fun place(control: Table) {
            val width = control.prefWidth + 2f
            if (used > 0f && used + width > contentWidth) {
                incomes.row()
                line = Table().apply { left() }
                incomes.add(line).width(contentWidth).left()
                used = 0f
            }
            line.add(control).minHeight(28f).padRight(2f)
            used += width
        }

        fun control(caption: String, selected: Boolean, action: () -> Unit): Table = Table().apply {
            if (selected) background = BaseScreen.skinStrings.getUiBackground(
                "CityScreen/CityStatsTable/InnerTable",
                tintColor = Color.valueOf("BCCCDD")
            )
            pad(1f, 2f, 1f, 2f)
            addIncomeTooltip(caption)
            if (screen.canCityBeChanged()) {
                touchable = Touchable.enabled
                onClick {
                    if (screen.canCityBeChanged()) {
                        action()
                        screen.update()
                    }
                }
            }
        }

        val numberWidth = "-99".toLabel(fontSize = 15, fontColor = ink).prefWidth
        fun focusCell(caption: String, stat: Stat?, value: Int = 0) {
            val focus = if (stat == null) CityFocus.NoFocus else city.cityAIFocus.safeValueOf(stat)
            val cell = control(caption, city.cityAIFocus == focus) {
                city.cityAIFocus = if (city.cityAIFocus == focus) CityFocus.NoFocus else focus
                city.reassignPopulation()
            }
            if (stat == null) cell.add(
                com.badlogic.gdx.scenes.scene2d.ui.Image(
                    HeroicCityStyle.handoffRegion(
                        "balance"
                    )
                )
            ).size(18f)
            else {
                cell.add(ImageGetter.getStatIcon(stat.name)).size(18f).padRight(2f)
                cell.add(value.toString().toLabel(fontSize = 15, fontColor = ink))
                    .minWidth(numberWidth).left()
            }
            place(cell)
        }
        focusCell("Default Focus", null)
        for ((stat, amount) in city.cityStats.currentCityStats) {
            if (stat == Stat.Faith && !city.civInfo.gameInfo.isReligionEnabled()) continue
            val value =
                    if (stat == Stat.Happiness) city.cityStats.happinessList.values.sum() else amount
            focusCell(stat.name, stat, value.roundToInt())
        }
        fun citizenIcon(mark: String): com.badlogic.gdx.scenes.scene2d.ui.Stack {
            val portrait = Table().apply {
                top().left(); add(ImageGetter.getStatIcon("Population")).size(16f)
            }
            val badge = Table().apply {
                bottom().right(); add(
                mark.toLabel(
                    fontSize = 13,
                    fontColor = ink
                )
            )
            }
            return com.badlogic.gdx.scenes.scene2d.ui.Stack(portrait, badge)
        }

        val reset = control("Reset Citizens", false) { city.reassignPopulation(true) }
        reset.add(citizenIcon("↻")).size(24f)
        place(reset)
        val growth = control("Avoid Growth", city.avoidGrowth) {
            city.avoidGrowth = !city.avoidGrowth
            city.reassignPopulation()
        }
        growth.add(citizenIcon("Ⅱ")).size(24f)
        place(growth)
    }

    /** Все строки панели остаются открытыми при наведении на любую из её кнопок. */
    private fun Table.addIncomeTooltip(caption: String) {
        addTooltip(caption)
        listeners.filterIsInstance<com.unciv.ui.utils.UncivTooltip<*>>().lastOrNull()?.avoidPanel =
                incomes
    }
}
