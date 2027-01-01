import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val previewInstall = providers.gradleProperty("previewInstall").orNull == "true"
val previewAppLinkHost = providers.gradleProperty("previewAppLinkHost").orNull
previewAppLinkHost?.let { host ->
    val dnsLabel = "[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"
    require(previewInstall) { "previewAppLinkHost requires -PpreviewInstall=true" }
    require(host.length <= 253 && host.matches(Regex("(?:$dnsLabel\\.)+$dnsLabel"))) {
        "previewAppLinkHost must be a lowercase DNS hostname without a scheme, port, or path"
    }
}

android {
    namespace = "vn.edu.uit.mobile"
    compileSdk = 36
    androidResources {
        generateLocaleConfig = true
        localeFilters += listOf("en", "vi")
    }
    defaultConfig {
        applicationId = "vn.edu.uit.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.1.9"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "PREVIEW_APP_LINK_HOST", "\"\"")
    }
    if (previewInstall) {
        defaultConfig {
            applicationId = "vn.edu.uit.mobile.preview"
            versionName = providers.gradleProperty("previewVersion").getOrElse("$versionName-preview")
            manifestPlaceholders["appLabel"] = "Campus Study Ledger Preview"
        }
    } else {
        defaultConfig.manifestPlaceholders["appLabel"] = "@string/brand_name"
    }
    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties()
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
    }
    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        getByName("release") {
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    if (previewAppLinkHost != null) {
        sourceSets.getByName("debug").manifest.srcFile("src/previewAppLinks/AndroidManifest.xml")
        buildTypes.getByName("debug") {
            manifestPlaceholders["previewAppLinkHost"] = previewAppLinkHost
            buildConfigField("String", "PREVIEW_APP_LINK_HOST", "\"$previewAppLinkHost\"")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/INDEX.LIST") }
}
kotlin { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
dependencies {
    androidTestImplementation(testFixtures(project(":core:domain")))
    androidTestImplementation(libs.android.test.runner)
    androidTestImplementation(libs.android.test.junit)
    androidTestImplementation(libs.android.test.uiautomator)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test)
    testImplementation(project(":core:network:daa"))
    testImplementation(project(":core:network:forum"))
    testImplementation(libs.ktor.core)
    testImplementation(libs.ktor.okhttp)
    androidTestImplementation(project(":core:network:forum"))
    androidTestImplementation(libs.ktor.core)
    androidTestImplementation(libs.ktor.okhttp)
    androidTestImplementation(libs.serialization)
    androidTestImplementation(libs.ktor.mock)
    testImplementation(libs.junit4)
    testImplementation(testFixtures(project(":core:domain")))
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)
    implementation(project(":core:data"))
    implementation(project(":core:auth"))
    implementation(project(":core:database"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:domain"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:schedule"))
    implementation(project(":feature:courses"))
    implementation(project(":feature:academic"))
    implementation(project(":feature:forum"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.ui)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.koin.android)
    implementation(libs.work)
    implementation(libs.core.ktx)
}

tasks.withType<Test>().configureEach {
    // Compose rendering uses the debug-only host Activity supplied by ui-test-manifest.
    if (name.contains("Release")) exclude("**/UmaDesignTest.class", "**/ChatGptDesignTest.class", "**/ForumReadingUxDesignTest.class", "**/ForumReadingLiveDesignTest.class", "**/AssistantDesignTest.class", "**/StudentChatDesignTest.class", "**/AssistantLiveDesignTest.class", "**/ForumDigestLiveDesignTest.class", "**/PassageSearchDesignTest.class", "**/PassageRetrievalLiveDesignTest.class", "**/AnnouncementsDesignTest.class", "**/AnnouncementsLiveDesignTest.class", "**/WorkspaceDesignTest.class", "**/WidgetNavigationTest.class", "**/StudyDesignTest.class", "**/CalendarExportDesignTest.class", "**/FreeTimeDesignTest.class", "**/WorkspaceSearchDesignTest.class", "**/OfflineDownloadsDesignTest.class", "**/BookmarksDesignTest.class", "**/TimetableImageDesignTest.class", "**/WorkloadDesignTest.class", "**/RevisionDesignTest.class", "**/PracticeDesignTest.class", "**/CodeTutorDesignTest.class", "**/ReadingDesignTest.class", "**/KnowledgeDesignTest.class", "**/ForumDesignTest.class", "**/ForumLiveDesignTest.class", "**/ForumAccountDesignTest.class", "**/ForumAccountLiveTest.class", "**/RoomScheduleDesignTest.class", "**/RoomScheduleLiveDesignTest.class")
    val accountLive = providers.gradleProperty("forumAccountLive").getOrElse("false").toBoolean()
    systemProperty("uit.forum.account.live", accountLive.toString())
    systemProperty("uit.forum.account.dir", layout.buildDirectory.dir("outputs/forum-account-private").get().asFile.absolutePath)
    outputs.upToDateWhen { !accountLive }
    outputs.doNotCacheIf("Authenticated Forum test must not be reused") { accountLive }
    val forumLive = providers.gradleProperty("forumLive").getOrElse("false").toBoolean()
    systemProperty("uit.forum.live", forumLive.toString())
    systemProperty("uit.forum.live.dir", layout.buildDirectory.dir("outputs/forum-live").get().asFile.absolutePath)
    outputs.upToDateWhen { !forumLive }
    outputs.doNotCacheIf("Live Forum verification must contact the current server") { forumLive }
    val recordUi = providers.gradleProperty("recordUi").getOrElse("false").toBoolean()
    systemProperty("roborazzi.test.record", recordUi)
    if (recordUi) systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    if (recordUi) outputs.dir(rootProject.layout.projectDirectory.dir("docs/design/previews"))
    systemProperty("uit.preview.dir", rootProject.layout.projectDirectory.dir("docs/design/previews").asFile.absolutePath)
}

tasks.withType<Test>().configureEach {
    val live = providers.gradleProperty("announcementsLive").getOrElse("false").toBoolean()
    systemProperty("uit.announcements.live", live.toString())
    systemProperty("uit.announcements.output", layout.buildDirectory.dir("outputs/announcements-live").get().asFile.absolutePath)
    outputs.upToDateWhen { !live }
    outputs.doNotCacheIf("Public announcement live evidence must contact UIT") { live }
}

tasks.withType<Test>().configureEach {
    val live = providers.gradleProperty("roomScheduleLive").getOrElse("false").toBoolean()
    systemProperty("uit.roomSchedule.live", live.toString())
    systemProperty("uit.roomSchedule.output", layout.buildDirectory.dir("outputs/room-schedule-live").get().asFile.absolutePath)
    if (live) systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    outputs.upToDateWhen { !live }
    outputs.doNotCacheIf("Public room schedule live evidence must contact UIT") { live }
}

tasks.withType<Test>().configureEach {
    val preview = providers.gradleProperty("assistantPreview").getOrElse("false").toBoolean()
    systemProperty("uit.assistant.preview", preview.toString())
    systemProperty("uit.assistant.capture.input", rootProject.layout.projectDirectory.dir("core/data/build/outputs/assistant-live").asFile.absolutePath)
    systemProperty("uit.assistant.capture.output", layout.buildDirectory.dir("outputs/assistant-live").get().asFile.absolutePath)
    outputs.upToDateWhen { !preview }
    outputs.doNotCacheIf("Assistant public-source render evidence is explicitly requested") { preview }
}

tasks.withType<Test>().configureEach {
    val preview = providers.gradleProperty("retrievalPreview").getOrElse("false").toBoolean()
    systemProperty("uit.retrieval.preview", preview.toString())
    systemProperty("uit.retrieval.input", rootProject.layout.projectDirectory.dir("core/data/build/outputs/retrieval-live").asFile.absolutePath)
    systemProperty("uit.retrieval.output", layout.buildDirectory.dir("outputs/retrieval-live").get().asFile.absolutePath)
    outputs.upToDateWhen { !preview }
    outputs.doNotCacheIf("Retrieval phone review must replay actual source/results") { preview }
}

tasks.withType<Test>().configureEach {
    providers.gradleProperty("umaCapture").orNull?.let { capture ->
        systemProperty("uit.uma.capture", capture)
        outputs.upToDateWhen { false }
        outputs.doNotCacheIf("Explicit UMA capture must render the selected actual response") { true }
    }
}
