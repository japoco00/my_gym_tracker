import groovy.json.JsonSlurper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Callable
import java.util.concurrent.Executors

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.jacopo.mygymtracker"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.jacopo.mygymtracker"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            // Personal app: the debug key lets Android Studio run release builds, which unlike
            // debuggable ones get compiled ahead of time and don't stutter while warming up.
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    // MigrationTestHelper reads the exported schemas as assets. Robolectric only sees the
    // debug variant's merged assets, so they go there (debug APK only, never release).
    sourceSets.getByName("debug").assets.directories.add("$projectDir/schemas")
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Robolectric needs this on SDK 36+: https://github.com/robolectric/robolectric/issues/11434
        unitTests.all { it.jvmArgs("--add-exports=java.base/jdk.internal.access=ALL-UNNAMED") }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

val downloadLibraryThumbs = tasks.register<DownloadLibraryThumbs>("downloadLibraryThumbs") {
    library.set(layout.projectDirectory.file("src/main/assets/exdb/library.json"))
    cacheDir.set(rootProject.layout.projectDirectory.dir("tools/exdb/.cache/thumbs"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(downloadLibraryThumbs, DownloadLibraryThumbs::outputDir)
    }
}


dependencies {
    // Core & Lifecycle
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose & Material 3
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.core)
    debugImplementation(libs.androidx.ui.tooling)

    // Colour scheme from a seed colour (Google's material-color-utilities)
    implementation(libs.materialkolor.material3)

    // Navigation (type-safe routes are @Serializable)
    implementation(libs.androidx.navigation.compose)

    // Room Persistence
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    // Settings
    implementation(libs.androidx.datastore.preferences)

    // Backup file (JSON)
    implementation(libs.kotlinx.serialization.json)

    // Charts
    implementation(libs.vico.compose.m3)

    // Home screen widgets
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Exercise library pictures: bundled stills, animated demos from the network
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.network.okhttp)

    // Unit Tests
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.room.testing)
}

/**
 * Bundles the exercise library's stills as `assets/exdb/thumbs/<id>.jpg`. They are © Gym visual, so they aren't
 * committed: the first build downloads them from the library's pinned upstream commit into [cacheDir], which `clean`
 * keeps, and needs internet.
 */
abstract class DownloadLibraryThumbs : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val library: RegularFileProperty

    @get:Internal
    abstract val cacheDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun bundle() {
        val file = JsonSlurper().parse(library.get().asFile) as Map<*, *>
        val source = file["source"] as String
        val media = (file["entries"] as List<*>).map { it as Map<*, *> }.associate { it["id"] as String to it["media"] as String }
        val cache = cacheDir.get().dir(source.take(7)).asFile.apply { mkdirs() }
        val missing = media.values.distinct().filterNot { File(cache, "$it.jpg").exists() }
        if (missing.isNotEmpty()) {
            logger.lifecycle("Downloading ${missing.size} exercise library stills into $cache")
            download(missing.associateWith { "https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/$source/images/$it.jpg" }, cache)
        }
        val thumbs = outputDir.get().dir("exdb/thumbs").asFile.apply { deleteRecursively(); mkdirs() }
        media.forEach { (id, name) -> File(cache, "$name.jpg").copyTo(File(thumbs, "$id.jpg")) }
    }

    private fun download(urls: Map<String, String>, cache: File) {
        val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build()
        val pool = Executors.newFixedThreadPool(16)
        val failures = try {
            urls.map { (name, url) ->
                pool.submit(Callable {
                    val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(60)).build()
                    val response = client.send(request, HttpResponse.BodyHandlers.ofByteArray())
                    check(response.statusCode() == 200) { "HTTP ${response.statusCode()} for $url" }
                    // Written aside, then renamed: a cancelled build leaves no half picture in the cache.
                    val part = File(cache, "$name.jpg.part").apply { writeBytes(response.body()) }
                    check(part.renameTo(File(cache, "$name.jpg"))) { "Couldn't save $name.jpg" }
                })
            }.mapNotNull { runCatching { it.get() }.exceptionOrNull() }
        } finally {
            pool.shutdown()
        }
        if (failures.isNotEmpty()) {
            throw GradleException(
                "${failures.size} of ${urls.size} exercise library stills failed to download. " +
                    "The first build needs internet; run it again online.",
                failures.first(),
            )
        }
    }
}