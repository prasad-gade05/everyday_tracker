package com.everydaytracker.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.sleep.SleepServiceController
import com.everydaytracker.app.ui.AppRoot

class MainActivity : ComponentActivity() {

    /** Tab requested by a notification tap ("habits" | "mood" | "sleep"). */
    var pendingTab = mutableStateOf<String?>(null)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingTab.value = intent?.getStringExtra("tab")
        setContent { AppRoot(pendingTab) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingTab.value = intent.getStringExtra("tab")
    }

    // Plees lifecycle: FGS lives only while backgrounded mid-sleep; stopped on foreground.
    override fun onStart() {
        super.onStart()
        SleepServiceController.stop(this)
    }

    override fun onStop() {
        if (AppStore.get().sleepStartMs.value > 0) {
            SleepServiceController.start(this)
        }
        super.onStop()
    }
}
