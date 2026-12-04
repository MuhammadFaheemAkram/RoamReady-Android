package co.bitfuse.roamready.core.push

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Android 13+ asks before an app may show notifications (7B). Asked ONCE,
 * when the signed-in app first appears; whatever the answer, the server is
 * told (PushRegistrar sends pushToken = null when notifications are off, so
 * it doesn't waste pushes). The user can change it later in system settings.
 */
@Composable
fun NotificationPermissionRequest() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val registrar = EntryPointAccessors.fromApplication(context.applicationContext, PushEntryPoint::class.java).registrar()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        context.prefs().edit { putBoolean(ASKED, true) }
        registrar.registerInBackground()
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!granted && !context.prefs().getBoolean(ASKED, false)) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PushEntryPoint {
    fun registrar(): PushRegistrar
}

private const val ASKED = "asked_notifications"

private fun Context.prefs() = getSharedPreferences("roamready_push_prompt", Context.MODE_PRIVATE)
