package com.guardsent.app.updates

enum class UpdateChannel(val label: String) {
    STABLE("Estável"),
    EXPERIMENTAL("Experimental");

    fun accepts(tag: String): Boolean = when (fromTag(tag)) {
        STABLE -> true
        EXPERIMENTAL -> this == EXPERIMENTAL
        null -> false
    }

    companion object {
        private val stable = Regex("v\\d+\\.\\d+\\.\\d+")
        private val experimental = Regex("v\\d+\\.\\d+\\.\\d+-beta\\.[1-9]\\d*")

        fun fromTag(tag: String): UpdateChannel? = when {
            stable.matches(tag) -> STABLE
            experimental.matches(tag) -> EXPERIMENTAL
            else -> null
        }
    }
}
