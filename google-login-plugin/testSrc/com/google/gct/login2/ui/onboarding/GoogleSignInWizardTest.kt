package com.google.gct.login2.ui.onboarding

import androidx.compose.ui.text.AnnotatedString
import com.android.testutils.VirtualTimeScheduler
import com.android.tools.adtui.swing.HeadlessDialogRule
import com.android.tools.adtui.swing.createModalDialogAndInteractWithIt
import com.android.tools.analytics.TestUsageTracker
import com.android.tools.analytics.UsageTracker
import com.android.tools.idea.testing.ui.flatten
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.google.gct.login2.TEST_EMAIL
import com.google.gct.login2.ui.onboarding.compose.checkTrackedContents
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.testFramework.EdtRule
import com.intellij.testFramework.ProjectRule
import com.intellij.testFramework.RunsInEdt
import com.intellij.ui.components.JBCheckBox
import icons.StudioIcons
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JEditorPane
import javax.swing.JLabel
import org.jetbrains.jewel.ui.icon.IconKey
import org.jsoup.Jsoup
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

@RunsInEdt
class GoogleSignInWizardTest {
  private val loginFeatureRule = LoginFeatureRule()
  private val loginUsersRule = LoginUsersRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(EdtRule())
      .around(ProjectRule())
      .around(HeadlessDialogRule())
      .around(loginFeatureRule)
      .around(loginUsersRule)!!

  private lateinit var tracker: TestUsageTracker

  @Before
  fun setUp() {
    tracker = TestUsageTracker(VirtualTimeScheduler())
    UsageTracker.setWriterForTest(tracker)
  }

  @After
  fun tearDown() {
    tracker.close()
    UsageTracker.cleanAfterTesting()
  }

  @Test
  fun `check cloud service step contents`() {
    loginFeatureRule.prepareFeatures()
    val wizard = GoogleSignInWizard()

    createModalDialogAndInteractWithIt(dialogTrigger = { wizard.show() }) { dialogWrapper ->
      assertThat(dialogWrapper.title).isEqualTo("Android Studio Sign-in Wizard")

      with(dialogWrapper.contentPanel.flatten()) {
        val titles =
          filterIsInstance<JLabel>().mapNotNull { it.text }.map { extractTextFromHtml(it) }
        assertThat(titles)
          .containsExactly(
            "Sign In",
            "Choose cloud services",
            "Title for test_feature_1",
            "Title for test_feature_2",
          )

        val descriptions =
          filterIsInstance<JEditorPane>().mapNotNull {
            val html = it.text
            extractTextFromHtml(html) ?: extractDivFromHtml(html) ?: extractIconTextFromHtml(html)
          }
        assertThat(descriptions)
          .containsExactly(
            "Please choose the services and features you'd like to enable when you sign into Android Studio with your Google account.",
            "description of test_feature_1",
            "description of test_feature_2",
          )
      }
    }
  }

  @Test
  fun `check combined login interaction, allow all features`() {
    loginFeatureRule.prepareFeatures()
    val wizard = GoogleSignInWizard()

    createModalDialogAndInteractWithIt(dialogTrigger = { wizard.show() }) { dialogWrapper ->
      with(dialogWrapper.rootPane.flatten()) {
        // all features are selected by default
        val checkBoxes = filterIsInstance<JBCheckBox>()
        assertThat(checkBoxes.size == 2).isTrue()
        assertThat(checkBoxes.all { it.isSelected }).isTrue()

        // click finish
        filterIsInstance<JButton>().single { it.text == "Finish" }.doClick()
      }
    }

    assertThat(wizard.getComponent().exitCode).isEqualTo(DialogWrapper.OK_EXIT_CODE)
    assertThat(loginUsersRule.getUser(TEST_EMAIL)!!.getAllowedFeatures())
      .containsExactly(
        loginFeatureRule.FEATURE1,
        loginFeatureRule.FEATURE2,
        loginFeatureRule.ENFORCED,
      )
    tracker.checkTrackedContents(listOf(loginFeatureRule.FEATURE1, loginFeatureRule.FEATURE2))
  }

  @Test
  fun `check combined login interaction, allow no features`() {
    loginFeatureRule.prepareFeatures()
    val wizard = GoogleSignInWizard()

    createModalDialogAndInteractWithIt(dialogTrigger = { wizard.show() }) { dialogWrapper ->
      with(dialogWrapper.rootPane.flatten()) {
        // deselect all features since all are selected by default beforehand
        val checkBoxes = filterIsInstance<JBCheckBox>()
        assertThat(checkBoxes.size == 2).isTrue()
        assertThat(checkBoxes.all { it.isSelected }).isTrue()
        checkBoxes.forEach { it.doClick() }

        // click finish
        filterIsInstance<JButton>().single { it.text == "Finish" }.doClick()
      }
    }

    assertThat(wizard.getComponent().exitCode).isEqualTo(DialogWrapper.OK_EXIT_CODE)
    assertThat(loginUsersRule.getUser(TEST_EMAIL)!!.getAllowedFeatures())
      .containsExactly(loginFeatureRule.ENFORCED)

    tracker.checkTrackedContents(emptyList())
  }

  private fun LoginFeatureRule.prepareFeatures() {
    FEATURE1.apply {
      onboardingWizardEntry =
        object : LoginFeature.OnboardingWizardEntry {
          override val icon: Icon
            get() = StudioIcons.Common.ANDROID_HEAD

          override val composeIconKey: IconKey
            get() = TODO("Not yet implemented")

          override val title: String = this@apply.title
          override val annotatedTitle: AnnotatedString
            get() = TODO("Not yet implemented")

          override val description: String = "description of $key"
        }
    }

    FEATURE2.apply {
      onboardingWizardEntry =
        object : LoginFeature.OnboardingWizardEntry {
          override val icon: Icon
            get() = StudioIcons.Common.ANDROID_HEAD

          override val composeIconKey: IconKey
            get() = TODO("Not yet implemented")

          override val title: String = this@apply.title
          override val annotatedTitle: AnnotatedString
            get() = TODO("Not yet implemented")

          override val description: String
            get() = "description of $key"
        }
    }

    // Make sure our features are list in [CloudServicesChooserStep] by the predefined order.
    allowedFeaturesList.apply {
      clear()
      addAll(listOf(FEATURE1.key, FEATURE2.key, FEATURE3.key))
    }
  }
}

private fun extractTextFromHtml(html: String): String? {
  val doc = Jsoup.parse(html)

  // Handling text nodes directly
  val textNodes = doc.body().textNodes()
  val extractedTextBuilder = StringBuilder()
  for (node in textNodes) {
    extractedTextBuilder.append(node.text().trim()).append(" ")
  }

  return extractedTextBuilder.toString().trim().takeUnless { it.isBlank() }
}

private fun extractDivFromHtml(html: String): String? {
  val doc = Jsoup.parse(html)

  // Select the div element
  val divElement = doc.select("div").first() ?: return null

  // Check if the div element was found
  val textNodes = divElement.textNodes()
  val extractedTextBuilder = StringBuilder()
  for (node in textNodes) {
    extractedTextBuilder.append(node.text().trim()).append(" ")
  }
  return extractedTextBuilder.toString().trim().takeUnless { it.isBlank() }
}

private fun extractIconTextFromHtml(html: String): String? {
  val doc = Jsoup.parse(html)
  return doc.body().firstElementChild()?.text()
}
