// SPDX-License-Identifier: FSL-1.1-ALv2

package com.asoc.candlepunch.app.android

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.asoc.candlepunch.project.CreateResult
import com.asoc.candlepunch.project.InMemoryProjectStore
import com.asoc.candlepunch.project.MetaChange
import com.asoc.candlepunch.project.OpenResult
import com.asoc.candlepunch.project.ProjectSession
import com.asoc.candlepunch.project.SessionEnvironment
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith

/** Leaving the app saves the open project there and then, without waiting for the autosave's pause (docs/PROJECT_MODEL.md §8.2). CI runs it on an emulator. */
@RunWith(AndroidJUnit4::class)
class SaveOnLeavingDeviceTest {
    @Test
    fun goingToTheBackgroundSavesAtOnce() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var app: CandlepunchApplication
            scenario.onActivity { app = it.application as CandlepunchApplication }
            val session = openAProject(app)
            session.update(MetaChange.SetScripts(listOf("Latn", "Cyrl")))
            assertTrue(session.hasUnsavedWork)
            scenario.moveToState(Lifecycle.State.CREATED)
            // Well inside the 1.5 seconds the autosave would have waited.
            runBlocking { withTimeout(1_000) { while (session.hasUnsavedWork) delay(5) } }
        }
    }

    /** A blank project held in memory, so that the test needs no folder from the system's picker. */
    private fun openAProject(app: CandlepunchApplication): ProjectSession =
        runBlocking {
            val environment = SessionEnvironment(CoroutineScope(SupervisorJob() + Dispatchers.Default), Dispatchers.IO)
            val made = InMemoryProjectStore("Leaving")
            val spec = DeviceTestSupport.fixtureSpec("Leaving")
            val first = assertIs<CreateResult.Created>(ProjectSession.create(made, spec, environment)).session
            first.close()
            assertIs<OpenResult.Opened>(app.workspace.openInMemory(made.snapshot().files, "Leaving")).session
        }
}
