/*
 * Copyright (C) 2024 The Android Open Source Project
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
package com.google.gct.login2.ui

import com.android.tools.adtui.border.RoundedCornerBorder
import com.android.tools.adtui.compose.IntUiPaletteDefaults
import com.intellij.ui.JBColor
import com.intellij.ui.NewUI
import com.intellij.util.ui.JBEmptyBorder
import com.intellij.util.ui.JBUI
import com.intellij.util.ui.UIUtil
import java.awt.Color
import javax.swing.JPanel

object GoogleLoginUI {
  object Colors {
    val foreground = UIUtil.getLabelForeground()
    val secondaryForeground = UIUtil.getLabelInfoForeground()

    object PopupMenu {
      val background: Color = JBUI.CurrentTheme.Popup.BACKGROUND
      val selectedBackground = UIUtil.getListSelectionBackground(true)
      val hoveredForeground = UIUtil.getListSelectionForeground(true)
    }

    object SettingsPanel {
      val listBackground = UIUtil.getListBackground()
      val selectedActiveChip =
        JBColor(IntUiPaletteDefaults.Light.Gray12, IntUiPaletteDefaults.Dark.Gray2)
      val defaultActiveChip =
        JBColor(IntUiPaletteDefaults.Light.Gray12, IntUiPaletteDefaults.Dark.Gray2)
    }
  }

  internal fun JPanel.showHoverEffect() = apply {
    border =
      RoundedCornerBorder(if (NewUI.isEnabled()) 8f else 0f, Colors.PopupMenu.selectedBackground)
  }

  internal fun JPanel.hideHoverEffect(parentBackground: Color) = apply {
    border = JBEmptyBorder(4).apply { background = parentBackground }
  }
}
