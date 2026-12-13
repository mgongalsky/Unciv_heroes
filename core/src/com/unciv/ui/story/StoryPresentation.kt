package com.unciv.ui.story

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.math.Vector2
import com.unciv.logic.WorldCommandAdapter
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.application.scenario.WorldAction
import com.unciv.pure.application.scenario.WorldCommand
import com.unciv.pure.application.story.AdvanceStory
import com.unciv.pure.domain.story.StoryEffectKind
import com.unciv.ui.popup.hasOpenPopups
import com.unciv.ui.worldscreen.WorldScreen

/** Показывает сохранённые сцены. Решения и продолжение атаки принадлежат исполнителю партии. */
class StoryPresentation(private val screen: WorldScreen) {
    private val commands = WorldCommandAdapter(screen.gameInfo)
    private var chatter: StoryChatterPanel? = null
    private var chatterRevision = -1L
    private var chatterWidth = 0f
    private var chatterHeight = 0f
    private var submitting = false

    private fun clearChatter() {
        chatter?.remove()
        chatter = null
        chatterRevision = -1L
    }

    /** Окно диалога и экран ролика закрываются после возврата из обработчика. Бой должен открыться поверх карты. */
    private fun submit(command: WorldCommand) {
        val game = screen.gameInfo
        val player = screen.viewingCiv.civName
        fun execute() {
            if (screen.game.gameInfo !== game || !screen.isPlayersTurn || screen.viewingCiv.civName != player) return
            commands.execute(player, command)
            screen.shouldUpdate = true
        }
        if (game.storyPendingAttack == null) {
            execute()
            return
        }
        if (submitting) return
        submitting = true
        Gdx.app.postRunnable {
            submitting = false
            if (screen.game.screen === screen) execute()
        }
    }

    /** Вызывается в GL-потоке перед обновлением обычных окон мирового экрана. */
    fun update() {
        if (submitting) return
        if (!screen.isPlayersTurn || screen.viewingCiv.isSpectator() || screen.hasOpenPopups()) {
            clearChatter()
            return
        }
        val game = screen.gameInfo
        val scenario = game.tileMap.story
        if (scenario == null) {
            clearChatter()
            return
        }
        val progress = game.storyProgress
        val pending = progress.pending.firstOrNull()
        if (pending == null) {
            clearChatter()
            // Старый снимок мог быть записан после ответа, пока следующий кадр ещё не наступил.
            if (game.storyPendingAttack?.ownerName == screen.viewingCiv.civName && screen.game.gameInfo === game) {
                commands.resumePending(screen.viewingCiv.civName)
                screen.shouldUpdate = true
            }
            return
        }
        if (pending.event.ownerName != screen.viewingCiv.civName) {
            clearChatter()
            return
        }
        if (pending.effect.kind == StoryEffectKind.Cinematic) {
            clearChatter()
            val cinematic = scenario.cinematics.first { it.id == pending.effect.reference }
            val command = commands.request(WorldAction.Answer(pending.sequence, cinematic = true))
            screen.game.pushScreen(StoryCinematicScreen(
                cinematic.assetPath, cinematic.fallbackText, cinematic.skippable
            ) { submit(command) })
            return
        }
        if (pending.effect.kind != StoryEffectKind.Dialogue) {
            clearChatter()
            return
        }
        if (!StoryRuntime.isMapActionBlocked(game)) {
            if (chatterRevision == progress.revision && chatter?.parent != null &&
                chatterWidth == screen.stage.width && chatterHeight == screen.stage.height) return
            clearChatter()
            chatterRevision = progress.revision
            chatterWidth = screen.stage.width
            chatterHeight = screen.stage.height
            chatter = StoryChatterPanel(screen, AdvanceStory.currentNode(scenario, progress)) {
                // Движение разрешено между показом и нажатием. Версия самой реплики остаётся исходной.
                if (game.storyProgress.revision == progress.revision && screen.game.screen === screen)
                    submit(commands.request(WorldAction.Answer(pending.sequence)))
                clearChatter()
                screen.shouldUpdate = true
            }.also { screen.stage.addActor(it) }
            return
        }
        clearChatter()
        val node = AdvanceStory.currentNode(scenario, progress)
        val choices = AdvanceStory.availableChoices(scenario, progress)
        val dialogue = scenario.dialogues.first { it.id == pending.effect.reference }
        dialogue.focus?.let { focus ->
            // Авторский фокус не раскрывает скрытую клетку другому участнику.
            val position = Vector2(focus.x, focus.y)
            if (screen.viewingCiv.viewableTiles.any { it.position == position })
                screen.mapHolder.setCenterPosition(position, immediately = true, selectUnit = false)
        }
        val command = commands.request(WorldAction.Answer(pending.sequence))
        StoryDialoguePopup(screen, node, choices) { answer ->
            if (screen.game.screen === screen)
                submit(command.copy(action = WorldAction.Answer(pending.sequence, answer)))
            true
        }.open()
    }

    /** Немодальная реплика, которой координатор уже назначил обработчик продолжения. */
    internal val currentChatter: StoryChatterPanel? get() = chatter
}
