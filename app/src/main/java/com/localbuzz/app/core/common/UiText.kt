package com.localbuzz.app.core.common

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * A string that is either already resolved or a string-resource reference,
 * so ViewModels can expose user-facing text without holding a [Context]
 * (required for e.g. error/empty-state messages built in a ViewModel).
 */
sealed interface UiText {
    data class Dynamic(val value: String) : UiText
    data class Resource(@param:StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText

    @Composable
    fun asString(): String = when (this) {
        is Dynamic -> value
        is Resource -> stringResource(resId, *args.toTypedArray())
    }

    fun asString(context: Context): String = when (this) {
        is Dynamic -> value
        is Resource -> context.getString(resId, *args.toTypedArray())
    }
}
