package app.snore

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { Screen() }
        }
    }

    private fun startListening() {
        startForegroundService(Intent(this, SnoreService::class.java))
    }

    private fun stopListening() {
        startService(Intent(this, SnoreService::class.java).setAction(SnoreService.ACTION_STOP))
    }

    @Composable
    private fun Screen() {
        val running by SnoreState.running.collectAsState()
        val score by SnoreState.score.collectAsState()
        val events by SnoreState.eventsInSeries.collectAsState()
        val triggers by SnoreState.triggers.collectAsState()
        val error by SnoreState.error.collectAsState()
        val threshold by SnoreState.threshold.collectAsState()

        val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted[Manifest.permission.RECORD_AUDIO] == true) startListening()
        }

        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Snore", style = MaterialTheme.typography.headlineMedium)

            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    if (running) {
                        stopListening()
                    } else {
                        val needed = buildList {
                            add(Manifest.permission.RECORD_AUDIO)
                            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        permissions.launch(needed.toTypedArray())
                    }
                },
            ) { Text(if (running) "Остановить" else "Начать прослушивание") }

            Text("Оценка храпа: ${"%.2f".format(score)}")
            LinearProgressIndicator(progress = { score }, modifier = Modifier.fillMaxWidth())

            Text("Порог срабатывания: ${"%.2f".format(threshold)}")
            Slider(
                value = threshold,
                onValueChange = { SnoreState.threshold.value = it },
                valueRange = 0.1f..0.9f,
            )

            Text("Храпов в серии: $events")
            Text("Срабатываний вибрации: $triggers")

            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}
