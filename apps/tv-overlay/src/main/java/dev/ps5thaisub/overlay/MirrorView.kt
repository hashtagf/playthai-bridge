package dev.ps5thaisub.overlay

import android.content.Context
import android.graphics.*
import android.view.View

/** Transparent, noninteractive subtitle-window images; never the Mac desktop/game video. */
class MirrorView(context: Context) : View(context) {
    private var frame: MirrorFrame? = null
    private var images = emptyList<Bitmap>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    fun update(value: MirrorFrame) {
        val decoded = value.layers.map { BitmapFactory.decodeByteArray(it.png, 0, it.png.size) }
        if (decoded.any { it == null }) {
            decoded.filterNotNull().forEach { it.recycle() }
            throw IllegalArgumentException("Invalid PNG")
        }
        images = decoded.filterNotNull()
        frame = value
        invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val current = frame ?: return
        val w = minOf(width.toFloat(), height * current.aspect)
        val h = w / current.aspect
        val left = (width - w) / 2; val top = (height - h) / 2
        current.layers.zip(images).forEach { (layer, image) ->
            canvas.drawBitmap(image, null, RectF(left + layer.x*w, top + layer.y*h,
                left + (layer.x+layer.width)*w, top + (layer.y+layer.height)*h), paint)
        }
    }
}
