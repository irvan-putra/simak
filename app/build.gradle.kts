plugins {
    id("com.android.application")
    jacoco
}

val appVersionName = "0.3.4"
val appVersionCode = 8

base {
    archivesName.set("simak-v$appVersionName")
}

android {
    namespace = "com.vanipy.simak"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vanipy.simak"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        create("release") {
            val ks = System.getenv("SIMAK_KEYSTORE_FILE")
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("SIMAK_STORE_PASSWORD")
                keyAlias = System.getenv("SIMAK_KEY_ALIAS")
                keyPassword = System.getenv("SIMAK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (System.getenv("SIMAK_KEYSTORE_FILE") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Robolectric defines the app's classes in its own sandbox classloader, which reports
                // no source location; without this every class a Robolectric test exercises is
                // measured as if it never ran.
                it.extensions.configure<JacocoTaskExtension>("jacoco") {
                    isIncludeNoLocationClasses = true
                    excludes = listOf("jdk.internal.*")
                }
                // Robolectric downloads its framework jars at test time. Prefer Google's
                // Maven Central mirror over repo1, and use the runtime bundle for offline runs.
                it.systemProperty("robolectric.dependency.repo.id", "central-mirror")
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2",
                )
                val bundle = project.findProperty("robolectricBundleDir") as String?
                if (bundle != null) {
                    it.systemProperty(
                        "robolectric.dependency.dir",
                        rootProject.file(bundle).absolutePath,
                    )
                }
            }
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1") // test-only, not in the APK
}

jacoco {
    toolVersion = "0.8.16"
}

// The tooling comes from cacah, our fork of JaCoCo, pinned to the tag v0.8.17-cacah.9 so the
// version a measurement came from can be read back later. It differs from upstream only in three
// filters for bytecode the Kotlin and Compose compilers write and no call site can reach; nothing
// of ours is excluded. https://github.com/irvan-putra/cacah
//
// The agent stays on upstream. Filtering happens when the report is built, in core and report; the
// agent only records probes and applies no filter. The agent cacah publishes on JitPack does not
// instrument this app's own classes - the exec comes back with the library classes and none of
// com.vanipy - so pinning it empties the measurement while the build stays green.
configurations.configureEach {
    if (name.startsWith("jacoco")) {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.jacoco" && requested.name != "org.jacoco.agent") {
                useTarget("com.github.irvan-putra.cacah:${requested.name}:v0.8.17-cacah.9")
            }
        }
    }
}

val appClasses = files(
    fileTree(layout.buildDirectory.dir("intermediates/javac/debug/compileDebugJavaWithJavac/classes")) {
        include("com/vanipy/simak/**")
        exclude("**/R.class", "**/R$*.class", "**/BuildConfig.class")
    },
    fileTree(layout.buildDirectory.dir("intermediates/javac/debug/classes")) {
        include("com/vanipy/simak/**")
        exclude("**/R.class", "**/R$*.class", "**/BuildConfig.class")
    }
)

tasks.register<JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    classDirectories.setFrom(appClasses)
    sourceDirectories.setFrom(files("src/main/java"))
    executionData.setFrom(fileTree(layout.buildDirectory) {
        include("outputs/unit_test_code_coverage/debugUnitTest/**/*.exec", "jacoco/testDebugUnitTest.exec", "jacoco-parts/*.exec")
    })
    reports {
        xml.required.set(true)
        html.required.set(true)
        csv.required.set(true)
    }
}
