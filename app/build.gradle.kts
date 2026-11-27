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
    versionCode = 2
    versionName = "2.0"
  }

  buildTypes {
    release {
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
