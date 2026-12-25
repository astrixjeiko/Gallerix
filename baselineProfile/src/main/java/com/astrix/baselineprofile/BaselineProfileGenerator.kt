package com.astrix.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile: the list of code that is worth compiling ahead of time, so the app starts quickly
 * and the busiest screens do not stutter the first time they are used. It walks through what people really do:
 * start, scroll Recent, open a picture, use the filter, look at the albums, Favorites and Trash, open a folder,
 * and open the tools (Compress, Add Overlay, Reverse Video), and Settings.
 *
 * Run it with a phone connected (Android 13 or newer, or a rooted older one), from the project folder:
 * ```
 * ./gradlew :app:generateReleaseBaselineProfile
 * ```
 * then check the effect with StartupBenchmarks and ScrollBenchmarks.
 *
 * Each step looks for something on the screen by its text and simply moves on if it is not there, so a missing
 * button never stops the run. The app is started fresh for every round, so each round must leave the app as it found
 * it: the filters are saved by the app, so the filter step clears them at the end.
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
            device.executeShellCommand("pm grant $packageName android.permission.READ_MEDIA_IMAGES")
            device.executeShellCommand("pm grant $packageName android.permission.READ_MEDIA_VIDEO")

            pressHome()
            startActivityAndWait()

            // 1. Wait for the grid and its thumbnails to load
            device.waitForIdle()
            device.wait(Until.hasObject(By.scrollable(true)), 10_000)
            Thread.sleep(2000)

            // 2. Scroll Recent down a few times (fast, like a fling), then back up
            scrollGrid(down = true, times = 4)
            scrollGrid(down = false, times = 3)

            // 3. Open a photo, swipe to the next one, go back
            step {
                device.click(device.displayWidth / 4, (device.displayHeight * 0.30).toInt())
                Thread.sleep(1500)
                device.swipe((device.displayWidth * 0.8).toInt(), device.displayHeight / 2, (device.displayWidth * 0.2).toInt(), device.displayHeight / 2, 20)
                Thread.sleep(800)
                device.pressBack()
                device.waitForIdle()
            }

            // 4. The filter sheet: type, a date range, then clear everything again
            step {
                tapDescription("Filter")
                tapText("Photos")
                tapText("Videos")
                tapText("Last 30 days")
                tapText("Clear all")
                tapText("Done")
            }

            // 5. Albums: Favorites, Trash, and a folder
            step {
                backToTabs()
                tapText("Albums", 1000)
                tapText("Favorites", 1200)
                scrollGrid(down = true, times = 1)
                device.pressBack(); device.waitForIdle()
                tapDescription("Trash", 1200)
                device.pressBack(); device.waitForIdle()
                device.click(device.displayWidth / 4, (device.displayHeight * 0.35).toInt())
                Thread.sleep(1500)
                scrollGrid(down = true, times = 2)
                scrollGrid(down = false, times = 1)
                device.pressBack(); device.waitForIdle()
            }

            // 6. Tools: Compress and Reverse Video open a picker, Add Overlay opens its editor
            step {
                backToTabs()
                tapText("Tools", 1000)
                openTool("Compress")
                device.pressBack(); device.waitForIdle()
                openTool("Add Overlay")
                device.click(device.displayWidth / 4, (device.displayHeight * 0.30).toInt())
                Thread.sleep(2500)
                for (tab in listOf("Format", "Draw", "Stickers", "Layers", "Media")) tapText(tab, 500)
                device.pressBack(); device.waitForIdle()
                device.pressBack(); device.waitForIdle()
                openTool("Reverse Video")
                device.click(device.displayWidth / 4, (device.displayHeight * 0.30).toInt())
                Thread.sleep(2500)
                for (tab in listOf("Mode", "Sound", "Quality", "Part")) tapText(tab, 500)
                device.pressBack(); device.waitForIdle()
                device.pressBack(); device.waitForIdle()
            }

            // 7. Settings, then back to Recent
            step {
                backToTabs()
                tapText("Settings", 1000)
                scrollGrid(down = true, times = 2)
                scrollGrid(down = false, times = 2)
                tapText("Recent", 1000)
            }
        }
    }
}

/** Runs one part of the walk-through. If something unexpected happens in it, the run goes on with the next part. */
internal inline fun step(block: () -> Unit) {
    try {
        block()
    } catch (_: Exception) {
        // not on the screen right now: carry on
    }
}

internal fun MacrobenchmarkScope.scrollGrid(down: Boolean, times: Int) {
    val w = device.displayWidth
    val h = device.displayHeight
    repeat(times) {
        if (down) device.swipe(w / 2, (h * 0.75).toInt(), w / 2, (h * 0.25).toInt(), 20)
        else device.swipe(w / 2, (h * 0.25).toInt(), w / 2, (h * 0.75).toInt(), 20)
        device.waitForIdle()
    }
}

internal fun MacrobenchmarkScope.tapText(text: String, pauseMs: Long = 700) {
    device.findObject(By.text(text))?.click()
    device.waitForIdle()
    Thread.sleep(pauseMs)
}

internal fun MacrobenchmarkScope.tapDescription(description: String, pauseMs: Long = 700) {
    device.findObject(By.desc(description))?.click()
    device.waitForIdle()
    Thread.sleep(pauseMs)
}

/** Back out of whatever is open until the bar with Recent / Albums / Tools / Settings shows again. */
internal fun MacrobenchmarkScope.backToTabs() {
    repeat(4) {
        if (device.hasObject(By.text("Tools"))) return
        device.pressBack()
        device.waitForIdle()
    }
}

/** On the Tools tab: scroll to a tool by its name (a few tries) and open it. */
internal fun MacrobenchmarkScope.openTool(title: String) {
    repeat(4) {
        val card = device.findObject(By.text(title))
        if (card != null) {
            card.click()
            device.waitForIdle()
            Thread.sleep(1200)
            return
        }
        scrollGrid(down = true, times = 1)
    }
}