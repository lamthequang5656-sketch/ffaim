package com.ffaim
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private val cap = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != RESULT_OK || r.data == null) { status.text = "tu choi"; return@registerForActivityResult }
        if (!accOn()) { status.text = "bat Accessibility"; startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return@registerForActivityResult }
        val i = Intent(this, AimService::class.java).apply { putExtra("code", r.resultCode); putExtra("data", r.data) }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        status.text = "dang chay"
    }
    private fun accOn(): Boolean {
        val e = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return e.split(':').any { it.equals("$packageName/.AimAccessibility", true) }
    }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(60,120,60,60) }
        status = TextView(this).apply { textSize = 16f; text = "1 bat Accessibility\n2 cho overlay\n3 START roi mo FF" }
        val btn = Button(this).apply {
            text = "START"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))); return@setOnClickListener }
                if (!accOn()) { status.text = "bat Accessibility truoc"; startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); return@setOnClickListener }
                cap.launch((getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).createScreenCaptureIntent())
            }
        }
        root.addView(status); root.addView(btn); setContentView(root)
    }
}
