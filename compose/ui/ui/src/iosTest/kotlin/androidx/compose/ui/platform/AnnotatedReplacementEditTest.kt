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

import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AnnotatedReplacementEditTest {
    @Test
    fun sameTextIsNoEdit() {
        // What macOS sends after most keys: the text the range already holds, with annotations.
        assertNull(
            annotatedReplacementEdit(
                text = "SlackTextView -",
                selection = TextRange(15),
                range = TextRange(0, 15),
                replacement = "SlackTextView -",
            )
        )
    }

    @Test
    fun textReplacementReplacesOnlyWhatChanged() {
        // Seen in a native field on a Mac after "-> " is typed: range 0..17 becomes
        // "SlackTextView → " and the caret moves from 17 to 16.
        assertEquals(
            TextReplacementEdit(range = TextRange(14, 16), text = "→", selection = TextRange(16)),
            annotatedReplacementEdit(
                text = "SlackTextView -> ",
                selection = TextRange(17),
                range = TextRange(0, 17),
                replacement = "SlackTextView → ",
            )
        )
    }

    @Test
    fun smartDash() {
        assertEquals(
            TextReplacementEdit(range = TextRange(3, 5), text = "—", selection = TextRange(6)),
            annotatedReplacementEdit(
                text = "x a--b ",
                selection = TextRange(7),
                range = TextRange(0, 7),
                replacement = "x a—b ",
            )
        )
    }

    @Test
    fun rangeInsideTheText() {
        assertEquals(
            TextReplacementEdit(range = TextRange(8, 10), text = "→", selection = TextRange(10, 13)),
            annotatedReplacementEdit(
                text = "abc def -> ghi",
                selection = TextRange(11, 14),
                range = TextRange(4, 11),
                replacement = "def → ",
            )
        )
    }

    @Test
    fun selectionBeforeTheEditStays() {
        assertEquals(
            TextReplacementEdit(range = TextRange(4, 6), text = "→", selection = TextRange(0, 3)),
            annotatedReplacementEdit(
                text = "abc -> ",
                selection = TextRange(0, 3),
                range = TextRange(0, 7),
                replacement = "abc → ",
            )
        )
    }

    @Test
    fun selectionInsideTheEditMovesToItsEnd() {
        assertEquals(
            TextReplacementEdit(range = TextRange(1, 4), text = "—", selection = TextRange(2)),
            annotatedReplacementEdit(
                text = "a---b",
                selection = TextRange(2, 3),
                range = TextRange(0, 5),
                replacement = "a—b",
            )
        )
    }

    @Test
    fun reversedSelectionKeepsItsDirection() {
        assertEquals(
            TextReplacementEdit(range = TextRange(2, 4), text = "→", selection = TextRange(5, 0)),
            annotatedReplacementEdit(
                text = "x -> y",
                selection = TextRange(6, 0),
                range = TextRange(0, 6),
                replacement = "x → y",
            )
        )
    }

    @Test
    fun insertion() {
        assertEquals(
            TextReplacementEdit(range = TextRange(1, 1), text = "X", selection = TextRange(3)),
            annotatedReplacementEdit(
                text = "ab",
                selection = TextRange(2),
                range = TextRange(0, 2),
                replacement = "aXb",
            )
        )
    }

    @Test
    fun deletion() {
        assertEquals(
            TextReplacementEdit(range = TextRange(1, 2), text = "", selection = TextRange(2)),
            annotatedReplacementEdit(
                text = "aXb",
                selection = TextRange(3),
                range = TextRange(0, 3),
                replacement = "ab",
            )
        )
    }

    @Test
    fun doesNotSplitSurrogatePairs() {
        // U+1F600 and U+1F603 share their high surrogate.
        assertEquals(
            TextReplacementEdit(
                range = TextRange(1, 3),
                text = "😃",
                selection = TextRange(4)
            ),
            annotatedReplacementEdit(
                text = "a😀b",
                selection = TextRange(4),
                range = TextRange(0, 4),
                replacement = "a😃b",
            )
        )
    }
}
