package com.unciv.ui.worldscreen.bottombar

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.models.translations.tr
import com.unciv.pure.application.battle.AssessBattleThreatUseCase
import com.unciv.pure.application.battle.AssessBattleThreatUseCase.ThreatLevel
import com.unciv.pure.application.battle.AssessBattleThreatUseCase.TroopSnapshot
import com.unciv.pure.domain.troop.Troop
import com.unciv.ui.images.ImageGetter
import com.unciv.ui.utils.extensions.addSeparator
import com.unciv.ui.utils.extensions.toLabel

private const val TROOP_SPRITE_WIDTH = 72f
private const val TROOP_SPRITE_HEIGHT = 86f

internal data class BattleThreatArmyPreview(
    val attackSkill: Int,
    val defenseSkill: Int,
    val troops: List<Troop>
)

private data class AggregatedTroop(
    val representative: Troop,
    val totalAmount: Int
)

/** Отображает готовую оценку боя и группирует живых защитников по типу отряда. */
internal fun buildBattleThreatPreview(
    result: AssessBattleThreatUseCase.Result,
    defenders: List<Troop>,
    defenseSkill: Int,
    rules: com.unciv.models.ruleset.Ruleset,
    availableWidth: Float?
): Table {
    val threatColor = when (result.level) {
        ThreatLevel.EASY -> Color(0.25f, 0.85f, 0.35f, 1f)
        ThreatLevel.FAVORABLE -> Color(0.65f, 0.9f, 0.25f, 1f)
        ThreatLevel.EVEN -> Color.GOLD
        ThreatLevel.DANGEROUS -> Color.ORANGE
        ThreatLevel.DEADLY -> Color.FIREBRICK
    }
    val threatText = when (result.level) {
        ThreatLevel.EASY -> "Easy fight"
        ThreatLevel.FAVORABLE -> "Favorable fight"
        ThreatLevel.EVEN -> "Even fight"
        ThreatLevel.DANGEROUS -> "Dangerous fight"
        ThreatLevel.DEADLY -> "Deadly fight"
    }
    val aggregated =
            defenders.filter { it.currentAmount > 0 }.groupBy { it.unitName }.values.map { group ->
                AggregatedTroop(group.first(), group.sumOf { it.currentAmount })
            }
    val compact = availableWidth != null
    val barWidth = availableWidth ?: 260f
    val spriteWidth = if (compact) minOf(36f, barWidth * 0.24f) else TROOP_SPRITE_WIDTH
    val spriteHeight = spriteWidth * TROOP_SPRITE_HEIGHT / TROOP_SPRITE_WIDTH
    val textWidth = (barWidth - spriteWidth - 4f).coerceAtLeast(1f)
    return Table().apply {
        if (compact) {
            left()
            add("Enemy forces".tr().toLabel(fontSize = 14).apply { wrap = true }).width(barWidth)
                .colspan(2).left().row()
            add(threatText.tr().toLabel(threatColor, 15).apply { wrap = true }).width(barWidth)
                .colspan(2).left().row()
        } else {
            defaults().pad(4f)
            add("Enemy forces".tr().toLabel(fontSize = 18)).left()
            add(threatText.tr().toLabel(threatColor, 18)).right().row()
        }
        add(
            ImageGetter.getProgressBarHorizontal(
                barWidth, if (compact) 5f else 7f,
                threatBarFraction(result.defenderToAttackerRatio), threatColor, Color.DARK_GRAY
            )
        )
            .colspan(2).fillX().padTop(2f).padBottom(4f).row()
        if (!compact) addSeparator(threatColor).colspan(2).padBottom(5f).row()
        for ((troop, amount) in aggregated) {
            val unit = rules.units[troop.unitName]
            val defense = unit?.defenceSkill ?: defenseSkill
            val range = if (troop.rangedStrength > 0) unit?.range ?: 2 else 0
            add(createTroopSprite(troop.unitName, spriteWidth, spriteHeight)).size(
                spriteWidth,
                spriteHeight
            ).left().padRight(4f)
            val details = Table().apply {
                left()
                val nameLabel =
                        "${troop.unitName.tr()} ×$amount".toLabel(fontSize = if (compact) 15 else 17)
                val statsLabel =
                        "ATK ${troop.damage}   DEF $defense   HP ${troop.maxHealth}   SPD ${troop.speed}   RNG $range".toLabel(
                            fontSize = 13
                        )
                for (label in listOf(nameLabel, statsLabel)) {
                    val cell = add(label).left()
                    if (compact) {
                        label.wrap = true
                        cell.width(textWidth)
                    }
                    row()
                }
            }
            val cell = add(details).left().padBottom(3f)
            if (compact) cell.width(textWidth) else cell.growX()
            row()
        }
    }
}

private fun createTroopSprite(unitName: String, spriteWidth: Float = TROOP_SPRITE_WIDTH, spriteHeight: Float = TROOP_SPRITE_HEIGHT): Group = Group().apply {
    setSize(spriteWidth, spriteHeight)
    val layers = ImageGetter.getLayeredImageColored(
        "TileSets/AbsoluteUnits/Units/$unitName",
        null,
        null,
        null
    )
    layers.forEach { image ->
        val scale = minOf(
            spriteWidth / image.width,
            spriteHeight / image.height
        )
        image.setScale(scale)
        image.setPosition(
            (spriteWidth - image.width * scale) / 2f,
            (spriteHeight - image.height * scale) / 2f
        )
        addActor(image)
    }
}

internal fun Troop.toThreatSnapshot() = TroopSnapshot(
    amount = currentAmount,
    damage = damage,
    maxHealth = maxHealth,
    speed = speed,
    range = if (rangedStrength > 0) ImageGetter.ruleset.units[unitName]?.range ?: 2 else 0
)

private fun threatBarFraction(ratio: Double): Float = when {
    !ratio.isFinite() -> 1f
    else -> (ratio / 2.0).toFloat().coerceIn(0.05f, 1f)
}
