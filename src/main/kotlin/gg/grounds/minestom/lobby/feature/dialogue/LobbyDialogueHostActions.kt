package gg.grounds.minestom.lobby.feature.dialogue

import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import net.minestom.server.instance.Instance

/** Binds finite host providers to current session identity and scheduled completion. */
internal class LobbyDialogueHostActions(
    private val sessions: LobbyDialogueSessions,
    private val instance: Instance,
) {
    fun bind(
        session: LobbyDialogueSessions.Session,
        provider: LobbyDialogueHostRegistration.ActionProvider,
    ): gg.grounds.dialogue.core.port.ActionHandler =
        object : gg.grounds.dialogue.core.port.ActionHandler {
            override fun execute(
                request: gg.grounds.dialogue.core.port.ActionHandler.ActionRequest
            ): CompletionStage<gg.grounds.dialogue.core.port.ActionHandler.ActionResult> =
                try {
                    sessions.handleAction(session) {
                        val ref = request.reference()
                        val handle = session.handle
                        if (
                            ref == null ||
                                !sessions.current(session) ||
                                request.key() != provider.key ||
                                request.arguments().isNotEmpty() ||
                                request.durable() ||
                                ref.audienceId != session.player.uuid.toString() ||
                                ref.hostGeneration != 0L ||
                                (handle != null &&
                                    ref.sessionId != handle.snapshot().sessionId()) ||
                                (session.actionSessionId != null &&
                                    ref.sessionId != session.actionSessionId)
                        )
                            return@handleAction CompletableFuture.completedFuture(
                                gg.grounds.dialogue.core.port.ActionHandler.ActionResult.REJECTED
                            )
                        session.actionSessionId = ref.sessionId
                        session.actions[ref]?.let {
                            return@handleAction it
                        }
                        val opened =
                            try {
                                provider.open(session.player)
                            } catch (_: Exception) {
                                null
                            }
                        val original = opened?.toCompletableFuture()
                        val outcome =
                            CompletableFuture<
                                gg.grounds.dialogue.core.port.ActionHandler.ActionResult
                            >()
                        if (original == null) {
                            outcome.complete(
                                gg.grounds.dialogue.core.port.ActionHandler.ActionResult.UNAVAILABLE
                            )
                        } else {
                            if (sessions.current(session)) session.pendingMenus.add(original)
                            else sessions.cancelMenu(original)
                            original
                                .orTimeout(5, java.util.concurrent.TimeUnit.SECONDS)
                                .whenComplete { accepted, failure ->
                                    session.pendingMenus.remove(original)
                                    // A service completes under its own lock. Renew delivery on the
                                    // host
                                    // scheduler rather than entering the owner or runtime from that
                                    // lock.
                                    instance.scheduler().scheduleNextTick {
                                        sessions.completeAction(session) {
                                            val result =
                                                if (
                                                    !sessions.current(session) ||
                                                        session.actionSessionId != ref.sessionId
                                                )
                                                    gg.grounds.dialogue.core.port.ActionHandler
                                                        .ActionResult
                                                        .REJECTED
                                                else if (failure == null && accepted == true)
                                                    gg.grounds.dialogue.core.port.ActionHandler
                                                        .ActionResult
                                                        .SUCCESS
                                                else
                                                    gg.grounds.dialogue.core.port.ActionHandler
                                                        .ActionResult
                                                        .UNAVAILABLE
                                            outcome.complete(result)
                                        }
                                        sessions.cancelReleasedMenus()
                                    }
                                }
                        }
                        // Requests only occur once per node visit. Keep the retry cache bounded.
                        if (session.actions.size >= 64)
                            session.actions.remove(session.actions.keys.first())
                        session.actions[ref] = outcome
                        outcome
                    }
                } finally {
                    sessions.cancelReleasedMenus()
                }

            override fun reconcile(
                reference: gg.grounds.dialogue.core.port.ActionHandler.ActionRef
            ) =
                CompletableFuture.completedFuture(
                    gg.grounds.dialogue.core.port.ActionHandler.ActionStatus.UNAVAILABLE
                )
        }
}
