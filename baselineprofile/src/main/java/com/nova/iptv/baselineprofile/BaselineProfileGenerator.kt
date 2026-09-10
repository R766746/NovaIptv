package com.nova.iptv.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {
    @get:Rule
    val baselineProfileRule = BaselineProfileRule()

    @Before
    fun seedCatalog() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val result = device.executeShellCommand(
            "am broadcast --include-stopped-packages -a $SEED_ACTION " +
                "-n $RELEASE_PACKAGE_NAME/$SEED_RECEIVER",
        )
        check("result=-1" in result) { "Baseline catalog seed failed: $result" }
    }

    @Test
    fun startup() = baselineProfileRule.collect(
        packageName = RELEASE_PACKAGE_NAME,
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
    }

    @Test
    fun homeAndPlayer() = baselineProfileRule.collect(
        packageName = RELEASE_PACKAGE_NAME,
    ) {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
        // Exercise the real 10k Home catalog, then enter the player path.
        repeat(4) { device.pressDPadDown() }
        repeat(3) { device.pressDPadRight() }
        device.pressEnter()
        device.waitForIdle()
        device.pressBack()
    }
}

private const val RELEASE_PACKAGE_NAME = "studio.vesper.player"
private const val SEED_ACTION = "studio.vesper.player.action.SEED_BENCHMARK_CATALOG"
private const val SEED_RECEIVER = "com.nova.iptv.benchmark.BenchmarkCatalogReceiver"
