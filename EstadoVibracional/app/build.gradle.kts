import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Versão A.B.C: as regras estão em versao.properties.
val arquivoVersao = rootProject.file("versao.properties")
val versao = Properties().apply { arquivoVersao.inputStream().use(::load) }
fun parte(nome: String) = versao.getProperty(nome).trim().toInt()

val commits = providers.exec {
    commandLine("git", "rev-list", "--count", "HEAD")
    workingDir = rootDir
    isIgnoreExitValue = true
}.standardOutput.asText.get().trim().toIntOrNull()

val a = parte("principal")
// Sem o histórico do Git (um .zip do GitHub, por exemplo), vale o último valor anotado.
val b = commits?.let { it - 1 } ?: parte("ajusteDoCommit")
val c = if (parte("ajusteDoCommit") == b) parte("ajuste") else 0

tasks.register("novoAjuste") {
    description = "Soma 1 ao C da versão A.B.C."
    val arquivo = arquivoVersao
    val (novoB, novoC) = b to c + 1
    val nova = "$a.$novoB.$novoC"
    doLast {
        arquivo.writeText(
            arquivo.readText()
                .replace(Regex("(?m)^ajuste=.*$"), "ajuste=$novoC")
                .replace(Regex("(?m)^ajusteDoCommit=.*$"), "ajusteDoCommit=$novoB")
        )
        println("Versão $nova")
    }
}

android {
    namespace = "app.estadovibracional"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        applicationId = "app.estadovibracional"
        minSdk = 29 // Android 10: permite gravar em Documentos sem pedir permissão
        targetSdk = 36
        versionCode = a * 1_000_000 + b * 1_000 + c
        versionName = "$a.$b.$c"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Chave de teste, para instalar direto no celular. Para a Play Store, use uma chave própria.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    testImplementation("junit:junit:4.13.2")
}
