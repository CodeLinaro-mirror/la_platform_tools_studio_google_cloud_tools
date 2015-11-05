/*
 * Copyright (C) 2014 The Android Open Source Project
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
package com.google.gct.idea.samples;

import com.android.tools.idea.ui.properties.BindingsManager;
import com.android.tools.idea.ui.properties.InvalidationListener;
import com.android.tools.idea.ui.properties.ListenerManager;
import com.android.tools.idea.ui.properties.ObservableValue;
import com.android.tools.idea.ui.properties.core.ObservableBool;
import com.android.tools.idea.ui.properties.core.OptionalProperty;
import com.android.tools.idea.ui.properties.core.OptionalValueProperty;
import com.android.tools.idea.ui.properties.core.StringProperty;
import com.android.tools.idea.ui.properties.expressions.object.FromOptionalExpression;
import com.android.tools.idea.ui.properties.swing.TextProperty;
import com.android.tools.idea.ui.wizard.StudioWizardStepPanel;
import com.android.tools.idea.wizard.model.ModelWizard;
import com.android.tools.idea.wizard.model.ModelWizardStep;
import com.android.utils.HtmlBuilder;
import com.appspot.gsamplesindex.samplesindex.model.Sample;
import com.appspot.gsamplesindex.samplesindex.model.SampleCollection;
import com.google.common.base.Optional;
import com.google.common.base.Strings;
import com.google.common.collect.Lists;
import com.google.gct.idea.util.GctBundle;
import com.intellij.openapi.util.text.StringUtil;
import com.intellij.ui.HyperlinkLabel;
import com.intellij.ui.SearchTextField;
import com.intellij.ui.components.JBLabel;
import com.intellij.ui.components.JBScrollPane;
import com.intellij.ui.treeStructure.Tree;
import com.intellij.util.Consumer;
import com.intellij.util.NotNullProducer;
import com.intellij.util.ui.UIUtil;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.event.TreeSelectionEvent;
import javax.swing.event.TreeSelectionListener;
import java.util.Collection;

/**
 * SampleBrowserStep is the first page in the Sample Import wizard that allows the user to select a sample to import
 */
public class SampleBrowserStep extends ModelWizardStep<SampleModel> {

  private final SampleCollection mySampleList;
  private final SampleSetupStep mySampleSetupStep;
  private final StudioWizardStepPanel myStudioPanel;
  private final BindingsManager myBindings = new BindingsManager();
  private final ListenerManager myListeners = new ListenerManager();
  private final OptionalProperty<Sample> mySample = new OptionalValueProperty<Sample>();

  private Tree mySampleTree;
  private SampleImportTreeManager mySampleTreeManager;
  private JPanel myPanel;
  private HyperlinkLabel myUrlField;
  private JBLabel myDescriptionLabel;
  private SearchTextField mySearchBox;
  private JPanel myDescriptionPanel;
  private SamplePreviewPanel mySamplePreviewPanel;
  private JBScrollPane mySamplePreviewScrollPanel;

  public SampleBrowserStep(@NotNull SampleModel model, @NotNull SampleCollection sampleList) {
    super(model, GctBundle.message("sample.browser.title"));
    mySampleList = sampleList;
    mySampleTreeManager = new SampleImportTreeManager(mySampleTree, mySampleList);

    myStudioPanel =
      new StudioWizardStepPanel(this, myPanel, GctBundle.message("sample.browser.description"));

    mySampleSetupStep = new SampleSetupStep(model);
  }

  @NotNull
  @Override
  protected JComponent getComponent() {
    return myStudioPanel;
  }

  @Override
  public JComponent getPreferredFocusComponent() {
    return mySearchBox;
  }

  @NotNull
  @Override
  protected Collection<? extends ModelWizardStep> createDependentSteps() {
    return Lists.newArrayList(mySampleSetupStep);
  }

  @Override
  protected void onWizardStarting(@NotNull ModelWizard.Facade wizard) {
    mySample.setNullableValue(mySampleTreeManager.getSelectedSample());
    mySampleTree.addTreeSelectionListener(new TreeSelectionListener() {
      @Override
      public void valueChanged(TreeSelectionEvent e) {
        mySample.setNullableValue(mySampleTreeManager.getSelectedSample());
      }
    });

    myUrlField.setOpaque(false);
    myDescriptionPanel.setBackground(UIUtil.getTextFieldBackground());
    // for better mouse wheel scrolling
    mySamplePreviewScrollPanel.getVerticalScrollBar().setUnitIncrement(16);

    myListeners.listenAndFire(mySample, new InvalidationListener() {
      @Override
      protected void onInvalidated(@NotNull ObservableValue<?> sender) {
        mySamplePreviewPanel.setSample(mySample.getValueOrNull());
      }
    });

    myListeners.listenAndFire(mySample, new Consumer<Optional<Sample>>() {
      @Override
      public void consume(Optional<Sample> sampleOpt) {
        StringBuilder urlBuilder = new StringBuilder();
        if (sampleOpt.isPresent()) {
          Sample sample = sampleOpt.get();
          String cloneUrl = sample.getCloneUrl();
          String path = sample.getPath();
          urlBuilder.append(cloneUrl);
          if (!Strings.isNullOrEmpty(path)) {
            urlBuilder.append(cloneUrl.endsWith("/") ? "" : "/");
            urlBuilder.append("tree/master/");
            urlBuilder.append(SampleModel.trimSlashes(path));
          }
        }

        String url = urlBuilder.toString();
        myUrlField.setHyperlinkText(url);
        myUrlField.setHyperlinkText(!url.isEmpty() ? GctBundle.message("sample.browse.source") : "");
        mySampleSetupStep.setUrl(url);
      }
    });

    StringProperty descriptionText = new TextProperty(myDescriptionLabel);
    myBindings.bind(descriptionText, new FromOptionalExpression<Sample, String>("", mySample) {
      @NotNull
      @Override
      protected String transform(@NotNull Sample sample) {
        HtmlBuilder description = new HtmlBuilder();
        description.openHtmlBody();
        if (sample.getDescription() != null) {
          description.addHtml(sample.getDescription());
        }
        else {
          description.add(GctBundle.message("sample.browser.no.description"));
        }
        description.newlineIfNecessary().newline();
        description.add("Tags: ");
        description.add(StringUtil.join(sample.getCategories(), ","));
        description.newlineIfNecessary().newline();
        description.closeHtmlBody();

        return description.getHtml();
      }
    });

    TextProperty searchValue = new TextProperty(mySearchBox.getTextEditor());
    myListeners.listenAndFire(searchValue, new Consumer<String>() {
      @Override
      public void consume(String keyword) {
        mySampleTreeManager.filterTree(keyword);
      }
    });

    myStudioPanel.registerErrorValidator(mySample, new NotNullProducer<String>() {
      @NotNull
      @Override
      public String produce() {
        return (!mySample.get().isPresent() ? GctBundle.message("sample.browser.please.select") : "");
      }
    });
  }

  @NotNull
  @Override
  protected ObservableBool canProceed() {
    return myStudioPanel.hasErrors().not();
  }

  @Override
  protected void onProceeding() {
    getModel().setSample(mySample.getValue());
  }

  @Override
  public void dispose() {
    myListeners.releaseAll();
    myBindings.releaseAll();
  }
}
