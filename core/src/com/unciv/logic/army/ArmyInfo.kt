package com.unciv.logic.army

import com.badlogic.gdx.utils.Json
import com.badlogic.gdx.utils.JsonValue
import com.unciv.logic.IsPartOfGameInfoSerialization
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.map.MapUnit
import com.unciv.models.GameConstants
import com.unciv.pure.application.army.AddUnitsUseCase
import com.unciv.pure.application.army.CalculateArmyFoodMaintenanceUseCase
import com.unciv.pure.application.army.DismissByMostMaintenanceUseCase
import com.unciv.pure.application.army.FillArmyUseCase
import com.unciv.pure.domain.army.Army
import com.unciv.pure.domain.army.IArmy
import com.unciv.pure.domain.troop.ITroopDefinitionSource
import com.unciv.pure.domain.troop.Troop
import com.unciv.pure.domain.troop.TroopFactory
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import com.unciv.pure.domain.army.copyForArmy

open class ArmyInfo(
    civInfo: CivilizationInfo? = null,
    val maxSlots: Int = _defaultMaxSlots ?: GameConstants.armySize,
    val army: Army = Army(maxSlots),
) : IsPartOfGameInfoSerialization, Json.Serializable, IArmy, KoinComponent {

    @Transient
    private var ownerAdapter: CivilizationInfo? = civInfo

    /** У нейтрального гарнизона есть мир без владельца. Связь восстанавливается вместе с городом. */
    @Transient
    internal var neutralWorld: com.unciv.logic.GameInfo? = null

    /** null означает армию без владельца, например нейтральный гарнизон; скрытая цивилизация не создаётся. */
    val ownerOrNull: CivilizationInfo?
        get() = ownerAdapter

    /** Автономные армии и временные объекты редактора не расходуют номера игрового мира. */
    internal val sessionWorld: com.unciv.logic.GameInfo?
        get() = ownerOrNull?.gameInfo?.takeUnless { it === CivilizationInfo.monsterGameInfo }
            ?: neutralWorld

    /** Обязательный доступ для старых сервисов игрока; для нейтральной армии нужно использовать ownerOrNull. */
    var civInfo: CivilizationInfo
        get() = ownerAdapter
            ?: throw UninitializedPropertyAccessException("Army has no bound civilization owner")
        set(value) {
            ownerAdapter = value
        }
    companion object {
        private var _defaultMaxSlots: Int? = null
        fun setTestingMaxSlots(slots: Int) {
            _defaultMaxSlots = slots
        }

        fun resetTestingMaxSlots() {
            _defaultMaxSlots = null
        }
    }

    init {
        require(army.maxSlots == maxSlots) { "Army slot count must match its adapter" }
    }

    @delegate:Transient
    private val troopSource: ITroopDefinitionSource by inject()

    /** Уже привязанная армия читает определения своего мира даже после запуска другой партии. */
    private val definitions: ITroopDefinitionSource
        get() = sessionWorld?.let { com.unciv.pure.domain.troop.RulesetTroopDefinitionSource(it.ruleSet) }
            ?: troopSource

    private val troops get() = army.getAllTroops()

    @Transient
    var hero: MapUnit? = null

    constructor(civInfo: CivilizationInfo, vararg troops: Pair<String, Int>) :
            this(civInfo, maxOf(_defaultMaxSlots ?: GameConstants.armySize, troops.size)) {
        initializeTroops(troops)
    }

    /** Side-effect-free constructor used by GDX Json; real ownership is restored by setTransients. */
    constructor() : this(null, _defaultMaxSlots ?: GameConstants.armySize)

    constructor(civInfo: CivilizationInfo, unitName: String, totalCount: Int) :
            this(civInfo, GameConstants.armySize) {
        fillArmy(unitName, totalCount)
    }

    /** Назначает или очищает внешние связи владельца и героя, сохраняя существующую армию и её войска. */
    fun setTransients(civInfo0: CivilizationInfo?, hero0: MapUnit?) {
        ownerAdapter = civInfo0
        hero = hero0
    }

    private fun initializeTroops(initialTroops: Array<out Pair<String, Int>>) {
        val source = definitions
        val ids = sessionWorld?.sessionIds
        for ((index, troop) in initialTroops.withIndex()) {
            if (index >= maxSlots) break
            troops[index] = TroopFactory.create(troop.first, troop.second, source, ids)
        }
        for (index in initialTroops.size until maxSlots) troops[index] = null
    }

    fun fillArmy(unitName: String, totalCount: Int) =
            FillArmyUseCase.execute(
                this,
                unitName,
                totalCount,
                definitions,
                sessionWorld?.sessionIds
            )

    fun addUnits(unitName: String, amount: Int): Boolean =
            AddUnitsUseCase.execute(this, unitName, amount, definitions, sessionWorld?.sessionIds)

    fun calculateFoodMaintenance(isInCity: Boolean): Float =
            CalculateArmyFoodMaintenanceUseCase.execute(this, isInCity)

    fun dismissByMostMaintenance() = DismissByMostMaintenanceUseCase.execute(this)

    override fun getTroopAt(index: Int): Troop? = troops.getOrNull(index)
    override fun contains(troop: Troop): Boolean = army.contains(troop)
    override fun getAllTroops(): Array<Troop?> = army.getAllTroops()
    override fun removeTroop(troop: Troop): Boolean = army.removeTroop(troop)
    override fun setTroopAt(index: Int, troop: Troop?) = army.setTroopAt(index, troop)

    internal fun removeTroopAt(index: Int): Troop? {
        if (index !in troops.indices) return null
        val removedTroop = troops[index]
        troops[index] = null
        return removedTroop
    }

    fun addTroop(troop: Troop): Boolean = army.addTroop(troop)

    internal fun swapTroops(index1: Int, index2: Int) {
        if (index1 !in troops.indices || index2 !in troops.indices) return
        val temporary = troops[index1]
        troops[index1] = troops[index2]
        troops[index2] = temporary
    }

    override fun write(json: Json) {
        json.writeArrayStart("slots")
        for (troop in troops) json.writeValue(troop)
        json.writeArrayEnd()
    }

    /** Читает сохранённые значения до загрузки правил. Номера партии на этом этапе ещё неизвестны. */
    override fun read(json: Json, jsonData: JsonValue) {
        val slots = jsonData.get("slots") ?: return
        val fields = mutableMapOf<Int, Set<String>>()
        savedFields = fields
        for (index in troops.indices) {
            val data = if (index < slots.size) slots.get(index) else null
            if (data == null || !data.has("amount")) {
                troops[index] = null
                continue
            }
            fields[index] = data.mapTo(HashSet()) { it.name }
            val troop =
                    if (data.has("speed") || data.has("maxHealth") || data.has("currentHealth")) {
                        json.readValue(Troop::class.java, data)
                    } else {
                        TroopFactory.createWithId(
                            data.getInt("id", 0), data.getString("unitName", "Spearman"),
                            data.getInt("amount", 0), troopSource
                        )
                    }
            require(troop.antiCavalryDamageBonusPercent >= 0) {
                "Negative anti-cavalry damage bonus for ${troop.unitName}"
            }
            troop.restoreFormationIfMissing()
            troops[index] = troop
        }
    }

    override fun finishBattle() = super<IArmy>.finishBattle()
    fun copySlots(): Array<Troop?> = troops

    /** Копирует контейнер слотов с прежними ссылками на войска; для независимого снимка города используется Army.deepCopy. */
    fun clone(): ArmyInfo {
        val copy = ArmyInfo(ownerOrNull, maxSlots)
        for (index in troops.indices) copy.setTroopAt(index, troops[index])
        return copy
    }
    override fun getBattleMorale(): Int = hero?.morale ?: 0
    override fun getBattleLuck(): Int = hero?.luck ?: 1

    /** Только до привязки правил. Не удерживаем дерево JSON всей партии через родительские ссылки слота. */
    @Transient
    private var savedFields: MutableMap<Int, Set<String>>? = null

    /** Дополняет старые слоты правилами карты. В партии вызывается после резервирования всех известных ID. */
    internal fun restoreSlots(
        source: ITroopDefinitionSource,
        ids: com.unciv.pure.domain.scenario.SessionIds? = null
    ) {
        for (index in troops.indices) {
            val troop = troops[index] ?: continue
            val id = if (troop.id <= 0 && ids != null) ids.nextTroop() else troop.id
            val fields = savedFields?.get(index)
            if (fields == null) {
                if (id != troop.id) troops[index] = troop.copyForArmy(id)
                continue
            }
            val name = troop.unitName
            if ("speed" !in fields && "maxHealth" !in fields && "currentHealth" !in fields) {
                troops[index] = TroopFactory.createWithId(id, name, troop.amount, source)
                continue
            }
            val support = if ("supportBonusPercent" in fields) troop.supportBonusPercent
            else source.getSupportBonusPercent(name).coerceAtLeast(0)
            val restored = if (id == troop.id && support == troop.supportBonusPercent) troop
            else troop.copyForArmy(id, support)
            if ("flanking" !in fields) restored.flanking = source.getFlankingProfile(name)
            if ("rangedShot" !in fields) restored.rangedShot = source.getRangedShotProfile(name)
            if ("ignoresMovementFormationPenalty" !in fields)
                restored.ignoresMovementFormationPenalty =
                        source.ignoresMovementFormationPenalty(name)
            if ("isCavalry" !in fields) restored.isCavalry = source.isCavalry(name)
            if ("antiCavalryDamageBonusPercent" !in fields)
                restored.antiCavalryDamageBonusPercent =
                        source.getAntiCavalryDamageBonusPercent(name)
            troops[index] = restored
        }
        savedFields = null
    }
}
