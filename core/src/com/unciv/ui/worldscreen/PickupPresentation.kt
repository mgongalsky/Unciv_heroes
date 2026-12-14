package com.unciv.ui.worldscreen

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.unciv.pure.application.visitable.PickupCollected
import com.unciv.ui.images.ImageGetter
import java.io.Closeable

/** Связывает события одной партии с изображениями видимых клеток текущего экрана. */
internal class PickupPresentation(private val screen: WorldScreen) {
    private var queue: PickupPresentationQueue? = null
    private var subscription: Closeable? = null
    val busy get() = queue?.busy == true

    fun attach() {
        if (subscription != null) return
        // Запоздалое событие старой подписки попадёт только в уже отсоединённую очередь.
        val current = PickupPresentationQueue(::show)
        queue = current
        subscription = screen.gameInfo.observePickups { event ->
            current.enqueue(event)
            Gdx.app.postRunnable {
                if (queue === current) screen.shouldUpdate = true
            }
        }
    }

    fun detach() {
        subscription?.close()
        subscription = null
        queue?.cancel()
        queue = null
        screen.shouldUpdate = true
    }

    /** Запрашиваем и последний кадр для обновления кнопок при отключённой непрерывной отрисовке. */
    fun advance(delta: Float) {
        val current = queue ?: return
        if (!current.busy) return
        current.advance(delta)
        if (!current.busy) screen.shouldUpdate = true
        Gdx.graphics.requestRendering()
    }

    private fun show(event: PickupCollected): PickupPresentationQueue.Fade? {
        val tile = screen.gameInfo.tileMap[Vector2(event.x, event.y)]
        val groups = screen.mapHolder.tileGroups[tile] ?: return null
        val viewer = if (screen.fogOfWar) screen.selectedCiv else screen.viewingCiv
        fun visible() = screen.game.settings.showResourcesAndImprovements && tile.improvement == null &&
            viewer === (if (screen.fogOfWar) screen.selectedCiv else screen.viewingCiv) &&
            groups.any { it.isViewable(viewer) }
        if (!visible()) return null
        val images = mutableListOf<Image>()
        for (group in groups) {
            if (!group.isViewable(viewer)) continue
            val path = group.tileSetStrings.getTile(event.kind.name)
            if (!ImageGetter.imageExists(path)) continue
            val image = ImageGetter.getImage(path)
            group.sizeAndPlaceOverHex(image)
            group.baseLayerGroup.addActor(image)
            images.add(image)
        }
        if (images.isEmpty()) return null
        return object : PickupPresentationQueue.Fade {
            override fun setOpacity(alpha: Float): Boolean {
                if (!visible() || images.none { it.parent != null }) return false
                for (image in images) image.color.a = alpha
                return true
            }

            override fun remove() {
                for (image in images) image.remove()
            }
        }
    }
}
