package com.nova.iptv.baselineprofile

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class ChannelScrollBenchmark {
    // Re-run after changing NovaTvScroll.DEFAULT_PIVOT_FRACTION or the TvLazy BringIntoViewSpec
    // animation: hold-Down frame timing is the regression signal for rail smooth-snap.

    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollLargeChannelCatalog() {
        benchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE_NAME,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.WARM,
            iterations = 5,
            setupBlock = {
                val seedResult = device.executeShellCommand(
                    "am broadcast --include-stopped-packages -a $SEED_ACTION " +
                        "-n $TARGET_PACKAGE_NAME/$SEED_RECEIVER",
                )
                check("result=-1" in seedResult) { "Benchmark catalog seed failed: $seedResult" }
                pressHome()
                startActivityAndWait()
                device.waitForIdle()
                repeat(2) { device.pressDPadRight() }
                device.waitForIdle()
            },
        ) {
            repeat(120) { device.pressDPadDown() }
            repeat(120) { device.pressDPadUp() }
            device.waitForIdle()
        }
    }
}

private const val SEED_ACTION = "studio.vesper.player.action.SEED_BENCHMARK_CATALOG"
private const val SEED_RECEIVER = "com.nova.iptv.benchmark.BenchmarkCatalogReceiver"
private const val TARGET_PACKAGE_NAME = "studio.vesper.player"
