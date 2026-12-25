package com.ffaim
import android.app.*
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.view.WindowManager
import kotlin.math.hypot

class AimService : Service() {
    private lateinit var proj: MediaProjection
    private var vd: VirtualDisplay? = null
    private lateinit var reader: ImageReader
    private var esp: EspView? = null
    private var running = true
    private var lastSwipe = 0L
    companion object {
        const val ESP_ON = true
        const val AIM_ON = false
        const val FOV = 220
        const val NECK = 14
        const val MINRED = 6
        const val TICK = 100L
        const val SWIPE = 60L
        const val MAXDRAG = 120f
        const val GAIN = 0.55f
        const val BOX_W = 60
        const val BOX_H = 140
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        val code = i?.getIntExtra("code",0) ?: return START_NOT_STICKY
        val data = i.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        proj = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data)
        startForeground(1, notif())
        if (ESP_ON) {
            esp = EspView(this)
            val wm = getSystemService(WINDOW_SERVICE) as WindowManager
            wm.addView(esp, WindowManager.LayoutParams(-1,-1,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT))
        }
        val m = resources.displayMetrics
        reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2)
        vd = proj.createVirtualDisplay("aim", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
        Thread { loop() }.start()
        return START_STICKY
    }
    data class Hit(val x: Float, val y: Float)
    private fun findAll(b: java.nio.ByteBuffer, st: Int, w: Int, h: Int, ps: Int): List<Hit> {
        val cx = w/2; val cy = h/2
        val pts = ArrayList<Hit>()
        for (y in (cy-FOV)..(cy+FOV) step 4) {
            if (y<0||y>=h) continue
            val rb = y*st
            for (x in (cx-FOV)..(cx+FOV) step 4) {
                if (x<0||x>=w) continue
                val idx = rb + x*ps
                if (idx+2 >= b.limit()) continue
                val r = b.get(idx).toInt() and 0xFF
                val g = b.get(idx+1).toInt() and 0xFF
                val bl = b.get(idx+2).toInt() and 0xFF
                if (r>=190 && g<=90 && bl<=90) pts.add(Hit(x.toFloat(), y.toFloat()))
            }
        }
        val out = ArrayList<Hit>()
        val used = BooleanArray(pts.size)
        for (i in pts.indices) {
            if (used[i]) continue
            var sx = 0f; var sy = 0f; var n = 0
            for (j in i until pts.size) {
                if (used[j]) continue
                if (hypot(pts[i].x-pts[j].x, pts[i].y-pts[j].y) < 30f) {
                    used[j] = true; sx += pts[j].x; sy += pts[j].y; n++
                }
            }
            if (n >= MINRED) out.add(Hit(sx/n, sy/n))
        }
        return out
    }
    private fun notif(): Notification {
        val id = "ffaim"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(id, "aim", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, id).setContentTitle("FFAim").setSmallIcon(android.R.drawable.ic_menu_compass).build()
    }
    override fun onDestroy() { running = false; vd?.release(); proj.stop(); super.onDestroy() }
    override fun onBind(i: Intent?): IBinder? = null
}
    private fun loop() {
        while (running) {
            val img = try { reader.acquireLatestImage() } catch (e: Exception) { null }
            if (img == null) { Thread.sleep(50); continue }
            val pl = img.planes[0]; val b = pl.buffer
            val w = img.width; val h = img.height
            val hits = findAll(b, pl.rowStride, w, h, pl.pixelStride)
            img.close()
            if (ESP_ON && esp != null) {
                esp?.setBoxes(hits.map { EspView.Box(it.x - BOX_W/2f, it.y - BOX_H + 20f, BOX_W.toFloat(), BOX_H.toFloat()) })
            }
            if (AIM_ON && hits.isNotEmpty()) {
                val cx = w/2f; val cy = h/2f
                var best = hits[0]; var bestD = Float.MAX_VALUE
                for (t in hits) {
                    val d = hypot(t.x - cx, t.y - cy)
                    if (d < bestD) { bestD = d; best = t }
                }
                val dx = best.x - cx; val dy = best.y + NECK - cy
                if (hypot(dx,dy) > 15f && System.currentTimeMillis()-lastSwipe >= TICK) {
                    val a = AimAccessibility.instance
                    if (a != null) {
                        var mx = dx*GAIN; var my = dy*GAIN
                        val l = hypot(mx,my)
                        if (l > MAXDRAG) { mx = mx/l*MAXDRAG; my = my/l*MAXDRAG }
                        a.swipe(cx, cy, cx+mx, cy+my, SWIPE)
                        lastSwipe = System.currentTimeMillis()
                    }
                }
            }
            Thread.sleep(TICK)
        }
    }
