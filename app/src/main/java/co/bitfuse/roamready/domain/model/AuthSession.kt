package co.bitfuse.roamready.domain.model

/**
 * The signed-in account (7A), from GET /me. Not a secret: it's kept in
 * DataStore so the app knows "me" at once, even offline. The TOKENS are not
 * here: they live only in the encrypted TokenStore (core/auth) and never
 * reach the UI layer.
 *
 * role: TRAVELLER, EDITOR or ADMIN (the catalog roles; the app only shows it).
 */
data class Account(
    val id: String,
    val email: String,
    val name: String,
    val role: String,
)

data class AuthSession(
    val account: Account,
)
