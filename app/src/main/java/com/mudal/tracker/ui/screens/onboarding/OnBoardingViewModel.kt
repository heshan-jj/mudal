package com.mudal.tracker.ui.screens.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.mudal.tracker.data.database.entity.AccountBalanceEntity
import com.mudal.tracker.data.manager.SmsScanManager
import com.mudal.tracker.data.preferences.UserPreferencesRepository
import com.mudal.tracker.data.repository.AccountBalanceRepository
import com.mudal.tracker.utils.CurrencyFormatter
import com.mudal.tracker.worker.OptimizedSmsReaderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.math.BigDecimal
import javax.inject.Inject

enum class OnBoardingStep {
    IMPORT,
    SETUP
}

data class OnBoardingUiState(
    val currentStep: OnBoardingStep = OnBoardingStep.IMPORT,
    val smsPermissionGranted: Boolean = false,
    /**
     * The SMS permission was refused in a way the system will not repeat
     * (permanently denied, or restricted on Android 14+ for a sideloaded app).
     */
    val smsPermissionBlocked: Boolean = false,
    val isScanning: Boolean = false,
    val scanTotal: Int = 0,
    val scanProcessed: Int = 0,
    val scanParsed: Int = 0,
    val scanSaved: Int = 0,
    val scanTimeElapsed: Long = 0L,
    val scanEstimatedRemaining: Long = 0L,
    val scanCompleted: Boolean = false,
    val accounts: List<AccountBalanceEntity> = emptyList(),
    val selectedAccountKey: String? = null,
    val isCompleting: Boolean = false
)

@HiltViewModel
class OnBoardingViewModel @Inject constructor(
    private val userPreferencesRepository: UserPreferencesRepository,
    private val smsScanManager: SmsScanManager,
    private val accountBalanceRepository: AccountBalanceRepository,
    @param:ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnBoardingUiState())
    val uiState: StateFlow<OnBoardingUiState> = _uiState.asStateFlow()

    private var scanProgressJob: kotlinx.coroutines.Job? = null

    fun onSmsPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(smsPermissionGranted = granted) }
    }

    /**
     * The system refused the SMS permission and will not ask again - the
     * user denied it permanently, or (Android 14+, sideloaded app) the
     * permission is "restricted" and can only be granted from the system
     * settings page. The step shows the way out instead of asking again.
     */
    fun onSmsPermissionBlocked(blocked: Boolean) {
        _uiState.update { it.copy(smsPermissionBlocked = blocked) }
    }

    fun goToNextStep() {
        val next = when (_uiState.value.currentStep) {
            OnBoardingStep.IMPORT -> OnBoardingStep.SETUP
            OnBoardingStep.SETUP -> OnBoardingStep.SETUP
        }
        if (next == OnBoardingStep.SETUP) {
            loadAccounts()
        }
        _uiState.update { it.copy(currentStep = next) }
    }

    fun goToPreviousStep() {
        val previous = when (_uiState.value.currentStep) {
            OnBoardingStep.IMPORT -> OnBoardingStep.IMPORT
            OnBoardingStep.SETUP -> OnBoardingStep.IMPORT
        }
        _uiState.update { it.copy(currentStep = previous) }
    }

    fun startSmsScan() {
        smsScanManager.startSmsLoggingScan()
        _uiState.update { it.copy(isScanning = true, scanCompleted = false) }
        observeScanProgress()
    }

    private fun observeScanProgress() {
        scanProgressJob?.cancel()
        val workManager = WorkManager.getInstance(context)
        scanProgressJob = viewModelScope.launch {
            workManager.getWorkInfosForUniqueWorkLiveData(OptimizedSmsReaderWorker.WORK_NAME)
                .asFlow()
                .collect { workInfos ->
                    val workInfo = workInfos.firstOrNull() ?: return@collect

                    val progress = workInfo.progress
                    val total = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_TOTAL, 0)
                    val processed = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_PROCESSED, 0)
                    val parsed = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_PARSED, 0)
                    val saved = progress.getInt(OptimizedSmsReaderWorker.PROGRESS_SAVED, 0)
                    val elapsed = progress.getLong(OptimizedSmsReaderWorker.PROGRESS_TIME_ELAPSED, 0L)
                    val remaining = progress.getLong(OptimizedSmsReaderWorker.PROGRESS_ESTIMATED_TIME_REMAINING, 0L)

                    when (workInfo.state) {
                        WorkInfo.State.RUNNING -> {
                            _uiState.update {
                                it.copy(
                                    isScanning = true,
                                    scanTotal = total,
                                    scanProcessed = processed,
                                    scanParsed = parsed,
                                    scanSaved = saved,
                                    scanTimeElapsed = elapsed,
                                    scanEstimatedRemaining = remaining
                                )
                            }
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            // `progress` is already empty once the work has
                            // finished, so fall back to the last counts seen
                            // while it ran - never to zero.
                            _uiState.update { it.completedWith(workInfo.outputData) }
                            loadAccounts()
                        }
                        WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                            _uiState.update {
                                it.copy(isScanning = false, scanCompleted = true)
                            }
                            loadAccounts()
                        }
                        else -> { /* ENQUEUED, BLOCKED */ }
                    }
                }
        }
    }

    fun loadAccounts() {
        viewModelScope.launch {
            val accounts = accountBalanceRepository.getAllLatestBalances().first()
                .filter { !it.isLiability && it.balance != BigDecimal.ZERO }
            _uiState.update { state ->
                state.copy(
                    accounts = accounts,
                    selectedAccountKey = if (accounts.size == 1) {
                        "${accounts[0].bankName}_${accounts[0].accountLast4}"
                    } else {
                        state.selectedAccountKey
                    }
                )
            }
        }
    }

    fun selectAccount(accountKey: String) {
        _uiState.update { it.copy(selectedAccountKey = accountKey) }
    }

    fun completeOnboarding(onComplete: () -> Unit) {
        if (_uiState.value.isCompleting) return
        _uiState.update { it.copy(isCompleting = true) }
        viewModelScope.launch {
            val state = _uiState.value
            if (state.selectedAccountKey != null) {
                userPreferencesRepository.updateMainAccountKey(state.selectedAccountKey)
                // The main account defines the user's default currency. Manual accounts
                // store the currency the user chose; SMS-tracked accounts fall back to the
                // bank parser's currency (their stored value may be the INR default even
                // for a non-INR bank).
                val mainAccount = state.accounts.firstOrNull {
                    "${it.bankName}_${it.accountLast4}" == state.selectedAccountKey
                }
                if (mainAccount != null) {
                    val currency = CurrencyFormatter.resolveAccountCurrency(
                        sourceType = mainAccount.sourceType,
                        storedCurrency = mainAccount.currency,
                        bankName = mainAccount.bankName
                    )
                    // Won't override a currency the user explicitly picked in Settings.
                    userPreferencesRepository.applyMainAccountCurrency(currency)
                }
            }
            userPreferencesRepository.updateHasCompletedOnboarding(true)
            _uiState.update { it.copy(isCompleting = false) }
            onComplete()
        }
    }

}

/**
 * The state once the scan has finished. Reads the worker's output, falling back
 * to the last counts seen while it ran - `progress` is already empty by then, so
 * falling back to 0 would report "No transactions found" after a full import.
 */
internal fun OnBoardingUiState.completedWith(out: Data): OnBoardingUiState = copy(
    isScanning = false,
    scanCompleted = true,
    scanTotal = out.getInt(OptimizedSmsReaderWorker.PROGRESS_TOTAL, scanTotal),
    scanProcessed = out.getInt(OptimizedSmsReaderWorker.PROGRESS_PROCESSED, scanProcessed),
    scanParsed = out.getInt(OptimizedSmsReaderWorker.PROGRESS_PARSED, scanParsed),
    scanSaved = out.getInt(OptimizedSmsReaderWorker.PROGRESS_SAVED, scanSaved)
)
