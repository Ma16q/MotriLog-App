plugins {
    id("com.android.application") version "9.3.3" apply false
}

// Keep build output outside OneDrive: OneDrive sync locks files in "build" and breaks the build.
val localAppData: String? = System.getenv("LOCALAPPDATA")
if (localAppData != null) {
    allprojects {
        layout.buildDirectory.set(file("$localAppData/MotriLogBuild/${project.name}"))
    }
}
