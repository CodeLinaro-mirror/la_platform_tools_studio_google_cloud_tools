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
 * Represents a single, self-contained task to be executed when a wizard is finished.
 *
 * This data class encapsulates a unit of work that needs to be performed as part of the wizard's
 * finalization process. It pairs a user-facing description of the task with its corresponding
 * executable logic, allowing for clear progress reporting while running multiple asynchronous
 * steps.
 *
 * @property description A human-readable text describing the task, suitable for display in the UI.
 * @property action The suspending lambda that performs the actual work for this task. It is
 *   executed with a `WizardState` receiver, giving it direct access to the collected wizard data.
 *   It is the implementer's responsibility to ensure that the work is performed on the appropriate
 *   [kotlinx.coroutines.CoroutineDispatcher], e.g., by using `withContext(Dispatchers.IO)` for
 *   blocking I/O operations.
 */
data class HandleFinishedTask(val description: String, val action: suspend WizardState.() -> Unit)

/**
 * Represents a logical component within a wizard, which may span one or more steps or pages.
 *
 * Each element is typically responsible for configuring a single service or feature. When the user
 * commits the wizard (e.g., by clicking "Finish"), a final action can be executed for each element.
 *
 * @property handleFinishedTask The primary action to execute for this component during the wizard's
 *   final commit phase. This is where logic like configuring a service or applying settings should
 *   be implemented, using data gathered from its associated pages. Returns `null` if this element
 *   has no action to perform.
 */
interface WizardStateElement {
  val handleFinishedTask: HandleFinishedTask?
    get() = null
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

  fun getAllCurrentStateElements(): List<WizardStateElement> = state.toMap().values.toList()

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
