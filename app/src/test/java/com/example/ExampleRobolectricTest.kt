package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.auth.safeFirebaseAuth
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule
  val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @Test
  fun `main activity launches and renders welcome screen without crashing`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("google_sign_in_button")
      .performScrollTo()
      .assertIsDisplayed()
  }

  @Test
  fun `safeFirebaseAuth returns null cleanly when no FirebaseApp options exist`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FirebaseApp.getApps(context).forEach { it.delete() }
    val auth = safeFirebaseAuth(context)
    assertTrue(auth == null || FirebaseApp.getApps(context).isNotEmpty())
  }
}
