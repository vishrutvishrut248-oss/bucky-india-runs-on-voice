package com.bucky.companion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.bucky.companion.ui.BuckyTheme
import com.bucky.companion.ui.Root

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as BuckyApp
        setContent { BuckyTheme { Root(app) } }
    }

    override fun onResume() {
        super.onResume()
        val app = application as BuckyApp
        app.model.refresh()
        app.ensureService(this)
    }
}
