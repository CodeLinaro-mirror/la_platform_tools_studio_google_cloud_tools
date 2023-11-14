/*
 * Copyright (C) 2023 The Android Open Source Project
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
package com.google.gct.login2

import com.android.tools.idea.testing.NamedExternalResource
import com.intellij.openapi.Disposable
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.util.Disposer
import com.intellij.testFramework.ExtensionTestUtil
import java.net.URL
import org.junit.runner.Description

class LoginFeatureRule : NamedExternalResource() {
  val FEATURE1 = FakeLoginFeature("test_feature_1", setOf("test.scope.1"))
  val FEATURE2 = FakeLoginFeature("test_feature_2", setOf("test.scope.2"))
  val ENFORCED = UserInfoEnforcedFeature()

  private lateinit var disposable: Disposable

  override fun before(description: Description) {
    disposable = Disposer.newDisposable()

    ExtensionTestUtil.maskExtensions(
      LoginFeature.EP_NAME,
      listOf(FEATURE1, FEATURE2, ENFORCED),
      disposable,
      false
    )
  }

  override fun after(description: Description) {
    Disposer.dispose(disposable)
  }
}

class FakeLoginFeature(featureName: String, scopes: Set<String>) : LoginFeature {
  override val name: String = featureName
  override val description: String = "This is for testing"
  override val infoUrl: URL? = null
  override val infoUrlDisplayText: String? = null
  override val settingsAction: AnAction? = null
  override val settingsActionDisplayText: String? = null
  override val oAuthScopes: Collection<String> = scopes
}
