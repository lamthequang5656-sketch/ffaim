package com.ffaim
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var status: TextView
    private val cap = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != RESULT_OK || r.data == null) { status.text = "tu choi"; return@registerForActivityResult }
        val i = Intent(this, AimService::class.java).apply { putExtra("code", r.resultCode); putExtra("data", r.data) }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        finishAndRemoveTask()
    }
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("ffaim", MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(60,120,60,60) }
        status = TextView(this).apply { textSize = 16f; text = "tick cai can dung roi bam START" }
        root.addView(status)
        val esp = CheckBox(this).apply { text = "ESP (khung dich)"; isChecked = prefs.getBoolean("esp", true) }
        root.addView(esp)
        val aim = CheckBox(this).apply { text = "AIM (tu keo vao dich)"; isChecked = prefs.getBoolean("aim", false) }
        root.addView(aim)
        val fire = CheckBox(this).apply { text = "ONESHOT (tu ban khi tam vao dich)"; isChecked = prefs.getBoolean("fire", true) }
        root.addView(fire)

        root.addView(TextView(this).apply { text = "DIEM NHAM" })
        val rg = RadioGroup(this)
        val head = RadioButton(this).apply { text = "HEAD (headshot)"; id = 3 }
        val neck = RadioButton(this).apply { text = "NECK"; id = 1 }
        val body = RadioButton(this).apply { text = "BODY"; id = 2 }
        rg.addView(head); rg.addView(neck); rg.addView(body)
        when (prefs.getInt("point", 1)) { 3 -> head.isChecked = true; 2 -> body.isChecked = true; else -> neck.isChecked = true }
        root.addView(rg)

        root.addView(TextView(this).apply { text = "KIEU AIM" })
        val rgS = RadioGroup(this)
        val soft = RadioButton(this).apply { text = "NHE TAM (mem, cham)"; id = 1 }
        val hard = RadioButton(this).apply { text = "DIM TAM (nhanh, manh)"; id = 2 }
        rgS.addView(soft); rgS.addView(hard)
        if (prefs.getInt("strength", 2) == 1) soft.isChecked = true else hard.isChecked = true
        root.addView(rgS)

        val btn = Button(this).apply {
            text = "START"
            setOnClickListener {
                prefs.edit()
                    .putBoolean("esp", esp.isChecked)
                    .putBoolean("aim", aim.isChecked)
                    .putBoolean("fire", fire.isChecked)
                    .putInt("point", when { head.isChecked -> 3; body.isChecked -> 2; else -> 1 })
                    .putInt("strength", if (soft.isChecked) 1 else 2)
                    .apply()
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    return@setOnClickListener
                }
                cap.launch((getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager).createScreenCaptureIntent())
            }
        }
        root.addView(btn)
        val stop = Button(this).apply {
            text = "STOP"
            setOnClickListener {
                stopService(Intent(this@MainActivity, AimService::class.java))
                finishAndRemoveTask()
            }
        }
        root.addView(stop)
        setContentView(root)
    }
}
