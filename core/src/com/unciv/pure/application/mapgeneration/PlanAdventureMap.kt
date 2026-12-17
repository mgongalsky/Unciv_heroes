package com.unciv.pure.application.mapgeneration

import com.unciv.pure.domain.mapgeneration.AdventureRewards
import com.unciv.pure.domain.mapgeneration.AdventureRoads
import com.unciv.pure.domain.visitable.PickupKind
import java.util.ArrayDeque
import kotlin.random.Random

/** Планирует содержимое проходимой суши без изменения карты и без расходования случайности партии. */
object PlanAdventureMap {
    /** Занятая клетка может оставаться проходимой. Для поселения дополнительно требуется подходящий рельеф. */
    data class Cell(
        val neighbors: List<Int>, val cost: Int = 1, val available: Boolean = true,
        val start: Boolean = false, val village: Boolean = false, val settleable: Boolean = true
    )

    /** Соседние находки принадлежат одной зоне охраны. */
    data class Guard(val cell: Int, val amount: Int, val rewards: Map<Int, PickupKind>)

    /** Индексы результата относятся к тому же упорядоченному снимку, что и вход. */
    data class Plan(
        val roads: Set<Int>, val newVillages: Set<Int>,
        val freeRewards: Map<Int, PickupKind>, val guards: List<Guard>
    )

    fun generate(
        cells: List<Cell>, seed: Long, kinds: List<PickupKind>,
        allowGuards: Boolean = true, allowVillages: Boolean = true
    ): Plan {
        val random = Random(seed xor 0x414456454E54L)
        val graph = cells.map { it.neighbors.distinct().sorted() }
        require(graph.indices.all { i -> graph[i].all { it in cells.indices && it != i && i in graph[it] } })
        val order = cells.indices.shuffled(random)
        val starts = cells.indices.filter { cells[it].start }
        val villages = cells.indices.filterTo(mutableSetOf()) { cells[it].village }
        val added = linkedSetOf<Int>()
        val free = linkedMapOf<Int, PickupKind>()
        val guards = mutableListOf<Guard>()
        val occupied = (starts + villages).toMutableSet()
        fun vacant(i: Int) = cells[i].available && i !in occupied

        // Обход по реальным связям учитывает берега, проходы и шов замкнутой карты.
        fun around(center: Int, radius: Int): Set<Int> {
            val seen = linkedSetOf(center)
            var layer = listOf(center)
            repeat(radius) {
                layer = layer.flatMap { graph[it] }.filter { seen.add(it) }
            }
            return seen
        }

        val safe = starts.flatMapTo(mutableSetOf()) { around(it, 3) }
        val targets = (starts + villages).toMutableSet()
        if (allowVillages) {
            // Сначала обеспечиваем возможность расширения рядом с каждым стартом.
            val tooClose = targets.flatMapTo(mutableSetOf()) { around(it, 3) }
            fun addVillage(i: Int) {
                added.add(i)
                occupied.add(i)
                targets.add(i)
                tooClose.addAll(around(i, 4))
            }
            for (start in starts) {
                val nearby = around(start, 7)
                if (nearby.any { it in villages + added && it !in safe }) continue
                order.firstOrNull { it in nearby && it !in tooClose && vacant(it) && cells[it].settleable }
                    ?.let { addVillage(it) }
            }
            for (i in order) {
                if (villages.size + added.size >= cells.size / 70) break
                if (i !in tooClose && vacant(i) && cells[i].settleable) addVillage(i)
            }
        }
        val roads = AdventureRoads.connect(graph, cells.map { it.cost }, targets)
        val pool = kinds.distinct().filter { AdventureRewards.value(it) > 0 }
        if (pool.isEmpty()) return Plan(roads, added, free, guards)
        for (start in starts) {
            val nearby = around(start, 3)
            val cell = order.firstOrNull { it in nearby && vacant(it) && it !in roads }
                ?: order.firstOrNull { it in nearby && vacant(it) } ?: continue
            free[cell] = if (PickupKind.Gold in pool) PickupKind.Gold else pool.first()
            occupied.add(cell)
        }
        val spaced = free.keys.flatMapTo(mutableSetOf()) { around(it, 2) }
        for (i in order) {
            if (free.size >= starts.size + cells.size / 55) break
            if (!vacant(i) || i in spaced || i in roads) continue
            free[i] = pool.random(random)
            occupied.add(i)
            spaced.addAll(around(i, 2))
        }
        if (!allowGuards) return Plan(roads, added, free, guards)

        val blocked = mutableSetOf<Int>()
        val excluded = mutableSetOf<Int>()
        val protectedRoutes = safe + targets + roads + free.keys
        for (i in order) {
            if (guards.size >= cells.size / 65) break
            if (i in excluded || !vacant(i) || graph[i].size < 3) continue
            val zone = graph[i].toSet() + i
            if (zone.any { it in protectedRoutes || it in blocked }) continue
            val approach = graph[i].firstOrNull { near -> graph[near].any { it !in zone && it !in blocked } }
                ?: continue
            val slots = graph[i].filter { it != approach && vacant(it) }.shuffled(random)
            if (slots.isEmpty() || !keepsPassage(graph, blocked, zone)) continue
            val count = minOf(slots.size, 1 + guards.size % 3)
            val rewards = slots.take(count).associateWith { pool.random(random) }
            guards.add(Guard(i, AdventureRewards.guardCount(rewards.values.toList()), rewards))
            blocked.addAll(zone)
            excluded.addAll(around(i, 4))
            occupied.addAll(rewards.keys)
            occupied.add(i)
        }
        return Plan(roads, added, free, guards)
    }

    /**
     * Удаление связной зоны не разрезает остров, если все её свободные внешние соседи
     * по-прежнему соединены. Обход заканчивается сразу после достижения последнего соседа.
     */
    private fun keepsPassage(graph: List<List<Int>>, blocked: Set<Int>, zone: Set<Int>): Boolean {
        val boundary = zone.flatMapTo(mutableSetOf()) { graph[it] }
        boundary.removeAll(zone)
        boundary.removeAll(blocked)
        if (boundary.isEmpty()) return false
        val first = boundary.first()
        val queue = ArrayDeque<Int>()
        val seen = mutableSetOf(first)
        queue.add(first)
        boundary.remove(first)
        while (queue.isNotEmpty() && boundary.isNotEmpty()) {
            for (next in graph[queue.removeFirst()]) {
                if (next in blocked || next in zone || !seen.add(next)) continue
                boundary.remove(next)
                queue.add(next)
            }
        }
        return boundary.isEmpty()
    }
}
