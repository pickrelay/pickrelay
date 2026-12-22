// 약속(contracts)의 예시가 JSON Schema에 맞는지 보는 시험만 들어 있다. 앱에는 들어가지 않는다.
plugins {
    java
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.json.schema.validator)
    testImplementation(libs.joni)
    testImplementation(libs.re2j)
}

tasks.test {
    // 약속 파일이나 brand.json이 바뀌면 시험을 다시 돌린다.
    inputs.files(fileTree(projectDir) {
        include("**/*.json", "*.md")
        exclude("build/**")
    }).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(fileTree(rootProject.layout.projectDirectory.dir("brands")) {
        include("*/brand.json")
    }).withPathSensitivity(PathSensitivity.RELATIVE)
    // 진짜 레시피(recipes/)도 이 시험이 본다.
    inputs.files(fileTree(rootProject.layout.projectDirectory.dir("recipes")) {
        include("**/*.json")
    }).withPathSensitivity(PathSensitivity.RELATIVE)
    val whyInvalid = layout.buildDirectory.file("reports/why-invalid.tsv")
    outputs.file(whyInvalid)
    doFirst { whyInvalid.get().asFile.delete() }
    testLogging {
        events("failed")
        showExceptions = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.SHORT
    }
}
