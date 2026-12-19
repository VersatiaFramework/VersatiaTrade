package dev.versatia.trade.shop

import dev.jorel.commandapi.CommandAPI
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.versatia.ConditionalOnPlugin
import dev.versatia.Phase
import dev.versatia.lifecycle.AutoInvoke
import dev.versatia.trade.TradePlugin

/**
 * `/shop <id>` opens a shop; NPCs open theirs by running it for the player. Registered only while
 * the CommandAPI plugin is on the server.
 */
@ConditionalOnPlugin("CommandAPI")
internal object ShopCommand {
    const val NAME = "shop"
    const val PERMISSION = "versatia.trade.command.shop"

    @AutoInvoke(Phase.PLUGIN_START_ONLY)
    fun register(plugin: TradePlugin, shops: Shops, sessions: ShopSessions) = commandAPICommand(NAME, plugin) {
        withPermission(PERMISSION)
        stringArgument("shop") {
            replaceSuggestions(ArgumentSuggestions.strings { shops.ids().toTypedArray() })
        }
        playerExecutor { player, args -> sessions.open(player, args["shop"] as String) }
        subcommand("list") {
            playerExecutor { player, _ -> sessions.list(player) }
        }
    }

    @AutoInvoke(Phase.PLUGIN_STOP)
    fun unregister() = CommandAPI.unregister(NAME, true)
}
