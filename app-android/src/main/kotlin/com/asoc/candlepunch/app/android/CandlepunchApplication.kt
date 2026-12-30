// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android

import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.asoc.candlepunch.app.android.widget.WidgetLaunch
import com.asoc.candlepunch.app.android.widget.WidgetPublisher
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectWorkspace
import com.asoc.candlepunch.project.StoreLookup
import com.asoc.candlepunch.project.storage.AndroidAppConfigStore
import com.asoc.candlepunch.project.storage.AndroidStorageProvider
import com.asoc.candlepunch.ui.crash.buildCrashReport
import com.asoc.candlepunch.ui.project.createProjectWorkspace
import com.asoc.candlepunch.ui.settings.APP_VERSION
import com.asoc.candlepunch.ui.settings.BuildChannel
import com.asoc.candlepunch.ui.settings.DistributionChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Holds the app's one [ProjectWorkspace] for the life of the process, outside any Activity's
 * Compose composition, so an Activity recreate (a configuration change) keeps the same open
 * session, its undo history included (docs/PROJECT_MODEL.md §6 keeps history only for a live
 * process, not across a real reopen). Process death still loses it, exactly as the design
 * intends; [ProjectWorkspace.reopenLast] then rebuilds it from disk.
 *
 * It also publishes the open project to the home-screen widgets (docs/SCREENS_V1.md §9) and
 * opens a recent project when one of their rows is tapped.
 */
class CandlepunchApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The store this build is for (app-android/build.gradle.kts, -Pcandlepunch.channel): the Play build shows no support link.
        BuildChannel.current = DistributionChannel.fromId(BuildConfig.DISTRIBUTION_CHANNEL)
        // Any crash leaves a report on this device for the next launch to show (nothing is sent anywhere).
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val report =
                    buildCrashReport(
                        error,
                        thread.name,
                        APP_VERSION,
                        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}",
                        java.util.Date().toString(),
                    )
                java.io.File(filesDir, CRASH_FILE).writeText(report)
            }
            previous?.uncaughtException(thread, error)
        }
        widgetPublisher.start()
    }

    /** The process's coroutine scope: the workspace's sessions, the widget publisher and widget redraws. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The document-tree storage the workspace and Ship's folder both write through. */
    val storage: AndroidStorageProvider by lazy { AndroidStorageProvider(this) }

    val workspace: ProjectWorkspace by lazy {
        createProjectWorkspace(
            scope = appScope,
            storage = storage,
            config = AndroidAppConfigStore(filesDir),
        )
    }

    /**
     * Saves the open project at once, for the moment the app leaves the screen: Android may end the process soon after. It runs on [appScope],
     * so it goes on when the activity that asked for it is gone.
     */
    fun saveNow() {
        appScope.launch { workspace.flush() }
    }

    private val widgetOpeningFlow = MutableStateFlow(false)

    /** True while a widget tap is opening a recent project; `MainActivity` holds its UI back until then. */
    val widgetOpening: StateFlow<Boolean> = widgetOpeningFlow.asStateFlow()

    /** Publishes the open project to the home-screen widgets; a newly placed widget asks it to publish again. */
    val widgetPublisher: WidgetPublisher by lazy { WidgetPublisher(this, workspace, appScope) }

    /**
     * Opens the recent project whose [WidgetLaunch.recentKey] is [key], as S01's row does. The open
     * project is closed only once the tapped one has opened, so a project that can't be reached or
     * read leaves the app as it was, undo history included, and says why in one line.
     */
    fun openRecentFromWidget(key: String) {
        if (widgetOpeningFlow.value) return
        widgetOpeningFlow.value = true
        appScope.launch {
            try {
                openRecent(key)?.let(::say)
            } finally {
                widgetOpeningFlow.value = false
            }
        }
    }

    /** Null when [key]'s project is open now; otherwise why it couldn't be opened. */
    private suspend fun openRecent(key: String): String? {
        val entry =
            workspace.loadRecentProjects().firstOrNull { WidgetLaunch.recentKey(it.location) == key }
                ?: return getString(R.string.widget_open_not_in_recents)
        if (workspace.current.value
                ?.store
                ?.location == entry.location
        ) {
            return null
        }
        when (storage.storeFor(entry.location)) {
            is StoreLookup.Available -> Unit
            StoreLookup.Missing -> return getString(R.string.widget_open_missing, entry.name)
            StoreLookup.PermissionNeeded -> return getString(R.string.widget_open_no_access, entry.name)
        }
        return when (val result = workspace.open(entry.location)) {
            is OpenResult.Opened, is OpenResult.NewerFormat -> {
                null
            }

            is OpenResult.NotAProject -> {
                getString(R.string.widget_open_not_a_project, entry.name)
            }

            is OpenResult.Damaged -> {
                getString(R.string.widget_open_failed, entry.name, result.message)
            }

            is OpenResult.StillUnsaved -> {
                getString(R.string.widget_open_still_unsaved, result.name)
            }
        }
    }

    private fun say(message: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }
}

/** The file, in the app's private files, that holds the last crash's report until it has been shown. */
const val CRASH_FILE: String = "last-crash.txt"
