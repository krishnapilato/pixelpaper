package com.khovakrishnapilato.pixelpaper.benchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

internal val targetAppId: String
    get() = checkNotNull(InstrumentationRegistry.getArguments().getString("targetAppId")) { "targetAppId is not set" }

private const val WAIT_MILLIS = 5_000L

/** Opens the app and gets past the tour, which is only there on a fresh install. */
internal fun MacrobenchmarkScope.openTable() {
    startActivityAndWait()
    device.wait(Until.findObject(By.text("Skip")), WAIT_MILLIS / 2)?.click()
    device.wait(Until.hasObject(By.desc("Settings")), WAIT_MILLIS)
}

/** With an empty library there is no grid to scroll, and the journey is only the way in. */
internal fun MacrobenchmarkScope.scrollTable() {
    val grid = device.wait(Until.findObject(By.scrollable(true)), WAIT_MILLIS / 2) ?: return
    grid.setGestureMargin(device.displayWidth / 5)
    repeat(2) {
        grid.fling(Direction.DOWN)
        device.waitForIdle()
    }
    grid.fling(Direction.UP)
    device.waitForIdle()
}

internal fun MacrobenchmarkScope.visitSettings() {
    device.findObject(By.desc("Settings"))?.click()
    device.wait(Until.hasObject(By.text("Free up space")), WAIT_MILLIS)
    device.pressBack()
    device.wait(Until.hasObject(By.desc("Settings")), WAIT_MILLIS)
}
