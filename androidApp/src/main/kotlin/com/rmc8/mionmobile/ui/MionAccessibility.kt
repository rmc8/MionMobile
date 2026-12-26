package com.rmc8.mionmobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import com.rmc8.mionmobile.R

@Composable
internal fun Modifier.mionLabel(labelRes: Int): Modifier {
    val label = stringResource(labelRes)
    return semantics(mergeDescendants = true) { contentDescription = label }
}

internal fun Modifier.mionLabel(label: String): Modifier =
    semantics(mergeDescendants = true) { contentDescription = label }

@Composable
internal fun Modifier.mionFieldLabel(labelRes: Int): Modifier =
    mionFieldLabel(stringResource(labelRes))

internal fun Modifier.mionFieldLabel(label: String): Modifier =
    semantics {
        contentDescription = label
        hintText = label
    }

@Composable
internal fun contextLabel(labelRes: Int, context: String): String =
    stringResource(R.string.accessibility_label_with_context, stringResource(labelRes), context)
