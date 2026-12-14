package com.unciv.app.desktop

import com.unciv.logic.GameInfo
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.domain.story.StoryDialogue
import com.unciv.pure.domain.story.StoryDialogueNode
import com.unciv.pure.domain.story.StoryEffect
import com.unciv.pure.domain.story.StoryEffectKind
import com.unciv.pure.domain.story.StoryEvent
import com.unciv.pure.domain.story.StoryEventKind
import com.unciv.pure.domain.story.StoryScenario
import com.unciv.pure.domain.story.StoryTrigger

/** Две последовательные реплики разведчицы для снимка автономной карты. */
internal fun startPreviewBriefing(world: GameInfo) {
    val dialogue = StoryDialogue(
        id = "scout-report", startNodeId = "road", pauseWorld = false,
        nodes = arrayListOf(
            StoryDialogueNode(id = "road", speaker = "Разведчица", text = "Дорога до города свободна. Дозор вернулся к воротам.", nextNodeId = "camp"),
            StoryDialogueNode(id = "camp", speaker = "Разведчица", text = "Отряд ждёт ваших приказов.")
        )
    )
    val trigger = StoryTrigger(id = "report", event = StoryEventKind.MissionStarted,
        effects = arrayListOf(StoryEffect(StoryEffectKind.Dialogue, dialogue.id)))
    world.tileMap.story = StoryScenario(dialogues = arrayListOf(dialogue), triggers = arrayListOf(trigger))
    StoryRuntime.emit(world, StoryEvent(kind = StoryEventKind.MissionStarted, ownerName = world.currentPlayer))
}
