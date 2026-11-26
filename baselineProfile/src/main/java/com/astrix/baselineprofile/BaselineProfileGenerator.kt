package com.astrix.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * This test class generates a basic startup baseline profile for the target package.
 *
 * We recommend you start with this but add important user flows to the profile to improve their performance.
 * Refer to the [baseline profile documentation](https://d.android.com/topic/performance/baselineprofiles)
 * for more information.
 *
 * You can run the generator with the "Generate Baseline Profile" run configuration in Android Studio or
 * the equivalent `generateBaselineProfile` gradle task:
 * ```
 * ./gradlew :app:generateReleaseBaselineProfile
 * ```
 * The run configuration runs the Gradle task and applies filtering to run only the generators.
 *
 * Check [documentation](https://d.android.com/topic/performance/benchmarking/macrobenchmark-instrumentation-args)
 * for more information about available instrumentation arguments.
 *
 * After you run the generator, you can verify the improvements running the [StartupBenchmarks] benchmark.
 *
 * When using this class to generate a baseline profile, only API 33+ or rooted API 28+ are supported.
 *
 * The minimum required version of androidx.benchmark to generate a baseline profile is 1.2.0.
 **/
@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        // The application id for the running build variant is read from the instrumentation arguments.
        rule.collect(
            packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
                ?: "com.astrix.gallerix",
            includeInStartupProfile = true
        ) {
            // Allow photo access first, otherwise the grid would be empty
            device.executeShellCommand("pm grant com.astrix.gallerix android.permission.READ_MEDIA_IMAGES")
            device.executeShellCommand("pm grant com.astrix.gallerix android.permission.READ_MEDIA_VIDEO")

            pressHome()
            startActivityAndWait()

            val w = device.displayWidth
            val h = device.displayHeight

            // 1. Wait for the grid and its thumbnails to load
            device.waitForIdle()
            Thread.sleep(2000)

            // 2. Scroll down a few times, then back up
            repeat(3) {
                device.swipe(w / 2, (h * 0.75).toInt(), w / 2, (h * 0.25).toInt(), 20)
                device.waitForIdle()
            }
            repeat(2) {
                device.swipe(w / 2, (h * 0.25).toInt(), w / 2, (h * 0.75).toInt(), 20)
                device.waitForIdle()
            }

            // 3. Open a photo, swipe to the next one, go back
            device.click(w / 4, (h * 0.30).toInt())
            Thread.sleep(1500)
            device.swipe((w * 0.8).toInt(), h / 2, (w * 0.2).toInt(), h / 2, 20)
            Thread.sleep(800)
            device.pressBack()
            device.waitForIdle()

            // 4. Open the Albums tab, then Settings, then return to Recent
            device.findObject(By.text("Albums"))?.click()
            device.waitForIdle()
            Thread.sleep(1000)
            device.findObject(By.text("Settings"))?.click()
            device.waitForIdle()
            device.findObject(By.text("Recent"))?.click()
            device.waitForIdle()
        }
    }
}