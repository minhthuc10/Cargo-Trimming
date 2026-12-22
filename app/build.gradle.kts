plugins {
  alias(libs.plugins.android.application)
}

android {
  namespace = "com.maritime.cargotrimming"
  compileSdk = 36
  defaultConfig {
    applicationId = "com.maritime.cargotrimming"
    minSdk = 24
    targetSdk = 36
    versionCode = 24
    versionName = "4.1.3"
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
    compose = false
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
  testImplementation(libs.junit)
  testImplementation(libs.json)
}
