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
    # do not sort: must match IML order
    test_deps = [
        "//tools/adt/idea/.idea/libraries:junit4",
        "//tools/adt/idea/as-driver:as-driver.utils",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as",
        "@intellij//:intellij-sdk",
        "//tools/adt/idea/.idea/libraries:truth",
        "//tools/adt/idea/.idea/libraries:google-api-client",
    ],
    test_srcs = ["testSrc"],
    visibility = ["//visibility:public"],
)
