import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.HostTestBuilder
import io.github.pickyrelay.buildlogic.Brand
import io.github.pickyrelay.buildlogic.BuildRecipeListTask
import io.github.pickyrelay.buildlogic.CopyLicenseTextsTask
import io.github.pickyrelay.buildlogic.LicenseList
import io.github.pickyrelay.buildlogic.GenerateBrandResourcesTask
import io.github.pickyrelay.buildlogic.GenerateScreenTextsTask
import io.github.pickyrelay.buildlogic.SealRecipeListTask
import io.github.pickyrelay.buildlogic.VerifyManifestTask
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    id("pickyrelay.build-logic")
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

// 로보렉트릭(JVM에서 안드로이드를 흉내 내는 시험 도구)이 시험 때 그 위에서 도는 안드로이드 파일(200MB쯤).
// 적어 두지 않으면 로보렉트릭이 시험 중에 스스로 내려받는다. 그 내려받기에는 기다리는 시간의 제한이 없어서,
// 받는 곳이 답하다 말면 시험이 끝없이 멈춘다(2026-12-23에 그렇게 되게 만들어 보고 확인했다 — docs/이어서-개발하기.md).
// 여기 적어 두면 Gradle이 다른 라이브러리와 똑같이 받고(시간 제한 · 다시 해 보기 · 받아 둔 것 다시 쓰기),
// 시험은 그 폴더에서만 찾는다(아래의 robolectric.dependency.dir) — 시험은 밖으로 나가지 않는다.
val robolectricAndroidAll: Configuration by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
val robolectricAndroidAllDir = layout.buildDirectory.dir("robolectric-android-all")
val copyRobolectricAndroidAll = tasks.register<Sync>("robolectricAndroidAll") {
    description = "Puts the Android jar that Robolectric runs the tests on where the tests look for it."
    from(robolectricAndroidAll)
    into(robolectricAndroidAllDir)
}

android {
    namespace = "io.github.pickyrelay"
    compileSdk = 36

    defaultConfig {
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.1.1"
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
            // 줄이기(R8) — 쓰지 않는 코드를 빼고, 남은 코드를 다듬고, 이름을 짧게 바꾼다. 두 판 다 켠다(2026-12-28에 정했다).
            // 구글 플레이가 묶음에 든 R8의 통계를 읽어 기준과 견준다(docs/내놓기.md §9). 이 앱만의 규칙은 proguard-rules.pro에 있다.
            // 시험은 줄이지 않은 판(debug)으로 돈다 — 줄인 판은 실제 폰에 깔아서 본다(docs/내놓기.md §8).
            // 자원 줄이기(isShrinkResources)는 켜지 않는다: 이 앱의 자원은 글과 글꼴뿐이라 얻는 것이 거의 없다.
            // 서명은 빌드에 넣지 않는다. 서명 키는 저장소 밖에 둔다(tools/sign-release.sh · tools/sign-play-bundle.sh).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 어느 커밋으로 만들었는지 적는 파일(META-INF/version-control-info.textproto)을 앱에 넣지 않는다.
            // 그 파일은 소스를 어떻게 받았는지에 따라 달라진다 — git으로 받으면 커밋 번호가, 압축 파일이나
            // 작업 사본(worktree)에서 만들면 '찾지 못함'이 적힌다(2026-12-23 확인). 같은 소스로 만든 앱은
            // 글자 하나까지 같아야 하므로 뺀다(docs/구상.md §8). 어느 커밋인지는 릴리스의 태그가 말한다.
            vcsInfo {
                include = false
            }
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
                test.systemProperty("pickyrelay.shots.dir", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
                // -Ppickyrelay.shots=Main,Home 처럼 적으면 이름에 그 낱말이 든 화면만 찍는다.
                test.systemProperty("pickyrelay.shots.only", providers.gradleProperty("pickyrelay.shots").getOrElse(""))
                // -Ppickyrelay.sets=1 이면 모든 화면을 영어 · 어두운 화면 · 큰 글씨로도 찍는다(시안에 없는 모습).
                test.systemProperty("pickyrelay.shots.sets", providers.gradleProperty("pickyrelay.sets").getOrElse(""))
                // -Ppickyrelay.store=<스토어 글이 있는 폴더> 이면 스토어에 올릴 화면 사진을 찍어 그 폴더에 둔다
                // (shots/StoreShotsTest — tools/store-shots.sh가 두 판에 하나씩 쓴다).
                test.systemProperty("pickyrelay.shots.store", providers.gradleProperty("pickyrelay.store").getOrElse(""))
                // 모든 화면을 살펴본 결과(잘린 글 · 겹친 글 · 작은 누르는 자리)를 적어 두는 곳.
                test.systemProperty("pickyrelay.reports.dir", layout.buildDirectory.dir("reports/screens").get().asFile.absolutePath)
                // 엔진 시험은 저장소의 레시피와 약속 파일을 읽는다. 그 파일이 바뀌면 시험을 다시 돌린다.
                test.inputs.dir(rootProject.layout.projectDirectory.dir("recipes")).withPathSensitivity(PathSensitivity.RELATIVE)
                test.inputs.dir(rootProject.layout.projectDirectory.dir("contracts/recipe")).withPathSensitivity(PathSensitivity.RELATIVE)
                test.inputs.dir(rootProject.layout.projectDirectory.dir("contracts/recipe-tests")).withPathSensitivity(PathSensitivity.RELATIVE)
                test.inputs.dir(rootProject.layout.projectDirectory.dir("contracts/list")).withPathSensitivity(PathSensitivity.RELATIVE)
                test.inputs.dir(rootProject.layout.projectDirectory.dir("contracts/contribution")).withPathSensitivity(PathSensitivity.RELATIVE)
                test.inputs.dir(rootProject.layout.projectDirectory.dir("contracts/brand")).withPathSensitivity(PathSensitivity.RELATIVE)
                // 로보렉트릭이 안드로이드 파일을 스스로 내려받지 않고, Gradle이 받아 둔 폴더에서만 찾는다(위의 robolectricAndroidAll).
                // 이 값이 있으면 로보렉트릭은 내려받는 길을 아예 쓰지 않는다(4.18.1의 LegacyDependencyResolver).
                test.inputs.files(copyRobolectricAndroidAll).withPropertyName("robolectricAndroidAll").withPathSensitivity(PathSensitivity.NAME_ONLY)
                test.systemProperty("robolectric.dependency.dir", robolectricAndroidAllDir.get().asFile.absolutePath)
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

        // 앱에 처음부터 들어 있는 레시피 목록. recipes/의 레시피를 한 파일로 묶는다(contracts/list.md §2).
        // 내려받은 목록이 없거나 서명이 맞지 않으면 앱은 이 목록을 쓴다.
        val recipeList = tasks.register<BuildRecipeListTask>("build${taskSuffix}RecipeList") {
            recipesDir.set(rootProject.layout.projectDirectory.dir("recipes"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(recipeList, BuildRecipeListTask::getAssetsDir)

        // 정보 화면(50)이 보여 주는 라이선스 전문과, 앱에 함께 들어가는 남의 것의 고지(NOTICE). 저장소에 있는 파일을 그대로 넣는다.
        // re2j는 jar에 라이선스 파일이 없고, 공개 접미사 목록은 OkHttp가 넣는다(고지 글은 CopyLicenseTextsTask에 있다).
        // 라이선스 목록(licenses/list.json)은 이 판에 실제로 들어가는 라이브러리에서 모은다(화면-설계 §57).
        // 목록이 모르는 라이브러리가 들어오면 빌드가 멈춘다 — build-logic의 LicenseList에 줄을 더한다.
        val licenseTexts = tasks.register<CopyLicenseTextsTask>("copy${taskSuffix}LicenseTexts") {
            apacheLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
            fontLicense.set(rootProject.layout.projectDirectory.file("third_party/ibm-plex/LICENSE.txt"))
            re2jLicense.set(rootProject.layout.projectDirectory.file("third_party/re2j/LICENSE"))
            modules.set(variant.runtimeConfiguration.incoming.resolutionResult.rootComponent.map { LicenseList.modulesOf(it) })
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

// 레시피 목록을 내놓을 때 쓰는 두 작업(tools/sign-recipe-list.sh가 부른다 — recipes/README.md).
// 서명은 빌드 밖에서 관리자가 한다. 비밀 쪽 키는 이 빌드를 지나가지 않고, 여기서는 공개 쪽 키로 확인만 한다.
// 전용 앱이 자기 목록을 낼 때는 -Ppickyrelay.brand=<이름>.
val recipeListToSign = tasks.register<BuildRecipeListTask>("recipeList") {
    group = "recipes"
    description = "Makes the recipe list file from recipes/, the bytes the maintainer signs."
    recipesDir.set(rootProject.layout.projectDirectory.dir("recipes"))
    assetsDir.set(layout.buildDirectory.dir("recipe-list/unsigned"))
}
tasks.register<SealRecipeListTask>("sealRecipeList") {
    group = "recipes"
    description = "Wraps the list and its signatures into the file apps download, if an app would take it."
    val brandId = providers.gradleProperty("pickyrelay.brand").getOrElse("default")
    val brand = brands[brandId] ?: throw GradleException("There is no brand '$brandId' in brands/")
    listFile.set(recipeListToSign.flatMap { it.assetsDir.file("recipes/list.json") })
    signatureFiles.from(fileTree(layout.buildDirectory.dir("recipe-list/signatures")) { include("*.sig") })
    brandJson.set(brand.jsonFile)
    // 주소에 목록 모양의 번호가 들어 있다(…/v1/list.json). 올릴 때 이 폴더 모양 그대로 올린다.
    signedFile.set(layout.buildDirectory.file("recipe-list/signed/v1/list.json"))
}

// 서버 쪽 해석기(parsers/js · parsers/python)는 같은 목록 파일을 꾸러미 안에 넣어 둔다.
// recipes/ 를 고친 뒤 이 작업으로 다시 넣는다. 넣어 둔 것이 recipes/ 와 다르면 해석기의 시험이 걸린다(parsers/README.md).
tasks.register("parserRecipeLists") {
    group = "recipes"
    description = "Copies the recipe list made from recipes/ into the parsers for servers (parsers/js, parsers/python)."
    val built = recipeListToSign.flatMap { it.assetsDir.file("recipes/list.json") }
    val copies = listOf(
        rootProject.layout.projectDirectory.file("parsers/js/recipe-list.json"),
        rootProject.layout.projectDirectory.file("parsers/python/src/pickyrelay_parser/recipe-list.json"),
    )
    inputs.file(built)
    outputs.files(copies)
    doLast {
        val bytes = built.get().asFile.readBytes()
        copies.forEach { it.asFile.writeBytes(bytes) }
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
    robolectricAndroidAll(libs.robolectric.android.all)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.work.testing)
    testImplementation(libs.okhttp.mockwebserver)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
