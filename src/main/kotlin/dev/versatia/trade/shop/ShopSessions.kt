package dev.versatia.trade.shop

import dev.versatia.di.LocalBean
import dev.versatia.text.Argument
import dev.versatia.text.arg
import dev.versatia.trade.config.TradeSound
import dev.versatia.trade.log.TradeLog
import dev.versatia.trade.money.Money
import dev.versatia.trade.session.TradeSessions
import dev.versatia.trade.session.TradeTexts
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * The shops players have open, one at most: every click buys or sells at once, so closing the
 * window, quitting or dying ends the shop with nothing to give back. See docs/shop.md.
 */
@LocalBean
internal class ShopSessions(
    private val shops: Shops,
    private val money: Money,
    private val texts: TradeTexts,
    private val windows: ShopWindows,
    private val log: TradeLog,
    private val trades: TradeSessions,
    private val logger: Logger,
) : Listener {
    private val open = HashMap<UUID, ActiveShop>()

    /** Opens [shop] for [player]; false when it cannot be, once the player was told why. */
    fun open(player: Player, shop: String): Boolean {
        if (!player.hasPermission(SHOP_PERMISSION)) return refuse(player, "shop.no-permission")
        if (trades.partnerOf(player) != null) return refuse(player, "shop.busy")
        val entry = shops.get(shop) ?: return refuse(player, "shop.no-shop", arg("shop", shop))
        if (money.funds() == null) return refuse(player, "shop.no-economy")
        val opening = ShopOpenEvent(player, entry)
        if (!opening.callEvent()) return refuse(player, opening.reason, "shop.denied")
        close(player)
        val active = ActiveShop(player, entry)
        open[player.uniqueId] = active
        active.window = windows.open(active, this)
        return true
    }

    fun buy(active: ActiveShop, entry: ShopItemEntry, count: Int): Boolean {
        val player = active.player
        val total = entry.buy.multiply(count.toBigDecimal())
        val event = ShopTransactionEvent(player, active.shop, entry.stack.clone(), count, total, true)
        if (!event.callEvent()) return refuse(player, event.reason, "shop.denied")
        val funds = money.funds() ?: return refuse(player, "shop.no-economy")
        if (!ShopInventories.fits(player, entry.stack, count)) return refuse(player, "shop.no-room", arg("item", entry.stack))
        if (!funds.withdraw(player, total)) return refuse(player, "shop.no-money", arg("item", entry.stack), arg("money", funds.format(total)))
        val bought = entry.stack.clone().apply { amount = count }
        val leftovers = player.inventory.addItem(bought).values.sumOf { it.amount }
        if (leftovers > 0) {
            logger.log(Level.SEVERE, "Taking back $leftovers of ${entry.stack.type} from ${player.name}: the shop sale did not fit after all")
            ShopInventories.take(player, entry.stack, count - leftovers)
            funds.deposit(player, total)
            return refuse(player, "shop.no-room", arg("item", entry.stack))
        }
        log.recordShop(player, active.shop, bought, total, true)
        texts.send(player, "shop.bought", arg("item", bought), arg("money", funds.format(total)))
        texts.play(player, TradeSound.COMPLETED)
        active.window?.redraw()
        return true
    }

    fun sell(active: ActiveShop, entry: ShopItemEntry, count: Int): Boolean {
        val player = active.player
        val sell = entry.sell ?: return refuse(player, "shop.no-sell", arg("item", entry.stack))
        val total = sell.multiply(count.toBigDecimal())
        val event = ShopTransactionEvent(player, active.shop, entry.stack.clone(), count, total, false)
        if (!event.callEvent()) return refuse(player, event.reason, "shop.denied")
        val funds = money.funds() ?: return refuse(player, "shop.no-economy")
        if (ShopInventories.count(player, entry.stack) < count) return refuse(player, "shop.short", arg("item", entry.stack))
        val taken = ShopInventories.take(player, entry.stack, count)
        if (taken < count || !funds.deposit(player, total)) {
            if (taken > 0) player.inventory.addItem(entry.stack.clone().apply { amount = taken })
            logger.log(Level.SEVERE, "Giving back $taken of ${entry.stack.type} to ${player.name}: the shop purchase failed")
            return refuse(player, "shop.economy-failed")
        }
        log.recordShop(player, active.shop, entry.stack.clone().apply { amount = count }, total, false)
        texts.send(player, "shop.sold", arg("item", entry.stack), arg("money", funds.format(total)))
        texts.play(player, TradeSound.COMPLETED)
        active.window?.redraw()
        return true
    }

    /** Lists the shops for [player]. */
    fun list(player: Player) {
        if (shops.all.isEmpty()) {
            refuse(player, "shop.none")
            return
        }
        texts.send(player, "shop.list", arg("shops", shops.all.values.joinToString { it.title }))
    }

    /** Ends the player's shop, if any; the window's close handler calls this. */
    fun closed(player: Player) {
        open.remove(player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = closed(event.player)

    @EventHandler
    fun onDeath(event: PlayerDeathEvent) = closed(event.player)

    private fun close(player: Player) {
        open.remove(player.uniqueId)?.window?.close()
    }

    private fun refuse(player: Player, key: String, vararg arguments: Argument): Boolean {
        texts.send(player, key, *arguments)
        texts.play(player, TradeSound.REFUSED)
        return false
    }

    private fun refuse(player: Player, reason: Component?, fallback: String): Boolean {
        reason?.let { player.sendMessage(it) } ?: texts.send(player, fallback)
        texts.play(player, TradeSound.REFUSED)
        return false
    }

    companion object {
        const val SHOP_PERMISSION = "versatia.trade.shop"
    }
}

/** One player's open shop. */
internal class ActiveShop(val player: Player, val shop: Shop, var window: ShopWindow? = null)
