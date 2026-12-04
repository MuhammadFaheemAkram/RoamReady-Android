package co.bitfuse.roamready.feature.settings

data class SettingsUiState(
    val darkModeEnabled: Boolean = false,
    val dynamicColorEnabled: Boolean = true,
    val autoSyncEnabled: Boolean = true,
    val cacheExpirationMillis: Long = CacheExpirationOption.ONE_DAY.millis,
    val isWorking: Boolean = false,
    /** 7A: who is signed in, and how many changes haven't reached the server yet. */
    val accountName: String = "",
    val accountEmail: String = "",
    val pendingChanges: Int = 0,
    val showSignOutDialog: Boolean = false,
    /** 7B: the account's settings on the server (every phone of the account). */
    val distanceUnit: String = "KM",
    val collaboratorAlerts: Boolean = true,
    val tripReminders: Boolean = true,
    val errorMessage: String? = null,
)

enum class CacheExpirationOption(val label: String, val millis: Long) {
    SIX_HOURS("6 hours", 6L * 60L * 60L * 1_000L),
    ONE_DAY("24 hours", 24L * 60L * 60L * 1_000L),
    SEVEN_DAYS("7 days", 7L * 24L * 60L * 60L * 1_000L),
}

sealed interface SettingsEffect {
    data class ShowSnackbar(val message: String) : SettingsEffect
}
