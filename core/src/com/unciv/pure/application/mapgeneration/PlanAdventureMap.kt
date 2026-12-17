package com.unciv.pure.application.mapgeneration

import com.unciv.pure.domain.mapgeneration.AdventureRewards
import com.unciv.pure.domain.mapgeneration.AdventureRoads
import com.unciv.pure.domain.visitable.PickupKind
import java.util.ArrayDeque
import kotlin.random.Random

/** Планирует содержимое проходимой суши без изменения карты и расходования случайности партии. */
object PlanAdventureMap {
    /** На месторождении может стоять отряд, но нельзя размещать новую находку или деревню. */
    data class Cell(
        val neighbors: List<Int>, val cost: Int = 1, val available: Boolean = true,
        val start: Boolean = false, val village: Boolean = false, val settleable: Boolean = true,
        val canStand: Boolean = available
    )

    /** Численность указана в эквиваленте крестьян. */
    data class Guard(val cell: Int, val amount: Int, val rewards: Map<Int, PickupKind>)

    data class Plan(
        val roads: Set<Int>, val newVillages: Set<Int>,
        val freeRewards: Map<Int, PickupKind>, val guards: List<Guard>
    )

    fun generate(
        cells: List<Cell>, seed: Long, kinds: List<PickupKind>,
        allowGuards: Boolean = true, allowVillages: Boolean = true
    ): Plan {
        val graph = cells.map { it.neighbors.distinct().sorted() }
        require(graph.indices.all { i -> graph[i].all { it in cells.indices && it != i && i in graph[it] } })
        val pool = kinds.distinct().filter { AdventureRewards.value(it) > 0 }
        val fixed = cells.count { it.start || it.village }
        val random = Random(seed xor 0x414456454E54L)
        fun layout() = generateLayout(cells, graph, pool, allowGuards, allowVillages, random)
        var best = layout()
        if (!allowGuards || pool.isEmpty()) return best
        repeat(7) {
            val target = 2 * (fixed + best.newVillages.size)
            if (best.guards.size >= target || target * 3 > cells.size * 30 / 100) return best
            val candidate = layout()
            if (candidate.newVillages.size >= best.newVillages.size && candidate.guards.size > best.guards.size)
                best = candidate
        }
        return best
    }

    private fun generateLayout(
        cells: List<Cell>, graph: List<List<Int>>, pool: List<PickupKind>,
        allowGuards: Boolean, allowVillages: Boolean, random: Random
    ): Plan {
        val order = cells.indices.shuffled(random)
        val starts = cells.indices.filter { cells[it].start }
        val villages = cells.indices.filterTo(mutableSetOf()) { cells[it].village }
        val added = linkedSetOf<Int>()
        val free = linkedMapOf<Int, PickupKind>()
        val guards = mutableListOf<Guard>()
        val occupied = (starts + villages).toMutableSet()
        fun vacant(i: Int) = cells[i].available && i !in occupied
        fun around(center: Int, radius: Int): Set<Int> {
            val seen = linkedSetOf(center)
            var layer = listOf(center)
            repeat(radius) { layer = layer.flatMap { graph[it] }.filter { seen.add(it) } }
            return seen
        }
        val safe = starts.flatMapTo(mutableSetOf()) { around(it, 3) }
        val targets = (starts + villages).toMutableSet()
        if (allowVillages) {
            val tooClose = targets.flatMapTo(mutableSetOf()) { around(it, 3) }
            fun addVillage(i: Int) {
                added.add(i)
                occupied.add(i)
                targets.add(i)
                tooClose.addAll(around(i, 4))
            }
            for (start in starts) {
                val nearby = around(start, 7)
                if (nearby.any { (it in villages || it in added) && it !in safe }) continue
                for (radius in 4..7) {
                    val area = around(start, radius)
                    val site = order.firstOrNull { it in area && it !in tooClose && vacant(it) && cells[it].settleable } ?: continue
                    addVillage(site)
                    break
                }
            }
            for (i in order) {
                if (villages.size + added.size >= cells.size / 70) break
                if (i !in tooClose && vacant(i) && cells[i].settleable) addVillage(i)
            }
        }
        val roads = AdventureRoads.connect(graph, cells.map { it.cost }, targets)
        if (pool.isEmpty()) return Plan(roads, added, free, guards)
        for (start in starts) {
            val nearby = around(start, 3)
            val cell = order.firstOrNull { it in nearby && vacant(it) && it !in roads }
                ?: order.firstOrNull { it in nearby && vacant(it) } ?: continue
            free[cell] = if (PickupKind.Gold in pool) PickupKind.Gold else pool.first()
            occupied.add(cell)
        }
        val uses = pool.associateWith { 0 }.toMutableMap()
        fun draw(excluded: Collection<PickupKind> = emptyList()): PickupKind {
            val choices = pool.filterNot { it in excluded }.ifEmpty { pool }
            val kind = choices.shuffled(random).minByOrNull { uses.getValue(it) }!!
            uses[kind] = uses.getValue(kind) + 1
            return kind
        }
        val blocked = mutableSetOf<Int>()
        if (allowGuards) {
            val protectedRoutes = (safe + targets + roads + free.keys).toMutableSet()
            val limit = cells.size * 30 / 100
            fun placeGuard(i: Int): Boolean {
                if (!cells[i].canStand || i in blocked || graph[i].size < 2) return false
                val zone = graph[i].toSet() + i
                if (blocked.size + zone.size > limit || zone.any { it in protectedRoutes || it in blocked }) return false
                if (graph[i].size == 2 && graph[i].any { near -> graph[near].none { it !in zone && it !in blocked } }) return false
                // Для подхода сначала используем клетку, на которую нельзя положить находку.
                val approach = graph[i].filter { near ->
                    cells[near].canStand && graph[near].any { it !in zone && it !in blocked }
                }.minByOrNull { if (vacant(it)) 1 else 0 } ?: return false
                val slots = graph[i].filter { it != approach && vacant(it) }
                if (slots.isEmpty() || !keepsPassage(graph, blocked, zone)) return false
                protectedRoutes.add(graph[approach].first { it !in zone && it !in blocked })
                val rewards = linkedMapOf<Int, PickupKind>()
                for (slot in slots.shuffled(random).take(1 + guards.size % 3))
                    rewards[slot] = draw(rewards.values)
                guards.add(Guard(i, AdventureRewards.guardCount(rewards.values.toList()), rewards))
                blocked.addAll(zone)
                return true
            }
            val candidates = targets.shuffled(random).map { village ->
                val close = around(village, 5)
                (close.shuffled(random) + (around(village, 7) - close).shuffled(random)).iterator()
            }
            repeat(3) {
                for (options in candidates) {
                    while (options.hasNext()) if (placeGuard(options.next())) break
                }
            }
            val minimum = maxOf(targets.size * 2, cells.size / 35)
            for (i in order) {
                if (guards.size >= minimum || blocked.size + 3 > limit) break
                placeGuard(i)
            }
        }
        val spaced = free.keys.flatMapTo(mutableSetOf()) { around(it, 2) }
        for (i in order) {
            if (free.size >= starts.size + cells.size / 45) break
            if (!vacant(i) || i in blocked || i in spaced || i in roads) continue
            free[i] = draw()
            occupied.add(i)
            spaced.addAll(around(i, 2))
        }
        return Plan(roads, added, free, guards)
    }

    /** Все свободные соседи удаляемой зоны должны оставаться связными. */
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
