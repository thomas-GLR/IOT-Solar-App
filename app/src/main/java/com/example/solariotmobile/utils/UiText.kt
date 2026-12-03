package com.example.solariotmobile.utils

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * Text produced by a ViewModel without access to a [Context]: either a string resource
 * (translatable) or a raw value coming from the server.
 */
sealed interface UiText {
    data class Dynamic(val value: String) : UiText

    class Resource(@StringRes val id: Int, vararg val args: Any) : UiText {
        override fun equals(other: Any?): Boolean =
            other is Resource && other.id == id && other.args.contentEquals(args)

        override fun hashCode(): Int = 31 * id + args.contentHashCode()

        override fun toString(): String = "Resource(id=$id, args=${args.contentToString()})"
    }

    @Composable
    fun asString(): String = when (this) {
        is Dynamic -> value
        is Resource -> stringResource(id, *args)
    }

    fun asString(context: Context): String = when (this) {
        is Dynamic -> value
        is Resource -> context.getString(id, *args)
    }
}
