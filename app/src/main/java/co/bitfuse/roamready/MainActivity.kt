package co.bitfuse.roamready

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import co.bitfuse.roamready.core.navigation.DeepLinks
import co.bitfuse.roamready.core.navigation.RoamReadyAppShell
import co.bitfuse.roamready.feature.auth.SessionGate
import co.bitfuse.roamready.feature.settings.AppSettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DeepLinks.handle(intent) // 7B: an invite link or a notification tap that started the app
        setContent {
            RoamReadyRoot()
        }
    }

    /**
     * A link or a notification tap while the app is running comes here.
     * singleTask, not singleTop (found in the 7B live check): tapping a push
     * while the app was in the background launches the LAUNCHER intent with
     * NEW_TASK; with singleTop Android just brings the existing task to the
     * front and DROPS the intent's extras (the tripId), so the trip didn't
     * open. singleTask always delivers the new intent here.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        DeepLinks.handle(intent)
    }
}

/**
 * 7A: the app is behind the SESSION GATE: signed out -> sign in / sign up;
 * signed in -> the app shell (as v1). Signing out, or a refresh token that
 * expired, brings the sign-in screen back from wherever the user is.
 */
@Composable
private fun RoamReadyRoot(viewModel: AppSettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    RoamReadyTheme(
        darkTheme = settings.darkModeEnabled,
        dynamicColor = settings.dynamicColorEnabled,
    ) {
        SessionGate {
            RoamReadyAppShell()
        }
    }
}
