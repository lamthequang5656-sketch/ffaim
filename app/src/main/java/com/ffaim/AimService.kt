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
    private var menu: MenuView? = null
    private var running = true
    private var lastSwipe = 0L
    private var lastFire = 0L
    private var lastFast = 0L
    private var prevX = 0f; private var prevY = 0f; private var prevT = 0L
    companion object {
        var ESP_ON = true
        var LINE_ON = true
        var HP_ON = true
        var NAME_ON = false
        var DIST_ON = true
        var FOV_RING_ON = true
        var AIM_ON = true
        var FIRE_ON = true
        var FAST_FIRE = false
        var LEAD_ON = true
        var NECK_ID = 0
        var GAIN = 0.95f
        var TICK = 50L
        var SWIPE = 35L
        var MAXDRAG = 220f
        const val HEAD_OFF = 0.20f
        const val NECK_OFF = 0.75f
        const val BODY_OFF = 2.2f
        const val LOCK_DIST = 28f
        const val FIRE_X = 0.86f
        const val FIRE_Y = 0.72f
        const val FIRE_CD = 240L
        const val FAST_CD = 90L
        const val FOV = 240
        const val MINRED = 10
        const val MIN_BW = 12f
        const val LEAD_MS = 140f
    }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        val prefs = getSharedPreferences("ffaim", MODE_PRIVATE)
        ESP_ON = prefs.getBoolean("esp", true)
        AIM_ON = prefs.getBoolean("aim", true)
        FIRE_ON = prefs.getBoolean("fire", true)
        NECK_ID = when (prefs.getInt("point", 3)) { 3 -> 0; 2 -> 2; else -> 1 }
        val code = i?.getIntExtra("code",0) ?: return START_NOT_STICKY
        val data = i.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        proj = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data)
        startForeground(1, notif())
        esp = EspView(this)
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        wm.addView(esp, WindowManager.LayoutParams(-1,-1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT))
        menu = MenuView(this); menu?.show()
        val m = resources.displayMetrics
        reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2)
        vd = proj.createVirtualDisplay("aim", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
        Thread { loop() }.start()
        return START_STICKY
    }
    private fun tapFire(w: Int, h: Int) {
        val a = AimAccessibility.instance ?: return
        val fx = w * FIRE_X; val fy = h * FIRE_Y
        a.swipe(fx, fy, fx + 1f, fy, 20L)
    }
    private fun loop() {
        while (running) {
            val img = try { reader.acquireLatestImage() } catch (e: Exception) { null }
            if (img == null) { Thread.sleep(40); continue }
            val pl = img.planes[0]; val b = pl.buffer
            val w = img.width; val h = img.height
            val hits = findAll(b, pl.rowStride, w, h, pl.pixelStride)
            img.close()
            val ev = esp
            if (ev != null) {
                ev.showLine = LINE_ON; ev.showHp = HP_ON; ev.showName = NAME_ON
                ev.showDist = DIST_ON; ev.showFov = FOV_RING_ON; ev.fovRadius = FOV.toFloat()
                ev.setBoxes(if (ESP_ON) hits.map {
                    val bw = it.bw
                    EspView.Box(it.x - bw*0.65f, it.y - bw*0.8f, bw*1.3f, bw*8f, (w*0.35f/bw).toInt())
                } else emptyList())
            }
            if (AIM_ON && hits.isNotEmpty()) {
                val cx = w/2f; val cy = h/2f
                var best = hits[0]; var bestD = Float.MAX_VALUE
                for (t in hits) {
                    val d = hypot(t.x - cx, t.y - cy)
                    if (d < bestD) { bestD = d; best = t }
                }
                val bw = best.bw
                val off = when (NECK_ID) { 0 -> bw*HEAD_OFF; 1 -> bw*NECK_OFF; else -> bw*BODY_OFF }
                var tx = best.x; var ty = best.y + off
                val now = System.currentTimeMillis()
                if (LEAD_ON && prevT > 0) {
                    val dt = (now - prevT).coerceAtLeast(1).toFloat()
                    val vx = (best.x - prevX) / dt
                    val vy = (best.y - prevY) / dt
                    if (hypot(vx, vy) < 1.8f) { tx += vx * LEAD_MS; ty += vy * LEAD_MS }
                }
                prevX = best.x; prevY = best.y; prevT = now
                val dx = tx - cx; val dy = ty - cy
                val dist = hypot(dx, dy)
                if (dist > 3f && now - lastSwipe >= TICK) {
                    val a = AimAccessibility.instance
                    if (a != null) {
                        var mx = dx*GAIN; var my = dy*GAIN
                        val l = hypot(mx,my)
                        if (l > MAXDRAG) { mx = mx/l*MAXDRAG; my = my/l*MAXDRAG }
                        a.swipe(cx, cy, cx+mx, cy+my, SWIPE)
                        lastSwipe = now
                    }
                }
                if (FIRE_ON && dist <= LOCK_DIST && now - lastFire >= FIRE_CD) { tapFire(w, h); lastFire = now }
                if (FAST_FIRE && now - lastFast >= FAST_CD) { tapFire(w, h); lastFast = now }
            } else {
                prevT = 0L
            }
            Thread.sleep(TICK)
        }
    }
    data class Hit(val x: Float, val y: Float, val bw: Float, val bh: Float)
    private fun findAll(b: java.nio.ByteBuffer, st: Int, w: Int, h: Int, ps: Int): List<Hit> {
        val cx = w/2; val cy = h/2
        val pts = ArrayList<Hit>()
        for (y in (cy-FOV)..(cy+FOV) step 3) {
            if (y<0||y>=h) continue
            val rb = y*st
            for (x in (cx-FOV)..(cx+FOV) step 3) {
                if (x<0||x>=w) continue
                val idx = rb + x*ps
                if (idx+2 >= b.limit()) continue
                val r = b.get(idx).toInt() and 0xFF
                val g = b.get(idx+1).toInt() and 0xFF
                val bl = b.get(idx+2).toInt() and 0xFF
                if (r>=200 && g>=10 && g<=70 && bl<=60) pts.add(Hit(x.toFloat(), y.toFloat(), 0f, 0f))
            }
        }
        val used = BooleanArray(pts.size)
        val out = ArrayList<Hit>()
        for (i in pts.indices) {
            if (used[i]) continue
            val group = ArrayList<Int>()
            for (j in i until pts.size) {
                if (used[j]) continue
                if (hypot(pts[i].x-pts[j].x, pts[i].y-pts[j].y) < 28f) { used[j] = true; group.add(j) }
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
                if (bw >= bh * 1.4f && bw >= MIN_BW) out.add(Hit(sx/group.size, sy/group.size, bw, bh))
            }
        }
        return out
    }
    private fun notif(): Notification {
        val id = "ffaim"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(id, "aim", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, id).setContentTitle("proxy dang chay").setSmallIcon(android.R.drawable.ic_menu_compass).build()
    }
    override fun onDestroy() {
        running = false; menu?.hide(); vd?.release(); proj.stop(); super.onDestroy()
    }
    override fun onBind(i: Intent?): IBinder? = null
}
