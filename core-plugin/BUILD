load("//tools/base/bazel:bazel.bzl", "iml_module")

# managed by go/iml_to_build [unb]
iml_module(
    name = "google-cloud-tools-core-as",
    # do not sort: must match IML order
    srcs = [
        "src",
        "resources",
    ],
    bundle_data = ["//tools/studio/google/cloud/tools/core-plugin/lib:licenses"],
    bundled_deps = [
        "//tools/studio/google/cloud/tools/core-plugin/third_party/gradle-appengine-builder-model:unb.gradle-appengine-builder-model-0.1.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-appengine-v1-rev9-1.22.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-source",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-debugger",
    ],
    iml_files = ["google-cloud-tools-core-as.iml"],
    lint_baseline = "lint_baseline.xml",
    project = "unb",
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    exports = [
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-appengine-v1-rev9-1.22.0",
    ],
    # do not sort: must match IML order
    deps = [
        "//prebuilts/studio/intellij-sdk:studio-sdk",
        "//prebuilts/studio/intellij-sdk:studio-sdk-plugin-git4idea",
        "//tools/adt/idea/.idea/libraries:unb.mockito[test]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/gradle-appengine-builder-model:unb.gradle-appengine-builder-model-0.1.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-appengine-v1-rev9-1.22.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-source",
        "//tools/studio/google/cloud/tools/core-plugin/lib:unb.google-api-services-debugger",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as[module]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit:unb.org.eclipse.jgit-3.3.0.201403021825-r",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit-junit:unb.org.eclipse.jgit.junit-3.0.0.201306101825-r",
        "//tools/adt/idea/.idea/libraries:unb.Guava",
    ],
)
