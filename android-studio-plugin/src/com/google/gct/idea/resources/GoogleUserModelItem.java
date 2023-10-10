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
package com.google.gct.idea.resources;

import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.services.cloudresourcemanager.v3.CloudResourceManager;
import com.google.api.services.cloudresourcemanager.v3.model.SearchProjectsResponse;
import com.google.common.base.Strings;
import com.google.api.services.cloudresourcemanager.v3.model.Project;
import com.google.gct.login.CredentialedUser;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.diagnostic.Logger;
import org.jetbrains.annotations.NotNull;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.awt.*;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.List;

/**
 * This model item represents a {@link com.google.gct.login.GoogleLogin} credentialed user
 * in the treeview of the project selector.
 */
class GoogleUserModelItem extends DefaultMutableTreeNode {
  private static final Logger LOG = Logger.getInstance(GoogleUserModelItem.class);
  private static final String PROJECT_DELETE_REQUESTED = "DELETE_REQUESTED";

  private final CredentialedUser myUser;
  private final DefaultTreeModel myTreeModel;
  private volatile boolean myIsSynchronizing;
  private volatile boolean myNeedsSynchronizing;

  GoogleUserModelItem(@NotNull CredentialedUser user, @NotNull DefaultTreeModel treeModel) {
    myUser = user;
    myTreeModel = treeModel;
    setNeedsSynchronizing();
  }

  public CredentialedUser getCredentialedUser() {
    return myUser;
  }

  public Image getImage() {
    return myUser.getPicture();
  }

  public String getName() {
    return myUser.getName();
  }

  public String getEmail() {
    return myUser.email;
  }

  // This method "dirties" the node, indicating that it needs another call to elysium to get its projects.
  // The call may not happen immediately if the google login is collapsed in the tree view.
  public void setNeedsSynchronizing() {
    myNeedsSynchronizing = true;

    removeAllChildren();
    add(new ResourceLoadingModelItem());
    myTreeModel.reload(this);
  }

  /*
   * This method kicks off synchronization of this user asynchronously.
   * If synchronization is already in progress, this call is ignored.
   */
  public void synchronize() {
    if (!myNeedsSynchronizing || myIsSynchronizing) {
      return;
    }
    myIsSynchronizing = true;

    ApplicationManager.getApplication().executeOnPooledThread(new Runnable() {
      @Override
      public void run() {
        try {
          loadUserProjects(myUser);
          myNeedsSynchronizing = false;
        }
        finally {
          myIsSynchronizing = false;
        }
      }
    });
  }

  public boolean isSynchronizing() {
    return myIsSynchronizing;
  }

  // If an error occurs during the elysium call, we load a model that shows the error.
  private void loadErrorState(@NotNull final Exception ex) {
    SwingUtilities.invokeLater(new Runnable() {
      @Override
      public void run() {
        GoogleUserModelItem.this.removeAllChildren();
        GoogleUserModelItem.this.add(new ResourceErrorModelItem("Error: " + ex.toString()));
        myTreeModel.reload(GoogleUserModelItem.this);
      }
    });
  }

  private void loadUserProjects(CredentialedUser user) {
    final List<DefaultMutableTreeNode> result = new ArrayList<DefaultMutableTreeNode>();

    CloudResourceManager cloudResourceManagerClient =
      new CloudResourceManager.Builder(new NetHttpTransport(), new GsonFactory(),
                                    user.credential).setApplicationName("Android Studio")
        .build();

    try {
      String pageToken = null;
      do {
        SearchProjectsResponse response = cloudResourceManagerClient.projects().search()
          .setPageSize(2000)
          .setPageToken(pageToken)
          .execute();
        if (response != null && response.getProjects() != null) {
          pageToken = response.getNextPageToken();
          for (Project pantheonProject : response.getProjects()) {
            if (!Strings.isNullOrEmpty(pantheonProject.getProjectId())
                // Ignore any projects scheduled for deletion.
                && Strings.isNullOrEmpty(pantheonProject.getDeleteTime())) {
              result.add(new ResourceProjectModelItem(pantheonProject));
            }
          }
        }
      } while (pageToken != null);
    }
    catch (Exception e) {
      LOG.error("Exception loading projects for " + myUser.getName(), e);
      loadErrorState(e);
      return;
    }

    result.add(new ResourceNewProjectModelItem());

    try {
      // We invoke back to the UI thread to update the model and treeview.
      SwingUtilities.invokeAndWait(new Runnable() {
        @Override
        public void run() {
          GoogleUserModelItem.this.removeAllChildren();

          for (DefaultMutableTreeNode item : result) {
            GoogleUserModelItem.this.add(item);
          }

          myTreeModel.reload(GoogleUserModelItem.this);
        }
      });
    }
    catch (InterruptedException ex) {
      LOG.error("InterruptedException loading projects for " + myUser.getName(), ex);
      loadErrorState(ex);
      Thread.currentThread().interrupt();
    }
    catch (InvocationTargetException ex) {
      LOG.error("InvocationTargetException loading projects for " + myUser.getName(), ex);
      loadErrorState(ex);
    }
  }
}
