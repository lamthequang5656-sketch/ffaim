package com.ffaim
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import java.util.concurrent.CopyOnWriteArrayList

class EspView(ctx: Context) : View(ctx) {
    data class Box(val x: Float, val y: Float, val w: Float, val h: Float, val dist: Int)
    private val list = CopyOnWriteArrayList<Box>()
    var fovRadius = 0f
    var showFov = false
    var showLine = true
    var showHp = true
    var showName = true
    var showDist = true

    private val boxPaint = Paint().apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 3f; isAntiAlias = true }
    private val linePaint = Paint().apply { color = Color.WHITE; strokeWidth = 2f; isAntiAlias = true; alpha = 200 }
    private val fovPaint = Paint().apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 2f; isAntiAlias = true; alpha = 120 }
    private val hpPaint = Paint().apply { color = Color.GREEN; strokeWidth = 4f; isAntiAlias = true }
    private val txt = Paint().apply { color = Color.WHITE; textSize = 26f; isAntiAlias = true }
    private val distTxt = Paint().apply { color = Color.YELLOW; textSize = 26f; isAntiAlias = true }

    fun setBoxes(b: List<Box>) { list.clear(); list.addAll(b); postInvalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        if (showFov && fovRadius > 0f) canvas.drawCircle(cx, cy, fovRadius, fovPaint)
        for (b in list) {
            val topX = b.x + b.w / 2f
            if (showLine) canvas.drawLine(cx, cy, topX, b.y, linePaint)
            canvas.drawRect(b.x, b.y, b.x + b.w, b.y + b.h, boxPaint)
            if (showHp) canvas.drawLine(b.x - 8f, b.y, b.x - 8f, b.y + b.h, hpPaint)
            if (showName) canvas.drawText("ENEMY", b.x, b.y - 8f, txt)
            if (showDist) canvas.drawText("${b.dist}m", b.x, b.y + b.h + 26f, distTxt)
        }
    }
}
