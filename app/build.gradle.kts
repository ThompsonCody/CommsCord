plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val discordSdk = rootProject.file("work/discord-sdk/discord_partner_sdk.aar")
val discordIdFile = rootProject.layout.projectDirectory.file("work/discord-sdk/application-id.txt")
val discordId = providers.fileContents(discordIdFile).asText.orNull?.trim()?.let { value ->
    requireNotNull(value.toLongOrNull()?.takeIf { it > 0 }) {
        "work/discord-sdk/application-id.txt must contain a positive Discord Application ID."
    }
}
val discordEnabled = discordId != null && discordSdk.isFile
val artworkOrigin = providers.gradleProperty("commscordArtworkOrigin").orNull.orEmpty().trim()
require(artworkOrigin.matches(Regex("[a-zA-Z0-9:/.-]*"))) { "Set commscordArtworkOrigin to an HTTPS origin." }
require(discordId == null || discordEnabled) {
    "Add discord_partner_sdk.aar to work/discord-sdk to use the configured Discord Application ID."
}

android {
    namespace = "com.overdrive.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.overdrive.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 15
        versionName = "0.3.0-alpha.12"
        buildConfigField("String", "ARTWORK_ORIGIN", "\"$artworkOrigin\"")
        buildConfigField("long", "DISCORD_APPLICATION_ID", "${discordId ?: 0}L")
    }

    buildFeatures {
        compose = true
        buildConfig = true
        prefab = discordEnabled
    }

    sourceSets.named("main") {
        kotlin.directories += if (discordEnabled) "src/discordLive/kotlin" else "src/discordPreview/kotlin"
    }

    if (discordEnabled) {
        ndkVersion = "28.2.13676358"
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
        splits {
            abi {
                isEnable = true
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
                isUniversalApk = true
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    if (discordEnabled) {
        implementation(files(discordSdk))
    }

    // The BOM keeps the Compose UI libraries on a tested set of versions.
    implementation(platform("androidx.compose:compose-bom:2025.08.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
