load("//tools/base/bazel:bazel.bzl", "iml_module")

# managed by go/iml_to_build [unb]
iml_module(
    name = "google-login-as",
    # do not sort: must match IML order
    srcs = [
        "resources",
        "src",
    ],
    bundle_data = ["//tools/studio/google/cloud/tools/google-login-plugin/lib:licenses"],
    bundled_deps = [
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/jackson-core-asl:unb.jackson-core-asl-1.9.11",
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/javax-servlet-api:unb.javax.servlet-api-3.0.1",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-api-services-oauth2-v2-rev70-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-gct-login-context-pg",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-http-client-jackson-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google.gdt.eclipse.login.common",
        "//prebuilts/tools/common/google-api-java-client/1.20.0:unb.google-api-java-client",
    ],
    iml_files = ["google-login-as.iml"],
    lint_baseline = "//tools/base/lint:studio-checks/empty_baseline.xml",
    project = "unb",
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    exports = [
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/javax-servlet-api:unb.javax.servlet-api-3.0.1",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-http-client-jackson-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google.gdt.eclipse.login.common",
        "//prebuilts/tools/common/google-api-java-client/1.20.0:unb.google-api-java-client",
    ],
    # do not sort: must match IML order
    deps = [
        "//prebuilts/studio/intellij-sdk:studio-sdk",
        "//tools/adt/idea/.idea/libraries:unb.Guava",
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/jackson-core-asl:unb.jackson-core-asl-1.9.11",
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/javax-servlet-api:unb.javax.servlet-api-3.0.1",
        "//tools/adt/idea/.idea/libraries:unb.mockito[test]",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-api-services-oauth2-v2-rev70-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-gct-login-context-pg",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google-http-client-jackson-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:unb.google.gdt.eclipse.login.common",
        "//prebuilts/tools/common/google-api-java-client/1.20.0:unb.google-api-java-client",
        "//prebuilts/tools/common/m2/repository/junit/junit/4.12:unb.junit-4.12[test]",
    ],
)
