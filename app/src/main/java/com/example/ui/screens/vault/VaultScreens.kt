package com.example.ui.screens.vault

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.example.data.local.VaultMetadataEntity
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.viewmodel.VaultUiState
import com.example.util.FileCategoryUtils
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun VaultAuthenticationScreen(
    vaultUi: VaultUiState,
    biometricEnabled: Boolean,
    onSetupPin: (String) -> Unit,
    onUnlockWithPin: (String) -> Boolean,
    onUnlockWithBiometric: () -> Unit,
    onRecoverPin: (String, String) -> Boolean,
    onSuccessNavigate: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalBlackHoleColors.current
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val biometricAvailable = remember(context) {
        val mgr = BiometricManager.from(context)
        mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    }

    LaunchedEffect(vaultUi.isUnlocked) {
        if (vaultUi.isUnlocked && vaultUi.generatedRecoveryCode == null) {
            onSuccessNavigate()
        }
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Private Vault",
                subtitle = "Local Android Keystore Encryption",
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 480.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                GlassSurface(highlightBorder = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.EnhancedEncryption, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) {
                            Text("Strictly On-Device Storage", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Private Vault files are encrypted with Android Keystore AES-256-GCM, hidden via .nomedia, and NEVER uploaded to Telegram Cloud.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (vaultUi.generatedRecoveryCode != null) {
                    GlassSurface(highlightBorder = true) {
                        Text("Save Your Recovery Key", style = MaterialTheme.typography.titleMedium, color = ext.warning)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Write down this one-time recovery key. If you forget your PIN without this code, Keystore-encrypted Vault files become permanently unrecoverable:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = vaultUi.generatedRecoveryCode,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        BlackHolePrimaryButton(
                            text = "I Saved My Recovery Key — Enter Vault",
                            onClick = onSuccessNavigate,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    return@Column
                }

                if (!vaultUi.hasPinConfigured) {
                    Text("Create a Vault PIN (4–8 digits)", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8) pin = it.filter(Char::isDigit) },
                        label = { Text("New PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_setup_pin_input")
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 8) confirmPin = it.filter(Char::isDigit) },
                        label = { Text("Confirm PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_setup_confirm_input")
                    )
                    Text(
                        "Warning: Forgetting your Vault PIN makes encrypted local files unrecoverable unless you save the recovery key generated next.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.warning
                    )
                    if (vaultUi.errorMessage != null) {
                        ErrorStateBanner(message = vaultUi.errorMessage)
                    }
                    BlackHolePrimaryButton(
                        text = "Initialize Encrypted Vault",
                        enabled = pin.length >= 4 && pin == confirmPin,
                        onClick = { onSetupPin(pin) },
                        icon = Icons.Outlined.Lock,
                        testTag = "vault_setup_btn",
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text("Enter Vault PIN", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 8) pin = it.filter(Char::isDigit) },
                        label = { Text("Vault PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("vault_unlock_pin_input")
                    )
                    if (vaultUi.errorMessage != null) {
                        ErrorStateBanner(message = vaultUi.errorMessage)
                    }
                    BlackHolePrimaryButton(
                        text = "Unlock Vault",
                        onClick = {
                            if (onUnlockWithPin(pin)) {
                                pin = ""
                                onSuccessNavigate()
                            }
                        },
                        icon = Icons.Outlined.LockOpen,
                        testTag = "vault_unlock_btn",
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (biometricEnabled && biometricAvailable && context is FragmentActivity) {
                        BlackHoleSecondaryButton(
                            text = "Unlock with Biometrics",
                            icon = Icons.Outlined.Fingerprint,
                            onClick = {
                                val executor = ContextCompat.getMainExecutor(context)
                                val prompt = BiometricPrompt(
                                    context,
                                    executor,
                                    object : BiometricPrompt.AuthenticationCallback() {
                                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                            onUnlockWithBiometric()
                                            onSuccessNavigate()
                                        }
                                    }
                                )
                                val info = BiometricPrompt.PromptInfo.Builder()
                                    .setTitle("Unlock Private Vault")
                                    .setSubtitle("Authenticate to access encrypted local files")
                                    .setNegativeButtonText("Use PIN")
                                    .build()
                                prompt.authenticate(info)
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    TextButton(onClick = { showRecoveryDialog = true }) {
                        Text("Forgot PIN? Use Recovery Code")
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        var recCode by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRecoveryDialog = false },
            title = { Text("Reset Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = recCode, onValueChange = { recCode = it }, label = { Text("Recovery Code") }, singleLine = true)
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 8) newPin = it.filter(Char::isDigit) },
                        label = { Text("New PIN (4+ digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (onRecoverPin(recCode, newPin)) {
                        showRecoveryDialog = false
                        onSuccessNavigate()
                    }
                }) { Text("Reset & Unlock") }
            },
            dismissButton = { TextButton(onClick = { showRecoveryDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PrivateVaultScreen(
    vaultItems: List<VaultMetadataEntity>,
    vaultTotalBytes: Long,
    onImportUris: (List<Uri>) -> Unit,
    onOpenVaultItem: suspend (VaultMetadataEntity) -> File?,
    onExportVaultItem: (VaultMetadataEntity, Uri) -> Unit,
    onDeleteVaultItem: (VaultMetadataEntity) -> Unit,
    onChangePin: (String, String) -> Boolean,
    onLockVault: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalBlackHoleColors.current
    var showChangePin by remember { mutableStateOf(false) }
    var exportPendingItem by remember { mutableStateOf<VaultMetadataEntity?>(null) }

    val photoVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(20)
    ) { uris -> if (uris.isNotEmpty()) onImportUris(uris) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> if (uris.isNotEmpty()) onImportUris(uris) }

    val exportDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val item = exportPendingItem
        if (destUri != null && item != null) {
            onExportVaultItem(item, destUri)
        }
        exportPendingItem = null
    }

    Scaffold(
        topBar = {
            TopBarHeader(
                title = "Private Vault",
                subtitle = "${vaultItems.size} encrypted • ${FileCategoryUtils.formatBytes(vaultTotalBytes)}",
                onBack = onLockVault,
                actions = {
                    IconButton(onClick = { showChangePin = true }) {
                        Icon(Icons.Outlined.Key, contentDescription = "Change PIN")
                    }
                    IconButton(onClick = onLockVault, modifier = Modifier.testTag("vault_lock_btn")) {
                        Icon(Icons.Outlined.Lock, contentDescription = "Lock Vault")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item {
                GlassSurface(highlightBorder = true) {
                    Text("Import & Encrypt Locally", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Files imported here are encrypted with AES-256-GCM inside .nomedia-isolated app storage and never synced to Telegram.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BlackHolePrimaryButton(
                            text = "Photos/Videos",
                            onClick = {
                                photoVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                            },
                            icon = Icons.Outlined.PhotoLibrary,
                            modifier = Modifier.weight(1f)
                        )
                        BlackHoleSecondaryButton(
                            text = "Documents",
                            onClick = { docPicker.launch(arrayOf("*/*")) },
                            icon = Icons.Outlined.AttachFile,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (vaultItems.isEmpty()) {
                item {
                    EmptyStatePanel(
                        title = "Private Vault Empty",
                        message = "Import sensitive photos, videos, or documents to encrypt them locally.",
                        icon = Icons.Outlined.Shield
                    )
                }
            } else {
                items(vaultItems, key = { it.id }) { item ->
                    GlassSurface(
                        onClick = {
                            scope.launch {
                                val decrypted = onOpenVaultItem(item)
                                if (decrypted != null) {
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", decrypted)
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, item.mimeType)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Open Decrypted Item"))
                                    }
                                }
                            }
                        },
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Lock, null, tint = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                Text(item.originalName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${FileCategoryUtils.formatBytes(item.originalSizeBytes)} • ${item.category}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = {
                                exportPendingItem = item
                                exportDocLauncher.launch(item.originalName)
                            }) {
                                Icon(Icons.Outlined.FileUpload, "Export decrypted")
                            }
                            IconButton(onClick = { onDeleteVaultItem(item) }) {
                                Icon(Icons.Outlined.Delete, "Delete from Vault", tint = ext.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showChangePin) {
        var cur by remember { mutableStateOf("") }
        var next by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePin = false },
            title = { Text("Change Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = cur,
                        onValueChange = { cur = it.filter(Char::isDigit) },
                        label = { Text("Current PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = next,
                        onValueChange = { if (it.length <= 8) next = it.filter(Char::isDigit) },
                        label = { Text("New PIN (4+ digits)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (onChangePin(cur, next)) showChangePin = false
                }) { Text("Update") }
            },
            dismissButton = { TextButton(onClick = { showChangePin = false }) { Text("Cancel") } }
        )
    }
}
