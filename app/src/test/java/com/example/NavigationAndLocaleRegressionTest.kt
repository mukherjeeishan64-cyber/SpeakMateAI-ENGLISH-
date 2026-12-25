package com.example

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppLanguage
import com.example.core.AppLocaleHelper
import com.example.ui.navigation.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NavigationAndLocaleRegressionTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private tailrec fun Context?.findActivityForTest(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivityForTest()
        else -> null
    }

    @Test
    fun `manifest declares locale and layoutDirection configChanges on MainActivity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val component = ComponentName(context, MainActivity::class.java)
        val info = context.packageManager.getActivityInfo(component, 0)

        val handlesLocale = (info.configChanges and ActivityInfo.CONFIG_LOCALE) != 0
        val handlesLayoutDir = (info.configChanges and ActivityInfo.CONFIG_LAYOUT_DIRECTION) != 0
        assertTrue("MainActivity must handle CONFIG_LOCALE to prevent Activity recreation", handlesLocale)
        assertTrue("MainActivity must handle CONFIG_LAYOUT_DIRECTION to prevent Activity recreation", handlesLayoutDir)
    }

    @Test
    fun `applyLocaleInPlace updates resources while keeping Activity reference intact`() {
        val activity = composeTestRule.activity
        val detachedContext = AppLocaleHelper.createLocalizedContext(activity, AppLanguage.BENGALI)
        // Regression proof: createConfigurationContext drops the Activity wrapper chain.
        assertNull("createConfigurationContext must NOT be used as LocalContext", detachedContext.findActivityForTest())

        val bnConfig = AppLocaleHelper.applyLocaleInPlace(activity, AppLanguage.BENGALI)
        assertSame(activity, activity.findActivityForTest())
        assertEquals("bn", bnConfig.locales.get(0).language)
        val bnNavHome = activity.getString(R.string.nav_home)
        assertTrue("Expected Bengali script for nav_home, got: $bnNavHome", bnNavHome.any { it in '\u0980'..'\u09FF' })

        val hiConfig = AppLocaleHelper.applyLocaleInPlace(activity, AppLanguage.HINDI)
        assertSame(activity, activity.findActivityForTest())
        assertEquals("hi", hiConfig.locales.get(0).language)
        val hiNavHome = activity.getString(R.string.nav_home)
        assertTrue("Expected Devanagari script for nav_home, got: $hiNavHome", hiNavHome.any { it in '\u0900'..'\u097F' })

        val enConfig = AppLocaleHelper.applyLocaleInPlace(activity, AppLanguage.ENGLISH)
        assertEquals("en", enConfig.locales.get(0).language)
        assertEquals("Home", activity.getString(R.string.nav_home))
    }

    @Test
    fun `button clicks navigate forward and live language changes preserve current screen and back stack`() {
        lateinit var navController: NavHostController
        var capturedContext: Context? = null
        var actionClicks = 0
        var activeLanguage by mutableStateOf(AppLanguage.ENGLISH)

        composeTestRule.setContent {
            val activityContext = LocalContext.current
            val localizedConfig = remember(activityContext, activeLanguage) {
                AppLocaleHelper.applyLocaleInPlace(activityContext, activeLanguage)
            }
            CompositionLocalProvider(LocalConfiguration provides localizedConfig) {
                capturedContext = LocalContext.current
                val controller = rememberNavController()
                navController = controller
                val backStackEntry by controller.currentBackStackEntryAsState()
                val currentDest = backStackEntry?.destination

                NavHost(navController = controller, startDestination = Route.Dashboard) {
                    composable<Route.Dashboard> {
                        Column {
                            Text(stringResource(R.string.nav_home), modifier = Modifier.testTag("screen_dashboard"))
                            Button(
                                onClick = { actionClicks++ },
                                modifier = Modifier.testTag("dashboard_ordinary_button")
                            ) {
                                Text("Action")
                            }
                            Button(
                                onClick = { controller.navigate(Route.Tutor) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_tutor_button")
                            ) {
                                Text("Open Tutor")
                            }
                            Button(
                                onClick = { controller.navigate(Route.Course) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_course_button")
                            ) {
                                Text("Open Course")
                            }
                            Button(
                                onClick = { controller.navigate(Route.ProfileSettings) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_profile_button")
                            ) {
                                Text("Open Profile")
                            }
                        }
                    }
                    composable<Route.Tutor> {
                        Column {
                            Text(stringResource(R.string.title_tutor), modifier = Modifier.testTag("screen_tutor"))
                            Button(
                                onClick = { actionClicks++ },
                                modifier = Modifier.testTag("tutor_ordinary_button")
                            ) {
                                Text("Send")
                            }
                            Button(
                                onClick = { controller.navigate(Route.AiVoiceCall) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_voice_call_button")
                            ) {
                                Text("Voice Call")
                            }
                        }
                    }
                    composable<Route.AiVoiceCall> {
                        BackHandler { controller.navigateUp() }
                        Column {
                            Text(stringResource(R.string.title_voice_call), modifier = Modifier.testTag("screen_voice_call"))
                            Button(
                                onClick = { actionClicks++ },
                                modifier = Modifier.testTag("voice_mute_button")
                            ) {
                                Text("Mute")
                            }
                        }
                    }
                    composable<Route.Course> {
                        Column {
                            Text(stringResource(R.string.title_course), modifier = Modifier.testTag("screen_course"))
                            Button(
                                onClick = { controller.navigate(Route.LessonDetail("lesson_1")) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_lesson_button")
                            ) {
                                Text("Lesson 1")
                            }
                        }
                    }
                    composable<Route.LessonDetail> {
                        Text(stringResource(R.string.title_lesson_study), modifier = Modifier.testTag("screen_lesson"))
                    }
                    composable<Route.ProfileSettings> {
                        Column {
                            Text(
                                text = stringResource(R.string.title_profile_settings),
                                modifier = Modifier.testTag("screen_profile")
                            )
                            Button(
                                onClick = { actionClicks++ },
                                modifier = Modifier.testTag("profile_save_button")
                            ) {
                                Text("Save")
                            }
                            Button(
                                onClick = { controller.navigate(Route.SubscriptionPlans) { launchSingleTop = true } },
                                modifier = Modifier.testTag("open_plans_button")
                            ) {
                                Text("Plans")
                            }
                            Button(
                                onClick = { activeLanguage = AppLanguage.BENGALI },
                                modifier = Modifier.testTag("switch_bn_button")
                            ) {
                                Text("বাংলা")
                            }
                            Button(
                                onClick = { activeLanguage = AppLanguage.HINDI },
                                modifier = Modifier.testTag("switch_hi_button")
                            ) {
                                Text("हिन्दी")
                            }
                            Button(
                                onClick = { activeLanguage = AppLanguage.ENGLISH },
                                modifier = Modifier.testTag("switch_en_button")
                            ) {
                                Text("English")
                            }
                        }
                    }
                    composable<Route.SubscriptionPlans> {
                        Text(
                            text = "${stringResource(R.string.title_plans_billing)}:${currentDest?.hasRoute<Route.SubscriptionPlans>()}",
                            modifier = Modifier.testTag("screen_plans")
                        )
                    }
                }
            }
        }

        composeTestRule.waitForIdle()
        assertNotNull("LocalContext must resolve to an Activity", capturedContext.findActivityForTest())
        assertTrue(capturedContext is ComponentActivity)

        // Ordinary button on Dashboard must NOT navigate away.
        composeTestRule.onNodeWithTag("dashboard_ordinary_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, actionClicks)
        assertTrue(navController.currentDestination?.hasRoute<Route.Dashboard>() == true)

        // Navigate Dashboard -> Tutor -> VoiceCall; ordinary buttons stay on screen.
        composeTestRule.onNodeWithTag("open_tutor_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("tutor_ordinary_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.Tutor>() == true)

        composeTestRule.onNodeWithTag("open_voice_call_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("voice_mute_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.AiVoiceCall>() == true)

        // Genuine Back press pops VoiceCall -> Tutor -> Dashboard.
        composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.Tutor>() == true)

        composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.Dashboard>() == true)

        // Navigate Dashboard -> Course -> LessonDetail -> Back -> Back.
        composeTestRule.onNodeWithTag("open_course_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_lesson_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.LessonDetail>() == true)

        composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.Course>() == true)
        composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.Dashboard>() == true)

        // Navigate Dashboard -> ProfileSettings, then switch en -> bn -> hi -> en.
        composeTestRule.onNodeWithTag("open_profile_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)

        composeTestRule.onNodeWithTag("switch_bn_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Switching to Bengali must keep user on ProfileSettings", navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)
        assertTrue("LocalContext must still be an Activity after Bengali switch", capturedContext is ComponentActivity)
        composeTestRule.onNodeWithText(composeTestRule.activity.getString(R.string.title_profile_settings)).assertIsDisplayed()

        composeTestRule.onNodeWithTag("profile_save_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Ordinary button after Bengali switch must stay on ProfileSettings", navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)

        composeTestRule.onNodeWithTag("switch_hi_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue("Switching to Hindi must keep user on ProfileSettings", navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)
        assertTrue("LocalContext must still be an Activity after Hindi switch", capturedContext is ComponentActivity)
        composeTestRule.onNodeWithText(composeTestRule.activity.getString(R.string.title_profile_settings)).assertIsDisplayed()

        // Navigate ProfileSettings -> SubscriptionPlans while in Hindi, then switch back to English on Profile.
        composeTestRule.onNodeWithTag("open_plans_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.SubscriptionPlans>() == true)

        composeTestRule.runOnIdle { composeTestRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)

        composeTestRule.onNodeWithTag("switch_en_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(navController.currentDestination?.hasRoute<Route.ProfileSettings>() == true)
        composeTestRule.onNodeWithText("Profile & Settings").assertIsDisplayed()
    }

    @Test
    fun `rememberSaveable splash flag does not reset across simulated recreation`() {
        val restorationTester = StateRestorationTester(composeTestRule)
        var showSplashValue = true

        restorationTester.setContent {
            var showSplash by rememberSaveable { mutableStateOf(true) }
            showSplashValue = showSplash
            if (showSplash) {
                Button(onClick = { showSplash = false }, modifier = Modifier.testTag("dismiss_splash")) {
                    Text("Splash")
                }
            } else {
                Text("MainScreen", modifier = Modifier.testTag("main_screen"))
            }
        }

        composeTestRule.onNodeWithTag("dismiss_splash").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("main_screen").assertIsDisplayed()

        restorationTester.emulateSavedInstanceStateRestore()
        composeTestRule.waitForIdle()
        assertTrue("showSplash must stay false after state restoration", !showSplashValue)
        composeTestRule.onNodeWithTag("main_screen").assertIsDisplayed()
    }
}
