package com.example.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.telegram.TelegramConfig
import com.example.ui.components.*
import com.example.ui.theme.LocalBlackHoleColors
import com.example.ui.theme.LocalStrings
import com.example.ui.viewmodel.StorageSetupUiState
import com.example.ui.viewmodel.TelegramAuthUiState

@Composable
fun TelegramConnectionScreen(
    isApiConfigured: Boolean,
    onContinueToPhone: () -> Unit,
    onSkipToApp: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
    ) {
        TopBarHeader(title = strings.connectTelegramTitle, onBack = onBack)

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            GlassSurface(highlightBorder = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Outlined.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Direct Telegram MTProto 2.0",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.connectTelegramDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            GlassSurface {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "API Credential Status",
                        style = MaterialTheme.typography.titleMedium
                    )
                    StatusBadge(
                        text = if (isApiConfigured) "Configured" else "Needs Secrets",
                        color = if (isApiConfigured) ext.success else ext.warning
                    )
                }
                Spacer(Modifier.height(8.dp))
                val configErr = TelegramConfig.configurationErrorMessage()
                Text(
                    text = if (isApiConfigured && configErr == null) {
                        "TELEGRAM_API_ID and TELEGRAM_API_HASH are configured via BuildConfig. Your session keys are encrypted locally using Android Keystore."
                    } else {
                        "${configErr ?: "Configuration Error: Telegram API credentials are missing or invalid."} You can still skip into the app to explore local Private Vault and settings."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            GlassSurface {
                Text("Security Guarantees", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "• Direct MTProto encryption between your device and Telegram DCs.\n" +
                        "• Session keys stored encrypted with Android Keystore AES-256-GCM.\n" +
                        "• Two-Step Verification password is checked via SRP and never stored or sent to any external service.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(8.dp))
            BlackHolePrimaryButton(
                text = "Connect via Phone Number",
                onClick = onContinueToPhone,
                icon = Icons.Outlined.PhoneAndroid,
                testTag = "tg_connect_phone_btn",
                modifier = Modifier.fillMaxWidth()
            )
            BlackHoleSecondaryButton(
                text = "Continue Without Cloud (Vault Only)",
                onClick = onSkipToApp,
                testTag = "tg_skip_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun PhoneNumberScreen(
    authState: TelegramAuthUiState,
    isApiConfigured: Boolean = true,
    onUpdatePhone: (String, String) -> Unit,
    onRequestCode: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val countryCodes = listOf("+880" to "BD", "+1" to "US", "+44" to "UK", "+91" to "IN", "+971" to "AE", "+65" to "SG")
    var dropdownExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
    ) {
        TopBarHeader(title = strings.phoneNumberLabel, subtitle = "Step 1 of 3 • MTProto Login", onBack = onBack)

        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .align(Alignment.CenterHorizontally)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Enter the phone number linked to your Telegram account. Telegram will send a one-time login code.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    OutlinedTextField(
                        value = authState.countryCode,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Code") },
                        trailingIcon = { Icon(Icons.Outlined.ArrowDropDown, contentDescription = "Select country code") },
                        modifier = Modifier
                            .width(116.dp)
                            .clickable { dropdownExpanded = true }
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable { dropdownExpanded = true }
                    )
                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        countryCodes.forEach { (code, region) ->
                            DropdownMenuItem(
                                text = { Text("$region ($code)") },
                                onClick = {
                                    onUpdatePhone(code, authState.phoneNumber)
                                    dropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = authState.phoneNumber,
                    onValueChange = { onUpdatePhone(authState.countryCode, it) },
                    label = { Text(strings.phoneNumberLabel) },
                    placeholder = { Text("1700000000") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("phone_input")
                )
            }

            if (!isApiConfigured) {
                ErrorStateBanner(
                    message = TelegramConfig.configurationErrorMessage()
                        ?: "Configuration Error: TELEGRAM_API_ID and TELEGRAM_API_HASH are missing or invalid. Set them in the AI Studio Secrets panel before connecting."
                )
            } else if (authState.errorMessage != null) {
                ErrorStateBanner(message = authState.errorMessage)
            }

            BlackHolePrimaryButton(
                text = if (authState.isLoading) "Sending Code..." else strings.requestCode,
                onClick = onRequestCode,
                enabled = !authState.isLoading && isApiConfigured,
                icon = Icons.AutoMirrored.Outlined.Send,
                testTag = "request_code_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun VerificationScreen(
    authState: TelegramAuthUiState,
    onUpdateCode: (String) -> Unit,
    onVerifyCode: () -> Unit,
    onResendCode: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
    ) {
        TopBarHeader(
            title = strings.verificationCodeLabel,
            subtitle = "${authState.countryCode}${authState.phoneNumber}",
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .align(Alignment.CenterHorizontally)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Enter the verification code delivered to your Telegram app or SMS.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = authState.verificationCode,
                onValueChange = onUpdateCode,
                label = { Text(strings.verificationCodeLabel) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("otp_input")
            )

            if (authState.errorMessage != null) {
                ErrorStateBanner(message = authState.errorMessage)
            }

            BlackHolePrimaryButton(
                text = if (authState.isLoading) "Verifying..." else strings.verifyCode,
                onClick = onVerifyCode,
                enabled = !authState.isLoading,
                icon = Icons.Outlined.VerifiedUser,
                testTag = "verify_code_btn",
                modifier = Modifier.fillMaxWidth()
            )

            val resendText = if (authState.resendSecondsRemaining > 0) {
                "${strings.resendCode} (${authState.resendSecondsRemaining}s)"
            } else {
                strings.resendCode
            }
            BlackHoleSecondaryButton(
                text = resendText,
                onClick = onResendCode,
                enabled = authState.resendSecondsRemaining == 0 && !authState.isLoading,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun TwoStepVerificationScreen(
    authState: TelegramAuthUiState,
    onUpdatePassword: (String) -> Unit,
    onSubmitPassword: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
    ) {
        TopBarHeader(title = strings.twoStepTitle, subtitle = "SRP Cloud Password", onBack = onBack)

        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .align(Alignment.CenterHorizontally)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Your Telegram account has Two-Step Verification enabled. Enter your cloud password to complete the MTProto SRP handshake.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = authState.twoStepPassword,
                onValueChange = onUpdatePassword,
                label = { Text(strings.twoStepPasswordLabel) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("two_step_password_input")
            )

            if (authState.errorMessage != null) {
                ErrorStateBanner(message = authState.errorMessage)
            }

            BlackHolePrimaryButton(
                text = if (authState.isLoading) "Authenticating..." else strings.verifyPassword,
                onClick = onSubmitPassword,
                enabled = !authState.isLoading,
                icon = Icons.Outlined.LockOpen,
                testTag = "two_step_submit_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StorageSetupScreen(
    setupState: StorageSetupUiState,
    onUpdateSetup: (String, Boolean) -> Unit,
    onProvisionStorage: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
    ) {
        TopBarHeader(title = strings.storageSetupTitle, onBack = onBack)

        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .align(Alignment.CenterHorizontally)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = strings.storageSetupDesc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = setupState.channelTitle,
                onValueChange = { onUpdateSetup(it, setupState.createIndexChannel) },
                label = { Text("Primary Private Storage Channel Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            GlassSurface {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Create Metadata Index Channel",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Stores an encrypted folder manifest so folders can be recovered on a new device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = setupState.createIndexChannel,
                        onCheckedChange = { onUpdateSetup(setupState.channelTitle, it) }
                    )
                }
            }

            if (setupState.isSettingUp) {
                GlassSurface {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text(
                            text = setupState.statusMessage ?: "Verifying remote channel...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            } else if (setupState.statusMessage != null) {
                GlassSurface(highlightBorder = true) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = ext.success)
                        Text(setupState.statusMessage, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (setupState.errorMessage != null) {
                ErrorStateBanner(message = setupState.errorMessage)
            }

            BlackHolePrimaryButton(
                text = "Create & Verify Storage Channel",
                onClick = onProvisionStorage,
                enabled = !setupState.isSettingUp,
                icon = Icons.Outlined.CloudDone,
                testTag = "storage_setup_provision_btn",
                modifier = Modifier.fillMaxWidth()
            )
            BlackHoleSecondaryButton(
                text = strings.skipForNow,
                onClick = onSkip,
                testTag = "storage_setup_skip_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun SetupCompleteScreen(
    onExplore: () -> Unit
) {
    val strings = LocalStrings.current
    val ext = LocalBlackHoleColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            OrbitalBrandLogo(size = 100.dp)
            StatusBadge(text = "Initialization Complete", color = ext.success)
            Text(
                text = strings.setupCompleteTitle,
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = strings.setupCompleteSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            BlackHolePrimaryButton(
                text = strings.exploreMyBlackHole,
                onClick = onExplore,
                icon = Icons.Outlined.RocketLaunch,
                testTag = "setup_complete_explore_btn",
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
