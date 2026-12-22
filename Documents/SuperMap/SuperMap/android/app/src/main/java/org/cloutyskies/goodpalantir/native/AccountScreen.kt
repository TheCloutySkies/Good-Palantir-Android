package org.cloutyskies.goodpalantir.native

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.fragment.app.FragmentActivity
import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AccountUi {
    var error by mutableStateOf("")
    var message by mutableStateOf("")
    var unlockedUid by mutableStateOf<String?>(null)
}

private fun vaultUnlockedFor(uid: String): Boolean = uid.isNotBlank() && AccountUi.unlockedUid == uid

private fun vaultPasscodeMatches(code: String, lock: JSONObject?, uid: String): Boolean {
    val digits = jsonInt(lock, "digits")
    val hash = jsonText(lock, "hash")
    if ((digits != 4 && digits != 6) || hash.length != 64 || uid.isBlank()) return false
    if (code.length != digits || !code.all { it.isDigit() }) return false
    return try {
        val spec = PBEKeySpec(code.toCharArray(), "supermap.vault.v1.$uid".toByteArray(Charsets.UTF_8), 120000, 256)
        val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val hex = derived.joinToString("") { "%02x".format(it) }
        MessageDigest.isEqual(hex.toByteArray(), hash.toByteArray())
    } catch (_: Exception) {
        false
    }
}

private fun canUseBiometrics(context: Context): Boolean =
    BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

private fun promptBiometrics(context: Context, onSuccess: () -> Unit, onError: (String) -> Unit) {
    val activity = context as? FragmentActivity
    if (activity == null) {
        onError("Biometric unlock is not available on this screen.")
        return
    }
    val executor = androidx.core.content.ContextCompat.getMainExecutor(context)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                    onError(errString.toString())
                }
            }
        },
    )
    prompt.authenticate(
        BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock your vault")
            .setSubtitle("Confirm it is you to open the vault.")
            .setNegativeButtonText("Use passcode")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            .build(),
    )
}

private fun accountAction(action: JSONObject, onAction: (JSONObject) -> Unit) = onAction(action)

@Composable
private fun AccountBanner(raw: JSONObject) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(jsonText(raw, "emoji", "◈"), fontSize = goodSp(28f))
            Column(Modifier.weight(1f)) {
                Text(
                    jsonText(raw, "name", "Member"),
                    fontSize = goodSp(18f),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val handle = jsonText(raw, "handle")
                val number = jsonText(raw, "number")
                if (handle.isNotBlank() || number.isNotBlank()) {
                    Text(
                        listOf(handle, if (number.isNotBlank()) "#$number" else "").filter { it.isNotBlank() }.joinToString(" · "),
                        fontSize = goodSp(13f),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SignInPanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("signin") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!jsonBool(raw, "authReady", true)) {
            item(key = "auth-wait") { GoodLoadingBar("Checking your account") }
        }
        item(key = "auth-head") {
            Text("Sign in to Good Palantir", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        }
        item(key = "auth-mode") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == "signin",
                    onClick = { mode = "signin" },
                    label = { Text("Sign in") },
                )
                FilterChip(
                    selected = mode == "signup",
                    onClick = { mode = "signup" },
                    label = { Text("Create account") },
                )
            }
        }
        if (mode == "signup") {
            item(key = "auth-name") {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Display name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().goodAutofillUsername(),
                )
            }
        }
        item(key = "auth-email") {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth().goodAutofillEmail(),
            )
        }
        item(key = "auth-password") {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth().goodAutofillPassword(newPassword = mode == "signup"),
            )
        }
        item(key = "auth-submit") {
            GoodPrimaryButton(
                text = if (mode == "signup") "Create account" else "Sign in",
                modifier = Modifier.fillMaxWidth(),
                enabled = email.isNotBlank() && password.isNotBlank() && (mode != "signup" || name.isNotBlank()),
            ) {
                val action = JSONObject()
                    .put("type", if (mode == "signup") "signUp" else "signIn")
                    .put("email", email.trim())
                    .put("password", password)
                if (mode == "signup") action.put("name", name.trim())
                accountAction(action, onAction)
                // Credential Manager offers to save the password for the next sign-in.
                val savedEmail = email.trim()
                val savedPassword = password
                scope.launch { GoodPasskeys.savePassword(context, savedEmail, savedPassword) }
            }
        }
        item(key = "auth-saved") {
            GoodSecondaryButton("Fill saved sign-in", Modifier.fillMaxWidth()) {
                scope.launch {
                    val saved = GoodPasskeys.savedPassword(context)
                    if (saved == null) {
                        AccountUi.message = "No saved sign-in for Good Palantir yet. Sign in once and Android will offer to save it."
                    } else {
                        email = saved.first
                        password = saved.second
                        mode = "signin"
                    }
                }
            }
        }
        item(key = "auth-other") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GoodSecondaryButton("Continue with Google", Modifier.fillMaxWidth()) {
                    accountAction(JSONObject().put("type", "signInGoogle"), onAction)
                }
                GoodSecondaryButton("Continue without an email", Modifier.fillMaxWidth()) {
                    accountAction(JSONObject().put("type", "continueAnonymous"), onAction)
                }
                TextButton(
                    onClick = { accountAction(JSONObject().put("type", "forgotPassword").put("email", email.trim()), onAction) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Forgot password") }
            }
        }
        item(key = "auth-note") {
            Text(
                "An account keeps your name, messages and vault. The map, feeds and bulletin stay readable without one.",
                fontSize = goodSp(13f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item(key = "auth-offline") {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GoodOfflinePanel()
                GoodBackupCard()
            }
        }
    }
}

@Composable
private fun ColumnScope.VaultPanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val context = LocalContext.current
    val uid = jsonText(raw, "uid")
    val lock = jsonObject(raw, "vaultLock")
    val vault = jsonArray(raw, "vault")?.objects() ?: emptyList()
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var dialog by remember { mutableStateOf<String?>(null) }
    var dialogValue by remember { mutableStateOf("") }
    var backupCode by remember { mutableStateOf("") }
    val locked = lock != null && !vaultUnlockedFor(uid)

    if (locked) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Vault locked", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(
                "Enter the ${jsonInt(lock, "digits")}-digit passcode for this account, or unlock with biometrics.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = goodSp(14f),
            )
            OutlinedTextField(
                value = code,
                onValueChange = { value -> code = value.filter { it.isDigit() }.take(jsonInt(lock, "digits")) },
                label = { Text("Vault passcode") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error, fontSize = goodSp(13f))
            GoodPrimaryButton("Unlock", Modifier.fillMaxWidth(), enabled = code.isNotBlank()) {
                if (vaultPasscodeMatches(code, lock, uid)) {
                    AccountUi.unlockedUid = uid
                    error = ""
                    code = ""
                } else {
                    error = "Wrong passcode."
                }
            }
            if (canUseBiometrics(context)) {
                GoodSecondaryButton("Unlock with biometrics", Modifier.fillMaxWidth()) {
                    promptBiometrics(
                        context,
                        onSuccess = {
                            AccountUi.unlockedUid = uid
                            error = ""
                        },
                        onError = { error = it },
                    )
                }
            }
        }
        return
    }

    val items = vault
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "vault-actions") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GoodSecondaryButton("Add place") {
                    accountAction(JSONObject().put("type", "vaultAddPlace"), onAction)
                }
                GoodSecondaryButton("New list") {
                    dialog = "list"
                    dialogValue = ""
                }
                GoodSecondaryButton("New folder") {
                    dialog = "folder"
                    dialogValue = ""
                }
                if (lock != null) {
                    GoodSecondaryButton("Backup") {
                        dialog = "backup"
                        backupCode = ""
                    }
                    GoodSecondaryButton("Restore") {
                        dialog = "restore"
                        backupCode = ""
                    }
                }
            }
        }
        item(key = "vault-head") {
            GoodSectionTitle("Vault", trailing = "${items.size} saved")
        }
        if (items.isEmpty()) {
            item(key = "vault-empty") { GoodEmptyLine("Nothing saved yet. Add a place or save an item from any screen.") }
        }
        items(items.size, key = { "vault-${jsonText(items[it], "id").ifBlank { it.toString() }}" }) { index ->
            val item = items[index]
            val id = jsonText(item, "id")
            val pinned = jsonBool(item, "pinned")
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            jsonText(item, "title", "Saved item"),
                            fontSize = goodSp(15f),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        GoodPill(jsonText(item, "kind", "saved"))
                    }
                    val summary = jsonText(item, "summary")
                    if (summary.isNotBlank()) {
                        Text(
                            summary,
                            fontSize = goodSp(13f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val tags = jsonArray(item, "tags")?.texts() ?: emptyList()
                    val meta = buildList {
                        addAll(tags.take(6))
                        val folder = jsonText(item, "folder")
                        if (folder.isNotBlank()) add(folder)
                        val listName = jsonText(item, "listName")
                        if (listName.isNotBlank()) add(listName)
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            meta.joinToString(" · "),
                            fontSize = goodSp(12f),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            accountAction(JSONObject().put("type", "vaultPin").put("id", id).put("pinned", !pinned), onAction)
                        }) { Text(if (pinned) "Unpin" else "Pin") }
                        TextButton(onClick = {
                            accountAction(JSONObject().put("type", "vaultDelete").put("id", id), onAction)
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    when (dialog) {
        "list", "folder" -> {
            val isList = dialog == "list"
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (isList) "New pin list" else "New vault folder") },
                text = {
                    OutlinedTextField(
                        value = dialogValue,
                        onValueChange = { dialogValue = it },
                        label = { Text("Name") },
                        singleLine = true,
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = dialogValue.isNotBlank(),
                        onClick = {
                            val action = JSONObject()
                                .put("type", if (isList) "vaultCreateList" else "vaultCreateFolder")
                                .put("name", dialogValue.trim())
                            accountAction(action, onAction)
                            dialog = null
                        },
                    ) { Text("Create") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            )
        }
        "backup", "restore" -> {
            val isBackup = dialog == "backup"
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(if (isBackup) "Back up vault" else "Restore vault") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (isBackup) "Enter your vault passcode. The vault is encrypted on this phone and saved as one 256 KB file."
                            else "Enter the vault passcode used for the backup. Your current vault items are replaced by the backup.",
                            fontSize = goodSp(13f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = backupCode,
                            onValueChange = { backupCode = it.filter { c -> c.isDigit() } },
                            label = { Text("Vault passcode") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = backupCode.isNotBlank(),
                        onClick = {
                            accountAction(
                                JSONObject()
                                    .put("type", if (isBackup) "vaultBackup" else "vaultRestore")
                                    .put("passcode", backupCode),
                                onAction,
                            )
                            dialog = null
                        },
                    ) { Text(if (isBackup) "Back up" else "Restore") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun ColumnScope.ProfilePanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    var displayName by remember(jsonText(raw, "name")) { mutableStateOf(jsonText(raw, "name")) }
    var bio by remember(jsonText(raw, "bio")) { mutableStateOf(jsonText(raw, "bio")) }
    var tagline by remember(jsonText(raw, "tagline")) { mutableStateOf(jsonText(raw, "tagline")) }
    var presence by remember(jsonText(raw, "presence", "offline")) { mutableStateOf(jsonText(raw, "presence", "offline")) }
    var discoverable by remember(jsonBool(raw, "discoverable", true)) { mutableStateOf(jsonBool(raw, "discoverable", true)) }
    val presences = listOf("online", "away", "busy", "incognito", "offline")

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "profile-fields") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(jsonText(raw, "handle"), {}, label = { Text("Username") }, singleLine = true, enabled = false, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(bio, { bio = it }, label = { Text("Bio") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tagline, { tagline = it }, label = { Text("Bulletin tagline") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Presence", fontSize = goodSp(13f), fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presences.forEach { value ->
                        FilterChip(selected = presence == value, onClick = { presence = value }, label = { Text(value) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Discoverable", fontSize = goodSp(15f), fontWeight = FontWeight.Medium)
                        Text("Let people find you in search and pal requests.", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = discoverable, onCheckedChange = { discoverable = it })
                }
                GoodPrimaryButton("Save profile", Modifier.fillMaxWidth()) {
                    accountAction(
                        JSONObject()
                            .put("type", "profileSave")
                            .put("displayName", displayName.trim())
                            .put("bio", bio.trim())
                            .put("tagline", tagline.trim())
                            .put("presence", presence)
                            .put("discoverable", discoverable),
                        onAction,
                    )
                }
                GoodSecondaryButton("Open Messages", Modifier.fillMaxWidth()) {
                    accountAction(JSONObject().put("type", "openMessages"), onAction)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PalsPanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val pals = jsonArray(raw, "pals")?.objects() ?: emptyList()
    val requests = jsonArray(raw, "requests")?.objects() ?: emptyList()
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "requests-head") { GoodSectionTitle("Requests", trailing = "${requests.size}") }
        if (requests.isEmpty()) {
            item(key = "requests-empty") { GoodEmptyLine("No pal requests waiting.") }
        }
        items(requests.size, key = { "request-${jsonText(requests[it], "id").ifBlank { it.toString() }}" }) { index ->
            val row = requests[index]
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(jsonText(row, "emoji", "◈"), fontSize = goodSp(22f))
                    Text(jsonText(row, "name", "Someone"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { accountAction(JSONObject().put("type", "palAccept").put("id", jsonText(row, "id")), onAction) }) { Text("Accept") }
                    TextButton(onClick = { accountAction(JSONObject().put("type", "palDecline").put("id", jsonText(row, "id")), onAction) }) { Text("Decline") }
                }
            }
        }
        item(key = "pals-head") { GoodSectionTitle("Pals", trailing = "${pals.size}") }
        if (pals.isEmpty()) {
            item(key = "pals-empty") { GoodEmptyLine("No pals yet. Add people from their profiles.") }
        }
        items(pals.size, key = { "pal-${jsonText(pals[it], "uid").ifBlank { it.toString() }}" }) { index ->
            val row = pals[index]
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(jsonText(row, "emoji", "◈"), fontSize = goodSp(22f))
                    Column(Modifier.weight(1f)) {
                        Text(jsonText(row, "name", "Pal"), fontSize = goodSp(15f), fontWeight = FontWeight.SemiBold)
                        Text(jsonText(row, "presence", "offline"), fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { accountAction(JSONObject().put("type", "palRemove").put("uid", jsonText(row, "uid")), onAction) }) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.StoragePanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    val storage = jsonObject(raw, "storage")
    val paused = jsonBool(storage, "paused")
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "storage-card") {
            GoodCard {
                Text("Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                if (storage == null) {
                    GoodEmptyLine("Storage details are not available right now.")
                } else {
                    val rows = listOf(
                        "Uploads this month" to "${jsonInt(storage, "uploads")} / ${jsonInt(storage, "monthLimit")}",
                        "Uploads today" to "${jsonInt(storage, "dayUploads")} / ${jsonInt(storage, "dayLimit")}",
                        "Stored" to "${jsonText(storage, "storedText")} / ${jsonText(storage, "storedLimitText")}",
                        "Resets" to jsonText(storage, "resetText"),
                        "App Check" to jsonText(storage, "appCheckText"),
                    )
                    rows.forEach { (label, value) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(label, fontSize = goodSp(14f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Text(value, fontSize = goodSp(14f), fontWeight = FontWeight.Medium)
                        }
                    }
                    val msg = jsonText(storage, "message")
                    if (msg.isNotBlank()) Text(msg, fontSize = goodSp(13f), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Pause uploads", fontSize = goodSp(15f), fontWeight = FontWeight.Medium)
                            Text(if (paused) "New uploads are paused." else "Uploads are allowed.", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = paused, onCheckedChange = {
                            accountAction(JSONObject().put("type", "storagePause").put("paused", it), onAction)
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.PrivacyPanel(raw: JSONObject, onAction: (JSONObject) -> Unit) {
    var visibility by remember(jsonText(raw, "visibility", "public")) { mutableStateOf(jsonText(raw, "visibility", "public")) }
    var searchable by remember(jsonBool(raw, "searchable", true)) { mutableStateOf(jsonBool(raw, "searchable", true)) }
    var showPals by remember(jsonText(raw, "showPals", "everyone")) { mutableStateOf(jsonText(raw, "showPals", "everyone")) }
    var confirmDelete by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "privacy-fields") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Profile visibility", fontSize = goodSp(14f), fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = visibility == "public", onClick = { visibility = "public" }, label = { Text("Public") })
                    FilterChip(selected = visibility == "private", onClick = { visibility = "private" }, label = { Text("Private") })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Searchable", fontSize = goodSp(15f), fontWeight = FontWeight.Medium)
                        Text("Allow people to find this profile.", fontSize = goodSp(12f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = searchable, onCheckedChange = { searchable = it })
                }
                Text("Who can see pals", fontSize = goodSp(14f), fontWeight = FontWeight.Medium)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("everyone" to "Everyone", "pals" to "Pals only", "nobody" to "Nobody").forEach { (id, label) ->
                        FilterChip(selected = showPals == id, onClick = { showPals = id }, label = { Text(label) })
                    }
                }
                GoodPrimaryButton("Save privacy", Modifier.fillMaxWidth()) {
                    accountAction(
                        JSONObject()
                            .put("type", "privacySave")
                            .put("visibility", visibility)
                            .put("searchable", searchable)
                            .put("showPals", showPals),
                        onAction,
                    )
                }
                GoodDivider()
                GoodSecondaryButton("Replay customization", Modifier.fillMaxWidth()) {
                    accountAction(JSONObject().put("type", "replayCustomization"), onAction)
                }
                GoodSecondaryButton("Delete account", Modifier.fillMaxWidth()) {
                    confirmDelete = true
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete account?") },
            text = { Text("This deletes the account and owned content. This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    accountAction(JSONObject().put("type", "deleteAccount"), onAction)
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun AccountScreen(onAction: (JSONObject) -> Unit, onClose: () -> Unit) {
    val raw = AccountStore.raw
    val signedIn = jsonBool(raw, "signedIn", false)
    val tabs = listOf("vault" to "Vault", "profile" to "Profile", "pals" to "Pals", "storage" to "Storage", "offline" to "Offline", "privacy" to "Privacy")
    var tab by remember { mutableStateOf("vault") }

    GoodScreen(
        topBar = {
            GoodTopBar(
                title = "Settings",
                subtitle = if (signedIn) listOf(jsonText(raw, "name"), jsonText(raw, "handle")).filter { it.isNotBlank() }.joinToString(" · ") else "Readable without an account",
                leading = { GoodBarButton("‹", "Close") { onClose() } },
                trailing = {
                    if (signedIn) {
                        TextButton(onClick = { accountAction(JSONObject().put("type", "signOut"), onAction) }) {
                            Text("Sign out", fontSize = goodSp(13f))
                        }
                    }
                },
            )
        },
        bottomBar = {
            GoodTabBar(selectedId = "settings") { selected ->
                onAction(JSONObject().put("type", "go").put("path", selected.path))
            }
        },
    ) {
        if (AccountUi.error.isNotBlank() || AccountUi.message.isNotBlank()) {
            Surface(
                color = if (AccountUi.error.isNotBlank()) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        AccountUi.error.ifBlank { AccountUi.message },
                        fontSize = goodSp(13f),
                        fontWeight = FontWeight.Medium,
                        color = if (AccountUi.error.isNotBlank()) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { AccountUi.error = ""; AccountUi.message = "" }) { Text("Dismiss") }
                }
            }
        }
        if (!signedIn) {
            SignInPanel(raw, onAction)
        } else {
            AccountBanner(raw)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tabs.forEach { (id, label) ->
                    FilterChip(selected = tab == id, onClick = { tab = id }, label = { Text(label) })
                }
            }
            when (tab) {
                "vault" -> VaultPanel(raw, onAction)
                "profile" -> ProfilePanel(raw, onAction)
                "pals" -> PalsPanel(raw, onAction)
                "storage" -> StoragePanel(raw, onAction)
                "offline" -> Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    GoodOfflinePanel()
                    GoodBackupCard()
                }
                "privacy" -> PrivacyPanel(raw, onAction)
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            GoodAppUpdateCard()
        }
    }
}
