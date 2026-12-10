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
            val preferences = getSharedPreferences("jg_hub_preferences", MODE_PRIVATE)
            val initialProjectsSeeded = preferences.getBoolean("initial_projects_seeded", false)

            if (!initialProjectsSeeded) {
                if (database.projectDao().count() == 0) {
                    val initialProjects = listOf(
                        ProjectEntity(
                            name = "JG Hub",
                            description = "Centro de control personal y herramientas técnicas.",
                            objective = "Centralizar proyectos, análisis APK, herramientas TV e historial técnico.",
                            status = "Activo",
                            githubUrl = "https://github.com/jonagavilan06-tech/-JG-Hub"
                        ),
                        ProjectEntity(
                            name = "J CREATION",
                            description = "Creador de personajes y vídeos con consistencia visual.",
                            objective = "Crear personajes y escenas con estilos 2D, 3D, anime y cómic.",
                            status = "Registrado",
                            githubUrl = "https://j-creation.pages.dev"
                        ),
                        ProjectEntity(
                            name = "JG Launcher",
                            description = "Launcher Android personal con favoritos, reloj y fondos personalizados.",
                            status = "Registrado",
                            githubUrl = "https://github.com/jonagavilan07-crypto/JG-Launcher"
                        ),
                        ProjectEntity(
                            name = "Jota Configuraciones",
                            description = "Herramientas de administración y mantenimiento para Android TV.",
                            status = "Registrado",
                            githubUrl = "https://github.com/jonagavilan07-crypto/Jota-Configuraciones"
                        ),
                        ProjectEntity(
                            name = "JG TV Bridge",
                            description = "Puente de comunicación y control entre el teléfono y la TV.",
                            status = "Registrado"
                        ),
                        ProjectEntity(
                            name = "JG Blur Racing",
                            description = "Proyecto de carreras Android para teléfonos.",
                            status = "Registrado"
                        )
                    )
                    initialProjects.forEach { database.projectDao().insert(it) }
                }

                preferences.edit()
                    .putBoolean("initial_projects_seeded", true)
                    .apply()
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
