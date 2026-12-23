package com.cinevault.tv.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    private fun waitBriefly(device: UiDevice, ms: Long = 1_500L) {
        device.waitForIdle(ms)
    }

    private fun dismissLayoutChooserIfShown(device: UiDevice) {
        device.findObject(By.textContains("Android TV"))?.let {
            it.click()
            waitBriefly(device)
        }
    }

    @Test
    fun generateStartupProfile() {
        rule.collect(
            packageName = "com.cinevault.tv",
            includeInStartupProfile = true,
            maxIterations = 3
        ) {
            pressHome()
            startActivityAndWait()
            waitBriefly(device, 2_000L)
            dismissLayoutChooserIfShown(device)
        }
    }

    @Test
    fun generateBaselineProfile() {
        rule.collect(
            packageName = "com.cinevault.tv",
            includeInStartupProfile = false,
            maxIterations = 3
        ) {
            pressHome()
            startActivityAndWait()
            waitBriefly(device, 2_000L)
            dismissLayoutChooserIfShown(device)

            repeat(5) {
                device.pressDPadRight()
            }
            waitBriefly(device, 1_000L)

            repeat(2) {
                device.pressDPadDown()
            }
            waitBriefly(device, 1_000L)

            repeat(3) {
                device.pressDPadRight()
            }
            waitBriefly(device, 1_000L)

            device.pressDPadCenter()
            waitBriefly(device, 1_500L)

            repeat(3) {
                device.pressDPadDown()
            }
            waitBriefly(device, 1_000L)

            device.pressBack()
            waitBriefly(device, 1_000L)
        }
    }
}
