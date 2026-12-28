package com.precisioncam.core.camera

/** What a code in front of the camera says, sorted by what can be done with it. */
sealed interface CodeText { val text: String; /** Short enough to stand over the picture. */ val title: String
    data class Link(override val text: String, override val title: String) : CodeText
    /** Something another app handles: a number to call, an address to write to, a place on the map. */ data class Contact(override val text: String, override val title: String) : CodeText
    data class Network(override val text: String, override val title: String, val password: String?) : CodeText
    data class Words(override val text: String, override val title: String) : CodeText
    companion object {
        private const val LONGEST = 40; private val CONTACTS = setOf("tel", "mailto", "sms", "smsto", "geo")
        fun of(raw: String): CodeText? { val text = raw.trim(); if (text.isEmpty() || text.length > 4_000) return null; val scheme = text.substringBefore(':', "").lowercase()
            if (scheme == "http" || scheme == "https") host(text)?.let { return Link(text, short(it)) }
            if (text.startsWith("WIFI:", true)) network(text)?.let { return it }
            if (scheme in CONTACTS && text.none { it.isISOControl() }) return Contact(text, short(text.substringAfter(':').substringBefore('?').ifEmpty { text }))
            return Words(text, short(text.lineSequence().first().filterNot { it.isISOControl() })) }
        private fun short(text: String) = if (text.length <= LONGEST) text else text.take(LONGEST - 1) + "…"
        /** The name of the machine that the address really leads to. What stands before an @ is there to deceive, and is left out. */
        internal fun host(address: String): String? { val rest = address.substringAfter("://", "").takeIf { it.isNotEmpty() } ?: return null; if (address.any { it.isWhitespace() || it.isISOControl() } || '\\' in address) return null
            val host = rest.takeWhile { it !in "/?#" }.substringAfterLast('@').let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBefore(':') }.lowercase()
            return host.takeIf { it.isNotEmpty() && (it.contains('.') || it.startsWith("[") || it == "localhost") } }
        private fun network(text: String): Network? { val parts = HashMap<String, String>(); var at = 5; val key = StringBuilder(); val value = StringBuilder(); var inValue = false
            while (at < text.length) { val c = text[at]
                if (c == '\\' && at + 1 < text.length) { (if (inValue) value else key).append(text[at + 1]); at += 2; continue }
                if (c == ':' && !inValue) inValue = true else if (c == ';') { if (inValue) parts[key.toString().uppercase()] = value.toString(); key.clear(); value.clear(); inValue = false } else (if (inValue) value else key).append(c)
                at++ }
            if (inValue) parts[key.toString().uppercase()] = value.toString()
            val name = parts["S"]?.takeIf { it.isNotEmpty() } ?: return null; return Network(text, short(name), parts["P"]?.takeIf { it.isNotEmpty() }) }
    }
}
