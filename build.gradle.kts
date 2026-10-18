plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.2.0"
    id("org.jetbrains.intellij.platform") version "2.2.0"
    id("org.jetbrains.grammarkit") version "2022.3.2"
}

group = "com.z80asm.plugin"
version = "1.1.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        intellijIdeaCommunity("2024.3.4")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
        pluginVerifier()
    }
    implementation("com.vladsch.flexmark:flexmark:0.64.8")
    implementation("com.vladsch.flexmark:flexmark-util-data:0.64.8")
    implementation("com.vladsch.flexmark:flexmark-ext-tables:0.64.8")

    testImplementation(kotlin("test"))
    testImplementation("junit:junit:4.13.2")
}

kotlin {
    jvmToolchain(17)
}

sourceSets {
    main {
        // Java source in gen directory disabled - using Kotlin lexer instead
    }
}

intellijPlatform {
    instrumentCode.set(false)

    pluginConfiguration {
        name.set("Z80 Assembler")
        version.set("1.0.0")
        ideaVersion {
            sinceBuild.set("241.0")
            untilBuild.set("262.*")
        }
    }
}

tasks {
    buildSearchableOptions {
        enabled = false
    }

    withType<JavaCompile> {
        sourceCompatibility = "17"
        targetCompatibility = "17"
    }
    withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
        compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        dependsOn("generateLexer")
    }

    compileJava {
        dependsOn("generateLexer")
    }

    signPlugin {
        certificateChain.set(System.getenv("CERTIFICATE_CHAIN"))
        privateKey.set(System.getenv("PRIVATE_KEY"))
        password.set(System.getenv("PRIVATE_KEY_PASSWORD"))
    }

    publishPlugin {
        token.set(System.getenv("PUBLISH_TOKEN"))
    }

    generateLexer {
        sourceFile.set(file("src/main/resources/z80asm/Z80Lexer.flex"))
        targetDir.set("src/main/gen")
        targetClass.set("com.z80asm.plugin.lexer.Z80Lexer")
        purgeOldFiles.set(true)
    }

    compileJava {
        dependsOn("generateLexer")
        dependsOn("compileKotlin")
        doFirst {
            val lexerFile = file("src/main/gen/Z80Lexer.java")
            if (lexerFile.exists()) {
                var content = lexerFile.readText()
                // Fix missing semicolon after package (Grammar-Kit bug)
                content = content.replace("package com.z80asm.plugin.lexer\n", "package com.z80asm.plugin.lexer;\n")
                // Make class public
                content = content.replace("class Z80Lexer implements com.intellij.lexer.FlexBase", "public class Z80Lexer implements com.intellij.lexer.FlexBase")
                // Add IElementType import if not present
                if (!content.contains("import com.intellij.psi.tree.IElementType")) {
                    content = content.replace("package com.z80asm.plugin.lexer;\n", "package com.z80asm.plugin.lexer;\nimport com.intellij.psi.tree.IElementType;\n", ignoreCase = false)
                }
                lexerFile.writeText(content)
            }
        }
    }

    test {
        maxHeapSize = "1024m"
    }

    withType<Jar> {
        from("src/main/gen")
    }
}

tasks.runIde {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21)) // Target JDK version
    })
}