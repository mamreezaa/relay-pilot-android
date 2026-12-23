package com.relaypilot.todo

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppStartTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun testAC1AppOpensAndItsLowestVersionIsAndroid10() {
        compose.onNodeWithText("To-do").assertIsDisplayed()
        assertEquals(29, compose.activity.applicationInfo.minSdkVersion)
        takeScreenshot().writeToTestStorage("qa-AC1")
    }
}
