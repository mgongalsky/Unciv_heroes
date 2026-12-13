package com.unciv.di

import com.unciv.logic.GameInfo
import com.unciv.models.ruleset.Ruleset
import com.unciv.pure.domain.supply.RealSupplyMechanic
import com.unciv.pure.domain.supply.SupplyMechanic
import com.unciv.pure.domain.troop.ITroopDefinitionSource
import com.unciv.pure.domain.troop.RulesetTroopDefinitionSource
import org.koin.dsl.module

val gameModule = module {
    single<Ruleset> { GameInfo.monsterRuleset }
    single<ITroopDefinitionSource> { RulesetTroopDefinitionSource(get()) }
    single<SupplyMechanic> { RealSupplyMechanic() }
}
