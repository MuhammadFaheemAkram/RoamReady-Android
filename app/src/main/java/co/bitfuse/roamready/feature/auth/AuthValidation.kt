package co.bitfuse.roamready.feature.auth

/**
 * Checked on the phone BEFORE any request, with the SAME limits as the API
 * (app/schemas/auth.py): password 8-128 characters, name 2-50. The server
 * checks again; this only saves a round trip and gives the message at once.
 */
object AuthValidation {
    const val MIN_PASSWORD = 8
    const val MAX_PASSWORD = 128
    const val MAX_NAME = 50

    fun validateLogin(email: String, password: String): LoginValidationResult {
        val emailError = validateEmail(email)
        // Signing in: only "did you type one". The length rule is for NEW
        // passwords; a wrong one is the server's 401 "Incorrect email or password".
        val passwordError = if (password.isBlank()) "Password is required" else null
        return LoginValidationResult(
            emailError = emailError,
            passwordError = passwordError,
            isValid = emailError == null && passwordError == null,
        )
    }

    fun validateSignUp(
        name: String,
        email: String,
        password: String,
        confirmPassword: String,
    ): SignUpValidationResult {
        val nameError = when {
            name.isBlank() -> "Name is required"
            name.trim().length < 2 -> "Name must be at least 2 characters"
            name.trim().length > MAX_NAME -> "Name can be at most $MAX_NAME characters"
            else -> null
        }
        val emailError = validateEmail(email)
        val passwordError = validatePassword(password)
        val confirmPasswordError = when {
            confirmPassword.isBlank() -> "Confirm your password"
            password != confirmPassword -> "Passwords do not match"
            else -> null
        }

        return SignUpValidationResult(
            nameError = nameError,
            emailError = emailError,
            passwordError = passwordError,
            confirmPasswordError = confirmPasswordError,
            isValid = listOf(nameError, emailError, passwordError, confirmPasswordError).all { it == null },
        )
    }

    private fun validateEmail(email: String): String? = when {
        email.isBlank() -> "Email is required"
        !email.contains("@") || !email.substringAfter("@").contains(".") -> "Enter a valid email"
        else -> null
    }

    private fun validatePassword(password: String): String? = when {
        password.isBlank() -> "Password is required"
        password.length < MIN_PASSWORD -> "Password must be at least $MIN_PASSWORD characters"
        password.length > MAX_PASSWORD -> "Password can be at most $MAX_PASSWORD characters"
        else -> null
    }
}

data class LoginValidationResult(
    val emailError: String?,
    val passwordError: String?,
    val isValid: Boolean,
)

data class SignUpValidationResult(
    val nameError: String?,
    val emailError: String?,
    val passwordError: String?,
    val confirmPasswordError: String?,
    val isValid: Boolean,
)
