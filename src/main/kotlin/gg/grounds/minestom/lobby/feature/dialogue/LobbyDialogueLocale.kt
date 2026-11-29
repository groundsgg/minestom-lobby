package gg.grounds.minestom.lobby.feature.dialogue

import gg.grounds.dialogue.core.text.LocaleContext
import gg.grounds.dialogue.core.validation.ValidatedDialogue
import java.util.Locale
import net.minestom.server.entity.Player

/** Resolves graph locales and owns subscribe, re-read and refresh ordering. */
internal class LobbyDialogueLocale(
    private val sessions: LobbyDialogueSessions,
    private val locale: (Player) -> String,
    private val observeLocale: (Player, Runnable) -> AutoCloseable,
    private val authoredEntries: Map<String, LobbyAuthoredDialogueCatalogue.Entry>,
    private val contents: Map<String, ValidatedDialogue>,
) {
    fun initialize(session: LobbyDialogueSessions.Session) {
        session.language =
            authoredEntries[session.binding.dialogue]?.locale(locale(session.player), 0)?.tag()
                ?: canonicalLocale(locale(session.player), session.defaultLocale)
    }

    fun subscribe(session: LobbyDialogueSessions.Session) {
        sessions.subscribeLocale(session) {
            observeLocale(session.player, Runnable { refresh(session) })
        }
        // A preference changed during preparation must not be lost after subscribing.
        refresh(session)
    }

    private fun refresh(session: LobbyDialogueSessions.Session) =
        sessions.refreshLocale(session) {
            val entry = authoredEntries[session.binding.dialogue]
            val language =
                entry?.locale(locale(session.player), session.revision)?.tag()
                    ?: canonicalLocale(locale(session.player), session.defaultLocale)
            if (language != session.language) {
                session.language = language
                session.speech?.invalidate(effectiveSpeechLocale(session, language))
                session.ticket?.refreshLocale(
                    authoredEntries[session.binding.dialogue]?.locale(language, ++session.revision)
                        ?: LocaleContext(language, ++session.revision, session.defaultLocale)
                )
            }
        }

    private fun canonicalLocale(tag: String, defaultTag: String): String =
        Locale.forLanguageTag(tag.replace('_', '-'))
            .takeIf { it.language.isNotEmpty() }
            ?.toLanguageTag() ?: defaultTag

    // Speech events carry the SDK's graph-selected locale, rather than the requested preference.
    private fun effectiveSpeechLocale(
        session: LobbyDialogueSessions.Session,
        requested: String,
    ): String {
        val supported =
            contents.getValue(session.binding.dialogue).definition().locales().supported()
        val language = Locale.forLanguageTag(requested).language
        return when {
            requested in supported -> requested
            language in supported -> language
            else -> session.defaultLocale
        }
    }
}
