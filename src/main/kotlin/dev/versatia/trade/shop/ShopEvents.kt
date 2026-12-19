package dev.versatia.trade.shop

import dev.versatia.trade.event.DeniableTradeEvent
import java.math.BigDecimal
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.inventory.ItemStack

/**
 * Before a shop opens for [player], once VersatiaTrade's own checks passed. The player reads the
 * reason of a denial.
 */
class ShopOpenEvent(val player: Player, val shop: Shop) : DeniableTradeEvent() {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()

        @JvmStatic
        fun getHandlerList() = handlerList
    }
}

/**
 * Before [player] buys ([purchase]) or sells [count] of [item] for [price] in [shop]: [item] is a
 * copy of the stack as it shows in the window. The player reads the reason of a denial.
 */
class ShopTransactionEvent(
    val player: Player,
    val shop: Shop,
    val item: ItemStack,
    val count: Int,
    val price: BigDecimal,
    val purchase: Boolean,
) : DeniableTradeEvent() {
    override fun getHandlers() = handlerList

    companion object {
        private val handlerList = HandlerList()

        @JvmStatic
        fun getHandlerList() = handlerList
    }
}
