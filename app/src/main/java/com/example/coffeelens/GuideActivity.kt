package com.example.coffeelens

import android.graphics.Color
import android.os.Bundle
import android.widget.ImageButton
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat

class GuideActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_guide)

        // Top bar styling matching MainActivity
        supportActionBar?.hide()
        window.statusBarColor = Color.parseColor("#EFE0D1")
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = true

        findViewById<ImageButton>(R.id.backButton).setOnClickListener {
            finish()
        }
    }
}