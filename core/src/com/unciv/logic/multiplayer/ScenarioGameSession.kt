package com.unciv.logic.multiplayer

import com.unciv.logic.GameInfo
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.TileInfo
import com.unciv.pure.application.scenario.OrderedScenarioSession
import com.unciv.pure.application.story.AdvanceStory
import com.unciv.pure.domain.story.StoryEffectKind
import com.unciv.scenario.protocol.*

/** Владеет миром комнаты. Сервер передаёт назначенную сторону после проверки доступа к комнате. */
class ScenarioGameSession(private val game: GameInfo) {
    private val engine = ScenarioGameEngine(game)
    private val session = OrderedScenarioSession(engine)

    private fun participant(player: String?): CivilizationInfo? = game.civilizations.firstOrNull {
        it.civName == player && it.playerType == PlayerType.Human && !it.isSpectator()
    }

    @Synchronized
    fun submit(player: String?, request: ScenarioRequest): ScenarioReply =
        session.submit(participant(player)?.civName, request)

    /** Снимок боя и право следующего тактического действия видны только участникам боя. */
    @Synchronized
    fun read(player: String?): ScenarioSnapshot {
        val viewer = participant(player)
        val tiles = if (viewer == null) emptyList() else game.tileMap.values.mapNotNull { tile ->
            tileFor(viewer, tile)
        }
        val battle = engine.battleFor(viewer?.civName)
        return ScenarioSnapshot(
            ScenarioProtocol.VERSION, session.cursor(viewer?.civName), game.turns,
            if (battle != null) engine.activePlayer else game.currentPlayer.takeUnless { game.shouldStopForVictory },
            viewer?.civName, viewer?.gold, tiles, viewer?.let { sceneFor(it) }, battle
        )
    }

    /** Под туманом не читаем текущее содержимое клетки, включая возникшие после разведки города. */
    private fun tileFor(viewer: CivilizationInfo, tile: TileInfo): ScenarioTile? {
        val visible = tile in viewer.viewableTiles
        if (!visible && !viewer.hasExplored(tile.position)) return null
        val point = ScenarioPoint(tile.position.x.toInt(), tile.position.y.toInt())
        if (!visible) return ScenarioTile(point, false, viewer.lastSeenImprovement[tile.position])
        val city = if (!tile.isCityCenter()) null else tile.getCity()?.let {
            val owned = it.ownerOrNull === viewer
            ScenarioCityView(it.name, if (owned) it.id else null,
                if (owned) it.cityConstructions.constructionQueue.toList() else null)
        }
        val units = tile.getUnits().filter {
            it.civInfo === viewer || !it.isInvisible(viewer) || tile in viewer.viewableInvisibleUnitsTiles
        }.map {
            ScenarioUnitView(it.id, it.name, it.civInfo.civName,
                if (it.civInfo === viewer) it.currentMovement else null)
        }.toList()
        return ScenarioTile(point, true, tile.improvement, tile.baseTerrain, city, units)
    }

    /** Получатель видит только текущую сцену и доступные ему ответы, без остальных элементов очереди. */
    private fun sceneFor(viewer: CivilizationInfo): ScenarioScene? {
        val story = game.tileMap.story ?: return null
        val progress = game.storyProgress
        val pending = progress.pending.firstOrNull() ?: return null
        if (pending.event.ownerName != viewer.civName) return null
        return when (pending.effect.kind) {
            StoryEffectKind.Cinematic -> ScenarioScene(pending.sequence, pending.effect.reference, true, null, emptyList())
            StoryEffectKind.Dialogue -> ScenarioScene(pending.sequence, pending.effect.reference, false,
                AdvanceStory.currentNode(story, progress).id,
                AdvanceStory.availableChoices(story, progress).map { it.id })
            else -> null
        }
    }
}
