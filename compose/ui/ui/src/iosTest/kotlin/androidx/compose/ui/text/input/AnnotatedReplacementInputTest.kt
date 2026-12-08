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

package androidx.compose.ui.text.input

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.platform.toUITextRange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ComposeTextInputView
import androidx.compose.ui.window.NativeTextInputView
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.toKString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import platform.Foundation.NSAttributedString
import platform.Foundation.NSMakeRange
import platform.Foundation.NSNotFound
import platform.Foundation.NSSelectorFromString
import platform.Foundation.create
import platform.UIKit.UIView
import platform.objc.class_getInstanceMethod
import platform.objc.method_getTypeEncoding
import platform.objc.object_getClass

/**
 * In an iOS app on a Mac, macOS applies text replacements and smart punctuation through UIKit's
 * private `replaceRange:withAnnotatedString:relativeReplacementRange:`.
 */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalForeignApi::class, BetaInteropApi::class)
class AnnotatedReplacementInputTest {
    private val selector =
        NSSelectorFromString("replaceRange:withAnnotatedString:relativeReplacementRange:")

    @Test
    fun inputViewsImplementTheMethodUIKitCalls() {
        for (view in listOf(ComposeTextInputView(doubleTapTimeoutMillis = 300), NativeTextInputView())) {
            assertTrue(view.respondsToSelector(selector), "$view")
            val method = class_getInstanceMethod(object_getClass(view), selector)
            // UITextField's signature, without the frame offsets.
            assertEquals(
                "v@:@@{_NSRange=QQ}",
                method_getTypeEncoding(method)?.toKString()?.filterNot { it.isDigit() },
            )
        }
    }

    @Test
    fun textReplacementReplacesTheTextAndKeepsTheCaretAfterIt() {
        val request = FakeRequest("SlackTextView -> ", TextRange(17))
        val view = connect(request)

        view.replaceRange("SlackTextView → ", TextRange(0, 17))

        assertEquals("SlackTextView → ", request.text)
        assertEquals(TextRange(16), request.selection)
        assertEquals(1, request.edits)
    }

    @Test
    fun textAfterTheRangeIsKept() {
        val request = FakeRequest("a--b xyz", TextRange(6, 8))
        val view = connect(request)

        view.replaceRange("a—b ", TextRange(0, 5))

        assertEquals("a—b xyz", request.text)
        assertEquals(TextRange(5, 7), request.selection)
    }

    @Test
    fun sameTextLeavesTheFieldAlone() {
        val request = FakeRequest("Compose", TextRange(7))
        val view = connect(request)

        view.replaceRange("Compose", TextRange(0, 7))

        assertEquals("Compose", request.text)
        assertEquals(TextRange(7), request.selection)
        assertEquals(0, request.edits)
    }

    private fun connect(request: FakeRequest): ComposeTextInputView {
        val host = UIView()
        val connection = ComposeTextInputConnection(
            updateView = {},
            view = host,
            coroutineScope = CoroutineScope(Dispatchers.Unconfined),
            viewConfiguration = TestViewConfiguration,
            focusedViewsList = null,
            focusManager = { null },
        )
        connection.start(request)
        return host.subviews.filterIsInstance<ComposeTextInputView>().single()
    }

    private fun ComposeTextInputView.replaceRange(text: String, range: TextRange) =
        replaceRange(
            range = range.toUITextRange(),
            withAnnotatedString = NSAttributedString.create(string = text),
            relativeReplacementRange = NSMakeRange(NSNotFound.toULong(), 0u),
        )
}

private object TestViewConfiguration : ViewConfiguration {
    override val longPressTimeoutMillis = 500L
    override val doubleTapTimeoutMillis = 300L
    override val doubleTapMinTimeMillis = 40L
    override val touchSlop = 18f
    override val handwritingSlop = 2f
    override val minimumTouchTargetSize = DpSize(48.dp, 48.dp)
    override val maximumFlingVelocity = 8000f
    override val minimumFlingVelocity = 50f
    override val handwritingGestureLineMargin = 16f
}

@OptIn(ExperimentalComposeUiApi::class)
private class FakeRequest(text: String, selection: TextRange) : PlatformTextInputMethodRequest {
    var text = text
        private set
    var selection = selection
        private set
    var edits = 0
        private set

    override val state = object : TextEditorState {
        override val selection get() = this@FakeRequest.selection
        override val composition: TextRange? get() = null
        override val text get() = this@FakeRequest.text
        override val length get() = text.length
        override fun get(index: Int) = text[index]
        override fun subSequence(startIndex: Int, endIndex: Int) =
            text.subSequence(startIndex, endIndex)
    }
    override val value = { TextFieldValue(text, selection) }
    override val imeOptions = ImeOptions.Default
    override val onEditCommand: (List<EditCommand>) -> Unit = {}
    override val onImeAction: ((ImeAction) -> Unit)? = null
    override val textLayoutResult: () -> TextLayoutResult? = { null }
    override val focusedRectInRoot: () -> Rect? = { null }
    override val textFieldRectInRoot: () -> Rect? = { null }
    override val textClippingRectInRoot: () -> Rect? = { null }
    override val unclippedTextOffsetInRoot: () -> Offset? = { null }
    override val editText: (block: TextEditingScope.() -> Unit) -> Unit = { block ->
        edits++
        Scope().block()
    }

    /** Applies edits like foundation's TextFieldState, for the commands the text input uses. */
    private inner class Scope : TextEditingScope {
        override fun setSelection(start: Int, end: Int) {
            selection = TextRange(start.coerceIn(0, text.length), end.coerceIn(0, text.length))
        }

        override fun commitText(text: CharSequence, newCursorPosition: Int) {
            check(newCursorPosition == 1)
            val old = this@FakeRequest.text
            this@FakeRequest.text =
                old.substring(0, selection.min) + text + old.substring(selection.max)
            selection = TextRange(selection.min + text.length)
        }

        override fun finishComposingText() {}

        override fun deleteSurroundingTextInCodePoints(
            lengthBeforeCursor: Int,
            lengthAfterCursor: Int
        ) = error("unexpected")

        override fun setComposingRegion(start: Int, end: Int) = error("unexpected")

        override fun setComposingText(text: CharSequence, newCursorPosition: Int) =
            error("unexpected")
    }
}
