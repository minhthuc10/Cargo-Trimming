plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "com.maritime.cargotrimming"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.maritime.cargotrimming"
    minSdk = 24
    targetSdk = 36
    versionCode = 18
    versionName = "4.0"
  }

  signingConfigs {
    create("release") {
      val ksFile = rootProject.file("release.keystore")
      val storePass = (project.findProperty("RELEASE_STORE_PASSWORD") ?: System.getenv("RELEASE_STORE_PASSWORD"))?.toString()
      val alias = (project.findProperty("RELEASE_KEY_ALIAS") ?: System.getenv("RELEASE_KEY_ALIAS"))?.toString()
      val keyPass = (project.findProperty("RELEASE_KEY_PASSWORD") ?: System.getenv("RELEASE_KEY_PASSWORD"))?.toString()
      if (ksFile.exists() && !storePass.isNullOrBlank() && !alias.isNullOrBlank() && !keyPass.isNullOrBlank()) {
        storeFile = ksFile
        storePassword = storePass
        keyAlias = alias
        keyPassword = keyPass
      } else if (System.getenv("REQUIRE_RELEASE_SIGNING") == "true") {
        throw GradleException("Release signing keystore/credentials missing (REQUIRE_RELEASE_SIGNING=true).")
      } else {
        initWith(getByName("debug"))
      }
    }
  }

  buildTypes {
    release {
      signingConfig = signingConfigs.getByName("release")
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(platform(libs.compose.bom))
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  implementation(libs.compose.material3)
  implementation(libs.compose.material.icons)
  implementation(libs.activity.compose)
  implementation(libs.lifecycle.viewmodel.compose)
  implementation("net.java.dev.jna:jna:5.15.0@aar")
  implementation(libs.gson)

  testImplementation(libs.junit)
  testImplementation(libs.json)
}
