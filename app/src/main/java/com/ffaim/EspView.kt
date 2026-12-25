package com.ffaim
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import java.util.concurrent.CopyOnWriteArrayList

class EspView(ctx: Context) : View(ctx) {
    data class Box(val x: Float, val y: Float, val w: Float, val h: Float)
    private val list = CopyOnWriteArrayList<Box>()
    private val paint = Paint().apply {
        color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 3f; isAntiAlias = true
    }
    private val txt = Paint().apply { color = Color.YELLOW; textSize = 28f; isAntiAlias = true }
    fun setBoxes(b: List<Box>) { list.clear(); list.addAll(b); postInvalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        for (b in list) {
            canvas.drawRect(b.x, b.y, b.x + b.w, b.y + b.h, paint)
            canvas.drawText("ENEMY", b.x, b.y - 6f, txt)
        }
    }
}
