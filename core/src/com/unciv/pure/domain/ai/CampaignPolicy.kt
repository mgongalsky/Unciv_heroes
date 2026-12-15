package com.unciv.pure.domain.ai

/** Условия начала похода и подготовки полевой армии в эксперименте на завоевание. */
object CampaignPolicy {
    /** При известной цели достаточно одной армии, для поиска соперника нужна ещё одна. */
    fun canStart(allowed: Boolean, knownCity: Boolean, readyArmies: Int): Boolean =
        allowed && readyArmies >= (if (knownCity) 1 else 2)

    /** Не уводим армию от доступной цели ради небольшого пополнения. */
    fun needsReinforcement(strength: Int, freeSlot: Boolean, nearbyTarget: Boolean): Boolean =
        freeSlot && strength in 1..49 && !nearbyTarget
}
