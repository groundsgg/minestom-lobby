package gg.grounds.minestom.lobby.integration

import gg.grounds.i18n.LocaleResolver
import gg.grounds.i18n.MessageKey
import gg.grounds.i18n.Translations
import gg.grounds.minigame.minestom.SidebarLocale
import java.util.Locale
import net.minestom.server.entity.Player

internal enum class LobbyMessage(override val id: String) : MessageKey {
    NOT_READY("lobby.not-ready"),
    SHUTTING_DOWN("lobby.shutting-down"),
    PLAYERS_ONLY("command.players-only"),
    INTRO_HINT("intro.hint"),
    INTRO_PACK_FAILED("intro.pack-failed"),
    INTRO_RANGE("intro.range"),
    DEMO_ENTER("demo.enter"),
    DEMO_MODE("demo.mode"),
    DEMO_MODE_DENIED("demo.mode-denied"),
    MARKET_GUARD("market.guard"),
    CINEMATIC_NARRATOR("cinematic.narrator"),
    CINEMATIC_REVEAL("cinematic.reveal"),
    CINEMATIC_CHOOSE("cinematic.choose"),
    CINEMATIC_CONTINUE("cinematic.continue"),
    CINEMATIC_SKIP("cinematic.skip"),
    MARKET_PLACE("market.place"),
    MARKET_INTRO("market.intro"),
    MARKET_WELCOME("market.welcome"),
    MARKET_WHERE("market.where"),
    MARKET_GATE("market.gate"),
    MARKET_SQUARE("market.square"),
    CINEMATIC_JOIN("cinematic.join"),
    CINEMATIC_HELP("cinematic.help"),
    CINEMATIC_FAILED("cinematic.failed"),
    MODE_CREATIVE("mode.creative"),
    MODE_ADVENTURE("mode.adventure"),
}

internal object LobbyMessages {
    val text =
        Translations.forBundle(
            "gg.grounds.lobby.runtime_messages",
            javaClass.classLoader,
            localeResolver =
                LocaleResolver { audience ->
                    (audience as? Player)?.let(SidebarLocale::localeOf) ?: Locale.ENGLISH
                },
        )
}
