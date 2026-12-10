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
    versionCode = 11
    versionName = "3.0"
  }

  signingConfigs {
    create("release") {
      val ksFile = rootProject.file("release.keystore")
      if (ksFile.exists() && project.hasProperty("RELEASE_STORE_PASSWORD")) {
        storeFile = ksFile
        storePassword = project.property("RELEASE_STORE_PASSWORD").toString()
        keyAlias = project.property("RELEASE_KEY_ALIAS").toString()
        keyPassword = project.property("RELEASE_KEY_PASSWORD").toString()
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
}
