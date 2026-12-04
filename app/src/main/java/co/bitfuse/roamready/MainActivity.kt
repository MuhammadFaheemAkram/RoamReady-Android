package co.bitfuse.roamready

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import co.bitfuse.roamready.core.navigation.RoamReadyAppShell
import co.bitfuse.roamready.feature.auth.SessionGate
import co.bitfuse.roamready.feature.settings.AppSettingsViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RoamReadyRoot()
        }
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
