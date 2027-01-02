package io.github.aedev.flow.data.recommendation

/** Snowball stemmer removed to reduce APK size; words are kept as-is. */
internal object NeuroStemmer {
    const val MIN_STEM = 3
    internal val LatinStemmers = setOf("en", "es", "pt", "fr", "de", "it")
    internal val OtherLatinLanguages = emptySet<String>()
    internal val OtherCyrillicLanguages = emptySet<String>()

    fun isUnstemmed(word: String): Boolean = true

    fun key(
        word: String,
        profile: String,
    ): String = word

    fun languageOf(
        word: String,
        profile: String,
    ): String? = null
}
