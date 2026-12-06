import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.Component
import org.gradle.process.ExecOperations
import org.gradle.work.DisableCachingByDefault
import javax.inject.Inject

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.h4ckm310n.s5w2c"
    compileSdk = 33

    defaultConfig {
        applicationId = "com.h4ckm310n.s5w2c"
        minSdk = 31
        targetSdk = 33
        versionCode = providers.gradleProperty("s5w2cVersionCode").map { it.toInt() }.getOrElse(4)
        versionName = providers.gradleProperty("s5w2cVersionName").getOrElse("2.1")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    bundle {
        language {
            enableSplit = false
        }
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.4.3"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

@DisableCachingByDefault(because = "Signed APKs should stay in the local build output")
abstract class SignHybridApks @Inject constructor(private val execOperations: ExecOperations) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val inputDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val keystore: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val apksignerJar: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val signingScript: RegularFileProperty

    @get:Internal
    lateinit var transformation: ArtifactTransformationRequest<SignHybridApks>

    @TaskAction
    fun sign() {
        val python = if (System.getProperty("os.name") == "Mac OS X") "/usr/bin/python3" else "python3"
        transformation.submit(this) { artifact ->
            val input = File(artifact.outputFile)
            val output = outputDirectory.file(input.name.replace("-unsigned.apk", ".apk")).get().asFile
            execOperations.exec {
                commandLine(
                    python,
                    signingScript.get().asFile,
                    keystore.get().asFile,
                    apksignerJar.get().asFile,
                    input,
                    output
                )
            }
            output
        }
    }
}

val signingKeystore = layout.file(
    providers.environmentVariable("S5W2C_SIGNING_KEYSTORE").map { File(it) }
        .orElse(File(System.getProperty("user.home"), "s5w2c-signing/s5w2c-release.p12"))
)
val signingTool = androidComponents.sdkComponents.sdkDirectory.map {
    it.file("build-tools/37.0.0/lib/apksigner.jar")
}
val signingScriptFile = rootProject.layout.projectDirectory.file("scripts/sign-apk.py")

fun signApks(component: Component) {
    val name = component.name.replaceFirstChar { it.uppercaseChar() }
    val task = tasks.register<SignHybridApks>("sign${name}HybridApks") {
        keystore.set(signingKeystore)
        apksignerJar.set(signingTool)
        signingScript.set(signingScriptFile)
    }
    val request = component.artifacts.use(task)
        .wiredWithDirectories(SignHybridApks::inputDirectory, SignHybridApks::outputDirectory)
        .toTransformMany(SingleArtifact.APK)
    task.configure { transformation = request }
}

androidComponents.onVariants { variant ->
    signApks(variant)
    variant.androidTest?.let { signApks(it) }
}

dependencies {

    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.1")
    implementation("androidx.activity:activity-compose:1.7.0")
    implementation(platform("androidx.compose:compose-bom:2023.03.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation(platform("androidx.compose:compose-bom:2023.03.00"))
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2023.03.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(platform("androidx.compose:compose-bom:2023.03.00"))
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
