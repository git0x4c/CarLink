import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
    id("com.android.library")
}

abstract class SyncOpenSourceLicensesTask : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val licensesDir: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val noticesFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun sync() {
        val target = outputDir.get().asFile.resolve("licenses")
        target.deleteRecursively()
        target.mkdirs()
        licensesDir.get().asFile.listFiles()
            ?.filter { it.isFile && it.extension == "txt" }
            ?.forEach { src -> src.copyTo(target.resolve(src.name), overwrite = true) }
        noticesFile.get().asFile.copyTo(target.resolve("THIRD_PARTY_NOTICES.txt"), overwrite = true)
    }
}

val syncOpenSourceLicenses = tasks.register<SyncOpenSourceLicensesTask>("syncOpenSourceLicenses") {
    licensesDir.set(rootProject.layout.projectDirectory.dir("LICENSES"))
    noticesFile.set(rootProject.layout.projectDirectory.file("THIRD_PARTY_NOTICES.md"))
    outputDir.set(layout.buildDirectory.dir("generated/openSourceLicenses"))
}

// Default to the verified Android 4.3/4.4 audio policy (skip legacy key focus, keep RCC, enable
// pure-Java Concentus Opus software decoding for navigation prompts).
val gl19AudioTest = providers.gradleProperty("diplay.gl19AudioTest").getOrElse("aopus")
val gl19Release = providers.gradleProperty("diplay.gl19Release").orNull == "true"

// The Dalvik-era smoke test needs Robolectric 4.12.2, the newest release that still ships the
// Android 4.4 (API 19) framework jar — 4.13 removed it. It is opt-in because it also replaces the
// test source set, so the default suite keeps compiling against the current Robolectric:
//   ./gradlew :common:testDebugUnitTest -Pdiplay.api19Smoke=true
val api19Smoke = providers.gradleProperty("diplay.api19Smoke").orNull == "true"
require(gl19AudioTest in setOf("baseline", "a", "b", "aopus")) {
    "diplay.gl19AudioTest must be baseline, a, b or aopus"
}

android {
    namespace = "com.shilapi.xcertplay.host"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        minSdk = 18
        buildConfigField("String", "GL19_AUDIO_TEST", "\"$gl19AudioTest\"")
        buildConfigField("boolean", "GL19_RELEASE", gl19Release.toString())
    }
    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    val testJavaDirs = if (api19Smoke) listOf("src/api19Test/java") else listOf("src/test/java")
    sourceSets.getByName("test").java.setSrcDirs(testJavaDirs)
    sourceSets.getByName("test").kotlin.setSrcDirs(testJavaDirs)
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(
            syncOpenSourceLicenses,
            SyncOpenSourceLicensesTask::outputDir,
        )
    }
}

// Robolectric 4.12.2 bundles an ASM that cannot read the JDK 25 bytecode the daemon runs on;
// the API-19 smoke test therefore forks its test JVM on JDK 17.
if (api19Smoke) {
    tasks.withType<Test>().configureEach {
        javaLauncher = javaToolchains.launcherFor {
            languageVersion = JavaLanguageVersion.of(17)
        }
    }
}

dependencies {
    api(project(":shared"))
    implementation("androidx.activity:activity:1.2.0")
    implementation("androidx.core:core-ktx:1.6.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    testImplementation("junit:junit:4.13.2")
    // 4.13 dropped the API 19 (4.4) framework jar, so the Dalvik-era smoke test pins 4.12.2.
    testImplementation("org.robolectric:robolectric:" + if (api19Smoke) "4.12.2" else "4.17")
}
