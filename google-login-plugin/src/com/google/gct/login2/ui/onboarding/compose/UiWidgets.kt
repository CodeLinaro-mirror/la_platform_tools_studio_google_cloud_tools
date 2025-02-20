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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.jetbrains.jewel.foundation.theme.LocalTextStyle
import org.jetbrains.jewel.ui.Orientation
import org.jetbrains.jewel.ui.component.Divider
import org.jetbrains.jewel.ui.component.Text

/**
 * A composable template representing an inner page within a wizard flow.
 *
 * This function is intended for creating consistent step displays within a multi-step wizard,
 * providing a standardized visual structure with a title (with optional icon), separator, and
 * content area.
 */
@Composable
fun InnerWizardContentPage(annotatedTitleString: AnnotatedString, content: @Composable () -> Unit) {
  Column {
    Text(
      text = annotatedTitleString,
      fontSize = LocalTextStyle.current.fontSize * 1.2,
      modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 32.dp),
    )

    Divider(orientation = Orientation.Horizontal, Modifier.fillMaxWidth())
    Box(Modifier.weight(1f)) { content() }
  }
}
