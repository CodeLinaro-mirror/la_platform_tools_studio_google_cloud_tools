load("//tools/base/bazel:bazel.bzl", "iml_module")

iml_module(
    name = "google-cloud-tools-core-as",
    # do not sort: must match IML order
    srcs = [
        "src",
        "resources",
    ],
    bundle_data = ["//tools/studio/google/cloud/tools/core-plugin/lib:licenses"],
    iml_files = ["google-cloud-tools-core-as.iml"],
    tags = ["managed"],
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    exports = [
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-appengine-v1-rev9-1.22.0",
    ],
    # do not sort: must match IML order
    runtime_deps = [
        "//tools/idea/platform/credential-store",
        "//tools/idea/json",
        "//tools/idea/xml/relaxng",
        "//tools/idea/java/compiler/instrumentation-util-8",
        "//tools/idea/plugins/IntelliLang/intellilang-jps-plugin",
    ],
    # do not sort: must match IML order
    deps = [
        "//tools/idea/java/openapi[module]",
        "//tools/idea/platform/platform-api[module]",
        "//tools/idea/platform/util[module]",
        "//tools/idea/platform/lang-api[module]",
        "//tools/idea/java/debugger/openapi:debugger-openapi[module]",
        "//tools/idea:jps-builders_and_others[module]",
        "//tools/idea/xml/dom-openapi[module]",
        "//tools/idea:java-impl[module]",
        "//tools/idea/xml/impl:xml[module]",
        "//tools/idea/platform/external-system-impl[module]",
        "//tools/idea/platform/external-system-api[module]",
        "//tools/idea/plugins/gradle[module]",
        "//tools/idea/plugins/groovy:jetgroovy[module]",
        "//tools/idea/.idea/libraries:mockito[test]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/gradle-appengine-builder-model:gradle-appengine-builder-model-0.1.0",
        "//tools/idea/platform/bootstrap[module]",
        "//tools/idea/java/execution/openapi:execution-openapi[module]",
        "//tools/idea/java/execution/impl:execution-impl[module]",
        "//tools/idea/platform/testFramework[module, test]",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-cloudresourcemanager-v1beta1-rev12-1.21.0",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-appengine-v1-rev9-1.22.0",
        "//tools/idea/plugins/git4idea[module]",
        "//tools/idea/platform/vcs-impl[module]",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-source",
        "//tools/idea/platform/xdebugger-impl[module]",
        "//tools/studio/google/cloud/tools/core-plugin/lib:google-api-services-debugger",
        "//tools/studio/google/cloud/tools/google-login-plugin:google-login-as[module]",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit:org.eclipse.jgit-3.3.0.201403021825-r",
        "//tools/studio/google/cloud/tools/core-plugin/third_party/org-eclipse-jgit-junit:org.eclipse.jgit.junit-3.0.0.201306101825-r",
        "//tools/idea/.idea/libraries:Guava",
    ],
)
