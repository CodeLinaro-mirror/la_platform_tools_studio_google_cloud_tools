load("//tools/base/bazel:bazel.bzl", "iml_module")

# managed by go/iml_to_build
iml_module(
    name = "google-login-as",
    # do not sort: must match IML order
    srcs = [
        "resources",
        "src",
    ],
    bundle_data = ["//tools/studio/google/cloud/tools/google-login-plugin/lib:licenses"],
    iml_files = ["google-login-as.iml"],
    lint_baseline = "//tools/base/lint:studio-checks/empty_baseline.xml",
    # do not sort: must match IML order
    test_runtime_deps = [
        "//tools/idea/xml/dom-impl:intellij.xml.dom.impl",
        "//tools/idea/platform/testFramework/extensions:intellij.platform.testExtensions",
        "//tools/idea/images:intellij.platform.images",
    ],
    test_srcs = ["testSrc"],
    test_tags = ["manual"],
    visibility = ["//visibility:public"],
    # do not sort: must match IML order
    exports = [
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/javax-servlet-api:javax.servlet-api-3.0.1",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google-http-client-jackson-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google.gdt.eclipse.login.common",
        "//prebuilts/tools/common/google-api-java-client/1.20.0:google-api-java-client-min-repackaged-1.20.0",
    ],
    # do not sort: must match IML order
    runtime_deps = [
        "//tools/idea/.idea/libraries:delight-rhino-sandbox",
        "//tools/idea/.idea/libraries:rhino",
        "//tools/idea/.idea/libraries:netty-handler-proxy",
        "//tools/idea/platform/usageView:intellij.platform.usageView",
        "//tools/idea/platform/execution-impl:intellij.platform.execution.impl",
        "//tools/idea/platform/inspect:intellij.platform.inspect",
        "//tools/idea/platform/credential-store:intellij.platform.credentialStore",
        "//tools/idea/xml/xml-structure-view-impl:intellij.xml.structureView.impl",
        "//tools/idea/spellchecker:intellij.spellchecker",
        "//tools/idea/platform/lvcs-impl:intellij.platform.lvcs.impl",
        "//tools/idea/platform/testRunner:intellij.platform.testRunner",
        "//tools/idea/platform/statistics/devkit:intellij.platform.statistics.devkit",
        "//tools/idea/platform/workspaceModel/ide:intellij.platform.workspaceModel.ide",
        "//tools/idea/platform/external-system-impl:intellij.platform.externalSystem.impl",
        "//tools/idea/platform/built-in-server:intellij.platform.builtInServer.impl",
        "//tools/idea/platform/tasks-platform-impl:intellij.platform.tasks.impl",
        "//tools/idea/platform/diagnostic:intellij.platform.diagnostic",
        "//tools/idea/.idea/libraries:error-prone-annotations",
        "//tools/idea/.idea/libraries:javax.activation",
        "//tools/idea/.idea/libraries:jaxb-api",
        "//tools/idea/.idea/libraries:jaxb-runtime",
        "//tools/idea/.idea/libraries:javax.annotation-api",
        "//tools/idea/.idea/libraries:org.codehaus.groovy_groovy-jsr223",
        "//tools/idea/.idea/libraries:org.codehaus.groovy_groovy-json",
        "//tools/idea/.idea/libraries:org.codehaus.groovy_groovy-templates",
        "//tools/idea/.idea/libraries:org.codehaus.groovy_groovy-xml",
    ],
    # do not sort: must match IML order
    deps = [
        "//tools/idea/java/openapi:intellij.java[module]",
        "//tools/idea/platform/platform-impl:intellij.platform.ide.impl[module]",
        "//tools/idea/.idea/libraries:Guava",
        "//tools/idea/.idea/libraries:jcip",
        "//tools/idea/.idea/libraries:JUnit3[test]",
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/jackson-core-asl:jackson-core-asl-1.9.11",
        "//tools/studio/google/cloud/tools/google-login-plugin/third_party/javax-servlet-api:javax.servlet-api-3.0.1",
        "//tools/idea/.idea/libraries:mockito[test]",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google-api-services-oauth2-v2-rev70-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google-gct-login-context-pg",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google-http-client-jackson-1.18.0-rc",
        "//tools/studio/google/cloud/tools/google-login-plugin/lib:google.gdt.eclipse.login.common",
        "//prebuilts/tools/common/google-api-java-client/1.20.0:google-api-java-client-min-repackaged-1.20.0",
        "//tools/idea/.idea/libraries:http-client",
        "//prebuilts/tools/common/m2/repository/junit/junit/4.12:jar[test]",
        "//tools/idea/.idea/libraries:gson",
    ],
)

# managed by go/iml_to_build [unb]
iml_module(
    name = "unb.google-login-as",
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
    tags = [
        "manual",
        "unb",
    ],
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
