plugins {
    id("com.android.application")
}

val sesl9 = mapOf(
    "sesl.androidx.appcompat:appcompat" to "1.8.0+1.0.38-sesl9+rev4",
    "sesl.androidx.coordinatorlayout:coordinatorlayout" to "1.3.0+1.0.6-sesl9+rev0",
    "sesl.androidx.core:core" to "1.19.0+1.0.29-sesl9+rev4",
    "sesl.androidx.customview:customview" to "1.2.0-rc01+1.0.1-sesl9+rev0",
    "sesl.androidx.drawerlayout:drawerlayout" to "1.2.0+1.0.5-sesl9+rev1",
    "sesl.androidx.fragment:fragment" to "1.9.0+1.0.6-sesl9+rev1",
    "sesl.androidx.indexscroll:indexscroll" to "1.0.2+1.0.2-sesl9+rev0",
    "sesl.com.google.android.material:material" to "1.14.0+1.0.47-sesl9+rev9",
    "sesl.androidx.picker:picker-app" to "1.0.17+1.0.17-sesl9+rev2",
    "sesl.androidx.picker:picker-basic" to "1.0.8+1.0.8-sesl9+rev1",
    "sesl.androidx.picker:picker-color" to "1.0.8+1.0.8-sesl9+rev0",
    "sesl.androidx.preference:preference" to "1.2.1+1.0.5-sesl9+rev0",
    "sesl.androidx.recyclerview:recyclerview" to "1.4.0+1.0.25-sesl9+rev4",
    "sesl.androidx.slidingpanelayout:slidingpanelayout" to "1.2.0+1.0.2-sesl9+rev0",
    "sesl.androidx.swiperefreshlayout:swiperefreshlayout" to "1.2.0-alpha01+1.0.2-sesl9+rev1",
    "sesl.androidx.viewpager:viewpager" to "1.1.0-beta01+1.0.1-sesl9+rev0",
    "sesl.androidx.viewpager2:viewpager2" to "1.1.0+1.0.5-sesl9+rev0",
)

android {
    namespace = "dev.bennett.codexmeter"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "dev.bennett.codexmeter"
        minSdk = 26
        targetSdk = 36
        versionCode = 30
        versionName = "2.9.0-alpha.56"
        providers.gradleProperty("demoVersionCode").orNull?.toIntOrNull()?.let {
            versionCode = it
        }
        providers.gradleProperty("demoVersionName").orNull?.let {
            versionName = it
        }
        fun escapeBuildConfig(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")
        fun configValue(name: String, raw: String?): String {
            val value = raw?.trim().orEmpty()
            if (value.any { it.code < 0x20 || it.code == 0x7f }) {
                throw GradleException("$name contains a control character; check the value passed to the build.")
            }
            return value
        }
        val updateApiUrl = configValue("demoUpdateUrl", providers.gradleProperty("demoUpdateUrl").orNull)
            .ifEmpty { "https://api.github.com/repos/BenItBuhner/Codex-Meter/releases?per_page=30" } // pragma: allowlist secret
        if (!updateApiUrl.startsWith("https://")) {
            throw GradleException("demoUpdateUrl must be an https URL.")
        }
        buildConfigField("String", "UPDATE_API_URL", "\"${escapeBuildConfig(updateApiUrl)}\"")
        fun buildSecret(name: String): String = escapeBuildConfig(
            configValue(name, providers.gradleProperty(name).orNull ?: System.getenv(name)))
        buildConfigField("String", "ANTIGRAVITY_CLIENT_ID",
            "\"${buildSecret("ANTIGRAVITY_CLIENT_ID")}\"")
        buildConfigField("String", "ANTIGRAVITY_CLIENT_SECRET",
            "\"${buildSecret("ANTIGRAVITY_CLIENT_SECRET")}\"")
    }

    buildFeatures {
        buildConfig = true
    }

    sourceSets.getByName("main").res.directories.add("src/main/res-classic")

    signingConfigs {
        create("localRelease") {
            val signingDir = rootProject.file(".local-signing")
            val keyStore = signingDir.resolve("codex-meter-local.p12")
            val passwordFile = signingDir.resolve("password")
            if (keyStore.isFile && passwordFile.isFile) {
                storeFile = keyStore
                storeType = "PKCS12"
                storePassword = passwordFile.readText().trim()
                keyAlias = "codexmeter"
                keyPassword = storePassword
            }
        }
    }

    val oneUi95 = providers.gradleProperty("oneUi95").orNull
    buildTypes {
        debug {
            buildConfigField("boolean", "ONE_UI_9_5_AVAILABLE", oneUi95 ?: "true")
            if (providers.gradleProperty("shrinkDebug").orNull == "true") {
                isMinifyEnabled = true
                isShrinkResources = true
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            }
        }
        release {
            buildConfigField("boolean", "ONE_UI_9_5_AVAILABLE", oneUi95 ?: "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("localRelease")
            ndk {
                abiFilters += (providers.gradleProperty("releaseAbis").orNull ?: "arm64-v8a")
                    .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        localeFilters += "en"
    }

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE*")
        jniLibs.useLegacyPackaging = true
    }

    lint {
        baseline = file("lint-baseline.xml")
        warningsAsErrors = true
        checkDependencies = false
        disable += setOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
        disable += "ChromeOsAbiSupport"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

configurations.configureEach {
    exclude(group = "androidx.core", module = "core")
    exclude(group = "androidx.core", module = "core-ktx")
    exclude(group = "androidx.appcompat", module = "appcompat")
    exclude(group = "androidx.fragment", module = "fragment")
    exclude(group = "androidx.recyclerview", module = "recyclerview")
    exclude(group = "androidx.preference", module = "preference")
    exclude(group = "androidx.coordinatorlayout", module = "coordinatorlayout")
    exclude(group = "androidx.customview", module = "customview")
    exclude(group = "androidx.drawerlayout", module = "drawerlayout")
    exclude(group = "androidx.viewpager", module = "viewpager")
    exclude(group = "androidx.viewpager2", module = "viewpager2")
    exclude(group = "com.google.android.material", module = "material")
}

dependencies {
    implementation(project(":shared"))
    implementation("com.google.android.gms:play-services-wearable:20.0.1")
    implementation("io.github.tribalfs:oneui-design:0.9.20+oneui8")
    implementation("io.github.oneuiproject:icons:1.1.0")
    implementation(project(":oneui9compat"))
    implementation(project(":glass"))
    implementation("com.github.BenItBuhner.Glasse:glasse-android:3c88314626")
    sesl9.forEach { (module, pinned) ->
        implementation(module) { version { strictly(pinned) } }
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
}
