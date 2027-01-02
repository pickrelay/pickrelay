plugins {
    `java-gradle-plugin`
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
    options.compilerArgs.add("-Xlint:all,-serial")
}

dependencies {
    testImplementation(libs.junit)
}

tasks.test {
    // 시험은 저장소에 있는 진짜 파일(brands/default 등)을 읽는다.
    systemProperty("pickyrelay.repoRoot", rootDir.parentFile.absolutePath)
    inputs.dir(rootDir.parentFile.resolve("brands")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootDir.parentFile.resolve("docs/화면-글.md")).withPathSensitivity(PathSensitivity.NONE)
    // 라이선스 시험은 third_party/의 글과 NOTICE를 읽는다: 그것만 바뀌어도 시험이 다시 돈다.
    inputs.dir(rootDir.parentFile.resolve("third_party")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootDir.parentFile.resolve("NOTICE")).withPathSensitivity(PathSensitivity.NONE)
    // 목록을 만드는 시험은 진짜 레시피(recipes/)를, 서명 시험은 약속의 시험 값을 읽는다.
    inputs.dir(rootDir.parentFile.resolve("recipes")).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(rootDir.parentFile.resolve("contracts/list/signature-vectors.json")).withPathSensitivity(PathSensitivity.NONE)
    // 서버 쪽 해석기에 넣어 둔 목록 사본 둘을, 여기서 만든 목록과 글자 하나까지 견준다.
    inputs.files(
        rootDir.parentFile.resolve("parsers/js/recipe-list.json"),
        rootDir.parentFile.resolve("parsers/python/src/pickyrelay_parser/recipe-list.json"),
    ).withPathSensitivity(PathSensitivity.NONE)
}

gradlePlugin {
    plugins {
        register("pickyrelayBuildLogic") {
            id = "pickyrelay.build-logic"
            implementationClass = "io.github.pickyrelay.buildlogic.BuildLogicPlugin"
        }
    }
}
