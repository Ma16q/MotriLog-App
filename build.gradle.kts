plugins {
    id("com.android.application") version "9.3.3" apply false
}

// Keep build output outside OneDrive: OneDrive sync locks files in "build" and breaks the build.
// MOTRILOG_BUILD_DIR can point a command-line build elsewhere, so it does not clash with Android Studio.
val buildRoot: String? = System.getenv("MOTRILOG_BUILD_DIR")
    ?: System.getenv("LOCALAPPDATA")?.let { "$it/MotriLogBuild" }
if (buildRoot != null) {
    allprojects {
        layout.buildDirectory.set(file("$buildRoot/${project.name}"))
    }
}
