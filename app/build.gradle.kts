import com.android.build.api.variant.FilterConfiguration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android)
    alias(libs.plugins.kotlinCompose)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.detekt)
}

// Signing settings: keystore.properties at the project root, or the file that the optional
// `keystore.properties=<path>` line in local.properties names, to keep the key out of the project.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.let { file -> file.inputStream().use { load(it) } }
}
val keystorePropertiesFile: File =
    rootProject.file(localProperties.getProperty("keystore.properties") ?: "keystore.properties")
val keystoreProperties = Properties()
if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
}

val leviniumVersionName = project.property("LEVINIUM_VERSION_NAME").toString()
val leviniumVersionCode = project.property("LEVINIUM_VERSION_CODE").toString().toInt()

base {
    archivesName = "levinium-photo-editor-$leviniumVersionName"
}

// One APK per processor type, plus a universal one. Each gets its own version code (the
// version code times 10 plus this number), as F-Droid needs, and so that an update never
// replaces an ABI-specific APK with the universal one.
val abiVersionCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86_64" to 3)

// -Pabi=arm64-v8a builds that one APK and no universal one (F-Droid builds each on its own).
val onlyAbi: String? = findProperty("abi")?.toString()?.also {
    require(it in abiVersionCodes) { "abi must be one of ${abiVersionCodes.keys}" }
}

android {
    compileSdk = project.libs.versions.app.build.compileSDKVersion.get().toInt()

    defaultConfig {
        applicationId = project.property("APPLICATION_ID").toString()
        minSdk = project.libs.versions.app.build.minimumSDK.get().toInt()
        targetSdk = project.libs.versions.app.build.targetSDK.get().toInt()
        versionName = leviniumVersionName
        versionCode = leviniumVersionCode
        buildConfigField("boolean", "LOG_RENDER_TIMES", "false")
    }
    splits {
        abi {
            isEnable = true
            reset()
            include(*(onlyAbi?.let { arrayOf(it) } ?: abiVersionCodes.keys.toTypedArray()))
            isUniversalApk = onlyAbi == null
        }
    }
    // Tesseract reads its model from a file; stored uncompressed, it copies out quickly.
    // Native libraries (Tesseract, ONNX Runtime) are compressed in the APK: about a third of the
    // download, at the cost of being unpacked on install.
    packaging {
        jniLibs {
            useLegacyPackaging = true
            // 32-bit x86 has no phones left; the universal APK would carry its 10 MB for nothing.
            excludes += "lib/x86/**"
        }
    }

    androidResources { noCompress += "traineddata" }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            register("release") {
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            buildConfigField("boolean", "LOG_RENDER_TIMES", "true")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        // The release build (shrunk by R8, not debuggable) signed with the debug key: for timing
        // and for checking that shrinking broke nothing. Installs next to the debug build.
        register("profile") {
            // After release: initWith copies what release has set so far.
            initWith(getByName("release"))
            applicationIdSuffix = ".profile"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            buildConfigField("boolean", "LOG_RENDER_TIMES", "true")
        }
    }

    sourceSets {
        getByName("main").java.directories.add("src/main/kotlin")
        getByName("test").java.directories.add("src/test/kotlin")
    }

    compileOptions {
        val javaVersion = JavaVersion.valueOf(libs.versions.app.build.javaVersion.get())
        sourceCompatibility = javaVersion
        targetCompatibility = javaVersion
    }

    tasks.withType<KotlinCompile> {
        compilerOptions.jvmTarget.set(JvmTarget.fromTarget(project.libs.versions.app.build.kotlinJVMTarget.get()))
    }

    // No dependency metadata blob: the APK carries nothing Google Play specific.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    namespace = project.property("APP_ID").toString()

    lint {
        checkReleaseBuilds = false
        abortOnError = true
        warningsAsErrors = false
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
            output.versionCode.set(leviniumVersionCode * 10 + (abiVersionCodes[abi] ?: 0))
        }
    }
}

// Release APKs under the names GitHub Releases shows: LeviniumPhotoEditor-0.1.0-arm64-v8a.apk.
tasks.register<Copy>("releaseApks") {
    dependsOn("assembleRelease")
    from(layout.buildDirectory.dir("outputs/apk/release"))
    include("*.apk")
    into(layout.buildDirectory.dir("dist"))
    rename { name ->
        name.replace("levinium-photo-editor-", "LeviniumPhotoEditor-")
            .replace("-release", "")
    }
}

detekt {
    baseline = file("detekt-baseline.xml")
    config.setFrom("$rootDir/detekt.yml")
    buildUponDefaultConfig = true
    allRules = false
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.exifinterface)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.tesseract4android)
    implementation(libs.onnxruntime.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    detektPlugins(libs.compose.detekt)
    testImplementation(libs.junit)
}
