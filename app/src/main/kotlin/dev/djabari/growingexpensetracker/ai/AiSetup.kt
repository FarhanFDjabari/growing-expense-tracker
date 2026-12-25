package dev.djabari.growingexpensetracker.ai

import java.net.URI
import java.net.URISyntaxException

enum class AiService { GEMINI, OPENROUTER, OTHER }

/** Which AI answers. Saved together with the key, so a key is only ever sent to the address it was entered for. */
data class AiSetup(
    val service: AiService = AiService.GEMINI,
    /** Not used for Gemini, whose model is fixed. */
    val model: String = "",
    /** Only for [AiService.OTHER]. */
    val address: String = "",
) {
    companion object {
        private const val CHAT = "/chat/completions"

        /** Most gateways give a base URL such as https://api.example.com/v1. The chat is always below it. */
        fun chatAddress(typed: String): String {
            val address = typed.trim().trimEnd('/')
            return if (address.isEmpty() || address.endsWith(CHAT)) address else address + CHAT
        }

        /** A key is sent in a header, which can't hold spaces or special characters. */
        fun looksLikeKey(text: String): Boolean = text.length >= 20 && text.all { it in '!'..'~' }

        fun looksLikeModel(text: String): Boolean = text.isNotEmpty() && text.all { it in '!'..'~' }

        /** The key must not travel unencrypted. */
        fun looksLikeAddress(text: String): Boolean = try {
            URI(text).let { it.scheme == "https" && !it.host.isNullOrEmpty() && it.userInfo == null }
        } catch (_: URISyntaxException) {
            false
        }
    }
}

/** A key and where it belongs. */
class AiConnection(val key: String, val setup: AiSetup)

/** Asks the service the user chose. */
class ChosenProvider(private val vault: KeyVault, private val onTokenUse: (TokenUse) -> Unit = {}) : AiProvider {
    // Kept, because a gateway remembers what its model can do.
    private var gateway: Pair<AiSetup, Gateway>? = null

    override suspend fun generate(request: AiRequest): AiResult {
        val connection = vault.read() ?: return AiResult.Failure(AiFailure.NO_KEY)
        val setup = connection.setup
        if (setup.service == AiService.GEMINI) return Gemini({ connection.key }, onTokenUse = onTokenUse).generate(request)
        val known = gateway?.takeIf { it.first == setup } ?: (setup to Gateway(setup, onTokenUse)).also { gateway = it }
        return known.second.generate(request, connection.key)
    }
}
