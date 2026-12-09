plugins {
    id("com.android.application") version "9.5.3" apply false
    id("com.android.library") version "9.5.3" apply false
}

val lint = if (JavaVersion.current() >= JavaVersion.VERSION_23) "-Xlint:all,-dangling-doc-comments" else "-Xlint:all"
subprojects {
    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.addAll(listOf(lint, "-Werror"))
    }
}
