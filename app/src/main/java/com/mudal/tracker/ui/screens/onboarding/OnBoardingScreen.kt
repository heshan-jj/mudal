package com.mudal.tracker.ui.screens.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mudal.tracker.R
import com.mudal.tracker.data.database.entity.AccountBalanceEntity
import com.mudal.tracker.ui.effects.overScrollVertical
import com.mudal.tracker.ui.theme.Dimensions
import com.mudal.tracker.ui.theme.MudalText
import com.mudal.tracker.ui.theme.Spacing
import com.mudal.tracker.ui.theme.income
import com.mudal.tracker.utils.CurrencyFormatter
import com.mudal.tracker.utils.SmsPermissionHelper
import com.mudal.tracker.utils.SmsPermissionState
import androidx.compose.foundation.isSystemInDarkTheme

@Composable
fun OnBoardingScreen(
    onOnboardingComplete: () -> Unit,
    viewModel: OnBoardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val stepOrder = remember { OnBoardingStep.entries.toList() }

    Scaffold(
        bottomBar = {
            OnBoardingBottomBar(
                uiState = uiState,
                onBack = { viewModel.goToPreviousStep() },
                onNext = { viewModel.goToNextStep() },
                onFinish = { viewModel.completeOnboarding(onOnboardingComplete) }
            )
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.currentStep,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            transitionSpec = {
                val targetIndex = stepOrder.indexOf(targetState)
                val initialIndex = stepOrder.indexOf(initialState)
                if (targetIndex > initialIndex) {
                    slideInHorizontally { it } togetherWith slideOutHorizontally { -it }
                } else {
                    slideInHorizontally { -it } togetherWith slideOutHorizontally { it }
                }
            },
            label = "onboarding_step"
        ) { step ->
            when (step) {
                OnBoardingStep.IMPORT -> ImportStep(
                    uiState = uiState,
                    onPermissionResult = { viewModel.onSmsPermissionResult(it) },
                    onPermissionBlocked = { viewModel.onSmsPermissionBlocked(it) },
                    onStartScan = { viewModel.startSmsScan() }
                )
                OnBoardingStep.SETUP -> SetupStep(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun ImportStep(
    uiState: OnBoardingUiState,
    onPermissionResult: (Boolean) -> Unit,
    onPermissionBlocked: (Boolean) -> Unit,
    onStartScan: () -> Unit
) {
    val context = LocalContext.current
    var hasRequested by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasRequested = true
        val readSmsGranted = permissions[Manifest.permission.READ_SMS] == true
        if (readSmsGranted) {
            onPermissionBlocked(false)
            onPermissionResult(true)
            onStartScan()
        } else {
            // The system refused without a dialog: on Android 14+ an app
            // installed outside the Play Store is "restricted" and SMS cannot
            // be granted until the user allows restricted settings.
            onPermissionBlocked(SmsPermissionHelper.state(context) == SmsPermissionState.BLOCKED)
            onPermissionResult(false)
        }
    }

    // Re-check on resume so the step reflects reality after returning from settings.
    val currentUiState by rememberUpdatedState(uiState)
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, hasRequested) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && hasRequested) {
                val granted = SmsPermissionHelper.isGranted(context)
                if (granted) {
                    val wasGranted = currentUiState.smsPermissionGranted
                    onPermissionBlocked(false)
                    onPermissionResult(true)
                    if (!wasGranted && !currentUiState.isScanning && !currentUiState.scanCompleted) {
                        onStartScan()
                    }
                } else {
                    onPermissionBlocked(SmsPermissionHelper.state(context) == SmsPermissionState.BLOCKED)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestPermissionAndScan() {
        if (SmsPermissionHelper.isGranted(context)) {
            onPermissionResult(true)
            onStartScan()
        } else {
            val permissions = mutableListOf(
                Manifest.permission.READ_SMS,
                Manifest.permission.RECEIVE_SMS
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(permissions.toTypedArray())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .overScrollVertical()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(Spacing.lg))

        Image(
            painter = painterResource(id = R.drawable.mudal_logo),
            contentDescription = stringResource(R.string.onboarding_logo_cd),
            modifier = Modifier.size(88.dp),
            contentScale = ContentScale.Fit
        )

        Spacer(modifier = Modifier.height(Spacing.lg))

        Text(
            text = stringResource(R.string.onboarding_import_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(Spacing.sm))

        Text(
            text = stringResource(R.string.onboarding_import_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(Spacing.xl))

        // State area: idle / scanning / done
        when {
            uiState.isScanning -> ScanProgressCard(uiState)
            uiState.scanCompleted -> ScanResultCard(uiState)
            else -> ImportCtaCard(onScan = { requestPermissionAndScan() })
        }

        Spacer(modifier = Modifier.height(Spacing.lg))

        // Privacy note (always visible when not scanning, reassurance before granting)
        if (!uiState.isScanning && !uiState.scanCompleted) {
            PrivacyNoteCard()
        }

        if (uiState.smsPermissionBlocked && !uiState.isScanning && !uiState.scanCompleted) {
            Spacer(modifier = Modifier.height(Spacing.md))
            BlockedPermissionCard(onOpenSettings = { SmsPermissionHelper.openAppSettings(context) })
        }

        Spacer(modifier = Modifier.height(Spacing.md))
    }
}

@Composable
private fun ImportCtaCard(onScan: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Sms,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.onboarding_import_cta_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.onboarding_import_cta_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Spacing.lg))
            Button(
                onClick = onScan,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(stringResource(R.string.onboarding_import_action))
            }
        }
    }
}

@Composable
private fun ScanProgressCard(uiState: OnBoardingUiState) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(modifier = Modifier.size(56.dp))
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.onboarding_scan_in_progress),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            if (uiState.scanTotal > 0) {
                val progress = (uiState.scanProcessed.toFloat() / uiState.scanTotal.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    text = pluralStringResource(
                        R.plurals.onboarding_scan_processed,
                        uiState.scanTotal,
                        uiState.scanProcessed,
                        uiState.scanTotal
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (uiState.scanParsed > 0) {
                    Text(
                        text = pluralStringResource(R.plurals.onboarding_scan_found, uiState.scanParsed, uiState.scanParsed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (uiState.scanEstimatedRemaining > 0) {
                    val seconds = (uiState.scanEstimatedRemaining / 1000).coerceAtLeast(1)
                    Text(
                        text = stringResource(R.string.onboarding_scan_remaining, seconds),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(Spacing.sm))
                Text(
                    text = stringResource(R.string.onboarding_scan_preparing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ScanResultCard(uiState: OnBoardingUiState) {
    val incomeColor = MaterialTheme.colorScheme.income
    val found = uiState.scanSaved > 0
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (found) incomeColor.copy(alpha = if (isSystemInDarkTheme()) 0.15f else 0.10f)
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = if (found) incomeColor.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = if (found) incomeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = if (found) stringResource(R.string.onboarding_scan_complete)
                else stringResource(R.string.onboarding_scan_complete_empty_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = if (found) {
                    pluralStringResource(R.plurals.onboarding_scan_saved, uiState.scanSaved, uiState.scanSaved, uiState.scanTotal)
                } else {
                    stringResource(R.string.onboarding_scan_none_found)
                },
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PrivacyNoteCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Text(
                text = stringResource(R.string.permission_privacy_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(Spacing.xs))
            Text(
                text = stringResource(R.string.permission_privacy_points),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun BlockedPermissionCard(onOpenSettings: () -> Unit) {
    val errorColor = MaterialTheme.colorScheme.error
    Card(
        colors = CardDefaults.cardColors(
            containerColor = errorColor.copy(alpha = if (isSystemInDarkTheme()) 0.15f else 0.10f)
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = errorColor
                )
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.onboarding_permission_blocked_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = errorColor
                )
            }
            Spacer(modifier = Modifier.height(Spacing.sm))
            Text(
                text = stringResource(R.string.onboarding_permission_blocked_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(Spacing.md))
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.onboarding_permission_open_settings))
            }
            Spacer(modifier = Modifier.height(Spacing.md))
            Text(
                text = stringResource(R.string.onboarding_permission_blocked_steps),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SetupStep(
    uiState: OnBoardingUiState,
    viewModel: OnBoardingViewModel
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .overScrollVertical()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.onboarding_setup_title),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(Spacing.xs))
        Text(
            text = stringResource(R.string.onboarding_setup_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(Spacing.lg))

        // Main account selection (the important bit)
        if (uiState.accounts.isNotEmpty()) {
            SectionLabel(text = stringResource(R.string.onboarding_main_account_title_short))
            Spacer(modifier = Modifier.height(Spacing.sm))
            uiState.accounts.forEach { account ->
                val accountKey = "${account.bankName}_${account.accountLast4}"
                val isSelected = uiState.selectedAccountKey == accountKey
                val mutedColor = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = Dimensions.Alpha.subtitle)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
                Card(
                    onClick = { viewModel.selectAccount(accountKey) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
                    border = if (isSelected) BorderStroke(Spacing.xxs, MaterialTheme.colorScheme.primary) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xs)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(Spacing.md)
                            .defaultMinSize(minHeight = Dimensions.Component.minTouchTarget),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                            Text(text = account.bankName, style = MaterialTheme.typography.titleSmall)
                            if (account.accountLast4 != AccountBalanceEntity.WALLET_ACCOUNT_MARKER) {
                                Text(text = "****${account.accountLast4}", style = MudalText.amountSmall, color = mutedColor)
                            }
                        }
                        Text(
                            text = CurrencyFormatter.formatCurrency(account.balance, account.currency),
                            style = MudalText.amountRow
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(Spacing.sm))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(R.string.onboarding_selected_cd),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(Dimensions.Icon.inline)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.onboarding_no_accounts_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(Spacing.md),
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(Spacing.lg))
        }

        Spacer(modifier = Modifier.height(Spacing.lg))
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun OnBoardingBottomBar(
    uiState: OnBoardingUiState,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit
) {
    val canGoBack = uiState.currentStep == OnBoardingStep.SETUP && !uiState.isScanning

    Column(modifier = Modifier.navigationBarsPadding()) {
        StepIndicator(
            currentStep = uiState.currentStep,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.sm)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canGoBack) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.onboarding_back)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(48.dp))
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (uiState.currentStep) {
                    OnBoardingStep.IMPORT -> {
                        if (uiState.isScanning) {
                            // no actions while scanning; let it finish
                        } else if (uiState.scanCompleted) {
                            Button(onClick = onNext) {
                                Text(stringResource(R.string.onboarding_continue))
                            }
                        } else {
                            TextButton(onClick = onNext) {
                                Text(stringResource(R.string.onboarding_set_up_manually))
                            }
                        }
                    }

                    OnBoardingStep.SETUP -> {
                        Button(
                            onClick = onFinish,
                            enabled = !uiState.isCompleting
                        ) {
                            if (uiState.isCompleting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(Dimensions.Icon.medium),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(stringResource(R.string.onboarding_finish))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepIndicator(
    currentStep: OnBoardingStep,
    modifier: Modifier = Modifier
) {
    val steps = OnBoardingStep.entries
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, step ->
            val isActive = step == currentStep
            val isPast = index < steps.indexOf(currentStep)
            Box(
                modifier = Modifier
                    .padding(horizontal = Spacing.xs)
                    .size(if (isActive) STEP_DOT_ACTIVE else STEP_DOT_INACTIVE)
                    .clip(CircleShape)
                    .background(
                        when {
                            isActive -> MaterialTheme.colorScheme.primary
                            isPast -> MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f)
                        }
                    )
            )
        }
    }
}

// Onboarding-only geometry. These are intentionally larger than any in-app
// token: full-screen illustrative moments, not list chrome.
private val STEP_DOT_ACTIVE = Spacing.sm
private val STEP_DOT_INACTIVE = 6.dp

