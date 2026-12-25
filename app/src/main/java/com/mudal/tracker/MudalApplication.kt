package com.mudal.tracker

import com.mudal.tracker.data.database.entity.builtinKey
import android.app.Activity
import android.app.Application
import android.content.res.Configuration as ResConfiguration
import android.os.Bundle
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mudal.tracker.data.preferences.UserPreferencesRepository
import com.mudal.tracker.data.repository.AppLockRepository
import com.mudal.tracker.data.webhook.WebhookSyncScheduler
import com.mudal.tracker.ui.icons.CategoryMapping
import com.mudal.tracker.utils.CurrencyFormatter
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

private const val LEGACY_SCHEDULED_FOLDER_BACKUP_WORK_NAME = "scheduled_folder_backup"

internal suspend fun cleanupLegacyScheduledFolderBackup(
    workManagerProvider: () -> androidx.work.WorkManager,
    userPreferencesRepository: UserPreferencesRepository,
    contentResolver: android.content.ContentResolver
) {
    try {
        workManagerProvider().cancelUniqueWork(LEGACY_SCHEDULED_FOLDER_BACKUP_WORK_NAME)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("MudalApplication", "Failed cancelling legacy folder backup work", e)
    }

    val legacyTreeUri = try {
        userPreferencesRepository.clearLegacyScheduledFolderBackup()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("MudalApplication", "Failed clearing legacy folder backup preferences", e)
        null
    }

    if (!legacyTreeUri.isNullOrBlank()) {
        try {
            contentResolver.releasePersistableUriPermission(
                android.net.Uri.parse(legacyTreeUri),
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("MudalApplication", "Failed releasing legacy folder backup URI permission", e)
        }
    }
}

@HiltAndroidApp
class MudalApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var appLockRepository: AppLockRepository

    @Inject
    lateinit var userPreferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var categoryRepository: com.mudal.tracker.data.repository.CategoryRepository

    @Inject
    lateinit var webhookSyncScheduler: WebhookSyncScheduler

    @Inject
    lateinit var goalRepository: com.mudal.tracker.data.repository.GoalRepository

    @Inject
    lateinit var databaseKeyManager: com.mudal.tracker.data.database.DatabaseKeyManager

    @Inject
    lateinit var selfTransferAutoPairer: com.mudal.tracker.data.manager.SelfTransferAutoPairer

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var activityReferences = 0
    private var isInForeground = false

    /**
     * Publicly accessible flag to check if the app is in the foreground.
     * Used by SmsBroadcastReceiver to determine whether to show notifications.
     */
    @Volatile
    var isAppInForeground: Boolean = false
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // Create CategoryMapping's snapshot-state map before any composition exists.
        // Left to its first use, it could be created after a composition's snapshot
        // was taken, and reading it inside that snapshot crashed with "Reading a
        // state that was created after the snapshot was taken" (Play vitals, 2.22.0).
        CategoryMapping.userStyles
        registerActivityLifecycleCallbacks(AppLockLifecycleObserver())
        lastLocales = resources.configuration.locales

        // Upgrade cleanup: run even if DB has a key error, since WorkManager/DataStore/SAF do not
        // touch MudalDatabase and old scheduled worker requests must still be cancelled.
        applicationScope.launch(Dispatchers.IO) {
            cleanupLegacyScheduledFolderBackup(
                workManagerProvider = { androidx.work.WorkManager.getInstance(this@MudalApplication) },
                userPreferencesRepository = userPreferencesRepository,
                contentResolver = contentResolver
            )
        }

        if (databaseKeyManager.hasKeyError()) {
            android.util.Log.w("MudalApplication", "Database key error detected on startup; pausing background database jobs")
            return
        }

        // Materialise recurring / scheduled manual (cash) transactions (#706):
        // a daily periodic run plus a one-shot catch-up now, so a device that was
        // off still creates anything that came due while it was down.
        com.mudal.tracker.worker.RecurringTransactionWorker.enqueuePeriodic(this)
        com.mudal.tracker.worker.RecurringTransactionWorker.enqueueOneShotCatchUp(this)
        applicationScope.launch(Dispatchers.IO) {
            try {
                if (!userPreferencesRepository.hasRunPhase4TransferSweep()) {
                    com.mudal.tracker.data.preferences.BankAccountMergeStore.mutationMutex.withLock {
                        selfTransferAutoPairer.sweepExistingUnpairedTransfers()
                    }
                    userPreferencesRepository.markPhase4TransferSweepDone()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("MudalApplication", "Skipping Phase 4 transfer sweep", e)
            }
        }
        applicationScope.launch {
            try {
                webhookSyncScheduler.observeSchedule()
            } catch (e: com.mudal.tracker.data.database.DatabaseKeyException) {
                android.util.Log.w("MudalApplication", "Skipping webhook schedule observer due to DB key error", e)
            }
        }

        // Goal widgets (#914): one hook for every goal write (screens, Add to goal,
        // restore, a linked transaction edited or deleted) instead of one per call site.
        // ponytail: re-queries goals on any transactions-table write; cheap at goal-list sizes.
        applicationScope.launch {
            try {
                goalRepository.observeGoals().distinctUntilChanged().drop(1).collect {
                    com.mudal.tracker.widget.GoalWidgetUpdateWorker.enqueueOneShot(this@MudalApplication)
                }
            } catch (e: com.mudal.tracker.data.database.DatabaseKeyException) {
                android.util.Log.w("MudalApplication", "Skipping goal observer due to DB key error", e)
            }
        }

        // Keep CurrencyFormatter's number-format style in sync with the user's
        // preference. CurrencyFormatter is a stateless object used from non-Compose
        // contexts (widgets, workers) too, so we push the value into its @Volatile
        // field rather than relying on a Compose-collected state.
        applicationScope.launch {
            userPreferencesRepository.numberFormatStyle.collectLatest { style ->
                CurrencyFormatter.numberFormatStyle = style
            }
        }

        // Mirror user category styles (color + emoji, #760) into CategoryMapping so
        // icon call sites outside ViewModels can render custom categories.
        applicationScope.launch {
            try {
                categoryRepository.getAllCategories().collectLatest { categories ->
                    com.mudal.tracker.data.mapper.BuiltinCategoryNames.update(categories)
                    val seedColors = com.mudal.shared.data.bootstrap.DefaultCategoryData.ALL.associate { it.name to it.colorHex }
                    val styles = categories.associate {
                        val key = it.builtinKey
                        it.name to CategoryMapping.UserStyle(
                            colorHex = it.color,
                            emoji = it.icon,
                            builtinKey = key?.takeIf { k -> k != it.name },
                            // A built-in still on its seeded colour uses the palette; one the
                            // user recoloured (now possible, #823) uses theirs.
                            customColor = key == null || !it.color.equals(seedColors[key], ignoreCase = true)
                        )
                    }
                    CategoryMapping.userStyles.keys.retainAll(styles.keys)
                    CategoryMapping.userStyles.putAll(styles)
                }
            } catch (e: com.mudal.tracker.data.database.DatabaseKeyException) {
                android.util.Log.w("MudalApplication", "Skipping category observer due to DB key error", e)
            }
        }
    }

    private var lastLocales: android.os.LocaleList? = null

    // Widgets bake translated text into their stored snapshots, so rebuild them
    // when the device or per-app language changes.
    override fun onConfigurationChanged(newConfig: ResConfiguration) {
        super.onConfigurationChanged(newConfig)
        val locales = newConfig.locales
        if (lastLocales != null && locales != lastLocales) {
            com.mudal.tracker.widget.WidgetRefresher.refreshTransactionWidgets(this)
        }
        lastLocales = locales
    }

    /**
     * Lifecycle observer to track app foreground/background state
     * This is used to trigger app lock when app returns from background
     */
    private inner class AppLockLifecycleObserver : ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

        override fun onActivityStarted(activity: Activity) {
            activityReferences++
            if (!isInForeground) {
                // App came to foreground
                isInForeground = true
                isAppInForeground = true
                // Check if app should be locked when returning from background
                checkAndLockApp()
            }
        }

        override fun onActivityResumed(activity: Activity) {}

        override fun onActivityPaused(activity: Activity) {}

        override fun onActivityStopped(activity: Activity) {
            activityReferences--
            if (activityReferences == 0) {
                // App went to background
                isInForeground = false
                isAppInForeground = false
                // Note: We don't need to do anything here
                // The lock state will be checked when app returns to foreground
            }
        }

        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

        override fun onActivityDestroyed(activity: Activity) {}

        private fun checkAndLockApp() {
            applicationScope.launch {
                // The AppLockRepository will determine if app should be locked
                // based on timeout settings
                // The lock state will be observed by the AppLockViewModel
            }
        }
    }
}
