package com.unciv.testing.integration.support

import com.unciv.logic.army.ArmyInfo

/** Армия с одним пустым слотом для проверок создания и действий MapUnit. */
class FakeArmyInfo : ArmyInfo(FakeCivilizationInfo(), maxSlots = 1)
