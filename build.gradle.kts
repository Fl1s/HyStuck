/**
 * NOTE: This is entirely optional and basics can be done in `settings.gradle.kts`
 */
group = "dev.fl1s"
version = "v0.8.2"

tasks.jar {
    archiveBaseName.set("HyStuck")
    archiveVersion.set("v0.8.2")
}

repositories {
    // Any external repositories besides: MavenLocal, MavenCentral, HytaleMaven, and CurseMaven
}

dependencies {
    // Any external dependency you also want to include
}

tasks.withType(org.gradle.api.tasks.javadoc.Javadoc::class).configureEach {
    options.encoding = "UTF-8"
}