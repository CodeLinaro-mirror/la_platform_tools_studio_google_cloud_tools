load("//tools/base/bazel:bazel.bzl", "iml_module")

iml_module(
    name = "google-cloud-tools-core-as",
    # do not sort: must match IML order
    srcs = [
        "src",
        "resources",
    ],
    tags = ["managed"],
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    deps = [
        "//tools:idea.openapi[module]",
        "//tools:idea.platform-api[module]",
        "//tools:idea.util[module]",
        "//tools:idea.lang-api[module]",
        "//tools:idea.debugger-openapi[module]",
        "//tools:idea.compiler-impl_and_others[module]",
        "//tools:idea.platform-impl_and_others[module]",
        "//tools:idea.java-impl[module]",
        "//tools:idea.external-system-api[module]",
        "//tools:idea.gradle[module]",
        "//tools:idea.jetgroovy[module]",
        "//tools/idea/.idea/libraries:mockito[test]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/gradle-appengine-builder-model:gradle-appengine-builder-model-0.1.0",
        "//tools:idea.bootstrap[module]",
        "//tools:idea.execution-openapi[module]",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/idea/.idea/libraries:google-api-java-client",
        "//tools/idea/plugins/git4idea:idea.git4idea[module]",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-source",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-debugger",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as[module]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit:org.eclipse.jgit-3.3.0.201403021825-r",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit-junit:org.eclipse.jgit.junit-3.0.0.201306101825-r",
    ],
)
