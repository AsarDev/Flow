package io.github.aedev.flow.platform

/** User-selected interface mode for the shared Flow APK. */
enum class AppUiMode {
    AUTOMATIC,
    MOBILE,
    TV;

    fun resolve(deviceFormFactor: DeviceFormFactor): AppUiRoot = AppUiRoot.MOBILE

    companion object {
        fun fromStorage(value: String?): AppUiMode = MOBILE
    }
}

/** The UI root rendered by [io.github.aedev.flow.MainActivity]. */
enum class AppUiRoot {
    MOBILE,
    TV,
}
