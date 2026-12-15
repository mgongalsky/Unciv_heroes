package com.unciv.pure.domain.city

/** Требование к месту основания одинаково для всех владельцев юнита. */
object CityFoundingRules {
    const val VILLAGE = "Small village"

    fun allowsSite(improvement: String?, water: Boolean, impassable: Boolean): Boolean =
        improvement == VILLAGE && !water && !impassable
}
