package dev.versatia.trade.shop

import dev.versatia.ConditionalOnPlugin
import dev.versatia.di.LocalBean
import dev.versatia.task.PluginScope
import dev.versatia.task.delayTicks
import java.util.logging.Logger
import kotlinx.coroutines.launch
import net.marpg.quests.event.QuestDialogueHookEvent
import net.marpg.quests.event.QuestDialogueHookPhase
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

/**
 * The `open-trade-shop` hook of MaRPG-Quests dialogues (`on-select` with `data: {shop: <id>}`):
 * opens that shop to the player. Only a choice opens a shop, never a node opening or entered:
 * replacing the dialogue window there would trap the player. The shop opens a tick later, once
 * the dialogue had its window closed after the hook.
 */
@ConditionalOnPlugin("MaRPG-Quests")
@LocalBean
internal class TradeShopHooks(
    private val sessions: ShopSessions,
    private val scope: PluginScope,
    private val logger: Logger,
) : Listener {
    @EventHandler
    fun onHook(event: QuestDialogueHookEvent) {
        if (event.hookName != HOOK || event.phase != QuestDialogueHookPhase.ON_SELECT) return
        val shopId = event.data["shop"] as? String
        if (shopId == null) {
            logger.warning("$HOOK at node ${event.nodeId} has no shop id; give it data: {shop: <id>}.")
            return
        }
        val player = event.player
        scope.launch {
            delayTicks(1)
            if (player.isOnline) sessions.open(player, shopId)
        }
    }

    companion object {
        const val HOOK = "open-trade-shop"
    }
}
