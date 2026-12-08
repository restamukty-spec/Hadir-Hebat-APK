package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppConstants
import com.example.data.model.UserAccount

@Composable
fun AccountCredentialsSettingsCard(
    account: UserAccount?,
    fallbackEmail: String,
    isBusy: Boolean,
    isLocalUsernameSession: Boolean = false,
    onSaveCredentials: (newUsername: String, newPassword: String, newEmail: String, onDone: () -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentEmail = (account?.email?.takeIf { it.isNotBlank() } ?: fallbackEmail).trim().lowercase()
    val currentUsername = account?.username?.trim().orEmpty()
    val hasPassword = !account?.webPasswordHash.isNullOrBlank()
    val isBootstrappedAdmin = currentEmail == AppConstants.BOOTSTRAPPED_ADMIN_EMAIL

    var showDialog by remember { mutableStateOf(false) }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("account_credentials_settings_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kredensial & Akses Login Akun",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Ubah username, kata sandi, dan alamat email untuk masuk ke akun ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (account?.mustChangeCredentials == true) {
                    StatusBadge(text = "Akun Baru", tone = BadgeTone.WARNING)
                }
            }

            HorizontalDivider()

            CredentialDetailRow(
                label = "Username Login",
                value = if (currentUsername.isNotBlank()) "@$currentUsername" else "Belum diatur"
            )
            CredentialDetailRow(
                label = "Alamat Email Login",
                value = currentEmail.ifBlank { "-" }
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kata Sandi",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusBadge(
                    text = if (hasPassword) "Sudah Diatur" else "Belum Diatur",
                    tone = if (hasPassword) BadgeTone.SUCCESS else BadgeTone.WARNING
                )
            }

            if (isBootstrappedAdmin) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Username & kata sandi Admin utama dapat diubah kapan saja. Alamat email utama (${AppConstants.BOOTSTRAPPED_ADMIN_EMAIL}) dikunci demi keamanan sekolah.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            FilledTonalButton(
                onClick = { showDialog = true },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("edit_credentials_button")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Ubah Username, Sandi & Email")
            }
        }
    }

    if (showDialog) {
        EditAccountCredentialsDialog(
            initialUsername = currentUsername,
            initialEmail = currentEmail,
            isBootstrappedAdmin = isBootstrappedAdmin,
            isLocalUsernameSession = isLocalUsernameSession,
            isBusy = isBusy,
            onDismiss = { showDialog = false },
            onSave = { newUsername, newPassword, newEmail ->
                onSaveCredentials(newUsername, newPassword, newEmail) {
                    showDialog = false
                }
            }
        )
    }
}

@Composable
private fun CredentialDetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun EditAccountCredentialsDialog(
    initialUsername: String,
    initialEmail: String,
    isBootstrappedAdmin: Boolean,
    isLocalUsernameSession: Boolean,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (newUsername: String, newPassword: String, newEmail: String) -> Unit
) {
    var username by remember { mutableStateOf(initialUsername) }
    var newPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf(initialEmail) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ubah Kredensial Login") },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.lowercase().replace("\\s+".toRegex(), "").take(50)
                        localError = null
                    },
                    label = { Text("Username Login") },
                    placeholder = { Text("mis. budi.santoso") },
                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                    supportingText = {
                        Text("Minimal 3 karakter (huruf kecil, angka, titik, _ atau -). Kosongkan jika tidak memakai username.")
                    },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_username_input")
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                    },
                    label = { Text("Kata Sandi Baru (Opsional)") },
                    placeholder = { Text("Minimal 6 karakter") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("cred_password_visibility_toggle")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Sembunyikan sandi" else "Tampilkan sandi"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    supportingText = {
                        Text("Kosongkan jika tidak ingin mengganti kata sandi saat ini.")
                    },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_password_input")
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it.trim().lowercase().take(150)
                        localError = null
                    },
                    label = { Text("Alamat Email Login Google") },
                    placeholder = { Text("nama@gmail.com") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    supportingText = {
                        Text(
                            when {
                                isBootstrappedAdmin ->
                                    "Email Admin utama (${AppConstants.BOOTSTRAPPED_ADMIN_EMAIL}) terkunci dan tidak dapat diubah."
                                isLocalUsernameSession ->
                                    "Untuk mengganti alamat email agar tersinkron ke cloud, masuk terlebih dahulu dengan Google."
                                else ->
                                    "Jika email diganti, sesi akan keluar otomatis agar Anda masuk kembali dengan email baru atau username."
                            }
                        )
                    },
                    singleLine = true,
                    enabled = !isBusy && !isBootstrappedAdmin && !isLocalUsernameSession,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_email_input")
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUsername = username.trim().lowercase()
                    val cleanEmail = email.trim().lowercase()
                    when {
                        cleanUsername.isNotBlank() && cleanUsername.length < 3 -> {
                            localError = "Username minimal 3 karakter."
                        }
                        cleanUsername.isNotBlank() && !cleanUsername.matches(Regex("^[a-z0-9._-]+$")) -> {
                            localError = "Username hanya boleh huruf kecil, angka, titik, garis bawah, atau tanda hubung."
                        }
                        newPassword.isNotBlank() && newPassword.length < 6 -> {
                            localError = "Kata sandi baru minimal 6 karakter."
                        }
                        !cleanEmail.contains("@") || cleanEmail.length !in 5..150 -> {
                            localError = "Format alamat email login tidak valid."
                        }
                        else -> {
                            onSave(cleanUsername, newPassword, cleanEmail)
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cred_save_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun NewAccountCredentialSetupDialog(
    account: UserAccount,
    isLocalUsernameSession: Boolean,
    isBusy: Boolean,
    onDismissForLater: () -> Unit,
    onSave: (newUsername: String, newPassword: String) -> Unit
) {
    var username by remember(account.id, account.username) {
        mutableStateOf(account.username.trim().lowercase())
    }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmVisible by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismissForLater,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Ganti Username & Kata Sandi")
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Akun ${account.roleEnum().label} (${account.fullName.ifBlank { account.email }}) baru didaftarkan oleh Admin. Silakan langsung atur atau ganti username serta kata sandi pribadi Anda sekarang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (isLocalUsernameSession) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Anda sedang masuk tanpa Google. Username & kata sandi baru langsung aktif di perangkat ini; hubungkan Google agar tersinkron ke cloud.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = username,
                    onValueChange = {
                        username = it.lowercase().replace("\\s+".toRegex(), "").take(50)
                        localError = null
                    },
                    label = { Text("Username Baru") },
                    placeholder = { Text("mis. budi.santoso") },
                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                    supportingText = {
                        Text("Minimal 3 karakter (huruf kecil, angka, titik, _, atau -).")
                    },
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_setup_username_input")
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        localError = null
                    },
                    label = { Text("Kata Sandi Baru") },
                    placeholder = { Text("Minimal 6 karakter") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("cred_setup_password_toggle")
                        ) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (passwordVisible) "Sembunyikan kata sandi" else "Tampilkan kata sandi"
                            )
                        }
                    },
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_setup_password_input")
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        localError = null
                    },
                    label = { Text("Ulangi Kata Sandi Baru") },
                    placeholder = { Text("Ketik ulang kata sandi baru") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { confirmVisible = !confirmVisible }) {
                            Icon(
                                imageVector = if (confirmVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (confirmVisible) "Sembunyikan konfirmasi sandi" else "Tampilkan konfirmasi sandi"
                            )
                        }
                    },
                    visualTransformation = if (confirmVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cred_setup_confirm_password_input")
                )

                Text(
                    text = "Email akun (${account.email}) tetap aktif dan juga dapat diubah kapan saja melalui menu Pengaturan.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUsername = username.trim().lowercase()
                    when {
                        cleanUsername.length < 3 -> {
                            localError = "Username baru minimal 3 karakter."
                        }
                        !cleanUsername.matches(Regex("^[a-z0-9._-]+$")) -> {
                            localError = "Username hanya boleh huruf kecil, angka, titik, garis bawah, atau tanda hubung."
                        }
                        newPassword.length < 6 -> {
                            localError = "Kata sandi baru minimal 6 karakter."
                        }
                        newPassword != confirmPassword -> {
                            localError = "Konfirmasi kata sandi tidak sama."
                        }
                        else -> {
                            onSave(cleanUsername, newPassword)
                        }
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cred_setup_save_button")
            ) {
                Text("Simpan & Aktifkan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismissForLater,
                enabled = !isBusy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cred_setup_later_button")
            ) {
                Text("Nanti Saja")
            }
        }
    )
}

