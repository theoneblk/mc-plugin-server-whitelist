plugins {
    id("pl.allegro.tech.build.axion-release") version "1.21.5"
    java
    `maven-publish`
    id("com.modrinth.minotaur") version "2.10.0"
}

scmVersion {
    tag {
        prefix.set("v")
        initialVersion({ _, _ -> "1.0.0" })
    }
    versionCreator("simple")
}

val paperApiVersion = providers.gradleProperty("paperApiVersion")
    .orElse("26.1.+")
    .get()

val paperApiTarget = providers.gradleProperty("paperApiTarget")
    .orElse("26.1")
    .get()

val javaVersion = providers.gradleProperty("javaVersion")
    .orElse("25")
    .get()
    .toInt()

// `make build-all` runs one Gradle build per Paper target in parallel, so each target gets
// its own build directory. Without the property, output stays in build/.
providers.gradleProperty("paperApiTarget").orNull?.let { target ->
    layout.buildDirectory.set(layout.projectDirectory.dir("build/$target"))
}

group = "dev.example"
version = providers.gradleProperty("releaseVersion").orNull ?: scmVersion.version

// Holds this plugin's own published jars. Public, so reading needs no token.
val forgejoPackages = "https://git.do.whydidibuildthis.xyz/api/packages/blake/maven"

repositories {
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.codemc.io/repository/creatorfromhell/")
    mavenCentral()
    exclusiveContent {
        forRepository { maven(forgejoPackages) }
        filter { includeGroup("dev.example") }
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly("net.milkbowl.vault:VaultUnlockedAPI:2.16")

    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaVersion))
}

tasks.processResources {
    val properties = mapOf(
        "version" to project.version,
        "apiVersion" to paperApiTarget
    )
    inputs.properties(properties)
    filesMatching("plugin.yml") {
        expand(properties)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(javaVersion)
}

tasks.jar {
    archiveBaseName.set("WhitelistBypass")
    archiveClassifier.set(paperApiTarget)
}

tasks.test {
    useJUnitPlatform()
}

// One for each Paper version, such as 1.0.0-26.4 or 1.0.0-26.4-SNAPSHOT. Maven only treats a version
// as a snapshot when -SNAPSHOT comes last.
val pluginVersion = project.version.toString()
val publishedVersion = pluginVersion.removeSuffix("-SNAPSHOT") + "-$paperApiTarget" +
    if (pluginVersion.endsWith("-SNAPSHOT")) "-SNAPSHOT" else ""

publishing {
    publications {
        create<MavenPublication>("maven") {
            // The jar to install on a server. It is complete, so the package lists no dependencies.
            artifact(tasks.jar) { classifier = null } // the version already names the Paper version
            version = publishedVersion
        }
    }
    repositories {
        maven(forgejoPackages) {
            name = "Forgejo"
            credentials(HttpHeaderCredentials::class) {
                name = "Authorization"
                value = "token ${providers.environmentVariable("PACKAGES_TOKEN").orNull}"
            }
            authentication { create<HttpHeaderAuthentication>("header") }
        }
    }
}

// Forgejo refuses to replace a release, so only the build of a tag may publish one. Without this, a
// master build of a commit that is already tagged would race the build of the tag.
val mayPublish = publishedVersion.endsWith("-SNAPSHOT") ||
    providers.environmentVariable("FORGEJO_REF_TYPE").orNull == "tag"
tasks.withType<PublishToMavenRepository>().configureEach {
    onlyIf("the version is a snapshot or this is the build of a tag") { mayPublish }
}

// The jar that CI already published to Forgejo, so that Modrinth gets the same file. Detached, because
// a configuration of this project would resolve these coordinates to the project itself.
val publishedJar = configurations.detachedConfiguration(
    dependencies.create("$group:$name:$publishedVersion@jar")
)

// Run by the CI build of a tag, which also sets MODRINTH_TOKEN.
modrinth {
    projectId.set(providers.environmentVariable("MODRINTH_PROJECT_ID"))
    versionNumber.set(publishedVersion)
    versionType.set("release")
    changelog.set("")
    uploadFile.set(provider { publishedJar.singleFile })
    autoAddDependsOn.set(false) // it would download the jar in every build
    // Every Minecraft version this jar supports, separated by commas.
    gameVersions.set(
        providers.gradleProperty("modrinthGameVersions").orElse(paperApiTarget).map { it.split(",") }
    )
    loaders.set(listOf("paper"))
}

tasks.modrinth {
    setDependsOn(emptyList<Any>()) // Minotaur adds assemble, but nothing needs to be built
}
