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

import com.android.testutils.TestUtils.eventually
import com.google.common.truth.Truth.assertThat
import com.intellij.testFramework.ApplicationRule
import com.intellij.testFramework.common.waitUntil
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.mockito.kotlin.spy
import org.mockito.kotlin.verify

class WizardDialogControllerTest {
  @get:Rule val applicationRule = ApplicationRule()

  private val dispatcher = UnconfinedTestDispatcher()

  @Test
  fun `test basic navigations, single page`() =
    runTest(dispatcher) {
      val wizardState = WizardState()
      val PAGE1 = createPage("Page 1", shouldShow = true)
      val pages = listOf<WizardPage>(PAGE1)
      val controller = spy(FakeController(pages, wizardState, this))

      assertThat(controller.currentPage).isEqualTo(PAGE1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isFalse()

      controller.goNext()

      eventually { verify(controller).close() }
    }

  @Test
  fun `test basic navigations, multiple pages`() =
    runTest(dispatcher) {
      val wizardState = WizardState()
      val PAGE1 = createPage("Page 1", shouldShow = true)
      val PAGE2 = createPage("Page 2", shouldShow = true)
      val PAGE3 = createPage("Page 3", shouldShow = true)

      val pages = listOf<WizardPage>(PAGE1, PAGE2, PAGE3)

      val controller = spy(FakeController(pages, wizardState, this))

      assertThat(controller.currentPage).isEqualTo(PAGE1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isTrue()

      controller.goNext()

      waitUntil { controller.currentPage != PAGE1 }
      assertThat(controller.currentPage).isEqualTo(PAGE2)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isTrue()

      controller.goNext()
      waitUntil { controller.currentPage != PAGE2 }
      assertThat(controller.currentPage).isEqualTo(PAGE3)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isFalse()

      controller.goPrevious()
      assertThat(controller.currentPage).isEqualTo(PAGE2)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isTrue()

      controller.goNext()
      waitUntil { controller.currentPage != PAGE2 }
      assertThat(controller.currentPage).isEqualTo(PAGE3)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isFalse()

      controller.goNext()
      eventually { verify(controller).close() }
    }

  @Test
  fun `test basic navigations, pages can be hidden`() =
    runTest(dispatcher) {
      val wizardState = WizardState()
      val PAGE1 = createPage("Page 1", shouldShow = true)
      val PAGE2 = createPage("Page 2", shouldShow = false)
      val PAGE3 = createPage("Page 3", shouldShow = true)

      val pages = listOf<WizardPage>(PAGE1, PAGE2, PAGE3)

      val controller = spy(FakeController(pages, wizardState, this))

      assertThat(controller.currentPage).isEqualTo(PAGE1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isTrue()

      controller.goNext()

      waitUntil { controller.currentPage != PAGE1 }
      assertThat(controller.currentPage).isEqualTo(PAGE3)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isFalse()

      controller.goPrevious()
      assertThat(controller.currentPage).isEqualTo(PAGE1)
      assertThat(controller.hasPreviousPage()).isFalse()
      assertThat(controller.hasNextPage()).isTrue()

      controller.goNext()
      waitUntil { controller.currentPage != PAGE1 }
      assertThat(controller.currentPage).isEqualTo(PAGE3)
      assertThat(controller.hasPreviousPage()).isTrue()
      assertThat(controller.hasNextPage()).isFalse()

      controller.goNext()
      eventually { verify(controller).close() }
    }
}
