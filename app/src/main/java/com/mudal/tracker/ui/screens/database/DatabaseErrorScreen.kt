package com.mudal.tracker.ui.screens.database

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.mudal.tracker.R
import com.mudal.tracker.ui.components.cards.MudalCardV2
import com.mudal.tracker.ui.theme.Dimensions
import com.mudal.tracker.ui.theme.Spacing

@Composable
fun DatabaseErrorScreen(
    errorMessage: String,
    onRestoreBackup: (Uri) -> Unit,
    onResetDatabase: () -> Unit,
    actionError: String? = null,
    isWorking: Boolean = false
) {
    var showResetConfirmDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { onRestoreBackup(it) }
    }

    Scaffold { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(Dimensions.Padding.dialog)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(Dimensions.Icon.emptyStateContainer)
            )

            Spacer(modifier = Modifier.height(Spacing.lg))

            Text(
                text = stringResource(R.string.db_error_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(Spacing.smd))

            Text(
                text = stringResource(R.string.db_error_message),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (errorMessage.isNotBlank() || !actionError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(Spacing.smd))
                MudalCardV2(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    contentPadding = Spacing.smd,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = listOfNotNull(
                            errorMessage.takeIf { it.isNotBlank() },
                            actionError?.takeIf { it.isNotBlank() }
                        ).joinToString("\n\n"),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.xl))

            Button(
                onClick = { filePickerLauncher.launch(arrayOf("application/json", "*/*")) },
                enabled = !isWorking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimensions.Component.buttonHeight),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (isWorking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Dimensions.Icon.inline),
                        strokeWidth = Spacing.xxs,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Icon(Icons.Default.Restore, contentDescription = null)
                }
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.db_error_restore_backup),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Spacer(modifier = Modifier.height(Spacing.md))

            OutlinedButton(
                onClick = { showResetConfirmDialog = true },
                enabled = !isWorking,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Dimensions.Component.buttonHeight),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) {
                Icon(Icons.Default.Warning, contentDescription = null)
                Spacer(modifier = Modifier.width(Spacing.sm))
                Text(
                    text = stringResource(R.string.db_error_reset_db),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }

    if (showResetConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showResetConfirmDialog = false },
            title = { Text(text = stringResource(R.string.db_error_reset_confirm_title)) },
            text = { Text(text = stringResource(R.string.db_error_reset_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirmDialog = false
                        onResetDatabase()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.db_error_reset_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirmDialog = false }) {
                    Text(stringResource(R.string.db_error_cancel))
                }
            }
        )
    }
}
