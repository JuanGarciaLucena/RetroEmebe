import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Hilt generates its code with KSP.
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Private values live in local.properties, which is never committed nor shared.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}

/** A local.properties value as a Java string literal for BuildConfig ("" when missing). */
fun localString(key: String): String {
    val value = localProperties.getProperty(key).orEmpty()
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.emebesoft.retroemebe"
    // 37: the current Compose, AndroidX and Coil releases require compiling against API 37.
    // Only the APIs available to compile against change; targetSdk (runtime behaviour) stays below.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.emebesoft.retroemebe"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

    }

    buildTypes {
        release {
            // R8: removes code and resources the app never reaches (in the Play version, everything
            // its switches turn off) and makes the rest faster. To read a crash report from a
            // release, use app/build/outputs/mapping/<variant>/mapping.txt.
            // Classic DSL: the new optimization {} block needs AGP 9.3 (or an experimental flag).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "src/main/keepRules/rules.keep",
            )
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        // For your own TV. ScreenScraper comes already set up with your account, read from
        // local.properties (screenscraper.devid, .devpassword, .user, .password), and the
        // console pictures (src/personal/assets, CC BY-NC-ND: not for distribution) are included.
        create("personal") {
            dimension = "distribution"
            // Its own package and name ("RetroEmebe Personal"), so it can live next to the Play one.
            applicationIdSuffix = ".personal"
            // smbj and AndroidSVG are only used here; their keep rules only here.
            proguardFile("src/personal/keepRules/personal.keep")
            buildConfigField("boolean", "PC_COPY", "true")
            buildConfigField("boolean", "RETROARCH_CONFIG", "true")
            buildConfigField("boolean", "SCREENSCRAPER", "true")
            buildConfigField("boolean", "CONSOLE_PICTURES", "true")
            buildConfigField("boolean", "WIKIPEDIA", "true")
            buildConfigField("boolean", "SCRAPER", "true")
            // Signed with the debug key, so a release installs over the debug builds with
            // adb (install -r) and keeps the app's data and settings.
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "SS_DEV_ID", localString("screenscraper.devid"))
            buildConfigField("String", "SS_DEV_PASSWORD", localString("screenscraper.devpassword"))
            buildConfigField("String", "SS_USER", localString("screenscraper.user"))
            buildConfigField("String", "SS_PASSWORD", localString("screenscraper.password"))
        }
        // For Google Play: nothing from third parties with rights of their own. No scraper at all
        // (neither ScreenScraper nor Libretro: games show their file name), no Wikipedia, no
        // third-party console pictures (its own drawings instead) and no copying from a PC, so it
        // needs no Internet permission (src/play/AndroidManifest.xml removes it). Sign it with your upload key
        // (Generate Signed App Bundle).
        create("play") {
            dimension = "distribution"
            // Package com.emebesoft.retroemebe.play: once published on Play it can never change.
            applicationIdSuffix = ".play"
            buildConfigField("boolean", "PC_COPY", "false")
            // Never reads nor writes RetroArch's own files (history, retroarch.cfg, remaps).
            buildConfigField("boolean", "RETROARCH_CONFIG", "false")
            buildConfigField("boolean", "SCREENSCRAPER", "false")
            buildConfigField("boolean", "CONSOLE_PICTURES", "false")
            buildConfigField("boolean", "WIKIPEDIA", "false")
            buildConfigField("boolean", "SCRAPER", "false")
            buildConfigField("String", "SS_DEV_ID", "\"\"")
            buildConfigField("String", "SS_DEV_PASSWORD", "\"\"")
            buildConfigField("String", "SS_USER", "\"\"")
            buildConfigField("String", "SS_PASSWORD", "\"\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            // Metadata repeated by smbj's dependencies; Android does not need it.
            excludes += setOf(
                "META-INF/versions/9/module-info.class",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
            )
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.savedstate)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.documentfile)
    implementation(libs.smbj)
    implementation(libs.androidsvg)
    implementation(libs.coil.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    testImplementation(libs.junit)
    testImplementation(libs.kxml2)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}