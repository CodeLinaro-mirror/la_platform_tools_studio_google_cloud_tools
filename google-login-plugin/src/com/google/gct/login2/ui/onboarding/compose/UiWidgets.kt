/*
 * Copyright (C) 2025 The Android Open Source Project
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
package com.google.gct.login2.ui.onboarding.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.foundation.theme.LocalTextStyle
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icon.IconKey

const val HEADER_INLINE_ICON_KEY = "header_inline_icon"

/**
 * A composable function that displays a header text for a wizard page, optionally including an
 * inline icon.
 */
@Composable
fun PageHeaderText(title: AnnotatedString, iconKey: IconKey? = null) {
  Text(
    text = title,
    inlineContent =
      mapOf(
        HEADER_INLINE_ICON_KEY to
          InlineTextContent(
            placeholder =
              Placeholder(
                width = 16.sp,
                height = 16.sp,
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
              )
          ) {
            iconKey?.let { Icon(iconKey, contentDescription = null) }
          }
      ),
    fontSize = LocalTextStyle.current.fontSize * 1.2,
    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 32.dp),
  )
}

/**
 * A composable template representing an inner page within a wizard flow.
 *
 * This function is intended for creating consistent step displays within a multi-step wizard,
 * providing a standardized visual structure with a title (with optional icon, see
 * [PageHeaderText]), separator, and content area.
 */
@Composable
fun InnerWizardContentPage(header: @Composable () -> Unit, content: @Composable () -> Unit) {
  Column {
    header()
    Divider(orientation = Orientation.Horizontal, Modifier.fillMaxWidth())
    Box(Modifier.weight(1f)) { content() }
  }
}

/** A checkbox with a primary label and additional explanatory text below. */
@Composable
internal fun CheckboxWithComment(
  annotatedString: AnnotatedString,
  iconKey: IconKey,
  comment: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }

  Row(
    verticalAlignment = Alignment.Top,
    modifier =
      Modifier.clickable(
        onClick = { onCheckedChange.invoke(!checked) },
        enabled = true,
        role = Role.Checkbox,
        interactionSource = interactionSource,
        indication = null, // Disable highlighting of the row on hover
      ),
  ) {
    Checkbox(
      checked = checked,
      onCheckedChange = { onCheckedChange.invoke(it) },
      interactionSource = interactionSource,
    )

    Spacer(modifier = Modifier.width(4.dp))

    Column {
      Row(Modifier.padding(top = 2.dp)) {
        Icon(iconKey, contentDescription = null)

        Spacer(modifier = Modifier.width(4.dp))

        Text(text = annotatedString, textAlign = TextAlign.Center)
      }

      Spacer(modifier = Modifier.height(4.dp))
      Text(text = comment, color = JewelTheme.globalColors.text.info)
    }
  }
}
