package com.unciv.pure.application.ai

import com.unciv.pure.domain.ai.AiPlayStyle

/** Назначает профиль только крупной цивилизации под управлением компьютера. */
object SelectAiStyle {
    fun resolve(computer: Boolean, major: Boolean, overrideStyle: AiPlayStyle? = null): AiPlayStyle? =
        if (computer && major) overrideStyle ?: AiPlayStyle.SCOUT else null
}
