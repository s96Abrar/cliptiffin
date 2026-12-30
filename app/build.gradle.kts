import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.type.ArtifactTypeDefinition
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

composeCompiler {
    // Lists and the data classes of core and data never change once made. Compose can't see that by itself.
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("config/compose-stability.conf"))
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
        // Settings links to the source of exactly this build, as GPL-3.0 asks. Empty when it was built without git.
        buildConfigField("String", "COMMIT", "\"${git("rev-parse", "HEAD").orEmpty()}\"")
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
    testImplementation(libs.compose.ui.test.junit4.accessibility)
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
val checkLiveReport = repoCheck("checkLiveReport", "live_report.py", "Tests the filter of the live check on its examples.")
checkLiveReport.configure { args("--self-test") }
val checkGroqTry = repoCheck("checkGroqTry", "groq_try.py", "Tests the owner's Groq script against a server on this computer.")
checkGroqTry.configure { args("--self-test") }
val checkManifest = repoCheck("checkManifest", "check_manifest.py", "Checks the merged release manifest.")
val checkCacert = repoCheck("checkCacert", "check_cacert.py", "Checks the list of certificate authorities.")

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val manifest = variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST)
        checkManifest.configure {
            inputs.file(manifest)
            argumentProviders.add { listOf(manifest.get().asFile.path) }
        }
    }
}

// Everything inside the app has an entry in config/licences.json (docs/legal/licences.md).
abstract class ListModules : DefaultTask() {
    @get:Input abstract val modules: ListProperty<String>
    @get:OutputFile abstract val list: RegularFileProperty

    @TaskAction
    fun write() = list.get().asFile.writeText(modules.get().joinToString("\n", postfix = "\n"))
}
val shippedModules = tasks.register<ListModules>("shippedModules") {
    list = layout.buildDirectory.file("licences/modules.txt")
}
val checkLicences = repoCheck("checkLicences", "licences.py", "Compares what the app ships with the list of licences.")
val updateLicences = repoCheck("updateLicences", "licences.py", "Writes the lists of licences from config/licences.json.")
updateLicences.configure {
    group = "documentation"
    args("--write")
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val shipped = variant.runtimeConfiguration.incoming
        val ids = shipped.resolutionResult.rootComponent.map { root ->
            val seen = linkedSetOf<ResolvedComponentResult>()
            val next = ArrayDeque(listOf(root))
            while (next.isNotEmpty()) {
                val one = next.removeFirst()
                if (seen.add(one)) one.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { next += it.selected }
            }
            seen.map { it.id }.filterIsInstance<ModuleComponentIdentifier>().map { it.displayName }.sorted()
        }
        shippedModules.configure { modules = ids }
        // The archive as it was published: Python and its libraries are in it.
        val engine = shipped.artifactView {
            componentFilter { it is ModuleComponentIdentifier && it.group == "io.github.junkfood02.youtubedl-android" && it.module == "library" }
            attributes { attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "aar") }
        }.files
        listOf(checkLicences, updateLicences).forEach { task ->
            task.configure {
                inputs.files(shippedModules, engine)
                val list = shippedModules.flatMap { it.list }
                argumentProviders.add { listOf(list.get().asFile.path, engine.singleFile.path) }
            }
        }
    }
}

val repoChecks = tasks.register("repoChecks") {
    group = "verification"
    description = "Runs every check in scripts/. Each one tests itself on its bad examples first."
    dependsOn(checkForbidden, checkFixtures, checkWorkflows, checkCacert, checkLiveReport, checkGroqTry, checkManifest, checkLicences)
}
tasks.named("check") { dependsOn(repoChecks) }

// --- Fixtures, screenshots and coverage (P1.5) ---

// Java reads Bangla file names back only with a UTF-8 locale; a machine without one would fail.
tasks.withType<Test>().configureEach { environment("LC_ALL", "C.UTF-8") }

android {
    sourceSets {
        // Tests read a shared case file as "/fixtures/<name>".
        getByName("test").resources.directories += rootProject.file("docs/testing").path
        // The same fakes work on the emulator.
        getByName("androidTest").kotlin.directories += file("src/test/java/app/cliptiffin/fakes").path
        getByName("androidTest").assets.directories += rootProject.file("docs/testing/fixtures").path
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
