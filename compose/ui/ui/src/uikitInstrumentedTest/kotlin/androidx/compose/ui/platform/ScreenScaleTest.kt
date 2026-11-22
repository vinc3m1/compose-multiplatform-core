/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package androidx.compose.ui.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.test.UIKitInstrumentedTest
import androidx.compose.ui.test.runUIKitInstrumentedTest
import androidx.compose.ui.uikit.utils.CMPMetalLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.QuartzCore.CAMetalLayer
import platform.UIKit.UIView
import platform.UIKit.UIWindow
import platform.UIKit.traitOverrides

@Suppress("unused")
internal class ScreenScaleInHostingViewTest: ScreenScaleTest({ runUIKitInstrumentedTest(true, it) })

@Suppress("unused")
internal class ScreenScaleInHostingViewControllerTest: ScreenScaleTest({ runUIKitInstrumentedTest(false, it) })

/**
 * A window moves to a screen with another scale, such as an iPad app on a Mac moved between a
 * Retina display and an external non-Retina one. UIKit reports it through the window's
 * `displayScale` trait, which these tests override.
 */
@OptIn(ExperimentalForeignApi::class)
internal abstract class ScreenScaleTest(
    private val runUIKitInstrumentedTest: (UIKitInstrumentedTest.() -> Unit) -> Unit
) {
    @Test
    fun displayScaleChangeUpdatesDensitySceneSizeAndDrawable() =
        sceneFollowsDisplayScale(parallelRendering = true)

    @Test
    fun displayScaleChangeUpdatesDensitySceneSizeAndDrawableWithoutParallelRendering() =
        sceneFollowsDisplayScale(parallelRendering = false)

    private fun sceneFollowsDisplayScale(parallelRendering: Boolean) = runUIKitInstrumentedTest {
        var density = 0f
        var fontScale = 0f
        var containerSize = IntSize.Zero
        var sceneSize = IntSize.Zero
        setContent(configure = { this.parallelRendering = parallelRendering }) {
            density = LocalDensity.current.density
            fontScale = LocalDensity.current.fontScale
            containerSize = LocalWindowInfo.current.containerSize
            Box(Modifier.fillMaxSize().onSizeChanged { sceneSize = it })
        }
        val window = checkNotNull(appDelegate.window())
        val initialScale = window.screen.scale
        val initialFontScale = fontScale
        assertEquals(initialScale.toFloat(), density)

        withDisplayScale(window, otherScale(initialScale)) { scale ->
            waitUntil { density == scale.toFloat() }
            waitForIdle()

            assertEquals(initialFontScale, fontScale)
            assertEquals(viewController.view.sizeInPixels(scale), sceneSize)
            assertEquals(window.sizeInPixels(scale), containerSize)
            assertEquals(viewController.view.sizeInPixels(scale), viewController.view.drawableSize())
        }

        waitUntil { density == initialScale.toFloat() }
        waitForIdle()

        assertEquals(viewController.view.sizeInPixels(initialScale), sceneSize)
        assertEquals(window.sizeInPixels(initialScale), containerSize)
        assertEquals(viewController.view.sizeInPixels(initialScale), viewController.view.drawableSize())
    }

    @Test
    fun popupOpenedAfterDisplayScaleChangeUsesUpdatedDensity() = runUIKitInstrumentedTest {
        val showPopup = mutableStateOf(false)
        var popupDensity = 0f

        setContent {
            if (showPopup.value) {
                Popup {
                    popupDensity = LocalDensity.current.density
                }
            }
        }
        val window = checkNotNull(appDelegate.window())

        withDisplayScale(window, otherScale(window.screen.scale)) { scale ->
            showPopup.value = true
            waitUntil { popupDensity == scale.toFloat() }
            showPopup.value = false
            waitForIdle()
        }
    }

    @Test
    fun openDialogUpdatesDensityAfterDisplayScaleChange() = runUIKitInstrumentedTest {
        var dialogDensity = 0f

        setContent {
            Dialog(onDismissRequest = {}) {
                dialogDensity = LocalDensity.current.density
            }
        }
        val window = checkNotNull(appDelegate.window())
        val initialScale = window.screen.scale
        assertEquals(initialScale.toFloat(), dialogDensity)

        withDisplayScale(window, otherScale(initialScale)) { scale ->
            waitUntil { dialogDensity == scale.toFloat() }
        }

        waitUntil { dialogDensity == initialScale.toFloat() }
    }

    private fun otherScale(scale: Double): Double = if (scale == 1.0) 2.0 else 1.0

    /**
     * Moves [window] to a screen with [scale] for [block], then back to the screen it was on.
     */
    private fun withDisplayScale(window: UIWindow, scale: Double, block: (Double) -> Unit) {
        val initialScale = window.traitCollection.displayScale
        window.traitOverrides.setDisplayScale(scale)
        try {
            block(scale)
        } finally {
            window.traitOverrides.setDisplayScale(initialScale)
        }
    }

    private fun UIView.sizeInPixels(scale: Double): IntSize = bounds.useContents {
        IntSize((size.width * scale).roundToInt(), (size.height * scale).roundToInt())
    }

    private fun UIView.drawableSize(): IntSize? {
        val drawableSize = (layer as? CMPMetalLayer)?.drawableSize
            ?: (layer as? CAMetalLayer)?.drawableSize
        if (drawableSize != null) {
            return drawableSize.useContents {
                IntSize(width.roundToInt(), height.roundToInt())
            }
        }
        subviews.forEach { subview ->
            (subview as UIView).drawableSize()?.let { return it }
        }
        return null
    }
}
