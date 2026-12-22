// 빌드할 때 쓰는 작은 도구들 — 아이콘 옮기기, 화면 글 만들기, 권한 검사.
// 자바로 쓴다: Gradle에 든 코틀린과 앱의 코틀린 판이 달라 생기는 문제를 피하고, 새로 받는 것도 없다.
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "build-logic"
