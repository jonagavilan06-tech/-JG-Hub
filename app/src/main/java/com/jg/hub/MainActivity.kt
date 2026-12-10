package com.jg.hub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.jg.hub.data.HubDatabase
import com.jg.hub.data.ProjectEntity
import com.jg.hub.ui.JGHubApp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val database = HubDatabase.getInstance(applicationContext)
        lifecycleScope.launch {
            if (database.projectDao().count() == 0) {
                database.projectDao().insert(
                    ProjectEntity(
                        name = "JG Hub",
                        description = "Centro de control personal y herramientas técnicas.",
                        status = "Activo"
                    )
                )
            }
        }

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    JGHubApp(database = database)
                }
            }
        }
    }
}
