plugins {
    application
}

dependencies {
    implementation(project(":render-effects"))
    runtimeOnly(project(":render-desktop"))
    runtimeOnly(project(":render-lwjgl3"))
    runtimeOnly(project(":render-plugins"))
    runtimeOnly(project(":render-plugins-json-gson"))
}

application {
    mainClass.set("uz.dukeengine.render.bench.RenderBench")
}

// -Dbench.hidden=true and the other bench.* switches given to gradle are the app's, not only gradle's.
tasks.named<JavaExec>("run") {
    System.getProperties().forEach { key, value ->
        if (key.toString().startsWith("bench.")) {
            systemProperty(key.toString(), value.toString())
        }
    }
}
