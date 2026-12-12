plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "ar.matias.listmaster"
    compileSdk = 34

    defaultConfig {
        applicationId = "ar.matias.listmaster"
        minSdk = 28
        targetSdk = 34
        versionCode = 33
        versionName = "2.11.0"
    }

    // La app no va a Play Store: se instala desde el APK. La release se firma
    // con una clave fija versionada en `keystore/listmaster.jks` para que el
    // APK de la CI y el de esta PC tengan la misma firma y se puedan instalar
    // uno encima del otro. Si cada build usara su propia clave de debug,
    // Android rechazaría la actualización (INSTALL_FAILED_UPDATE_INCOMPATIBLE).
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/listmaster.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // El lint de release rompe la build en esta máquina al armar su reporte.
    lint {
        checkReleaseBuilds = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// La sesión web sirve la misma PWA que GitHub Pages. Se copia a los assets al
// compilar para que no existan dos versiones distintas.
val syncPwaAssets by tasks.registering(Sync::class) {
    from(rootProject.layout.projectDirectory.dir("pwa")) {
        // sw.js no: la sesión web es temporal y no debe cachear el shell.
        exclude(
            "tests/**",
            "tools/**",
            "package.json",
            "README.md",
            "DEPLOY.md",
            "PRIVACY.md",
            "robots.txt",
            "_headers",
            "sw.js",
        )
    }
    into(layout.buildDirectory.dir("generated/pwaAssets/pwa"))
}

android {
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/pwaAssets"))
}

tasks.named("preBuild").configure { dependsOn(syncPwaAssets) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("com.google.code.gson:gson:2.10.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.1.5")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    releaseImplementation("androidx.compose.ui:ui-test-manifest")
}
