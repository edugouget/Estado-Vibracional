import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Versão A.B.C: as regras estão em versao.properties.
val arquivoVersao = rootProject.file("versao.properties")
val versao = Properties().apply { arquivoVersao.inputStream().use(::load) }
fun parte(nome: String) = versao.getProperty(nome).trim().toInt()

val a = parte("principal")
val b = parte("commit")
val c = parte("ajuste")

fun tarefaDeVersao(nome: String, descricao: String, novoB: Int, novoC: Int) = tasks.register(nome) {
    description = descricao
    val arquivo = arquivoVersao
    val nova = "$a.$novoB.$novoC"
    doLast {
        arquivo.writeText(
            arquivo.readText()
                .replace(Regex("(?m)^commit=.*$"), "commit=$novoB")
                .replace(Regex("(?m)^ajuste=.*$"), "ajuste=$novoC")
        )
        println("Versão $nova")
    }
}
tarefaDeVersao("novoAjuste", "Soma 1 ao C da versão A.B.C.", b, c + 1)
tarefaDeVersao("novoCommit", "Soma 1 ao B da versão A.B.C e zera o C.", b + 1, 0)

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
