plugins {
    `java-library`
}

val glasse = "b4e07f9d78"
val skiko = "0.156.1"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api("com.github.BenItBuhner.Glasse:glasskit:$glasse")
    compileOnly("org.jetbrains.skiko:skiko-awt:$skiko")
    testImplementation("org.jetbrains.skiko:skiko-awt:$skiko")
    testImplementation("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:$skiko")
    testImplementation("com.github.BenItBuhner.Glasse:glasse-demo-kt:$glasse")
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    maxHeapSize = "4g"
    System.getProperties().forEach { (k, v) ->
        if (k.toString().startsWith("cap")) systemProperty(k.toString(), v)
    }
}
