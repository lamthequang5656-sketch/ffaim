package com.ffaim
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView

class MenuView(private val ctx: Context) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var root: View? = null

    fun show() {
        val ll = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#CC111111"))
            setPadding(24, 20, 24, 20)
        }
        val title = TextView(ctx).apply {
            text = "PROXY (keo di chuyen)"
            setTextColor(Color.parseColor("#FFDD00")); textSize = 12f
        }
        ll.addView(title)

        fun cb(label: String, get: () -> Boolean, set: (Boolean) -> Unit) {
            ll.addView(CheckBox(ctx).apply {
                text = label; setTextColor(Color.WHITE); textSize = 12f; isChecked = get()
                setOnCheckedChangeListener { _, v -> set(v) }
            })
        }
        cb("ESP", { AimService.ESP_ON }) { AimService.ESP_ON = it }
        cb("TIA", { AimService.LINE_ON }) { AimService.LINE_ON = it }
        cb("THANH MAU", { AimService.HP_ON }) { AimService.HP_ON = it }
        cb("TEN", { AimService.NAME_ON }) { AimService.NAME_ON = it }
        cb("SO MET", { AimService.DIST_ON }) { AimService.DIST_ON = it }
        cb("VONG FOV", { AimService.FOV_RING_ON }) { AimService.FOV_RING_ON = it }
        cb("AIM", { AimService.AIM_ON }) { AimService.AIM_ON = it }
        cb("ONESHOT", { AimService.FIRE_ON }) { AimService.FIRE_ON = it }
        cb("FAST FIRE", { AimService.FAST_FIRE }) { AimService.FAST_FIRE = it }
        cb("DAN DUOI", { AimService.LEAD_ON }) { AimService.LEAD_ON = it }

        ll.addView(Button(ctx).apply {
            text = "POINT: " + pointName(AimService.NECK_ID)
            setOnClickListener {
                AimService.NECK_ID = (AimService.NECK_ID + 1) % 3
                text = "POINT: " + pointName(AimService.NECK_ID)
            }
        })
        ll.addView(Button(ctx).apply { text = "X"; setOnClickListener { hide() } })

        val p = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { x = 30; y = 160; gravity = Gravity.TOP or Gravity.START }

        var dx = 0f; var dy = 0f
        title.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { dx = e.rawX - p.x; dy = e.rawY - p.y; true }
                MotionEvent.ACTION_MOVE -> { p.x = (e.rawX - dx).toInt(); p.y = (e.rawY - dy).toInt(); wm.updateViewLayout(ll, p); true }
                else -> false
            }
        }
        root = ll
        wm.addView(ll, p)
    }

    private fun pointName(v: Int) = when (v) { 0 -> "HEAD"; 2 -> "BODY"; else -> "NECK" }

    fun hide() {
        root?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        root = null
    }
}
