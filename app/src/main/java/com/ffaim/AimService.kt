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
import android.view.View
import android.view.WindowManager
import kotlin.math.hypot

class AimService : Service() {
    private lateinit var proj: MediaProjection
    private var vd: VirtualDisplay? = null
    private lateinit var reader: ImageReader
    private var running = true
    private var lastSwipe = 0L
    companion object { const val FOV=220; const val NECK=14; const val MINRED=25; const val TICK=100L; const val SWIPE=60L; const val MAXDRAG=120f; const val GAIN=0.55f }
    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        val code = i?.getIntExtra("code",0) ?: return START_NOT_STICKY
        val data = i.getParcelableExtra<Intent>("data") ?: return START_NOT_STICKY
        proj = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).getMediaProjection(code, data)
        startForeground(1, notif())
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        wm.addView(View(this), WindowManager.LayoutParams(-1,-1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT))
        val m = resources.displayMetrics
        reader = ImageReader.newInstance(m.widthPixels, m.heightPixels, PixelFormat.RGBA_8888, 2)
        vd = proj.createVirtualDisplay("aim", m.widthPixels, m.heightPixels, m.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null)
        Thread { loop() }.start()
        return START_STICKY
    }
    private fun loop() {
        while (running) {
            val img = try { reader.acquireLatestImage() } catch (e: Exception) { null }
            if (img == null) { Thread.sleep(50); continue }
            val pl = img.planes[0]; val b = pl.buffer
            val hit = findRed(b, pl.rowStride, img.width, img.height, pl.pixelStride)
            img.close()
            if (hit != null) {
                val cx = img.width/2f; val cy = img.height/2f
                val dx = hit.first - cx; val dy = hit.second - cy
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
    private fun findRed(b: java.nio.ByteBuffer, st: Int, w: Int, h: Int, ps: Int): Pair<Float,Float>? {
        val cx = w/2; val cy = h/2; var sx=0L; var sy=0L; var c=0
        for (y in (cy-FOV)..(cy+FOV) step 3) {
            if (y<0||y>=h) continue
            val rb = y*st
            for (x in (cx-FOV)..(cx+FOV) step 3) {
                if (x<0||x>=w) continue
                val idx = rb + x*ps
                if (idx+2 >= b.limit()) continue
                val r = b.get(idx).toInt() and 0xFF; val g = b.get(idx+1).toInt() and 0xFF; val bl = b.get(idx+2).toInt() and 0xFF
                if (r>=180 && g<=110 && bl<=90) { sx+=x; sy+=y; c++ }
            }
        }
        if (c < MINRED) return null
        return Pair((sx/c).toFloat(), (sy/c).toFloat() + NECK)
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
