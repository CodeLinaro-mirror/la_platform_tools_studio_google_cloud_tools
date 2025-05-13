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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.tools.adtui.compose.StudioComposePanel
import com.android.tools.idea.concurrency.createCoroutineScope
import com.google.gct.login2.chime.ChimeApi
import com.intellij.ide.BrowserUtil
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.util.ui.JBUI
import javax.swing.JComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.jetbrains.jewel.foundation.theme.JewelTheme
import org.jetbrains.jewel.ui.component.Checkbox
import org.jetbrains.jewel.ui.component.Icon
import org.jetbrains.jewel.ui.component.OutlinedButton
import org.jetbrains.jewel.ui.component.Text
import org.jetbrains.jewel.ui.icons.AllIconsKeys
import org.jetbrains.jewel.ui.theme.defaultButtonStyle
import org.jetbrains.jewel.ui.theme.linkStyle

private val DIALOG_SIZE = JBUI.size(650, 500)

class MarketingSignUpDialog(private val chime: ChimeApi) : DialogWrapper(false) {

  // Tracks the users opt in status
  private val optInStatus = mutableStateOf(false)
  // Keeps the checkbox and button disabled until optInStatus is fetched
  private val isReady = mutableStateOf(false)

  private val scope = disposable.createCoroutineScope()

  init {
    scope.launch(Dispatchers.IO) {
      optInStatus.value = chime.getOptInStatus()
      isReady.value = true
    }
    title = "Android Studio"
    isResizable = false
    init()
  }

  override fun createCenterPanel(): JComponent? {
    val component = StudioComposePanel {
      MarketingSignUpPage {
        scope.launch(Dispatchers.IO) { chime.setOptInStatus(optInStatus.value) }
        close(OK_EXIT_CODE)
      }
    }
    component.preferredSize = DIALOG_SIZE
    return component
  }

  override fun createContentPaneBorder() = null

  override fun createSouthPanel() = null

  @Composable
  internal fun MarketingSignUpPage(onClick: () -> Unit) {
    val optIn = remember { optInStatus }
    val ready = remember { isReady }
    Row(
      Modifier.fillMaxSize(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Spacer(Modifier.weight(0.15f))
      Column(
        Modifier.weight(0.7f).padding(15.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
      ) {
        Icon(AllIconsKeys.General.SuccessLogin, contentDescription = null)
        Spacer(Modifier.height(24.dp))

        Text(
          "You are signed in",
          color = Color.LightGray,
          fontSize = 24.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(24.dp))

        Text("You can check out cloud services in Android Studio via", color = Color.LightGray)
        Text(
          "Settings > Google Accounts and Services",
          color = Color.LightGray,
          fontWeight = FontWeight.Bold,
        )

        Row(
          Modifier.fillMaxWidth().padding(horizontal = 30.dp, vertical = 20.dp),
          horizontalArrangement = Arrangement.Center,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Checkbox(optIn.value, { optIn.value = it }, Modifier.align(Alignment.Top), ready.value)
          Spacer(modifier = Modifier.width(8.dp))
          Column {
            Text(
              "Receive relevant emails and notification regarding Android Studio news and feature updates."
            )
            Spacer(Modifier.height(8.dp))
            Text(createCheckboxCommentString(), color = Color.Gray)
          }
        }

        OutlinedButton(
          onClick = { onClick() },
          style = JewelTheme.defaultButtonStyle,
          enabled = ready.value,
        ) {
          Text("Finish")
        }
      }
      Spacer(Modifier.weight(0.15f))
    }
  }

  @Composable
  private fun createCheckboxCommentString() = buildAnnotatedString {
    withStyle(SpanStyle(Color.Gray)) {
      append(
        "By opting in, your usage data for Android Studio will be associated with your Google Account. This helps us send you personalized communications in accordance with "
      )
    }
    pushLink(
      LinkAnnotation.Clickable(
        "policy",
        TextLinkStyles(
          SpanStyle(
            textDecoration = TextDecoration.Underline,
            fontStyle = FontStyle.Italic,
            color = JewelTheme.linkStyle.colors.content,
          )
        ),
      ) {
        BrowserUtil.browse("https://policies.google.com/privacy")
      }
    )
    append("Google's Privacy Policy")
    pop()
    withStyle(SpanStyle(Color.Gray)) {
      append(". You can always change preferences in settings at any time.")
    }
  }
}
