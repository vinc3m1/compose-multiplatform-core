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

#import <UIKit/UIKit.h>
#import "CMPMacros.h"

/// A private UITextInput method that UIKit calls in an iOS app on a Mac to apply text that macOS
/// changed, such as a text replacement ("->" to "→") or a smart dash ("--" to "—"), from
/// -[UIKBInputDelegateManager replaceAnnotationRange:contextBeforeLength:withAnnotatedString:relativeReplacementRange:].
/// UITextField and UITextView implement it. An input view that doesn't ignores the change, though
/// UIKit still moves the selection by the change in length, so macOS's copy of the text stays out
/// of step with the field's. Declared so that Compose's input views can implement it.
@protocol CMPTextInputAnnotatedReplacement <NSObject>

/// Sets the text in `range` to the string of `annotatedString`, which is usually the text the range
/// already holds, with annotations only. `relativeReplacementRange` is NSNotFound or the part that
/// changed; the whole string can be compared with the range's text either way.
- (void)replaceRange:(nullable UITextRange *)range
 withAnnotatedString:(nullable NSAttributedString *)annotatedString
relativeReplacementRange:(NSRange)relativeReplacementRange;

@end

@interface CMPTextInputView : UIView <UITextInput>

NS_ASSUME_NONNULL_BEGIN
- (nullable UITextPosition *)positionWithinRangeFarthestInDirection:(UITextRange *)range
                                                farthestInDirection:(UITextLayoutDirection)direction CMP_ABSTRACT_FUNCTION;
- (nullable UITextPosition *)positionWithinRangeAtCharacterOffset:(UITextRange *)range
                                                atCharacterOffset:(NSInteger)offset CMP_ABSTRACT_FUNCTION;
NS_ASSUME_NONNULL_END

- (void)activateTextInputInteractionIfNeeded;

- (void)deactivateTextInputInteractionIfNeeded;

@end
