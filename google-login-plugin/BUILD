load("//tools/base/bazel:bazel.bzl", "iml_module")

# managed by go/iml_to_build
iml_module(
    name = "google-login-as",
    # do not sort: must match IML order
    srcs = ["src"],
    iml_files = ["google-login-as.iml"],
    kotlin_use_compose = True,
    lint_baseline = "//tools/base/lint:studio-checks/empty_baseline.xml",
    resources = ["resources"],
    test_class = "com.android.tools.idea.AndroidCommonTestSuite",
    test_data = glob(["testData/**"]),
    # do not sort: must match IML order
    test_deps = [
        "//tools/adt/idea/.idea/libraries:junit4",
        "//tools/adt/idea/.idea/libraries:mockito",
        "//tools/adt/idea/android-common:intellij.android.common.tests",
        "//tools/adt/idea/.idea/libraries:truth",
        "//tools/analytics-library/testing:android.sdktools.analytics-testing",
        "//tools/base/testutils:studio.android.sdktools.testutils",
        "@intellij//:test-framework",
        "//tools/base/studio-grpc-testutils:studio.studio-grpc-testutils",
        "//tools/adt/idea/.idea/libraries:jetbrains.kotlinx.coroutines.test",
        "//tools/adt/idea/adt-testutils:intellij.android.adt.testutils",
        "//tools/adt/idea/.idea/libraries:mockito-kotlin",
        "//tools/adt/idea/artwork-compose:intellij.android.artwork-compose",
        "//tools/adt/idea/adt-ui-compose:intellij.android.adt.ui.compose.tests",
    ],
    test_srcs = ["testSrc"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    exports = [
        "//prebuilts/tools/common/m2:javax-servlet",
        "//prebuilts/tools/common/m2:oauth2",
        "//tools/adt/idea/.idea/libraries:google-api-client",
    ],
    # do not sort: must match IML order
    deps = [
        "@intellij//:intellij-sdk",
        "@intellij//:com.intellij.java",
        "//prebuilts/tools/common/m2:javax-servlet",
        "//prebuilts/tools/common/m2:jsr305-2.0.1",
        "//prebuilts/tools/common/m2:oauth2",
        "//tools/adt/idea/.idea/libraries:jetty",
        "//tools/base/flags:studio.android.sdktools.flags",
        "//tools/adt/idea/android-common:intellij.android.common",
        "//tools/adt/idea/.idea/libraries:studio-grpc",
        "//tools/adt/idea/.idea/libraries:studio-analytics-proto",
        "//tools/analytics-library/tracker:analytics-tracker",
        "//tools/adt/idea/.idea/libraries:google-api-client",
        "//tools/adt/idea/adt-ui:intellij.android.adt.ui",
        "//tools/adt/idea/artwork:intellij.android.artwork",
        "//tools/adt/idea/wizard-model:intellij.android.wizard.model",
        "//tools/adt/idea/wizard:intellij.android.wizard",
        "//tools/adt/idea/observable:intellij.android.observable",
        "//tools/adt/idea/observable-ui:intellij.android.observable.ui",
        "@intellij//:intellij.libraries.grpc",
        "//tools/adt/idea/adt-ui-compose:intellij.android.adt.ui.compose",
    ],
)
