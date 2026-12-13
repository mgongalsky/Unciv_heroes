package com.unciv.pure.application.scenario

import com.unciv.pure.domain.city.ScenarioPlayerSlot

/** Снимок участника после выбора нации. Для определения хода достаточно роли и типа управления. */
data class SessionParticipant(
    val name: String,
    val human: Boolean,
    val major: Boolean,
    val slotId: String = ""
)

/** Подготавливает назначения сценария и выбирает активного участника при запуске и восстановлении мира. */
object SessionParticipants {
    /** Сохраняем ход из снимка. При новом старте человек-наблюдатель также считается человеком. */
    fun activePlayer(participants: List<SessionParticipant>, currentPlayer: String): String {
        if (currentPlayer.isNotEmpty()) {
            require(participants.any { it.name == currentPlayer }) { "Unknown current player: $currentPlayer" }
            return currentPlayer
        }
        return participants.firstOrNull { it.human }?.name
            ?: participants.firstOrNull { it.major }?.name
            ?: throw IllegalArgumentException("No human or major AI participant can start the game")
    }

    /** Имена уже разрешены для случайных наций. Проверку полноты и уникальности выполняет общий код слотов. */
    fun bindings(slots: List<ScenarioPlayerSlot>, participants: List<SessionParticipant>): Map<String, String> =
        ScenarioPlayerBindings.resolve(slots, participants.map { it.slotId to it.name })
}
