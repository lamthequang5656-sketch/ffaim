package com.ffaim
import android.app.*
import android.app.ActivityManager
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
    private var lastFire = 0L
    companion object {
        var ESP_ON = true
        var AIM_ON = false
        var FIRE_ON = true
        var NECK = 8
        var GAIN = 0.9f
        var TICK = 60L
        var SWIPE = 40L
        var MAXDRAG = 200f
        // ==== toa do nut BAN, ti le theo man hinh (0..1) ====
        // chinh cho khop layout FF cua m:
        // vd nut ban o goc phai duoi -> 0.86 / 0.72
        const val FIRE_X = 0.86f
        const val FIRE_Y = 0.72f
        const val FIRE_CD = 220L   // nghi giua 2 phat
        const val LOCK_DIST = 45f  // tam <= 45px thi coi nhu da khoa vao dich
        const val FOV = 220
        const val MINRED = 10
        const val BOX_W = 60
        const val BOX_H = 140
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        val prefs = getSharedPreferences("ffaim", MODE_PRIVATE)
        ESP_ON = prefs.getBoolean("esp", true)
        AIM_ON = prefs.getBoolean("aim", false)
        FIRE_ON = prefs.getBoolean("fire", true)
        NECK = when (prefs.getInt("point", 1)) { 3 -> 8; 2 -> 45; else -> 16 }
        if (prefs.getInt("strength", 2) == 1) {
            GAIN = 0.35f; TICK = 100L; SWIPE = 80L; MAXDRAG = 100f
        } else {
            GAIN = 0.9f; TICK = 60L; SWIPE = 40L; MAXDRAG = 200f
        }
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
    private fun inFF(): Boolean {
        val pkg = AimAccessibility.instance?.currentPkg ?: ""
        if (pkg.isNotEmpty()) return pkg.contains("freefire", true)
        val am = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val top = am.runningAppProcesses?.maxByOrNull { it.importance }?.processName ?: ""
        return top.contains("freefire", true)
    }
    private fun loop() {
        while (running) {
            if (!inFF()) { esp?.setBoxes(emptyList()); Thread.sleep(300); continue }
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
                val now = System.currentTimeMillis()
                val dist = hypot(dx, dy)
                if (dist > 5f && now - lastSwipe >= TICK) {
                    val a = AimAccessibility.instance
                    if (a != null) {
                        var mx = dx*GAIN; var my = dy*GAIN
                        val l = hypot(mx,my)
                        if (l > MAXDRAG) { mx = mx/l*MAXDRAG; my = my/l*MAXDRAG }
                        a.swipe(cx, cy, cx+mx, cy+my, SWIPE)
                        lastSwipe = now
                    }
                }
                // ONESHOT: tam da khoa vao dich -> tap nut ban
                if (FIRE_ON && dist <= LOCK_DIST && now - lastFire >= FIRE_CD) {
                    val a = AimAccessibility.instance
                    if (a != null) {
                        val fx = w * FIRE_X; val fy = h * FIRE_Y
                        a.swipe(fx, fy, fx + 2f, fy, 25L)
                        lastFire = now
                    }
                }
            }
            Thread.sleep(TICK)
        }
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
                if (r>=200 && g>=10 && g<=70 && bl<=60) pts.add(Hit(x.toFloat(), y.toFloat()))
            }
        }
        val used = BooleanArray(pts.size)
        val out = ArrayList<Hit>()
        for (i in pts.indices) {
            if (used[i]) continue
            val group = ArrayList<Int>()
            for (j in i until pts.size) {
                if (used[j]) continue
                if (hypot(pts[i].x-pts[j].x, pts[i].y-pts[j].y) < 30f) { used[j] = true; group.add(j) }
            }
            if (group.size >= MINRED) {
                var minX=Float.MAX_VALUE; var maxX=0f; var minY=Float.MAX_VALUE; var maxY=0f
                var sx=0f; var sy=0f
                for (k in group) {
                    val p = pts[k]; sx += p.x; sy += p.y
                    if (p.x<minX) minX=p.x; if (p.x>maxX) maxX=p.x
                    if (p.y<minY) minY=p.y; if (p.y>maxY) maxY=p.y
                }
                val bw = maxX-minX; val bh = maxY-minY
                if (bw >= bh * 1.5f) out.add(Hit(sx/group.size, sy/group.size))
            }
        }
        return out
    }
    private fun notif(): Notification {
        val id = "ffaim"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(id, "aim", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, id).setContentTitle("FFAim dang chay").setSmallIcon(android.R.drawable.ic_menu_compass).build()
    }
    override fun onDestroy() { running = false; vd?.release(); proj.stop(); super.onDestroy() }
    override fun onBind(i: Intent?): IBinder? = null
}
