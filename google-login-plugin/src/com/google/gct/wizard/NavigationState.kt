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
package com.google.gct.wizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.CircularProgressIndicatorBig
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.theme.defaultButtonStyle

/** Represents the various states of the navigation process. */
sealed class NavigationState {
  /** The wizard page is ready, no navigation is in progress. */
  object Ready : NavigationState()

  /** Navigation is in progress (e.g., finding the next page). */
  data class InProgress(val message: String = "Loading...") : NavigationState()

  /** An error occurred during navigation. */
  data class Error(val message: String? = null, val cause: Throwable? = null) : NavigationState()
}

@Composable
internal fun InProgress(text: String = "Loading...") {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      CircularProgressIndicatorBig()
      Spacer(modifier = Modifier.width(4.dp))
      Text(text)
    }
  }
}

@Composable
internal fun Error(errorMessage: String, onRetry: () -> Unit) {
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      modifier = Modifier.padding(all = 16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(text = errorMessage, textAlign = TextAlign.Center)
      OutlinedButton(onClick = onRetry, style = JewelTheme.defaultButtonStyle) { Text("Retry") }
    }
  }
}
