// AGP 9 includes Kotlin. The Compose plugin also pins its Kotlin compiler version.
plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21" apply false
}
