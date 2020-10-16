load("//tools/base/bazel:bazel.bzl", "iml_module")

# managed by go/iml_to_build [unb]
iml_module(
    name = "google-cloud-tools-as",
    # do not sort: must match IML order
    srcs = [
        "src",
        "resources",
    ],
    bundle_data = [
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:licenses",
    ] + glob([
        "resources/clientTemplates/**",
        "resources/templates/**",
    ]),
    bundled_deps = [
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.gradle-appengine-builder-model-0.1.0",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.samplesindex-v1-1.0-SNAPSHOT",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.google-api-services-source",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.google-api-services-debugger",
    ],
    iml_files = ["google-cloud-tools-as.iml"],
    lint_baseline = "lint_baseline.xml",
    project = "unb",
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    deps = [
        "//prebuilts/studio/intellij-sdk:studio-sdk",
        "//prebuilts/studio/intellij-sdk:studio-sdk-plugin-Kotlin",
        "//prebuilts/studio/intellij-sdk:studio-sdk-plugin-gradle",
        "//prebuilts/studio/intellij-sdk:studio-sdk-plugin-Groovy",
        "//prebuilts/studio/intellij-sdk:studio-sdk-plugin-git4idea",
        "//tools/adt/idea/android:intellij.android.core[module]",
        "//tools/adt/idea/android-test-framework:intellij.android.testFramework[module, test]",
        "//tools/adt/idea/.idea/libraries:unb.mockito[test]",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.gradle-appengine-builder-model-0.1.0",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.samplesindex-v1-1.0-SNAPSHOT",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.google-api-services-source",
        "//tools/studio/google/cloud/tools/android-studio-plugin/lib:unb.google-api-services-debugger",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as[module]",
        "//tools/studio/google/cloud/tools/core-plugin:google-cloud-tools-core-as[module]",
        "//tools/adt/idea/observable:intellij.android.observable[module]",
        "//tools/adt/idea/adt-ui:intellij.android.adt.ui[module]",
        "//tools/adt/idea/wizard:intellij.android.wizard[module]",
        "//tools/adt/idea/wizard-model:intellij.android.wizard.model[module]",
        "//tools/adt/idea/observable-ui:intellij.android.observable.ui[module]",
        "//tools/adt/idea/.idea/libraries:unb.protobuf",
        "//tools/adt/idea/.idea/libraries:unb.studio-analytics-proto",
        "//tools/analytics-library/tracker:analytics-tracker[module]",
    ],
)
