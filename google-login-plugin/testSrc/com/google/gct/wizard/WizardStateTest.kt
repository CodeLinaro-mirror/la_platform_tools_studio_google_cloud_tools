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

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class StateA() : WizardStateElement {
  override fun WizardState.handleFinished() = Unit
}

class StateB : WizardStateElement {
  override fun WizardState.handleFinished() = Unit
}

class WizardStateTest {
  @Test
  fun `can create and retrieve states`() {
    val stateProvider = WizardState()

    val stateA = stateProvider.getOrCreateState { StateA() }
    val stateB = stateProvider.getOrCreateState { StateB() }
    assertThat(stateProvider.getOrCreateState { StateA() }).isEqualTo(stateA)
    assertThat(stateProvider.getOrCreateState { StateB() }).isEqualTo(stateB)

    val currentStates = stateProvider.getCurrentStates()
    assertThat(currentStates.size).isEqualTo(2)
    assertThat(currentStates).containsExactly(stateA, stateB)
  }
}
