package com.example

import android.content.Context
import android.graphics.Color
import androidx.core.view.WindowCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Sorting Helper", appName)
  }

  @Test
  fun `mainActivity sets white status bar icons over transparent bar in light mode`() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertEquals(Color.TRANSPARENT, activity.window.statusBarColor)
        assertFalse(
          "Expected white/light status bar icons over the dark India Post Red header",
          controller.isAppearanceLightStatusBars
        )
        assertTrue(
          "Expected dark navigation bar icons over the white bottom bar",
          controller.isAppearanceLightNavigationBars
        )
      }
    }
  }

  @Test
  @Config(sdk = [36], qualifiers = "night")
  fun `mainActivity preserves dark navigation bar icons and white status bar icons in night mode`() {
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertEquals(Color.TRANSPARENT, activity.window.statusBarColor)
        assertFalse(controller.isAppearanceLightStatusBars)
        assertTrue(controller.isAppearanceLightNavigationBars)
      }
    }
  }
}
