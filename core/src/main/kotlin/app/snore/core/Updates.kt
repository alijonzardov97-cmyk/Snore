package app.snore.core

/** Номера сборок на GitHub Releases: тег `build-N`, где N совпадает с versionCode приложения. */
object Updates {
    private val TAG = Regex("^build-(\\d{1,6})$")

    /** Номер сборки из тега или null, если тег чужой. */
    fun buildNumber(tag: String): Int? = TAG.matchEntire(tag.trim())?.groupValues?.get(1)?.toIntOrNull()

    fun isNewer(remote: Int, current: Int): Boolean = remote > current
}
