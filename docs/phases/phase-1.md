# Phase 1 build sheet: Foundation

Plan 0.3, prepared 2026-12-28. Branch `phase-1-foundation`. Read with `docs/sdlc/implementation-plan.md` (Phase 1), TRD §2, §5 (first block), §11, §12 and `docs/release/release-plan.md`.

Every file here was built and run together before it was written down. **Copy it exactly.** Don't tidy, shorten or modernise it. If a command gives another result than the one written here, stop and report the command and its output.

## 0. How to work
1. Do P1.1 to P1.7 in this order. One commit per step: `P1.1: Gradle project`, and so on.
2. A block headed **File** is the whole file. A block headed **Append** goes to the end of a file that is already there.
3. End every file with one line break. Use spaces, never tabs.
4. After each step run the commands under **Verify**, then `./gradlew check`, then commit.
5. Change nothing under **Already in the branch**. If one of these files seems wrong, stop and report it.

### Already in the branch
Binary, generated or long files. They are finished and proven. Don't write them again.

| File | What it is |
|---|---|
| `gradlew`, `gradlew.bat`, `gradle/wrapper/*` | Gradle 9.6.0 wrapper with `distributionSha256Sum`. `gradle-wrapper.jar` has SHA-256 `497c8c2a7e5031f6aa847f88104aa80a93532ec32ee17bdb8d1d2f67a194a9c7` |
| `gradle/libs.versions.toml` | Every version of TRD §2.1 |
| `gradle/verification-metadata.xml` | SHA-256 of every dependency, see P1.3 |
| `config/preview.p12` | The public preview key (release plan §3). Certificate SHA-256 `fbedc6c5600715d0e99ec031564abdadb18cc628494997fc1f5e033add8dbf21` |
| `config/manifest-allowlist.json`, `config/min-device-tests.txt`, `version.txt` | Settings of the checks; the version text |
| `scripts/` | All check scripts, with their bad examples in `scripts/tests/` |
| `app/src/test/snapshots/*.png` | The two pictures of the placeholder screen |
| `.gitignore`, `.gitattributes` | Keeps keys out; keeps line endings and fixtures as they are |

### Before you start
| Command | Expected |
|---|---|
| `java -version` | 21 |
| `cat local.properties` | One line, `sdk.dir=` and the folder of the Android SDK. Not committed. Make it if it is missing |
| `ls $ANDROID_HOME/platforms/android-37.2 $ANDROID_HOME/build-tools/37.0.0` | Both exist |
| `python3 --version` | 3.9 or later |
| `git rev-parse --is-shallow-repository` | `false` |
| `./gradlew --version` | Gradle 9.6.0. It checks the hash of the download |

### Traps
- **AGP 9 compiles Kotlin itself.** Never apply `org.jetbrains.kotlin.android`.
- **A failing Python check** shows in Gradle only as `Process 'command 'python3'' finished with non-zero exit value 1`. Run the script itself to see why, for example `python3 -B scripts/check_forbidden.py`.
- **`testDebugUnitTest` alone never compares pictures.** `check` and `verifyRoborazziDebug` do.
- **Emulator test names can't hold spaces.** Android 10 refuses them and the build stops with "Space characters in SimpleName".
- **Lint warnings are errors.** Fix the cause. Don't add a `disable` or a baseline.
- **The app name has two keys.** `launcher_name` is the name under the icon and differs per build type. `app_name` is used inside the app and never changes, so pictures stay the same.
- **Never raise the two numbers in `Screenshots.kt`,** and never run `recordRoborazziDebug` to make a red picture green without looking at it.
- **A new dependency or version** also needs new hashes, written with an empty cache, see P1.3. Local settings that use a mirror of Maven Central must never get into the repository.

---
## P1.1 Gradle project
Order: Gradle files, resources, code. There are no tests in this step.

**File** `settings.gradle.kts`

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ClipTiffin"
include(":app")
```

**File** `build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.kover) apply false
}
```

**File** `gradle.properties`

```properties
org.gradle.jvmargs=-Xmx4g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8
org.gradle.caching=true
org.gradle.parallel=true
org.gradle.configuration-cache=true

android.useAndroidX=true

# Paths in screenshot tests start at app/src/test/snapshots, set in app/build.gradle.kts.
roborazzi.record.filePathStrategy=relativePathFromRoborazziContextOutputDirectory
```

**File** `app/build.gradle.kts`

```kotlin
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
    alias(libs.plugins.kover)
}

val appVersion = providers.fileContents(rootProject.layout.projectDirectory.file("version.txt")).asText.get().trim()
require(Regex("""\d+\.\d+\.\d+(-rc\.\d+)?""").matches(appVersion)) { "version.txt must hold one version, such as 0.1.0" }

/** What a git command prints, or null when git, the repository or its history is missing. */
fun git(vararg arguments: String): String? = try {
    val result = providers.exec {
        workingDir = rootDir
        commandLine(listOf("git") + arguments)
        isIgnoreExitValue = true
    }
    result.standardOutput.asText.get().trim().takeIf { result.result.get().exitValue == 0 }
} catch (_: Exception) {
    null
}

// The version code is the number of commits, so it needs the whole history (release plan section 2).
// Someone who builds from a source archive has no history and passes -PversionCode=<number>.
val appVersionCode = providers.gradleProperty("versionCode").orNull?.toInt()
    ?: git("rev-list", "--count", "HEAD")?.toInt()?.takeIf { git("rev-parse", "--is-shallow-repository") == "false" }
    ?: throw GradleException(
        "The version code is the number of commits, and git can't tell it here. " +
            "Install git and clone the full history (git fetch --unshallow), or pass -PversionCode=<number>.",
    )

// GitHub's emulators are x86_64. -PsmokeAbi=x86_64 builds the preview app for them.
val previewAbi = providers.gradleProperty("smokeAbi").getOrElse("arm64-v8a")
require(previewAbi in setOf("arm64-v8a", "x86_64")) { "smokeAbi must be arm64-v8a or x86_64, not '$previewAbi'" }

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

android {
    namespace = "app.cliptiffin"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "app.cliptiffin"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // This key is public on purpose. It signs only app.cliptiffin.preview, so that every test
        // build installs over the one before. It proves nothing about who made an APK, and it must
        // never sign the release app: scripts/check_release_apk.sh fails if it does.
        // See docs/release/release-plan.md section 3.
        create("preview") {
            storeFile = rootProject.file("config/preview.p12")
            storeType = "PKCS12"
            storePassword = "cliptiffin-preview"
            keyAlias = "preview"
            keyPassword = "cliptiffin-preview"
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Always unsigned here. The owner's key is used only by the release workflow, without Gradle.
            signingConfig = null
            ndk { abiFilters += "arm64-v8a" }
        }
        // The release build under another name, so it can be kept next to the real app.
        create("preview") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".preview"
            signingConfig = signingConfigs.getByName("preview")
            ndk {
                abiFilters.clear()
                abiFilters += previewAbi
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        // The download engine runs its programs from the extracted native library folder.
        jniLibs { useLegacyPackaging = true }
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        // Versions are fixed in the TRD, so "a newer one exists" must not turn a build red.
        disable += listOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
        // The app is for phones, and the engine doubles the size with every ABI.
        disable += "ChromeOsAbiSupport"
        // P2.2 adds all texts and icons long before the screens that use them. P10.1 removes this line.
        disable += "UnusedResources"
    }
}

ksp {
    arg("room.schemaLocation", layout.projectDirectory.dir("schemas").asFile.path)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.core.ktx)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.work.runtime)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui.compose)
    implementation(libs.coil.compose)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.ytdl.library)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.turbine)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.room.testing)
    testImplementation(libs.work.testing)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.okhttp.tls)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.truth)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.compose.ui.test.junit4.accessibility)
    androidTestImplementation(libs.work.testing)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.okhttp.tls)
}
```

**File** `app/proguard-rules.pro`

```text
# The download engine is called from its native part and reads JSON by reflection.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-dontwarn java.beans.**
-dontwarn org.w3c.dom.**

# A copied error keeps its line numbers. Names are still shortened.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
```

**File** `app/src/main/AndroidManifest.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <!-- A step adds a permission only when it needs it. config/manifest-allowlist.json lists what is allowed. -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_DATA_SYNC" />

    <application
        android:name=".ClipTiffinApp"
        android:allowBackup="false"
        android:dataExtractionRules="@xml/data_extraction_rules"
        android:fullBackupContent="@xml/full_backup_content"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/launcher_name"
        android:networkSecurityConfig="@xml/network_security_config"
        android:supportsRtl="true"
        android:theme="@style/Theme.ClipTiffin"
        android:usesCleartextTraffic="false">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <!-- WorkManager declares this service without a type, and Android stops the app without one. -->
        <service
            android:name="androidx.work.impl.foreground.SystemForegroundService"
            android:foregroundServiceType="dataSync"
            tools:node="merge" />
    </application>
</manifest>
```

**File** `app/src/main/res/xml/data_extraction_rules.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Android 12 and later. Nothing leaves the phone through backup or a device transfer. -->
<data-extraction-rules>
    <cloud-backup>
        <exclude domain="root" />
        <exclude domain="file" />
        <exclude domain="database" />
        <exclude domain="sharedpref" />
        <exclude domain="external" />
        <exclude domain="device_root" />
        <exclude domain="device_file" />
        <exclude domain="device_database" />
        <exclude domain="device_sharedpref" />
    </cloud-backup>
    <device-transfer>
        <exclude domain="root" />
        <exclude domain="file" />
        <exclude domain="database" />
        <exclude domain="sharedpref" />
        <exclude domain="external" />
        <exclude domain="device_root" />
        <exclude domain="device_file" />
        <exclude domain="device_database" />
        <exclude domain="device_sharedpref" />
    </device-transfer>
</data-extraction-rules>
```

**File** `app/src/main/res/xml/full_backup_content.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Android 10 and 11. The same promise as data_extraction_rules.xml. -->
<full-backup-content>
    <exclude domain="root" />
    <exclude domain="file" />
    <exclude domain="database" />
    <exclude domain="sharedpref" />
    <exclude domain="external" />
    <exclude domain="device_root" />
    <exclude domain="device_file" />
    <exclude domain="device_database" />
    <exclude domain="device_sharedpref" />
</full-backup-content>
```

**File** `app/src/main/res/xml/network_security_config.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="false">
        <trust-anchors>
            <certificates src="system" />
        </trust-anchors>
    </base-config>
</network-security-config>
```

**File** `app/src/debug/res/xml/network_security_config.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Replaces the main file in the debug app only, so a tester can inspect its traffic. -->
<network-security-config>
    <debug-overrides>
        <trust-anchors>
            <certificates src="user" />
        </trust-anchors>
    </debug-overrides>
    <base-config cleartextTrafficPermitted="false">
        <trust-anchors>
            <certificates src="system" />
        </trust-anchors>
    </base-config>
</network-security-config>
```

**File** `app/src/main/res/values/strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <!-- Under the icon. The debug and preview apps replace it, so that three icons can be told apart. -->
    <string name="launcher_name">ClipTiffin</string>
    <!-- Inside the app, the same in every build. -->
    <string name="app_name">ClipTiffin</string>
    <string name="set_app_version">Version %1$s</string>
</resources>
```

**File** `app/src/debug/res/values/strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="launcher_name">ClipTiffin Debug</string>
</resources>
```

**File** `app/src/preview/res/values/strings.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="launcher_name">ClipTiffin Preview</string>
</resources>
```

**File** `app/src/main/res/values/colors.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Only what Android draws before Compose starts. Everything else is in ui/theme. -->
<resources>
    <color name="window_background">#F4F5F7</color>
    <color name="launcher_background">#FFC83D</color>
    <color name="launcher_foreground">#2A1F00</color>
</resources>
```

**File** `app/src/main/res/values-night/colors.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="window_background">#101216</color>
</resources>
```

**File** `app/src/main/res/values/themes.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.ClipTiffin" parent="android:Theme.Material.Light.NoActionBar">
        <item name="android:windowBackground">@color/window_background</item>
    </style>
</resources>
```

**File** `app/src/main/res/values-night/themes.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.ClipTiffin" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">@color/window_background</item>
    </style>
</resources>
```

**File** `app/src/main/res/mipmap-anydpi/ic_launcher.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
```

**File** `app/src/main/res/drawable/ic_launcher_foreground.xml`

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Two stacked tins, the Library icon in the mockups. Kept inside the 66 dp safe circle. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <path
        android:pathData="M38,34 H70 A5,5 0 0 1 75,39 V46 A5,5 0 0 1 70,51 H38 A5,5 0 0 1 33,46 V39 A5,5 0 0 1 38,34 Z"
        android:strokeColor="@color/launcher_foreground"
        android:strokeWidth="5" />
    <path
        android:pathData="M38,57 H70 A5,5 0 0 1 75,62 V69 A5,5 0 0 1 70,74 H38 A5,5 0 0 1 33,69 V62 A5,5 0 0 1 38,57 Z"
        android:strokeColor="@color/launcher_foreground"
        android:strokeWidth="5" />
</vector>
```

**File** `app/src/main/java/app/cliptiffin/ui/theme/Theme.kt`

```kotlin
package app.cliptiffin.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Only the roles the placeholder uses, from design brief section 4. Step P2.1 replaces this file. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF17191E),
    onPrimary = Color(0xFFF4F5F7),
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF17191E),
    surface = Color(0xFFF4F5F7),
    onSurface = Color(0xFF17191E),
    onSurfaceVariant = Color(0xFF545A65),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFECEEF2),
    onPrimary = Color(0xFF17191E),
    background = Color(0xFF101216),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF101216),
    onSurface = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFFA9B0BC),
)

@Composable
fun ClipTiffinTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
```

**File** `app/src/main/java/app/cliptiffin/ui/placeholder/PlaceholderScreen.kt`

```kotlin
package app.cliptiffin.ui.placeholder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.cliptiffin.R

/** Shown until phase 4 adds the library. The version tells which build is on the phone. */
@Composable
fun PlaceholderScreen(version: String) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.safeDrawingPadding(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(R.string.set_app_version, version),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
```

**File** `app/src/main/java/app/cliptiffin/MainActivity.kt`

```kotlin
package app.cliptiffin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.cliptiffin.ui.placeholder.PlaceholderScreen
import app.cliptiffin.ui.theme.ClipTiffinTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ClipTiffinTheme {
                PlaceholderScreen(version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
        }
    }
}
```

**File** `app/src/main/java/app/cliptiffin/ClipTiffinApp.kt`

```kotlin
package app.cliptiffin

import android.app.Application
import android.os.Build
import android.os.StrictMode

class ClipTiffinApp : Application() {

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) watchForMistakes()
    }

    /** Debug only: Android writes a log entry when the main thread is blocked or something leaks. */
    private fun watchForMistakes() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectActivityLeaks()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectFileUriExposure()
                .detectContentUriWithoutPermission()
                .detectCleartextNetwork()
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) detectUnsafeIntentLaunch() }
                .penaltyLog()
                .build(),
        )
    }
}
```

### Verify P1.1
| Command | Expected |
|---|---|
| `./gradlew assembleDebug assemblePreview assembleRelease` | `BUILD SUCCESSFUL`. The first run takes 5 to 15 minutes |
| `ls app/build/outputs/apk/*/*.apk` | `app-debug.apk`, `app-preview.apk`, `app-release-unsigned.apk` |
| `scripts/check_release_apk.sh app/build/outputs/apk/release/app-release-unsigned.apk 36700160` | `OK: app.cliptiffin 0.1.0 (<commits>), arm64-v8a, <about 20.6 million> bytes, unsigned` |
| `scripts/pack_preview.sh app/build/outputs/apk/preview/app-preview.apk build/preview` | `OK: app.cliptiffin.preview 0.1.0 (<commits>), arm64-v8a, signed with the preview key` |

The two scripts need `ANDROID_HOME`. `<commits>` is the number from `git rev-list --count HEAD` when you built; after a commit, build again before `pack_preview.sh`.

---
## P1.2 Shared core and contracts
Order: append the test set-up, write the tests, see them fail to compile, write the code.

**Append** to `app/build.gradle.kts`

```kotlin
// --- Tests on the computer (P1.2) ---

android {
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// By itself, Robolectric downloads its Android runtime during the tests, and nobody checks it.
// Gradle fetches it instead, so it is verified and cached like every other dependency.
val robolectricRuntime = configurations.create("robolectricRuntime") {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies {
    robolectricRuntime(libs.robolectric.android36)
}
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricRuntime)
    into(layout.buildDirectory.dir("robolectric"))
}

tasks.withType<Test>().configureEach {
    inputs.files(robolectricJars).withPropertyName("robolectricJars").withPathSensitivity(PathSensitivity.NAME_ONLY)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric").get().asFile.path)
    systemProperty("user.language", "en")
    systemProperty("user.country", "US")
    systemProperty("user.timezone", "UTC")
    maxHeapSize = "2g"
}
```

**File** `app/src/test/resources/robolectric.properties`

```properties
sdk=36
qualifiers=en-rUS-w412dp-h915dp-xxhdpi
graphicsMode=NATIVE
```

**File** `app/src/test/java/app/cliptiffin/fakes/FakeClock.kt`

```kotlin
package app.cliptiffin.fakes

import app.cliptiffin.core.Clock

/** Starts at 2026-01-01 00:00 UTC and moves only when a test says so. */
class FakeClock(var time: Long = 1_767_225_600_000) : Clock {

    override fun now(): Long = time

    fun advanceBy(milliseconds: Long) {
        time += milliseconds
    }
}
```

**File** `app/src/test/java/app/cliptiffin/fakes/FakeNetwork.kt`

```kotlin
package app.cliptiffin.fakes

import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import kotlinx.coroutines.flow.MutableStateFlow

class FakeNetwork(initial: NetworkState = NetworkState.UNMETERED) : NetworkMonitor {
    override val state = MutableStateFlow(initial)
}
```

**File** `app/src/test/java/app/cliptiffin/ContractsTest.kt`

```kotlin
package app.cliptiffin

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.Clock
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.Ready
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeNetwork
import com.google.common.truth.Truth.assertThat
import kotlin.enums.EnumEntries
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Test

/** Uses every type of TRD section 5 once. Each later step adds its own types here. */
class ContractsTest {

    @Test
    fun `TC-CON-1 outcome and error`() {
        val ok: Outcome<Int> = Outcome.Ok(1)
        val err: Outcome<Int> = Outcome.Err(
            AppError(ErrorCode.STORAGE_FULL, detail = "redacted", retryAtMs = 5, bytesNeeded = 7),
        )

        assertThat(listOf(ok, err).map(::describe)).containsExactly("1", "STORAGE_FULL redacted 5 7").inOrder()
        assertThat(AppError(ErrorCode.OFFLINE)).isEqualTo(AppError(ErrorCode.OFFLINE, null, null, null))
    }

    @Test
    fun `TC-CON-1 retry policy of every error`() {
        val byPolicy = ErrorCode.entries.groupBy({ it.retry }, { it.name })

        assertThat(byPolicy).containsExactly(
            RetryPolicy.AUTO, listOf("OFFLINE"),
            RetryPolicy.LATER, listOf("BOT_CHECK", "RATE_LIMITED", "LIVE_NOT_SUPPORTED", "SERVICE_LIMIT"),
            RetryPolicy.AFTER_FIX, listOf("STORAGE_FULL", "SERVICE_KEY_NEEDED", "SERVICE_KEY_REJECTED"),
            RetryPolicy.UPDATE_ENGINE, listOf("FORMAT_UNAVAILABLE", "EXTRACTOR_OUTDATED"),
            RetryPolicy.MANUAL,
            listOf("ENGINE_NOT_READY", "MERGE_FAILED", "TRANSCRIBE_FAILED", "DELETE_FAILED", "CANCELLED", "UNKNOWN"),
            RetryPolicy.NEVER,
            listOf(
                "NO_LINK", "UNSUPPORTED_SITE", "NOT_A_VIDEO", "LOGIN_REQUIRED", "PRIVATE_OR_REMOVED",
                "AGE_RESTRICTED", "GEO_BLOCKED", "TOO_LONG", "NO_SPEECH", "BAD_FILE", "BAD_LIBRARY_FILE",
            ),
        )
    }

    @Test
    fun `TC-CON-1 names stored in the database`() {
        assertThat(names(Platform.entries)).isEqualTo("YOUTUBE FACEBOOK")
        assertThat(names(MediaKind.entries)).isEqualTo("VIDEO AUDIO")
        assertThat(names(DownloadKind.entries)).isEqualTo("VIDEO AUDIO SPEECH")
        assertThat(names(VideoQuality.entries)).isEqualTo("BEST P720 P480 DATA_SAVER")
        assertThat(names(JobType.entries)).isEqualTo("VIDEO AUDIO TRANSCRIPT")
        assertThat(names(JobState.entries)).isEqualTo("QUEUED RUNNING DONE FAILED CANCELLED")
        assertThat(names(JobStage.entries)).isEqualTo("FETCHING DOWNLOADING FINISHING TRANSCRIBING")
        assertThat(names(MetaState.entries)).isEqualTo("PENDING BASIC OK FAILED")
        assertThat(names(WatchState.entries)).isEqualTo("NOT_WATCHED WATCHING WATCHED")
        assertThat(names(TranscriptSource.entries)).isEqualTo("CAPTIONS AUTO_CAPTIONS SERVICE IMPORTED")
        assertThat(names(CleanupRule.entries)).isEqualTo("OFF DAYS_7")
        assertThat(names(ThemeChoice.entries)).isEqualTo("SYSTEM LIGHT DARK")
        assertThat(names(ServiceId.entries)).isEqualTo("NONE GROQ")
    }

    @Test
    fun `TC-CON-1 clock, dispatchers and network`() {
        val fakeClock = FakeClock(time = 1_000)
        fakeClock.advanceBy(500)
        val clock: Clock = fakeClock
        val network = FakeNetwork(NetworkState.METERED)
        val monitor: NetworkMonitor = network
        network.state.value = NetworkState.OFFLINE
        val main = StandardTestDispatcher()
        val dispatchers = AppDispatchers(main, io = main, default = main)

        assertThat(clock.now()).isEqualTo(1_500)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)
        assertThat(setOf(dispatchers.main, dispatchers.io, dispatchers.default)).containsExactly(main)
    }

    @Test
    fun `TC-CON-1 unfinished parts are hidden`() {
        assertThat(listOf(Ready.DOWNLOADS, Ready.WATCH_AND_SHARE, Ready.TEXT, Ready.STORAGE))
            .containsExactly(false, false, false, false)
    }

    private fun describe(outcome: Outcome<Int>): String = when (outcome) {
        is Outcome.Ok -> outcome.value.toString()
        is Outcome.Err -> with(outcome.error) { "$code $detail $retryAtMs $bytesNeeded" }
    }

    private fun names(entries: EnumEntries<*>): String = entries.joinToString(" ") { it.name }
}
```

**File** `app/src/test/java/app/cliptiffin/ClipTiffinAppTest.kt`

```kotlin
package app.cliptiffin

import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.SystemClock
import com.google.common.truth.Truth.assertThat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClipTiffinAppTest {

    private val app = ApplicationProvider.getApplicationContext<ClipTiffinApp>()

    @Test
    fun `debug app starts with main thread checks on`() {
        assertThat(app.packageName).isEqualTo("app.cliptiffin.debug")
        assertThat(StrictMode.getThreadPolicy().toString()).isNotEqualTo(StrictMode.ThreadPolicy.LAX.toString())
    }

    @Test
    fun `container holds the real clock and dispatchers`() {
        assertThat(app.container.clock).isEqualTo(SystemClock)
        assertThat(app.container.dispatchers.main).isEqualTo(Dispatchers.Main)
    }

    @Test
    fun `tests run in English and UTC on every computer`() {
        assertThat(Locale.getDefault()).isEqualTo(Locale.US)
        assertThat(TimeZone.getDefault().id).isEqualTo("UTC")
    }
}
```

**File** `app/src/test/java/app/cliptiffin/core/NetworkMonitorTest.kt`

```kotlin
package app.cliptiffin.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
class NetworkMonitorTest {

    private val connectivity = ApplicationProvider.getApplicationContext<Context>()
        .getSystemService(ConnectivityManager::class.java)
    private val shadow = shadowOf(connectivity)
    private val network = ShadowNetwork.newInstance(1)

    @Test
    fun `follows the network Android uses`() {
        shadow.setDefaultNetworkActive(false)
        shadow.setActiveNetworkInfo(null)
        val monitor = AndroidNetworkMonitor(connectivity)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)

        change(NET_CAPABILITY_VALIDATED, NET_CAPABILITY_NOT_METERED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.UNMETERED)

        change(NET_CAPABILITY_VALIDATED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.METERED)

        change(NET_CAPABILITY_NOT_METERED)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)

        change(NET_CAPABILITY_VALIDATED)
        shadow.networkCallbacks.toList().forEach { it.onLost(network) }
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)
    }

    private fun change(vararg abilities: Int) {
        val capabilities: NetworkCapabilities = ShadowNetworkCapabilities.newInstance()
        abilities.forEach { shadowOf(capabilities).addCapability(it) }
        shadow.networkCallbacks.toList().forEach { it.onCapabilitiesChanged(network, capabilities) }
    }
}
```

**File** `app/src/main/java/app/cliptiffin/core/Outcome.kt`

```kotlin
package app.cliptiffin.core

/** The answer of anything that can fail in a way the owner should hear about. */
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Err(val error: AppError) : Outcome<Nothing>
}
```

**File** `app/src/main/java/app/cliptiffin/core/AppError.kt`

```kotlin
package app.cliptiffin.core

data class AppError(
    val code: ErrorCode,
    val detail: String? = null,       // redacted text for "Copy details"; never stored
    val retryAtMs: Long? = null,      // when "Try again" becomes useful
    val bytesNeeded: Long? = null,    // STORAGE_FULL: how much more space is needed
)
enum class RetryPolicy { AUTO, LATER, AFTER_FIX, UPDATE_ENGINE, MANUAL, NEVER }

enum class ErrorCode(val retry: RetryPolicy) {
    NO_LINK(RetryPolicy.NEVER), UNSUPPORTED_SITE(RetryPolicy.NEVER), NOT_A_VIDEO(RetryPolicy.NEVER),
    OFFLINE(RetryPolicy.AUTO), LOGIN_REQUIRED(RetryPolicy.NEVER), PRIVATE_OR_REMOVED(RetryPolicy.NEVER),
    AGE_RESTRICTED(RetryPolicy.NEVER), GEO_BLOCKED(RetryPolicy.NEVER), BOT_CHECK(RetryPolicy.LATER),
    RATE_LIMITED(RetryPolicy.LATER), LIVE_NOT_SUPPORTED(RetryPolicy.LATER),
    FORMAT_UNAVAILABLE(RetryPolicy.UPDATE_ENGINE), EXTRACTOR_OUTDATED(RetryPolicy.UPDATE_ENGINE),
    ENGINE_NOT_READY(RetryPolicy.MANUAL), STORAGE_FULL(RetryPolicy.AFTER_FIX), MERGE_FAILED(RetryPolicy.MANUAL),
    SERVICE_KEY_NEEDED(RetryPolicy.AFTER_FIX), SERVICE_KEY_REJECTED(RetryPolicy.AFTER_FIX),
    SERVICE_LIMIT(RetryPolicy.LATER), TOO_LONG(RetryPolicy.NEVER), NO_SPEECH(RetryPolicy.NEVER),
    TRANSCRIBE_FAILED(RetryPolicy.MANUAL), BAD_FILE(RetryPolicy.NEVER), BAD_LIBRARY_FILE(RetryPolicy.NEVER),
    DELETE_FAILED(RetryPolicy.MANUAL), CANCELLED(RetryPolicy.MANUAL), UNKNOWN(RetryPolicy.MANUAL)
}
```

**File** `app/src/main/java/app/cliptiffin/core/Types.kt`

```kotlin
package app.cliptiffin.core

// The names are stored in the database. Renaming one loses data.

enum class Platform { YOUTUBE, FACEBOOK }
enum class MediaKind { VIDEO, AUDIO }
enum class DownloadKind { VIDEO, AUDIO, SPEECH }
enum class VideoQuality { BEST, P720, P480, DATA_SAVER }                // BEST = 1080, DATA_SAVER = 360
enum class JobType { VIDEO, AUDIO, TRANSCRIPT }
enum class JobState { QUEUED, RUNNING, DONE, FAILED, CANCELLED }
enum class JobStage { FETCHING, DOWNLOADING, FINISHING, TRANSCRIBING }
enum class MetaState { PENDING, BASIC, OK, FAILED }                     // BASIC = title and picture, no length yet
enum class WatchState { NOT_WATCHED, WATCHING, WATCHED }
enum class TranscriptSource { CAPTIONS, AUTO_CAPTIONS, SERVICE, IMPORTED }
enum class CleanupRule { OFF, DAYS_7 }
enum class ThemeChoice { SYSTEM, LIGHT, DARK }
enum class ServiceId { NONE, GROQ }
```

**File** `app/src/main/java/app/cliptiffin/core/Clock.kt`

```kotlin
package app.cliptiffin.core

interface Clock {
    /** Epoch milliseconds. */
    fun now(): Long
}

/** The only place that reads the time of the phone. Tests use FakeClock. */
object SystemClock : Clock {
    override fun now(): Long = System.currentTimeMillis()
}
```

**File** `app/src/main/java/app/cliptiffin/core/AppDispatchers.kt`

```kotlin
package app.cliptiffin.core

import kotlinx.coroutines.CoroutineDispatcher

class AppDispatchers(val main: CoroutineDispatcher, val io: CoroutineDispatcher, val default: CoroutineDispatcher)
```

**File** `app/src/main/java/app/cliptiffin/core/NetworkMonitor.kt`

```kotlin
package app.cliptiffin.core

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class NetworkState { OFFLINE, METERED, UNMETERED }

interface NetworkMonitor {
    val state: StateFlow<NetworkState>
}

/** Follows the network Android uses by default. Lives as long as the app, so it is never unregistered. */
class AndroidNetworkMonitor(connectivity: ConnectivityManager) : NetworkMonitor {

    override val state = MutableStateFlow(
        connectivity.getNetworkCapabilities(connectivity.activeNetwork).toState(),
    )

    init {
        connectivity.registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    state.value = capabilities.toState()
                }

                override fun onLost(network: Network) {
                    state.value = NetworkState.OFFLINE
                }
            },
        )
    }
}

/** A network counts only when Android has reached the internet through it, so a hotel login page is OFFLINE. */
private fun NetworkCapabilities?.toState(): NetworkState = when {
    this == null || !hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> NetworkState.OFFLINE
    hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) -> NetworkState.UNMETERED
    else -> NetworkState.METERED
}
```

**File** `app/src/main/java/app/cliptiffin/core/Ready.kt`

```kotlin
package app.cliptiffin.core

/**
 * Finished parts of the app. A control whose constant is false isn't shown.
 * Phases 6, 7, 8 and 9 switch on one each, and phase 9 then deletes this file.
 */
object Ready {
    const val DOWNLOADS = false
    const val WATCH_AND_SHARE = false
    const val TEXT = false
    const val STORAGE = false
}
```

**File** `app/src/main/java/app/cliptiffin/AppContainer.kt`

```kotlin
package app.cliptiffin

import android.content.Context
import android.net.ConnectivityManager
import app.cliptiffin.core.AndroidNetworkMonitor
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.SystemClock
import kotlinx.coroutines.Dispatchers

/** Builds the objects the app shares. Workers and screens get them from ClipTiffinApp.container. */
class AppContainer(context: Context) {

    val dispatchers = AppDispatchers(main = Dispatchers.Main, io = Dispatchers.IO, default = Dispatchers.Default)

    val clock: Clock = SystemClock

    val network: NetworkMonitor by lazy {
        AndroidNetworkMonitor(context.getSystemService(ConnectivityManager::class.java))
    }
}
```

**Replace** the whole of `ClipTiffinApp.kt`:

**File** `app/src/main/java/app/cliptiffin/ClipTiffinApp.kt`

```kotlin
package app.cliptiffin

import android.app.Application
import android.os.Build
import android.os.StrictMode

class ClipTiffinApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        if (BuildConfig.DEBUG) watchForMistakes()
    }

    /** Debug only: Android writes a log entry when the main thread is blocked or something leaks. */
    private fun watchForMistakes() {
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .detectCustomSlowCalls()
                .penaltyLog()
                .build(),
        )
        StrictMode.setVmPolicy(
            StrictMode.VmPolicy.Builder()
                .detectActivityLeaks()
                .detectLeakedClosableObjects()
                .detectLeakedRegistrationObjects()
                .detectFileUriExposure()
                .detectContentUriWithoutPermission()
                .detectCleartextNetwork()
                .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) detectUnsafeIntentLaunch() }
                .penaltyLog()
                .build(),
        )
    }
}
```

### Verify P1.2
| Command | Expected |
|---|---|
| `./gradlew :app:testDebugUnitTest` | `BUILD SUCCESSFUL`; 9 tests: `ContractsTest` 5 (TC-CON-1), `ClipTiffinAppTest` 3, `NetworkMonitorTest` 1 |
| `grep -ln "import android" app/src/main/java/app/cliptiffin/core/*.kt` | Only `NetworkMonitor.kt` |

---
## P1.3 Dependency verification
`gradle/verification-metadata.xml` and `distributionSha256Sum` are already in the branch. This step proves them. Write no file.

**What the file covers:** `check`, `assembleDebug`, `assemblePreview`, `assembleRelease`, `assembleDebugAndroidTest`, `recordRoborazziDebug` and the tools of `connectedDebugAndroidTest`; also the Windows and Mac versions of `aapt2`, so the project builds on any computer. Source and documentation archives, which only the editor downloads, are not checked.

### Verify P1.3
| Command | Expected |
|---|---|
| `grep distributionSha256Sum gradle/wrapper/gradle-wrapper.properties` | `bbaeb2fef8710818cf0e261201dab964c572f92b942812df0c3620d62a529a01`. Compare it with "Binary-only" of 9.6.0 on gradle.org/release-checksums. If that page is blocked for you, write so in the hand-over |
| `GRADLE_USER_HOME=$(mktemp -d) ./gradlew check assembleDebug assemblePreview assembleRelease assembleDebugAndroidTest` | `BUILD SUCCESSFUL` with an empty cache. Downloads about 1.5 GB. In a place that needs a mirror, copy the mirror's `init.d` file into the new folder first |
| TC-CI-2: `cp gradle/verification-metadata.xml /tmp/v.xml`, then `sed -i '/<component group="androidx.activity" name="activity-compose"/,/<\/component>/ s/<sha256 value="./<sha256 value="0/' gradle/verification-metadata.xml`, then `./gradlew :app:compileDebugKotlin` | `BUILD FAILED` with `Dependency verification failed` and the name `activity-compose` |
| `cp /tmp/v.xml gradle/verification-metadata.xml`, then `git diff --stat gradle` | Empty |

If the first character of a hash was already `0`, change it to `1` instead.

Commit this step with `git commit --allow-empty -m "P1.3: Dependency verification proven"`.

**Later, when a phase adds or changes a dependency:**
```bash
export GRADLE_USER_HOME=$(mktemp -d)   # must be empty, see below
./gradlew --continue --write-verification-metadata sha256 check assembleDebug assemblePreview assembleRelease assembleDebugAndroidTest connectedDebugAndroidTest
unset GRADLE_USER_HOME
git diff gradle/verification-metadata.xml   # only the new dependency and what it brings may be added
```
- `connectedDebugAndroidTest` fails with "No connected devices" on a computer without an emulator. That is fine; its tools are written down before that.
- **Always start with an empty cache.** With a used one Gradle leaves out parent and BOM files that it has read before. Your build then works, and the pull request fails with `Checksums are missing from verification metadata`.
- If the run crashes ("Gradle build daemon disappeared", mostly too little memory), its cache is used but nothing was written. Delete it and start again with a new empty one. To save memory, run the tasks one after another with the same cache; every single run must finish.
- For a new version of `aapt2`, also add the `-osx` and `-windows` files by hand, as they are now.

Never delete the file, set `verify-metadata` to false, or use `--dependency-verification=off` or `lenient`.

---
## P1.4 Pattern, manifest and workflow checks
The scripts are already in the branch. Each one tests itself on its bad examples before every run. This step connects them to Gradle.

**Append** to `app/build.gradle.kts`

```kotlin
// --- Checks of the repository (P1.4) ---

// Windows installs Python as "python". -Ppython=<path> chooses another one.
val python = providers.gradleProperty("python")
    .getOrElse(if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3")

fun repoCheck(name: String, script: String, what: String) = tasks.register<Exec>(name) {
    group = "verification"
    description = what
    workingDir = rootDir
    commandLine(python, "-B", "scripts/$script")
}

val checkForbidden = repoCheck("checkForbidden", "check_forbidden.py", "Fails on code the rules forbid.")
val checkFixtures = repoCheck("checkFixtures", "check_fixtures.py", "Checks the test fixtures.")
val checkWorkflows = repoCheck("checkWorkflows", "check_workflows.py", "Checks the GitHub workflows.")
val checkManifest = repoCheck("checkManifest", "check_manifest.py", "Checks the merged release manifest.")

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        checkManifest.configure {
            inputs.file(manifest)
            argumentProviders.add { listOf(manifest.get().asFile.path) }
        }
    }
}

val repoChecks = tasks.register("repoChecks") {
    group = "verification"
    description = "Runs every check in scripts/. Each one tests itself on its bad examples first."
    dependsOn(checkForbidden, checkFixtures, checkWorkflows, checkManifest)
}
tasks.named("check") { dependsOn(repoChecks) }
```

### Verify P1.4
| Command | Expected |
|---|---|
| `for s in forbidden manifest workflows fixtures; do python3 -B scripts/check_$s.py --self-test; done` | Four lines ending in `self-test: OK` (TC-CI-3) |
| `./gradlew -q repoChecks` | `Forbidden patterns: OK`, `Release manifest: OK`, `Workflows (0 files): OK`, `Fixtures: OK` in any order (TC-SEC-4, TC-SEC-9, TC-BAK-1) |
| Put `allowBackup="true"` in the main manifest, run `./gradlew checkManifest`, put it back | `BUILD FAILED`; `application: allowBackup is true, allowed is false` |
| Write `fun q() { Thread.sleep(1) }` to `app/src/test/java/Zz.kt`, run `./gradlew checkForbidden`, delete the file | `BUILD FAILED`; `app/src/test/java/Zz.kt:1: Never sleep` |

---
## P1.5 Tests, screenshots and coverage set up

**Append** to `app/build.gradle.kts`

```kotlin
// --- Fixtures, screenshots and coverage (P1.5) ---

android {
    sourceSets {
        // Tests read a shared case file as "/fixtures/<name>".
        getByName("test").resources.directories += rootProject.file("docs/testing").path
        // The same fakes work on the emulator.
        getByName("androidTest").kotlin.directories += file("src/test/java/app/cliptiffin/fakes").path
    }
}

roborazzi {
    outputDir.set(layout.projectDirectory.dir("src/test/snapshots"))
}

// Coverage counts only where there is no Android (TRD section 12.1). Screens have screenshots.
kover {
    reports {
        filters {
            includes {
                classes(
                    "app.cliptiffin.core.*",
                    "app.cliptiffin.link.*",
                    "app.cliptiffin.watch.*",
                    "app.cliptiffin.engine.YtDlpCommands*",
                    "app.cliptiffin.engine.YtDlpErrorMapper*",
                    "app.cliptiffin.engine.FormatSizes*",
                    "app.cliptiffin.engine.Redactor*",
                    "app.cliptiffin.engine.ReleaseVerifier*",
                    "app.cliptiffin.files.FileNames*",
                    "app.cliptiffin.files.CleanupPolicy*",
                    "app.cliptiffin.transcript.CaptionParser*",
                    "app.cliptiffin.transcript.TranscriptExporter*",
                    "app.cliptiffin.transcript.TranscriptImporter*",
                )
            }
        }
        // Without this, "check" would also compile and test the release and preview apps.
        total {
            verify { onCheck = false }
        }
        variant("debug") {
            verify {
                rule("At least 90 % of lines in pure code") { minBound(90) }
            }
        }
    }
}

tasks.named("check") { dependsOn("verifyRoborazziDebug", "koverVerifyDebug") }
```

**File** `app/src/test/java/app/cliptiffin/testing/Fixtures.kt`

```kotlin
package app.cliptiffin.testing

/** The text of docs/testing/fixtures/[name]. */
fun fixture(name: String): String =
    checkNotNull(object {}.javaClass.getResource("/fixtures/$name")) { "No fixture $name" }.readText()
```

**File** `app/src/test/java/app/cliptiffin/testing/FixturesTest.kt`

```kotlin
package app.cliptiffin.testing

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FixturesTest {

    @Test
    fun `tests can read the shared fixtures`() {
        assertThat(fixture("captions-corrupt.vtt")).startsWith("WEBVTT")
    }
}
```

**File** `app/src/test/java/app/cliptiffin/testing/Screenshots.kt`

```kotlin
package app.cliptiffin.testing

import androidx.compose.ui.test.SemanticsNodeInteraction
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage

/**
 * Compares this node with app/src/test/snapshots/[name].png.
 * maxDistance ignores colour differences nobody can see; changeThreshold is the share of pixels
 * that may still differ. Never raise either one to make a test pass.
 */
fun SemanticsNodeInteraction.matchesScreenshot(name: String) {
    captureRoboImage(
        filePath = "$name.png",
        roborazziOptions = RoborazziOptions(
            compareOptions = RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.007f),
                changeThreshold = 0.0005f,
            ),
        ),
    )
}
```

**File** `app/src/test/java/app/cliptiffin/ui/placeholder/PlaceholderScreenTest.kt`

```kotlin
package app.cliptiffin.ui.placeholder

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.cliptiffin.testing.matchesScreenshot
import app.cliptiffin.ui.theme.ClipTiffinTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaceholderScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun light() = looksLike("placeholder-light", darkTheme = false)

    @Test
    fun dark() = looksLike("placeholder-dark", darkTheme = true)

    private fun looksLike(picture: String, darkTheme: Boolean) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = darkTheme) {
                PlaceholderScreen(version = "0.1.0 (42)")
            }
        }

        compose.onRoot().matchesScreenshot(picture)
    }
}
```

**File** `app/src/androidTest/java/app/cliptiffin/testing/DeviceScreenshots.kt`

```kotlin
package app.cliptiffin.testing

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Saves a picture for people to look at; nothing is compared. The Android plugin copies it to
 * app/build/outputs/connected_android_test_additional_output, and CI uploads it as ui-screens.
 * Does nothing when the test isn't started by Gradle.
 */
fun SemanticsNodeInteraction.saveDeviceScreenshot(name: String) {
    val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
    File(folder).mkdirs()
    File(folder, "$name.png").outputStream().use { file ->
        captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, file)
    }
}
```

**File** `app/src/androidTest/java/app/cliptiffin/MainActivityTest.kt`

```kotlin
package app.cliptiffin

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.testing.saveDeviceScreenshot
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun appStartsAndShowsItsName() {
        assertThat(FakeClock(time = 1).now()).isEqualTo(1)
        compose.onNodeWithText("ClipTiffin").assertIsDisplayed()
        compose.onRoot().saveDeviceScreenshot("placeholder")
    }
}
```

### Verify P1.5
| Command | Expected |
|---|---|
| `./gradlew check assembleDebugAndroidTest` | `BUILD SUCCESSFUL`; 12 tests on the computer |
| Move `app/src/test/snapshots/placeholder-dark.png` away, run `./gradlew check`, `git checkout app/src/test/snapshots` | `BUILD FAILED`; `PlaceholderScreenTest > dark FAILED` |
| TC-CI-1: in `Theme.kt`, light `onSurfaceVariant`, change `545A65` to `545A75`, run `./gradlew check`, change it back | `BUILD FAILED`; `PlaceholderScreenTest > light FAILED`; the difference is in `app/build/outputs/roborazzi/placeholder-light_compare.png` |
| `./gradlew check` | `BUILD SUCCESSFUL` again |
| `git status --short app/src/test/snapshots` | Empty: the pictures are unchanged |

---
## P1.6 Pull request workflow
Two local actions hold what several jobs share. All five workflow and action files pass `actionlint`.

**File** `.github/actions/gradle-setup/action.yml`

```yaml
name: Set up the build
description: Java, the Android SDK packages and Gradle, the same in every job.

inputs:
  cache:
    description: "'write' saves the Gradle cache on main, 'read' only uses it, 'off' starts clean."
    required: false
    default: read

runs:
  using: composite
  steps:
    - uses: actions/setup-java@d1374f8ac74474200d16ef8ecee22c7ae7a51880 # v6.3.0
      with:
        distribution: temurin
        java-version: 21

    - name: Install the Android SDK packages
      shell: bash
      run: |
        manager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
        # sdkmanager closes its input early, which "yes" reports as an error.
        (yes || true) | "$manager" --licenses >/dev/null
        "$manager" --install "platforms;android-37.2" "build-tools;37.0.0" "platform-tools" >/dev/null
        test -f "$ANDROID_HOME/platforms/android-37.2/android.jar"

    # Also checks gradle-wrapper.jar against Gradle's published checksums.
    - uses: gradle/actions/setup-gradle@e8fca55a592a1b6a1217db26eec54c8faaf5aceb # v6.5.0
      with:
        cache-provider: basic
        cache-disabled: ${{ inputs.cache == 'off' }}
        cache-read-only: ${{ inputs.cache != 'write' || github.ref != 'refs/heads/main' }}
```

**File** `.github/actions/device-tests/action.yml`

```yaml
name: Device tests
description: Boots an emulator, runs scripts/run_device_tests.sh and uploads the pictures and reports.

inputs:
  api-level:
    description: Android API level of the emulator
    required: true
  target:
    description: Kind of system image
    required: true
  suffix:
    description: Added to the names of the uploads, so that several jobs of one run don't collide
    required: false
    default: ""

runs:
  using: composite
  steps:
    - name: Let the emulator use hardware acceleration
      shell: bash
      run: |
        echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' \
          | sudo tee /etc/udev/rules.d/99-kvm4all.rules >/dev/null
        sudo udevadm control --reload-rules
        sudo udevadm trigger --name-match=kvm
        test -e /dev/kvm

    # Built first, so that the compiler and the emulator don't compete.
    - name: Build the test apps
      shell: bash
      run: ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

    - name: Restore the booted emulator of an earlier run
      id: snapshot
      uses: actions/cache@55cc8345863c7cc4c66a329aec7e433d2d1c52a9 # v6.1.0
      with:
        path: |
          ~/.android/avd/*
          ~/.android/adb*
        key: avd-${{ runner.os }}-${{ inputs.api-level }}-${{ inputs.target }}-1

    # If this fails, the first try below boots from nothing, so it isn't an error yet.
    - name: Boot once and keep the snapshot
      if: steps.snapshot.outputs.cache-hit != 'true'
      continue-on-error: true
      uses: reactivecircus/android-emulator-runner@a421e43855164a8197daf9d8d40fe71c6996bb0d # v2.38.0
      with:
        api-level: ${{ inputs.api-level }}
        target: ${{ inputs.target }}
        arch: x86_64
        profile: pixel_6
        cores: 4
        emulator-boot-timeout: 300
        force-avd-creation: false
        emulator-options: -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none
        script: echo "The snapshot is ready"

    - name: Run on the emulator
      id: first
      continue-on-error: true
      uses: reactivecircus/android-emulator-runner@a421e43855164a8197daf9d8d40fe71c6996bb0d # v2.38.0
      with:
        api-level: ${{ inputs.api-level }}
        target: ${{ inputs.target }}
        arch: x86_64
        profile: pixel_6
        cores: 4
        emulator-boot-timeout: 300
        force-avd-creation: false
        emulator-options: -no-snapshot-save -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none
        script: scripts/run_device_tests.sh

    # run_device_tests.sh writes this file as soon as the emulator is up. Without it, the emulator
    # failed to start, and one more try is fair. A failed test is never run again.
    - name: Did the emulator start?
      id: boot
      if: steps.first.outcome == 'failure'
      shell: bash
      run: |
        if [ -f build/device/started ]; then
          echo "retry=false" >> "$GITHUB_OUTPUT"
        else
          echo "::warning::The emulator didn't start. Trying once more with a new one."
          echo "retry=true" >> "$GITHUB_OUTPUT"
        fi

    - name: Run on a new emulator, only after a failed start
      id: second
      if: steps.boot.outputs.retry == 'true'
      continue-on-error: true
      uses: reactivecircus/android-emulator-runner@a421e43855164a8197daf9d8d40fe71c6996bb0d # v2.38.0
      with:
        api-level: ${{ inputs.api-level }}
        target: ${{ inputs.target }}
        arch: x86_64
        profile: pixel_6
        cores: 4
        emulator-boot-timeout: 300
        force-avd-creation: true
        emulator-options: -no-snapshot -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none
        script: scripts/run_device_tests.sh

    - name: Upload the screenshots
      if: always()
      uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
      with:
        name: ui-screens${{ inputs.suffix }}
        path: build/device/ui-screens
        if-no-files-found: warn
        retention-days: 14

    - name: Upload the reports
      if: always()
      uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
      with:
        name: device-reports${{ inputs.suffix }}
        path: |
          build/device/*.txt
          app/build/reports/androidTests
          app/build/outputs/androidTest-results
        if-no-files-found: warn
        retention-days: 14

    - name: Result
      if: always()
      shell: bash
      env:
        FIRST: ${{ steps.first.outcome }}
        SECOND: ${{ steps.second.outcome }}
      run: |
        echo "First try: $FIRST. Second try: $SECOND."
        [ "$FIRST" = success ] || [ "$SECOND" = success ]
```

**File** `.github/workflows/ci.yml`

```yaml
name: CI

on:
  pull_request:
  push:
    branches: [main]

permissions:
  contents: read

concurrency:
  group: ci-${{ github.ref }}
  cancel-in-progress: ${{ github.event_name == 'pull_request' }}

jobs:
  check:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          fetch-depth: 0 # versionCode counts the commits
          persist-credentials: false

      - uses: ./.github/actions/gradle-setup
        with:
          cache: write

      - name: Lint, tests, screenshots, coverage and the repository checks
        run: ./gradlew check

      - name: Upload reports and screenshot differences
        if: failure()
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: check-reports
          path: |
            app/build/reports
            app/build/test-results
            app/build/outputs/roborazzi
          if-no-files-found: ignore
          retention-days: 14

  release-build:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          fetch-depth: 0
          persist-credentials: false

      - uses: ./.github/actions/gradle-setup

      - name: Build the release app and check its manifest
        run: ./gradlew :app:assembleRelease :app:checkManifest

      - name: At most 35 MB, arm64 only, unsigned
        run: scripts/check_release_apk.sh app/build/outputs/apk/release/app-release-unsigned.apk 36700160

  device:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          fetch-depth: 0
          persist-credentials: false

      - uses: ./.github/actions/gradle-setup

      - uses: ./.github/actions/device-tests
        with:
          api-level: 36
          target: google_apis
```

**File** `.github/workflows/device-extra.yml`

```yaml
name: Device tests on other phones

# Every night on main, and by hand on any branch.
on:
  schedule:
    - cron: "17 2 * * *"
  workflow_dispatch:

permissions:
  contents: read

concurrency:
  group: device-extra-${{ github.ref }}
  cancel-in-progress: true

jobs:
  device:
    name: device (API ${{ matrix.api-level }}, ${{ matrix.target }})
    runs-on: ubuntu-latest
    timeout-minutes: 30
    strategy:
      fail-fast: false
      matrix:
        include:
          - api-level: 29 # the oldest Android we support
            target: default
          - api-level: 36 # 16 KB memory pages
            target: google_apis_ps16k
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          fetch-depth: 0
          persist-credentials: false

      - uses: ./.github/actions/gradle-setup

      - uses: ./.github/actions/device-tests
        with:
          api-level: ${{ matrix.api-level }}
          target: ${{ matrix.target }}
          suffix: -api${{ matrix.api-level }}-${{ matrix.target }}
```

**File** `.github/dependabot.yml`

```yaml
version: 2
updates:
  # Keeps the pinned commits of our actions current. Someone reviews every one; never merged automatically.
  - package-ecosystem: github-actions
    directories:
      - /
      - /.github/actions/*
    schedule:
      interval: weekly
    cooldown:
      default-days: 7 # a bad release is usually found within days
    groups:
      actions:
        patterns: ["*"]

  # Security fixes only: a limit of 0 switches ordinary version updates off.
  # Each one also needs new checksums in gradle/verification-metadata.xml.
  - package-ecosystem: gradle
    directory: /
    schedule:
      interval: weekly
    open-pull-requests-limit: 0
```

### Verify P1.6
| Command | Expected |
|---|---|
| `python3 -B scripts/check_workflows.py` | `Workflows (4 files): OK` |
| `scripts/run_device_tests.sh --count /nonexistent; echo $?` | `0 device tests finished, at least 1 expected`, `FAIL: too few device tests`, `1` |
| `git ls-files -s gradlew scripts/*.sh scripts/check_*.py` | Mode `100755` for all except `scripts/apk_tools.sh` |
| After the push: the pull request | `check`, `release-build` and `device` are green (TC-REL-3) |
| The `device` run's artifact `ui-screens` | Holds `placeholder.png` and `minified-start.png`; both show the name and the version |
| Once, in a commit that is undone afterwards: `99` in `config/min-device-tests.txt` | `device` is red with `FAIL: too few device tests` |

Only GitHub can prove the last three. If a picture differs only there, don't record it again on your computer: download `check-reports`, look at the `_compare.png`, and report it.

---
## P1.7 Preview APK workflow

**File** `.github/workflows/preview-apk.yml`

```yaml
name: Preview APK

# How to start it and install the app: docs/release/release-plan.md sections 4 and 5.
on:
  workflow_dispatch:
    inputs:
      note:
        description: "What is this build for? (optional, shown publicly)"
        required: false
        type: string
        default: ""

permissions:
  contents: read

concurrency:
  group: preview-apk-${{ github.ref }}
  cancel-in-progress: true

jobs:
  preview:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    steps:
      - uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1
        with:
          fetch-depth: 0
          persist-credentials: false

      - uses: ./.github/actions/gradle-setup
        with:
          cache: "off" # people install this one, so nothing comes from an earlier run

      - name: Build
        run: ./gradlew :app:assemblePreview

      - name: Check and pack
        id: pack
        run: scripts/pack_preview.sh app/build/outputs/apk/preview/app-preview.apk build/preview

      - name: Upload
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: ${{ steps.pack.outputs.name }}
          path: build/preview
          if-no-files-found: error
          retention-days: 30

      - name: Explain how to install it
        env:
          VERSION: ${{ steps.pack.outputs.version }}
          NAME: ${{ steps.pack.outputs.name }}
          # Free text, so it is only ever passed as data and never written into a command.
          NOTE: ${{ inputs.note }}
          REF: ${{ github.ref_name }}
          SHA: ${{ github.sha }}
        run: scripts/preview_summary.sh build/preview >> "$GITHUB_STEP_SUMMARY"
```

### Verify P1.7
| Command | Expected |
|---|---|
| `python3 -B scripts/check_workflows.py` | `Workflows (5 files): OK` |
| `./gradlew assemblePreview && scripts/pack_preview.sh app/build/outputs/apk/preview/app-preview.apk build/preview && ls build/preview` | `OK: …`; `INSTALL.txt`, `SHA256SUMS.txt`, `cliptiffin-preview-<commits>.apk` |
| `VERSION=1 NAME=n REF=main SHA=0 NOTE='$(id)' scripts/preview_summary.sh build/preview` | The note is printed as the text `$(id)` |

GitHub shows **Run workflow** only after the file is on `main`. So the first real run is an owner check after the merge.

---
## What the tester checks again
- TC-CON-1, TC-CI-1, TC-CI-2, TC-CI-3, TC-SEC-4, TC-SEC-9, TC-BAK-1, TC-REL-3, with the commands above.
- `git diff` of the branch against this sheet: no file has other content, no file is missing.
- Every action in `.github` has the commit written here.
- The merged release manifest (`app/build/intermediates/merged_manifest/release/`) by eye.
- Both pictures of `ui-screens`, against `app/src/test/snapshots/`.

**Never merge** if an agent has changed a hash, a picture, a script or an allow-list to get green.

## Owner checks
Only the owner ticks these; they are in `docs/lifecycle/status.md`.
- [ ] Branch protection for `main`: pull request needed; `check`, `release-build` and `device` required
- [ ] Preview workflow run, app installed on the phone, name and version shown (release plan §4 and §5)
- [ ] Dependabot security updates and secret scanning switched on

## Left for later steps
| What | Step |
|---|---|
| Full theme, bundled font, final launcher icon | P2.1, P2.2 |
| `ShareReceiverActivity` in the manifest and its allow-list | P4.1 |
| `scripts/smoke.py` replaces the short start test in `run_device_tests.sh`; `ui/placeholder/` goes when S-01 is there | P4.4, P4.11 |
| `POST_NOTIFICATIONS` | P6.5 |
| Lint's `UnusedResources` back on | P10.1 |
