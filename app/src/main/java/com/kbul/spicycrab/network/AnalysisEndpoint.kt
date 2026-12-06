package com.kbul.spicycrab.network

import java.net.URI

/**
 * A user-entered OpenAI-compatible base URL (e.g. `http://192.168.1.20:11434/v1`). Anything public
 * must be https; plain http is only accepted for this device or a private network, where a local
 * model server rarely has a certificate.
 */
object AnalysisEndpoint {

    fun isAllowed(raw: String): Boolean {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return when (uri.scheme?.lowercase()) {
            "https" -> true
            "http" -> isLocal(host)
            else -> false
        }
    }

    fun chatCompletionsUrl(base: String): String = base.trim().trimEnd('/').let {
        if (it.endsWith("/chat/completions")) it else "$it/chat/completions"
    }

    private fun isLocal(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".lan")) return true
        val octets = host.split('.').mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it !in 0..255 }) return false
        val (a, b) = octets
        return a == 127 || a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
    }
}
