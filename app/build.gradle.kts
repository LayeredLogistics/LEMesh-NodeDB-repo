import java.time.Duration
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
}

fun envValue(name: String): String =
  providers.environmentVariable(name).orNull?.trim().orEmpty()

val releaseKeystorePath = envValue("KEYSTORE_PATH")
val releaseStorePassword = envValue("STORE_PASSWORD").ifBlank { envValue("KEYSTORE_PASSWORD") }
val releaseKeyAlias = envValue("KEY_ALIAS")
val releaseKeyPassword = envValue("KEY_PASSWORD")
val releaseKeystoreFile = releaseKeystorePath.takeIf { it.isNotEmpty() }?.let { file(it) }
val hasReleaseSigning =
  releaseKeystoreFile != null &&
    releaseKeystoreFile.isFile &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()
val requireReleaseSigning = envValue("REQUIRE_RELEASE_SIGNING").equals("true", ignoreCase = true)

if (requireReleaseSigning && !hasReleaseSigning) {
  throw GradleException(
    "Release signing is required, but KEYSTORE_PATH, STORE_PASSWORD (or KEYSTORE_PASSWORD), " +
      "KEY_ALIAS, and KEY_PASSWORD must all be set and the keystore file must exist. " +
      "Refusing to build a differently signed APK."
  )
}

val projectDebugKeystore = rootProject.file("debug.keystore")
val userDebugKeystore = file("${System.getProperty("user.home")}/.android/debug.keystore")
val resolvedDebugKeystore = when {
  projectDebugKeystore.isFile -> projectDebugKeystore
  userDebugKeystore.isFile -> userDebugKeystore
  else -> null
}

val localVersionCode = 67
val explicitVersionCode =
  envValue("VERSION_CODE").toIntOrNull()
    ?: (findProperty("versionCode") as? String)?.toIntOrNull()
val ciRunNumber = envValue("GITHUB_RUN_NUMBER").toIntOrNull()
val resolvedVersionCode =
  explicitVersionCode
    ?: ciRunNumber?.let { 1000 + it }
    ?: localVersionCode

android {
  namespace = "us.lemesh.nodedb"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.lemesh.nodedbmap"
    minSdk = 26
    targetSdk = 36
    versionCode = resolvedVersionCode
    versionName = "$resolvedVersionCode.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    create("release") {
      if (hasReleaseSigning) {
        storeFile = releaseKeystoreFile
        storePassword = releaseStorePassword
        keyAlias = releaseKeyAlias
        keyPassword = releaseKeyPassword
      }
    }
    create("debugConfig") {
      if (resolvedDebugKeystore != null) {
        storeFile = resolvedDebugKeystore
        storePassword = "android"
        keyAlias = "androiddebugkey"
        keyPassword = "android"
      }
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = if (hasReleaseSigning) {
        signingConfigs.getByName("release")
      } else if (resolvedDebugKeystore != null) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
    }
    debug {
      signingConfig = if (resolvedDebugKeystore != null) {
        signingConfigs.getByName("debugConfig")
      } else {
        signingConfigs.getByName("debug")
      }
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "1024m"
        it.forkEvery = 1
        it.timeout.set(Duration.ofMinutes(25))
        it.testLogging {
          events("failed", "skipped")
          exceptionFormat = TestExceptionFormat.FULL
        }
        it.addTestListener(object : TestListener {
          override fun beforeSuite(suite: TestDescriptor) {
            suite.className?.let { className ->
              println("Running $className")
            }
          }
          override fun afterSuite(suite: TestDescriptor, result: TestResult) {}
          override fun beforeTest(testDescriptor: TestDescriptor) {}
          override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {}
        })
      }
    }
  }
  lint {
    checkReleaseBuilds = false
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

kotlin {
  compilerOptions {
    freeCompilerArgs.add("-Xbackend-threads=4")
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)
  implementation(libs.osmdroid.android)
  implementation(libs.meshtastic.protobufs)
  implementation(libs.zxing.core)
  implementation(libs.androidx.window)
  implementation(libs.androidx.webkit)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.view)
  implementation(libs.okhttp)
  implementation("androidx.security:security-crypto:1.1.0-alpha06")
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

tasks.register("exportShareableApk") {
  val apkDir = layout.buildDirectory.dir("outputs/apk/debug")
  val destFile = layout.buildDirectory.file("outputs/share/LEMesh-Horizon-Share.apk")
  inputs.files(apkDir.map { dir -> dir.asFileTree.matching { include("*.apk") } })
  outputs.file(destFile)
  mustRunAfter(tasks.matching { it.name == "packageDebug" || it.name == "createDebugApkListingFileRedirect" })
  doLast {
    val apk = apkDir.get().asFile.listFiles()
      ?.firstOrNull { it.isFile && it.extension.equals("apk", ignoreCase = true) }
    if (apk != null) {
      val outFile = destFile.get().asFile
      outFile.parentFile?.mkdirs()
      apk.copyTo(outFile, overwrite = true)
    }
  }
}

tasks.register<Delete>("cleanRootShareApk") {
  delete(rootProject.layout.projectDirectory.file("LEMesh-Horizon-Share.apk"))
}
