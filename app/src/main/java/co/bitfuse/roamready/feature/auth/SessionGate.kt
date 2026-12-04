package co.bitfuse.roamready.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * THE SESSION GATE (7A, DevJourney Android's design): what the app shows depends only
 * on whether someone is signed in.
 *
 *   null   still reading the tokens from disk -> a spinner (a few ms)
 *   false  the sign-in / sign-up screens
 *   true   the app
 *
 * No navigation calls on success: signing in changes the session, and the
 * gate switches by itself. The same happens the other way when a refresh
 * token expires, from wherever the user is.
 */
@Composable
fun SessionGate(
    sessionViewModel: SessionViewModel = hiltViewModel(),
    signedInContent: @Composable () -> Unit,
) {
    val isLoggedIn by sessionViewModel.isLoggedIn.collectAsStateWithLifecycle()

    when (isLoggedIn) {
        null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        false -> Surface(modifier = Modifier.fillMaxSize()) { AuthScreens() }
        true -> signedInContent()
    }
}

@Composable
private fun AuthScreens() {
    var showSignUp by rememberSaveable { mutableStateOf(false) }

    if (showSignUp) {
        BackHandler { showSignUp = false }
        SignUpRoute(
            onSignUpSuccess = {}, // the gate switches to the app by itself
            onBackToLoginClick = { showSignUp = false },
        )
    } else {
        LoginRoute(
            onLoginSuccess = {},
            onSignUpClick = { showSignUp = true },
        )
    }
}
