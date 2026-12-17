package com.example.data

data class Language(
    val code: String,
    val name: String,
    val flag: String // Emoji flag
) {
    companion object {
        val SUPPORTED_LANGUAGES = listOf(
            Language("en", "English (US)", "🇺🇸"),
            Language("en-gb", "English (UK)", "🇬🇧"),
            Language("ha", "Hausa", "🇳🇬"),
            Language("ar", "Arabic", "🇸🇦"),
            Language("fr", "French", "🇫🇷"),
            Language("es", "Spanish", "🇪🇸"),
            Language("de", "German", "🇩🇪"),
            Language("hi", "Hindi", "🇮🇳"),
            Language("ur", "Urdu", "🇵🇰"),
            Language("sw", "Swahili", "🇰🇪"),
            Language("yo", "Yoruba", "🇳🇬"),
            Language("ig", "Igbo", "🇳🇬"),
            Language("pt", "Portuguese", "🇧🇷"),
            Language("ru", "Russian", "🇷🇺"),
            Language("ja", "Japanese", "🇯🇵"),
            Language("ko", "Korean", "🇰🇷"),
            Language("zh-cn", "Chinese (Simplified)", "🇨🇳"),
            Language("tr", "Turkish", "🇹🇷"),
            Language("it", "Italian", "🇮🇹"),
            Language("bn", "Bengali", "🇧🇩"),
            Language("ta", "Tamil", "🇮🇳"),
            Language("vi", "Vietnamese", "🇻🇳"),
            Language("id", "Indonesian", "🇮🇩")
        )
    }
}
