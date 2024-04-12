package com.google.gct.login2.ui.onboarding

import com.android.flags.junit.FlagRule
import com.android.tools.adtui.swing.HeadlessDialogRule
import com.android.tools.adtui.swing.createModalDialogAndInteractWithIt
import com.android.tools.idea.flags.StudioFlags
import com.android.tools.idea.testing.ui.flatten
import com.google.common.truth.Truth.assertThat
import com.google.gct.login2.LoginFeature
import com.google.gct.login2.LoginFeatureRule
import com.google.gct.login2.LoginUsersRule
import com.google.gct.login2.TEST_EMAIL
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
import org.jsoup.Jsoup
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain

@RunsInEdt
class GoogleSignInWizardTest {
  private val loginFeatureRule = LoginFeatureRule()
  private val loginUsersRule = LoginUsersRule()

  @get:Rule
  val chain =
    RuleChain.outerRule(FlagRule(StudioFlags.ENABLE_SETTINGS_ACCOUNT_UI, true))
      .around(EdtRule())
      .around(ProjectRule())
      .around(HeadlessDialogRule())
      .around(loginFeatureRule)
      .around(loginUsersRule)!!

  @Test
  fun `check cloud service step contents`() {
    loginFeatureRule.prepareFeatures()
    val wizard = GoogleSignInWizard()

    createModalDialogAndInteractWithIt(dialogTrigger = { wizard.show() }) { dialogWrapper ->
      assertThat(dialogWrapper.title).isEqualTo("Android Studio Sign-in Wizard")

      with(dialogWrapper.contentPanel.flatten()) {
        val labels = filterIsInstance<JLabel>().mapNotNull { it.text }
        assertThat(labels).containsExactly("Sign In", "Choose cloud services")

        val features =
          filterIsInstance<JEditorPane>().mapNotNull {
            val html = it.text
            extractTextFromHtml(html) ?: extractDivFromHtml(html) ?: extractIconTextFromHtml(html)
          }
        assertThat(features)
          .containsExactly(
            "Please choose the services and features you'd like to enable when you sign into Android Studio with your Google account.",
            "test_feature_1",
            "description of test_feature_1",
            "test_feature_2",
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
  }

  private fun LoginFeatureRule.prepareFeatures() {
    FEATURE1.apply {
      onboardingWizardEntry =
        object : LoginFeature.OnboardingWizardEntry {
          override val icon: Icon
            get() = StudioIcons.Common.ANDROID_HEAD

          override val name: String
            get() = this@apply.featureName

          override val description: String
            get() = "description of ${this@apply.featureName}"
        }
    }

    FEATURE2.apply {
      onboardingWizardEntry =
        object : LoginFeature.OnboardingWizardEntry {
          override val icon: Icon
            get() = StudioIcons.Common.ANDROID_HEAD

          override val name: String
            get() = this@apply.featureName

          override val description: String
            get() = "description of ${this@apply.featureName}"
        }
    }

    // Make sure our features are list in [CloudServicesChooserStep] by the predefined order.
    allowedFeaturesList.apply {
      clear()
      addAll(listOf(FEATURE1.name, FEATURE2.name))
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
