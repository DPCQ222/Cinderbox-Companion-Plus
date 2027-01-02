package com.sdvsync.ui.screens

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.sdvsync.R
import com.sdvsync.logging.AppLogger
import com.sdvsync.steam.AuthState
import com.sdvsync.ui.components.EyeClosedData
import com.sdvsync.ui.components.EyeOpenData
import com.sdvsync.ui.components.PixelDivider
import com.sdvsync.ui.components.PixelIcon
import com.sdvsync.ui.components.PixelLoadingSpinner
import com.sdvsync.ui.components.QrCodeData
import com.sdvsync.ui.components.SparkleOverlay
import com.sdvsync.ui.components.StardewButton
import com.sdvsync.ui.components.StardewButtonVariant
import com.sdvsync.ui.components.StardewCard
import com.sdvsync.ui.components.StardewOutlinedButton
import com.sdvsync.ui.components.StardewTopAppBar
import com.sdvsync.ui.viewmodels.LoginViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onContinueLocal: () -> Unit = onLoginSuccess,
    viewModel: LoginViewModel = koinViewModel()
) {
    val authState by viewModel.authState.collectAsState()
    val username by viewModel.username.collectAsState()
    val password by viewModel.password.collectAsState()
    val twoFactorCode by viewModel.twoFactorCode.collectAsState()
    val transportPref by com.sdvsync.ui.AppModePreferences.steamTransportPref.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var passwordVisible by remember { mutableStateOf(false) }

    LaunchedEffect(authState) {
        if (authState is AuthState.LoggedIn) {
            com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, false)
            onLoginSuccess()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.tryResumeSession()
    }

    val warmTextFieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = MaterialTheme.colorScheme.primary,
        cursorColor = MaterialTheme.colorScheme.primary,
        focusedLabelColor = MaterialTheme.colorScheme.primary
    )

    Scaffold(
        topBar = {
            StardewTopAppBar(title = stringResource(R.string.login_title))
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            com.sdvsync.ui.components.StardewTitleParallaxBackdrop()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(Modifier.weight(1f))

                StardewCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 14.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            SparkleOverlay(
                                modifier = Modifier.size(width = 180.dp, height = 72.dp)
                            )
                            com.sdvsync.ui.components.OfficialJunimoSprite(
                                season = com.sdvsync.ui.theme.StardewSeason.SPRING,
                                size = 56.dp
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            stringResource(R.string.login_brand_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))

                when (val state = authState) {
                    is AuthState.Idle -> {
                        StardewButton(
                            onClick = {
                                com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, true)
                                onContinueLocal()
                            },
                            variant = StardewButtonVariant.Gold,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("立即进入本地农场（免 Steam）")
                        }
                        Spacer(Modifier.height(10.dp))
                        StardewCard {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Steam 连接线路（连不上可切换）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    com.sdvsync.ui.SteamTransportPref.entries.forEach { pref ->
                                        com.sdvsync.ui.components.StardewChip(
                                            selected = transportPref == pref,
                                            onClick = {
                                                com.sdvsync.ui.AppModePreferences.setSteamTransportPref(context, pref)
                                            },
                                            label = pref.labelZh
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        LoginOptions(
                            username = username,
                            password = password,
                            passwordVisible = passwordVisible,
                            textFieldColors = warmTextFieldColors,
                            onUsernameChange = viewModel::updateUsername,
                            onPasswordChange = viewModel::updatePassword,
                            onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                            onLogin = { viewModel.login() },
                            onQRLogin = { viewModel.loginWithQR() }
                        )
                    }

                    is AuthState.Connecting -> {
                        LoginProgress(
                            messageRes = R.string.login_connecting,
                            onCancel = viewModel::cancelLogin
                        )
                        Spacer(Modifier.height(10.dp))
                        StardewOutlinedButton(
                            onClick = {
                                com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, true)
                                onContinueLocal()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("暂不等待，先进入本地农场")
                        }
                    }

                    is AuthState.Authenticating -> {
                        LoginProgress(
                            messageRes = R.string.login_authenticating,
                            onCancel = viewModel::cancelLogin
                        )
                        Spacer(Modifier.height(10.dp))
                        StardewOutlinedButton(
                            onClick = {
                                com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, true)
                                onContinueLocal()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("先进入本地农场")
                        }
                    }

                    is AuthState.LoggingIn -> {
                        LoginProgress(
                            messageRes = R.string.login_logging_in,
                            onCancel = viewModel::cancelLogin
                        )
                        Spacer(Modifier.height(10.dp))
                        StardewOutlinedButton(
                            onClick = {
                                com.sdvsync.ui.AppModePreferences.setLocalOnlyMode(context, true)
                                onContinueLocal()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("先进入本地农场（后台继续连接）")
                        }
                    }

                    is AuthState.WaitingForQRScan -> {
                        QRLoginView(
                            challengeUrl = state.challengeUrl,
                            onCancel = { viewModel.cancelQRLogin() }
                        )
                    }

                    is AuthState.WaitingForDeviceConfirmation -> {
                        Text(
                            stringResource(R.string.login_device_confirmation_title),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.login_device_confirmation_prompt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(24.dp))
                        StardewButton(
                            onClick = viewModel::confirmDeviceApproval,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.login_device_confirmation_continue))
                        }
                        if (state.canUseCode) {
                            Spacer(Modifier.height(12.dp))
                            StardewOutlinedButton(
                                onClick = viewModel::useSteamGuardCode,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.login_device_confirmation_use_code))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        StardewOutlinedButton(
                            onClick = viewModel::cancelLogin,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }

                    is AuthState.WaitingFor2FA -> {
                        Text(
                            if (state.is2FACode) {
                                stringResource(R.string.login_2fa_steam_guard)
                            } else {
                                stringResource(R.string.login_2fa_email_prompt)
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = twoFactorCode,
                            onValueChange = viewModel::updateTwoFactorCode,
                            label = { Text(stringResource(R.string.login_2fa_label)) },
                            singleLine = true,
                            isError = state.previousCodeWasIncorrect,
                            supportingText = if (state.previousCodeWasIncorrect) {
                                {
                                    Text(stringResource(R.string.login_2fa_incorrect))
                                }
                            } else {
                                null
                            },
                            colors = warmTextFieldColors,
                            shape = RectangleShape,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (viewModel.submit2FA()) {
                                        focusManager.clearFocus()
                                    }
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(16.dp))
                        StardewButton(
                            onClick = { viewModel.submit2FA() },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = twoFactorCode.isNotBlank()
                        ) {
                            Text(stringResource(R.string.login_2fa_submit))
                        }
                        Spacer(Modifier.height(12.dp))
                        StardewOutlinedButton(
                            onClick = viewModel::cancelLogin,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                    }

                    is AuthState.Error -> {
                        val context = LocalContext.current
                        Text(
                            state.message,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        if (state.canRetrySavedSession) {
                            Spacer(Modifier.height(16.dp))
                            StardewButton(
                                onClick = viewModel::tryResumeSession,
                                modifier = Modifier.fillMaxWidth(),
                                variant = StardewButtonVariant.Action
                            ) {
                                Text(stringResource(R.string.login_retry_saved_session))
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        LoginOptions(
                            username = username,
                            password = password,
                            passwordVisible = passwordVisible,
                            textFieldColors = warmTextFieldColors,
                            onUsernameChange = viewModel::updateUsername,
                            onPasswordChange = viewModel::updatePassword,
                            onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                            onLogin = { viewModel.login() },
                            onQRLogin = { viewModel.loginWithQR() }
                        )
                        Spacer(Modifier.height(24.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StardewOutlinedButton(
                                onClick = { AppLogger.copyLogs(context) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.login_copy_logs))
                            }
                            StardewOutlinedButton(
                                onClick = { AppLogger.shareLogs(context) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.login_share_logs))
                            }
                        }
                    }

                    is AuthState.LoggedIn -> {
                        PixelLoadingSpinner()
                    }
                }

                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LoginProgress(@StringRes messageRes: Int, onCancel: () -> Unit) {
    PixelLoadingSpinner()
    Spacer(Modifier.height(16.dp))
    Text(
        stringResource(messageRes),
        style = MaterialTheme.typography.bodyLarge
    )
    Spacer(Modifier.height(24.dp))
    StardewOutlinedButton(onClick = onCancel) {
        Text(stringResource(R.string.action_cancel))
    }
}

@Composable
private fun LoginOptions(
    username: String,
    password: String,
    passwordVisible: Boolean,
    textFieldColors: TextFieldColors,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onLogin: () -> Unit,
    onQRLogin: () -> Unit
) {
    val iconTint = MaterialTheme.colorScheme.onSurfaceVariant
    val canLogin = username.isNotBlank() && password.isNotBlank()

    StardewCard {
        Column(modifier = Modifier.padding(16.dp)) {
            StardewOutlinedButton(
                onClick = onQRLogin,
                modifier = Modifier.fillMaxWidth()
            ) {
                PixelIcon(
                    pixelData = QrCodeData,
                    palette = listOf(androidx.compose.ui.graphics.Color.Transparent, iconTint),
                    size = 20.dp
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.login_qr_button))
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PixelDivider(Modifier.weight(1f))
                Text(
                    stringResource(R.string.login_or_divider),
                    modifier = Modifier.padding(horizontal = 14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                PixelDivider(Modifier.weight(1f))
            }

            Spacer(Modifier.height(16.dp))

            com.sdvsync.ui.components.StardewTextField(
                value = username,
                onValueChange = onUsernameChange,
                label = stringResource(R.string.login_username_hint),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            com.sdvsync.ui.components.StardewTextField(
                value = password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.login_password_hint),
                singleLine = true,
                visualTransformation = if (passwordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    val visibilityDescription = stringResource(
                        if (passwordVisible) {
                            R.string.login_hide_password
                        } else {
                            R.string.login_show_password
                        }
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clickable(onClick = onTogglePasswordVisibility)
                            .semantics {
                                contentDescription = visibilityDescription
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        PixelIcon(
                            pixelData = if (passwordVisible) EyeOpenData else EyeClosedData,
                            palette = listOf(
                                androidx.compose.ui.graphics.Color.Transparent,
                                iconTint
                            ),
                            size = 20.dp
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (canLogin) {
                            onLogin()
                        }
                    }
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(18.dp))
            StardewButton(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth(),
                variant = StardewButtonVariant.Action,
                enabled = canLogin
            ) {
                Text(stringResource(R.string.login_button))
            }
        }
    }
}

@Composable
private fun QRLoginView(challengeUrl: String, onCancel: () -> Unit) {
    Text(
        stringResource(R.string.login_qr_title),
        style = MaterialTheme.typography.titleLarge
    )
    Spacer(Modifier.height(8.dp))
    Text(
        stringResource(R.string.login_qr_instructions),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(24.dp))

    StardewCard(modifier = Modifier.size(240.dp)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            QrCodeImage(
                data = challengeUrl,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    Spacer(Modifier.height(24.dp))
    StardewOutlinedButton(onClick = onCancel) {
        Text(stringResource(R.string.action_cancel))
    }
}

@Composable
private fun QrCodeImage(data: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val sizePx = with(density) { 200.dp.roundToPx() }
    val qrContentDescription = stringResource(R.string.login_qr_content_description)

    var bitmap by remember(data) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(data) {
        bitmap = withContext(Dispatchers.IO) {
            val writer = QRCodeWriter()
            val hints = mapOf<EncodeHintType, Any>(EncodeHintType.MARGIN to 1)
            val matrix = writer.encode(data, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    pixels[y * w + x] = if (matrix[x, y]) {
                        android.graphics.Color.BLACK
                    } else {
                        android.graphics.Color.WHITE
                    }
                }
            }
            createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                it.setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }
    }

    bitmap?.let {
        Image(
            painter = BitmapPainter(it.asImageBitmap()),
            contentDescription = qrContentDescription,
            modifier = modifier
        )
    } ?: Box(modifier, contentAlignment = Alignment.Center) {
        PixelLoadingSpinner(size = 48.dp)
    }
}
