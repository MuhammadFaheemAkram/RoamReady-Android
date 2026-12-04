package co.bitfuse.roamready.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import co.bitfuse.roamready.domain.model.Account
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "roamready_session")

/**
 * WHO is signed in (7A): the account from GET /me, so the app knows "me" at
 * once at start, even offline. Its own file (not the settings one): it's
 * cleared on sign-out and kept out of backups (res/xml/backup_rules.xml).
 *
 * NOT the tokens: those are secrets and live only in the encrypted
 * TokenStore (core/auth).
 */
/**
 * "Who is signed in?" for code that only READS it (the sync engine). An
 * interface so device tests can answer without touching the app's real
 * session file (the tests run inside the installed app's process).
 */
interface CurrentAccount {
    val currentAccount: Flow<Account?>
}

@Singleton
class SessionLocalDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : CurrentAccount {
    override val currentAccount: Flow<Account?> = context.sessionDataStore.data.map { preferences ->
        val id = preferences[Keys.id]
        if (id.isNullOrBlank()) {
            null
        } else {
            Account(
                id = id,
                email = preferences[Keys.email].orEmpty(),
                name = preferences[Keys.name].orEmpty(),
                role = preferences[Keys.role] ?: "TRAVELLER",
            )
        }
    }

    suspend fun save(account: Account) {
        context.sessionDataStore.edit { preferences ->
            preferences[Keys.id] = account.id
            preferences[Keys.email] = account.email
            preferences[Keys.name] = account.name
            preferences[Keys.role] = account.role
        }
    }

    suspend fun clear() {
        context.sessionDataStore.edit { it.clear() }
    }

    private object Keys {
        val id = stringPreferencesKey("account_id")
        val email = stringPreferencesKey("account_email")
        val name = stringPreferencesKey("account_name")
        val role = stringPreferencesKey("account_role")
    }
}
