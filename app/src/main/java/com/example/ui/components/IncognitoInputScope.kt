package com.example.ui.components

import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Forces Android IME keyboards into incognito mode (`IME_FLAG_NO_PERSONALIZED_LEARNING` + `"nm"`)
 * across all child text inputs so addresses, memos, PGP messages, and PINs are never learned or cached by keyboards.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoInputScope(
    content: @Composable () -> Unit
) {
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            val incognitoRequest = PlatformTextInputMethodRequest { outAttributes ->
                outAttributes.imeOptions =
                    outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                val existingPrivate = outAttributes.privateImeOptions
                outAttributes.privateImeOptions = if (existingPrivate.isNullOrBlank()) {
                    "nm"
                } else if (!existingPrivate.split(',').contains("nm")) {
                    "$existingPrivate,nm"
                } else {
                    existingPrivate
                }
                request.createInputConnection(outAttributes)
            }
            nextHandler.startInputMethod(incognitoRequest)
        },
        content = content
    )
}
