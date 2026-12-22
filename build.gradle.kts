plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// ./gradlew check 한 번으로 빌드 도구(build-logic)의 시험까지 돈다.
tasks.register("check") {
    group = "verification"
    description = "Runs the tests of the build logic too."
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
