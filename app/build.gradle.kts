import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HostTestBuilder
import io.github.pickrelay.buildlogic.Brand
import io.github.pickrelay.buildlogic.CopyLicenseTextsTask
import io.github.pickrelay.buildlogic.GenerateBrandResourcesTask
import io.github.pickrelay.buildlogic.GenerateScreenTextsTask
import io.github.pickrelay.buildlogic.VerifyManifestTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    id("pickrelay.build-logic")
}

// 빌드는 두 축이다 — 판(direct · play) × 브랜드(brands/<id>/brand.json이 있는 폴더마다 하나).
// 공식 앱은 brands/default. 전용 앱은 brands/ 아래에 폴더를 더하면 된다(docs/구상.md §14).
val brands = Brand.discover(rootProject.layout.projectDirectory.dir("brands").asFile)

// 문자 권한 — 직접 설치판에만 있고 플레이판에는 하나도 없어야 한다(docs/구상.md §7-1).
val smsPermissions = setOf(
    "android.permission.READ_SMS",
    "android.permission.RECEIVE_SMS",
    "android.permission.RECEIVE_MMS",
)

// 플레이판에 있으면 안 되는 권한. 문자 · 통화 기록 묶음 전체와, 플레이판에서 쓰지 않기로 한 둘
// (docs/이어서-개발하기.md §6).
val forbiddenInPlay = smsPermissions + setOf(
    "android.permission.SEND_SMS",
    "android.permission.WRITE_SMS",
    "android.permission.RECEIVE_WAP_PUSH",
    "android.permission.READ_CALL_LOG",
    "android.permission.WRITE_CALL_LOG",
    "android.permission.PROCESS_OUTGOING_CALLS",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
)

// 어느 판에도 없어야 하는 권한. 앱은 문자를 읽기만 하고, 연락처는 보지 않는다.
// 접근성 권한은 검사 작업이 늘 따로 막는다.
val forbiddenEverywhere = setOf(
    "android.permission.SEND_SMS",
    "android.permission.WRITE_SMS",
    "android.permission.READ_CONTACTS",
    "android.permission.WRITE_CONTACTS",
    "android.permission.GET_ACCOUNTS",
)

android {
    namespace = "io.github.pickrelay"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    flavorDimensions += listOf("edition", "brand")
    productFlavors {
        // fgsSubtype: 늘 도는 서비스가 하는 일을 적은 글(매니페스트의 PROPERTY_SPECIAL_USE_FGS_SUBTYPE). 플레이 심사에서 읽힌다.
        // 플레이판은 문자를 읽지 않으므로 문자를 적지 않는다(검사: VerifyManifestTask).
        create("direct") {
            dimension = "edition"
            buildConfigField("String", "EDITION", "\"direct\"")
            manifestPlaceholders["fgsSubtype"] = "Forwards the texts and app notifications the user picked to the user's own " +
                "server as they arrive, and keeps the ones it could not send yet until the server takes them."
        }
        create("play") {
            dimension = "edition"
            buildConfigField("String", "EDITION", "\"play\"")
            manifestPlaceholders["fgsSubtype"] = "Forwards the app notifications the user picked to the user's own server as " +
                "they arrive, and keeps the ones it could not send yet until the server takes them."
        }
        brands.keys.forEach { brandId ->
            create(brandId) {
                dimension = "brand"
            }
        }
    }

    buildTypes {
        release {
            // 줄이기 · 서명은 앱을 내놓는 단계에서 정한다. 서명 키는 저장소 밖에 둔다.
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // 앱이 글을 가진 언어만 넣는다. 언어를 더하면 res/xml/locales_config.xml과 함께 여기에도 적는다.
    androidResources {
        localeFilters += listOf("en", "ko")
    }

    // 앱 안(설정)에서 언어를 바꿀 수 있다. 플레이에 올리는 묶음(AAB)이 폰의 언어만 깔면
    // 바꾼 언어의 글이 없어서, 모든 언어를 함께 깐다(구글 Play 라이브러리 없이 하는 길).
    bundle {
        language {
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // 구글 열쇠로 잠근 의존성 목록을 앱에 넣지 않는다 — F-Droid에서 같은 앱을 다시 빌드할 수 있어야 한다.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { test ->
                // 화면을 진짜처럼 그려서 사진으로 남긴다. 사진은 build/ 아래에만 둔다.
                test.systemProperty("robolectric.graphicsMode", "NATIVE")
                test.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                test.systemProperty("pickrelay.shots.dir", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
                // -Ppickrelay.shots=Main,Home 처럼 적으면 이름에 그 낱말이 든 화면만 찍는다.
                test.systemProperty("pickrelay.shots.only", providers.gradleProperty("pickrelay.shots").getOrElse(""))
                // -Ppickrelay.sets=1 이면 모든 화면을 영어 · 어두운 화면 · 큰 글씨로도 찍는다(시안에 없는 모습).
                test.systemProperty("pickrelay.shots.sets", providers.gradleProperty("pickrelay.sets").getOrElse(""))
                // 모든 화면을 살펴본 결과(잘린 글 · 겹친 글 · 작은 누르는 자리)를 적어 두는 곳.
                test.systemProperty("pickrelay.reports.dir", layout.buildDirectory.dir("reports/screens").get().asFile.absolutePath)
                test.maxHeapSize = "2g"
                // 자바 17(ARM 맥)의 C1 번역기가 컴포즈의 큰 함수 하나를 번역하다가 통째로 멈춘다
                // ("Field too big for insn"). 시험이 길어지면 늘 일어나서, 그 함수 하나만 번역하지 않게 한다.
                test.jvmArgs(
                    "-XX:CompileCommand=quiet",
                    "-XX:CompileCommand=exclude,androidx.compose.runtime.Recomposer\$runRecomposeAndApplyChanges\$2::invokeSuspend\$lambda\$2",
                )
            }
        }
    }

    lint {
        // 판 번호는 일부러 고정해 둔다(다시 빌드해도 같은 앱). 새 판으로 올리는 일은 따로 한다.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

androidComponents {
    // 브랜드가 패키지 이름을 적지 않은 판은 만들지 않는다(문자를 읽는 전용 앱에는 플레이판이 없다).
    beforeVariants { builder ->
        val edition = builder.productFlavors.first { it.first == "edition" }.second
        val brand = brands.getValue(builder.productFlavors.first { it.first == "brand" }.second)
        if (!brand.hasEdition(edition)) {
            builder.enable = false
        }
        // 단위 시험은 debug 판에서만 돌린다. 같은 코드를 release로 한 번 더 돌리지 않고,
        // 시험이 쓰는 화면 목록(src/debug/)도 debug 판에만 있다.
        if (builder.buildType != "debug") {
            builder.hostTests[HostTestBuilder.UNIT_TEST_TYPE]?.enable = false
        }
    }
    onVariants { variant ->
        val edition = variant.productFlavors.first { it.first == "edition" }.second
        val brand = brands.getValue(variant.productFlavors.first { it.first == "brand" }.second)
        val taskSuffix = variant.name.replaceFirstChar { it.uppercase() }

        // 패키지 이름은 brand.json이 정한다.
        variant.applicationId.set(brand.applicationId(edition))

        // 앱 이름 · 아이콘은 brands/<id>/에서 만든다. 손으로 고치는 파일이 아니다.
        val brandResources = tasks.register<GenerateBrandResourcesTask>("generate${taskSuffix}BrandResources") {
            brandJson.set(brand.jsonFile)
            iconDir.set(brand.iconDir)
        }
        variant.sources.res?.addGeneratedSourceDirectory(brandResources, GenerateBrandResourcesTask::getResDir)
        variant.sources.assets?.addGeneratedSourceDirectory(brandResources, GenerateBrandResourcesTask::getAssetsDir)

        // 화면의 글은 문서의 표(docs/화면-글.md)에서 만든다. 손으로 옮겨 적지 않는다.
        val screenTexts = tasks.register<GenerateScreenTextsTask>("generate${taskSuffix}ScreenTexts") {
            textsFile.set(rootProject.layout.projectDirectory.file("docs/화면-글.md"))
            this.edition.set(edition)
        }
        variant.sources.res?.addGeneratedSourceDirectory(screenTexts, GenerateScreenTextsTask::getResDir)
        variant.sources.assets?.addGeneratedSourceDirectory(screenTexts, GenerateScreenTextsTask::getAssetsDir)

        // 정보 화면(50)이 보여 주는 라이선스 전문과, 앱에 함께 들어가는 남의 것의 고지(NOTICE). 저장소에 있는 파일을 그대로 넣는다.
        // re2j는 jar에 라이선스 파일이 없고, 공개 접미사 목록은 OkHttp가 넣는다(고지 글은 CopyLicenseTextsTask에 있다).
        val licenseTexts = tasks.register<CopyLicenseTextsTask>("copy${taskSuffix}LicenseTexts") {
            apacheLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
            fontLicense.set(rootProject.layout.projectDirectory.file("third_party/ibm-plex/LICENSE.txt"))
            re2jLicense.set(rootProject.layout.projectDirectory.file("third_party/re2j/LICENSE"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(licenseTexts, CopyLicenseTextsTask::getAssetsDir)

        // 합쳐진 매니페스트(라이브러리가 넣은 것까지)를 앱으로 묶기 전에 검사한다.
        // 검사를 지나간 매니페스트만 다음 단계로 가므로, 규칙을 어긴 앱은 만들어지지 않는다.
        val verifyManifest = tasks.register<VerifyManifestTask>("verify${taskSuffix}Manifest") {
            variantName.set(variant.name)
            forbiddenPermissions.set(if (edition == "play") forbiddenInPlay + forbiddenEverywhere else forbiddenEverywhere)
            requiredPermissions.set(if (edition == "direct") smsPermissions else emptySet())
            readsTexts.set(edition == "direct")
            report.set(layout.buildDirectory.file("reports/manifest-permissions/${variant.name}.txt"))
        }
        variant.artifacts.use(verifyManifest)
            .wiredWithFiles(VerifyManifestTask::getMergedManifest, VerifyManifestTask::getVerifiedManifest)
            .toTransform(SingleArtifact.MERGED_MANIFEST)
        tasks.named("check") { dependsOn(verifyManifest) }

        // lint는 그냥 두면 한 판만 본다. 두 판은 글과 자원이 달라서, 디버그 빌드는 판마다 본다.
        if (variant.buildType == "debug") tasks.named("check") { dependsOn("lint$taskSuffix") }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    // 누를 때의 물결 표시만 가져온다. 머티리얼의 부품 · 색은 쓰지 않는다 — 화면은 시안대로 직접 그린다.
    implementation(libs.androidx.compose.material.ripple)

    // 읽기와 보내기(3단계)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.work.runtime)
    implementation(libs.okhttp)
    // 은행 글을 읽는 정규식. 안드로이드의 정규식과 달리 글 길이에 비례하는 시간 안에 끝난다.
    implementation(libs.re2j)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
