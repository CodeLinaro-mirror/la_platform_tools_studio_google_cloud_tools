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

import androidx.compose.runtime.mutableStateMapOf

/**
 * Represents a state element within a wizard flow, typically associated with a set of one or more
 * pages that collectively configure or interact with a single service.
 *
 * This interface encapsulates the actions to be performed upon successful completion of the wizard.
 */
interface WizardStateElement {

  /**
   * Executes the actions defined for the completion of the wizard.
   *
   * This method is called when the user has successfully finished all steps of the wizard.
   * Implementations should contain the logic necessary to finalize the wizard's operation, such as
   * saving data, triggering service calls, or updating application state.
   */
  fun WizardState.handleFinished()
}

/**
 * Provides access to and manages wizard states.
 *
 * This class is responsible for:
 * - **Storing wizard states:** Maintains a map of wizard states, keyed by their respective class.
 * - **Creating and retrieving states:** Provides methods to create and retrieve instances of wizard
 *   states, ensuring that each state is created only once within the context of a given wizard.
 */
class WizardState {
  private val state = mutableStateMapOf<Class<out WizardStateElement>, WizardStateElement>()

  fun getCurrentStates(): List<WizardStateElement> = state.toMap().values.toList()

  @Suppress("UNCHECKED_CAST")
  fun <T : WizardStateElement> getOrCreateState(key: Class<T>, defaultState: () -> T): T {
    return state.computeIfAbsent(key) { defaultState() } as T
  }

  /**
   * Retrieves wizard-scoped state of the given type, or creates it if it has not yet been created
   * in this wizard.
   */
  inline fun <reified T : WizardStateElement> getOrCreateState(noinline defaultState: () -> T): T {
    return getOrCreateState(T::class.java, defaultState)
  }
}
