load("//tools/base/bazel:bazel.bzl", "iml_module", "iml_test")

iml_test(
    name = "LoginE2ETest",
    timeout = "long",
    module = ":google-login-as-integration",
    tags_linux = ["block-network"],
    tags_windows = ["block-network"],
    test_class = "com.google.gct.login2.LoginE2ETest",
)

# managed by go/iml_to_build
iml_module(
    name = "google-login-as-integration",
    enable_tests = False,
    iml_files = ["google-login-as-integration.iml"],
    test_srcs = ["testSrc"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    deps = [
        "//tools/adt/idea/.idea/libraries:junit4[test]",
        "//tools/adt/idea/as-driver:as-driver.utils[module, test]",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as[module, test]",
        "@intellij//:intellij-sdk[test]",
        "//tools/adt/idea/.idea/libraries:truth[test]",
        "//tools/adt/idea/.idea/libraries:google-api-client[test]",
    ],
)
