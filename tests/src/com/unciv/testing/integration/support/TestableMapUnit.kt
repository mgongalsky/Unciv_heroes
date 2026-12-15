package com.unciv.testing.integration.support

import com.unciv.logic.army.ArmyInfo
import com.unciv.logic.map.MapUnit

open class TestableMapUnit : MapUnit() {
    override fun createArmy(): ArmyInfo = FakeArmyInfo()
}
