import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.CommonExtension
import com.android.build.api.dsl.LibraryExtension
import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val isJunimoAarBuild = project.hasProperty("junimoBuildAar")
apply(plugin = if (isJunimoAarBuild) "com.android.library" else "com.android.application")

val commonAndroid = extensions.getByName("android") as CommonExtension<*, *, *, *, *, *>
commonAndroid.apply {
    namespace = "com.sdvsync"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        aidl = true
        buildConfig = true
    }

    androidResources { noCompress += "zip" }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/BCKEY.DSA"
            excludes += "META-INF/BCKEY.SF"
            excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
            excludes += "commonMain/**"
            excludes += "nativeMain/**"
            excludes += "nonJvmMain/**"
            excludes += "unixMain/**"
            excludes += "webMain/**"
            excludes += "linuxMain/**"
            excludes += "jsAndWasmSharedMain/**"
            excludes += "concurrentMain/**"
            excludes += "androidNativeMain/**"
            excludes += "nativeOtherMain/**"
            excludes += "nativeUnixLikeMain/**"
        }
        jniLibs { useLegacyPackaging = true }
    }
}

if (isJunimoAarBuild) {
    extensions.configure<LibraryExtension>("android") {
        defaultConfig {
            buildConfigField("String", "VERSION_NAME", "\"2.1.2\"")
            buildConfigField("int", "VERSION_CODE", "40")
            consumerProguardFiles("proguard-rules.pro")
        }
        buildTypes {
            release {
                isMinifyEnabled = false
            }
        }
    }
} else {
    extensions.configure<ApplicationExtension>("android") {
        defaultConfig {
            applicationId = "com.sdvsync.plus"
            targetSdk = 35
            versionCode = 40
            versionName = "2.1.2"
        }

        signingConfigs {
            val localProps = Properties()
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use {
                localProps.load(it)
            }
            val keystoreFile = file("${rootProject.projectDir}/keystore.jks")
            val storePass = localProps.getProperty("STORE_PASSWORD") ?: System.getenv("STORE_PASSWORD")
            val keyPass = localProps.getProperty("KEY_PASSWORD") ?: System.getenv("KEY_PASSWORD")
            val alias = localProps.getProperty("KEY_ALIAS") ?: System.getenv("KEY_ALIAS") ?: "cinderbox"
            if (keystoreFile.exists() && !storePass.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                create("release") {
                    storeFile = keystoreFile
                    storePassword = storePass
                    keyAlias = alias
                    keyPassword = keyPass
                }
            }
        }

        buildTypes {
            release {
                isMinifyEnabled = true
                isShrinkResources = true
                signingConfigs.findByName("release")?.let { signingConfig = it }
                proguardFiles(
                    getDefaultProguardFile("proguard-android-optimize.txt"),
                    "proguard-rules.pro"
                )
            }
        }

        extensions.configure<com.android.build.gradle.AppExtension>("android") {
            applicationVariants.all {
                outputs.all {
                    (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                        "JunimoBox-v$versionName.apk"
                }
            }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) } }

dependencies {
    // AndroidX
    "implementation"(libs.androidx.core.ktx)
    "implementation"(libs.androidx.lifecycle.runtime.ktx)
    "implementation"(libs.androidx.lifecycle.runtime.compose)
    "implementation"(libs.androidx.lifecycle.viewmodel.compose)
    "implementation"(libs.androidx.activity.compose)
    "implementation"(libs.androidx.navigation.compose)
    "implementation"(libs.androidx.datastore.preferences)
    "implementation"(libs.tink.android)
    "implementation"(libs.androidx.documentfile)

    // Compose
    "implementation"(platform(libs.androidx.compose.bom))
    "implementation"(libs.androidx.compose.ui)
    "implementation"(libs.androidx.compose.ui.graphics)
    "implementation"(libs.androidx.compose.ui.tooling.preview)
    "implementation"(libs.androidx.compose.material3)
    "implementation"(libs.androidx.compose.material.icons.extended)
    "debugImplementation"(libs.androidx.compose.ui.tooling)

    // Steam
    "implementation"(libs.javasteam)
    "implementation"(libs.javasteam.depotdownloader)
    "implementation"(libs.protobuf.java)
    "implementation"(libs.spongycastle)
    "implementation"(libs.xz)
    "implementation"(libs.commons.compress)
    "implementation"(libs.junrar)

    // Networking
    "implementation"(libs.okhttp)

    // DI
    "implementation"(libs.koin.android)
    "implementation"(libs.koin.androidx.compose)

    // Coroutines
    "implementation"(libs.kotlinx.coroutines.android)

    // QR Code
    "implementation"(libs.zxing.core)

    // Image loading
    "implementation"(libs.coil.compose)
    "implementation"(libs.coil.network.okhttp)

    // Widget
    "implementation"(libs.androidx.glance.appwidget)
    "implementation"(libs.androidx.glance.material3)
    "implementation"(libs.androidx.work.runtime)

    // Shizuku
    "implementation"(libs.shizuku.api)
    "implementation"(libs.shizuku.provider)

    // Testing
    "testImplementation"(libs.junit)
    "testImplementation"(libs.org.json)
    "androidTestImplementation"("androidx.test:runner:1.6.2")
    "androidTestImplementation"("androidx.test.ext:junit:1.2.1")
}

ktlint { android.set(true) }

if (isJunimoAarBuild) {
    tasks.register("exportJunimoUiForDotnet") {
        dependsOn("assembleRelease")
        doLast {
            val outRoot = rootProject.file("smapi-host/Launcher/JunimoDeps")
            val libsDir = outRoot.resolve("libs")
            if (outRoot.exists()) outRoot.deleteRecursively()
            libsDir.mkdirs()

            val aarFile = layout.buildDirectory.file("outputs/aar/app-release.aar").get().asFile
            require(aarFile.exists()) { "Expected AAR not found: ${aarFile.absolutePath}" }
            aarFile.copyTo(outRoot.resolve("junimo-ui.aar"), overwrite = true)

            val config = configurations.getByName("releaseRuntimeClasspath")
            val rawFiles = config.resolvedConfiguration.resolvedArtifacts
            val manifestLines = mutableListOf<String>()
            var count = 0
            for (artifact in rawFiles) {
                val file = artifact.file
                if (!file.isFile) continue
                val ext = artifact.extension?.lowercase() ?: continue
                if (ext != "aar" && ext != "jar") continue
                val id = artifact.moduleVersion.id
                val safeName = "${id.group}_${id.name}_${id.version}".replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val dest = libsDir.resolve("$safeName.$ext")
                if (!dest.exists()) {
                    file.copyTo(dest, overwrite = true)
                    count++
                    manifestLines.add("${id.group}:${id.name}:${id.version} -> ${dest.name}")
                }
            }
            outRoot.resolve("deps-manifest.txt").writeText(manifestLines.sorted().joinToString("\n"))
            println("Exported junimo-ui.aar + $count runtime libraries to ${outRoot.absolutePath}")
        }
    }
}
