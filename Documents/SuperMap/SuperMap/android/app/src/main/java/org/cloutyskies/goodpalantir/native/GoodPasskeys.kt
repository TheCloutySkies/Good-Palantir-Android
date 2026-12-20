package org.cloutyskies.goodpalantir.native

import android.content.Context
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics

/**
 * Credential Manager for the sign-in form and Compose autofill hints for its
 * fields. Passwords saved after a sign-in are offered back by the system's
 * credential provider, the same place passkeys appear.
 */
object GoodPasskeys {

    suspend fun savePassword(context: Context, email: String, password: String): Boolean {
        val userId = email.trim()
        if (userId.isEmpty() || password.isEmpty()) return false
        return try {
            val manager = CredentialManager.create(context.applicationContext)
            manager.createCredential(context.applicationContext, CreatePasswordRequest(userId, password))
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun savedPassword(context: Context): Pair<String, String>? {
        return try {
            val manager = CredentialManager.create(context.applicationContext)
            val request = GetCredentialRequest(listOf(GetPasswordOption()))
            val response = manager.getCredential(context.applicationContext, request)
            val credential = response.credential
            if (credential is PasswordCredential) credential.id to credential.password else null
        } catch (_: Exception) {
            null
        }
    }
}

/** Marks an email field for autofill. */
fun Modifier.goodAutofillEmail(): Modifier = semantics { contentType = ContentType.EmailAddress }

/** Marks a username field for autofill. */
fun Modifier.goodAutofillUsername(): Modifier = semantics { contentType = ContentType.Username }

/** Marks a password field for autofill. */
fun Modifier.goodAutofillPassword(newPassword: Boolean = false): Modifier = semantics {
    contentType = if (newPassword) ContentType.NewPassword else ContentType.Password
}
