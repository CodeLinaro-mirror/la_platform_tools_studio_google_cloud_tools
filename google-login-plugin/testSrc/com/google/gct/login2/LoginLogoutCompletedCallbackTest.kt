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
package com.google.gct.login2

import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Test

class LoginLogoutCompletedCallbackTest {
  @Test
  fun `plus callbacks`() {
    val countDownLatch = CountDownLatch(2)
    val callback1 = LoginLogoutCompletedCallback { countDownLatch.countDown() }
    val callback2 = LoginLogoutCompletedCallback { countDownLatch.countDown() }

    (callback1 + callback2).onCompleted()
    assertThat(countDownLatch.await(1, TimeUnit.SECONDS)).isTrue()
  }
}
