package com.astrix.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Measures how smoothly the Recent grid scrolls: how long each frame takes (and how many are too slow), with and
 * without the baseline profile. Lower is better. Run it before and after a change to see if it helped:
 * ```
 * ./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
 * ```
 * The numbers to look at are frameDurationCpuMs and frameOverrunMs (P50 is the usual frame, P99 the worst ones).
 **/
@RunWith(AndroidJUnit4::class)
@LargeTest
class ScrollBenchmarks {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun scrollRecentCompilationNone() =
        benchmark(CompilationMode.None())

    @Test
    fun scrollRecentBaselineProfiles() =
        benchmark(CompilationMode.Partial(BaselineProfileMode.Require))

    private fun benchmark(compilationMode: CompilationMode) {
        rule.measureRepeated(
            packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
                ?: throw Exception("targetAppId not passed as instrumentation runner arg"),
            metrics = listOf(FrameTimingMetric()),
            compilationMode = compilationMode,
            startupMode = StartupMode.WARM,
            iterations = 8,
            setupBlock = {
                device.executeShellCommand("pm grant $packageName android.permission.READ_MEDIA_IMAGES")
                device.executeShellCommand("pm grant $packageName android.permission.READ_MEDIA_VIDEO")
                pressHome()
                startActivityAndWait()
                device.wait(Until.hasObject(By.scrollable(true)), 10_000)
                Thread.sleep(1500)   // let the first thumbnails load, so the scroll is what is measured
            },
            measureBlock = {
                scrollGrid(down = true, times = 6)
                scrollGrid(down = false, times = 6)
            }
        )
    }
}