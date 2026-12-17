package com.unciv.pure.domain.mapgeneration

import java.util.PriorityQueue

/** Строит дороги между целями на графе проходимой суши. Индексы клеток задают стабильный порядок. */
object AdventureRoads {
    /** Снимок расстояния позволяет отбрасывать устаревшие записи без поиска внутри очереди. */
    private data class Step(val cell: Int, val distance: Long)

    /**
     * Стоимость входа положительна. Соседство симметрично и уже учитывает замыкание карты.
     * Возвращает только клетки законченных маршрутов, включая оба конца каждой дороги.
     */
    fun connect(neighbors: List<List<Int>>, costs: List<Int>, targets: Collection<Int>): Set<Int> {
        val cells = neighbors.indices
        require(costs.size == neighbors.size && costs.all { it > 0 })
        require(targets.all { it in cells })
        require(cells.all { cell -> neighbors[cell].all { it in cells && cell in neighbors[it] } })
        val remaining = targets.toSortedSet()
        if (remaining.size < 2) return emptySet()
        val roads = linkedSetOf<Int>()
        val distance = LongArray(neighbors.size) { Long.MAX_VALUE }
        val parent = IntArray(neighbors.size) { -1 }
        val queue = PriorityQueue(compareBy<Step> { it.distance }.thenBy { it.cell })

        fun addSource(cell: Int) {
            distance[cell] = 0L
            parent[cell] = -1
            queue.add(Step(cell, 0L))
        }

        while (remaining.isNotEmpty()) {
            // Пустая очередь означает, что остальные цели лежат на других островах.
            if (queue.isEmpty()) {
                val root = remaining.first()
                remaining.remove(root)
                addSource(root)
                if (remaining.isEmpty()) break
            }
            val (cell, cost) = queue.remove()
            if (cost != distance[cell]) continue
            if (remaining.remove(cell)) {
                // Новая ветка становится набором источников Дейкстры. Старые пути остаются
                // допустимыми верхними границами, поэтому полный перезапуск поиска не нужен.
                var current = cell
                while (distance[current] != 0L) {
                    val previous = parent[current]
                    roads.add(current)
                    addSource(current)
                    current = previous
                }
                roads.add(current)
                continue
            }
            for (next in neighbors[cell]) {
                val candidate = cost + costs[next]
                if (candidate >= distance[next]) continue
                distance[next] = candidate
                parent[next] = cell
                queue.add(Step(next, candidate))
            }
        }
        return roads
    }
}
