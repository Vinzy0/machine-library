package com.machinelibrary.data

import java.net.URL
import java.net.URLDecoder

object Links {
    private val WEB = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val BARE = Regex("""[\w-]+(\.[\w-]+)*\.[a-z]{2,}(:\d+)?([/?#]\S*)?""", RegexOption.IGNORE_CASE)
    private val HOST = Regex("""[\p{L}\p{N}]([\p{L}\p{N}._-]*[\p{L}\p{N}])?|\[[0-9a-fA-F:.]+]""")
    private val YOUTUBE_ID = Regex("""(?:youtu\.be/|[?&]v=|/shorts/|/live/|/embed/)([\w-]{11})""")

    /** Every distinct web address in shared or typed text. Empty when there is none. */
    fun extract(text: String): List<String> {
        val found = WEB.findAll(text).map { trimEnd(it.value) }.filter(::isValid).distinct().toList()
        if (found.isNotEmpty()) return found
        val typed = text.trim()
        return if (BARE.matches(typed)) listOf("https://$typed").filter(::isValid) else emptyList()
    }

    fun isValid(url: String): Boolean =
        WEB.matches(url) && runCatching { HOST.matches(URL(url).host) }.getOrDefault(false)

    fun domain(url: String): String = URL(url).host.lowercase().removePrefix("www.").removePrefix("m.")

    fun isYouTube(domain: String?) = domain == "youtu.be" || domain == "youtube.com" || domain?.endsWith(".youtube.com") == true

    fun isUdemy(domain: String?) = domain == "udemy.com" || domain?.endsWith(".udemy.com") == true

    /** YouTube adds a new tracking code to every share, so compare videos rather than text. */
    fun sameTarget(a: String, b: String): Boolean = a == b || youTubeId(a)?.let { it == youTubeId(b) } == true

    private fun youTubeId(url: String) =
        if (isYouTube(domain(url))) YOUTUBE_ID.find(url)?.groupValues?.get(1) else null

    /** Readable name before, or without, a preview: the words in the address, else the site. */
    fun fallbackTitle(url: String): String {
        val domain = domain(url)
        if (isYouTube(domain)) return "YouTube video"
        val slug = URL(url).path.split('/').filter { '-' in it || '_' in it }.maxByOrNull { it.length } ?: return domain
        val words = runCatching { URLDecoder.decode(slug, "UTF-8") }.getOrDefault(slug)
            .replace(Regex("""\.\w{2,5}$"""), "").replace(Regex("[-_]+"), " ").trim()
        return if (words.count { it.isLetter() } > words.length / 2) words.replaceFirstChar { it.uppercase() } else domain
    }

    /** Apps often send the page title as the share subject. It is the best title available offline. */
    fun titleFromSubject(subject: String?): String? {
        val s = subject?.trim().orEmpty()
        val title = Regex("""^Watch ["“](.+)["”] on YouTube$""").find(s)?.groupValues?.get(1) ?: s
        return title.takeIf { it.isNotBlank() && !it.contains("://") }?.take(MAX_TITLE)
    }

    private fun trimEnd(raw: String): String {
        var url = raw
        while (true) {
            val last = url.last()
            val stray = last in ".,;:!?'*”’»" ||
                (last == ')' && url.count { it == ')' } > url.count { it == '(' }) ||
                (last == ']' && url.count { it == ']' } > url.count { it == '[' })
            if (!stray) return url
            url = url.dropLast(1)
        }
    }
}

const val MAX_TITLE = 200
