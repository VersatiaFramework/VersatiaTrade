package dev.versatia.trade.shop

import dev.versatia.di.LocalBean
import dev.versatia.text.arg
import dev.versatia.trade.config.TradeSettings
import dev.versatia.trade.config.WindowIcon
import dev.versatia.trade.identity.ItemIdentities
import dev.versatia.trade.money.Money
import dev.versatia.trade.config.TradeSound
import dev.versatia.trade.session.TradeTexts
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.ItemLore
import io.papermc.paper.datacomponent.item.TooltipDisplay
import java.math.BigDecimal
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.invui.gui.Gui
import xyz.xenondevs.invui.item.Item
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.invui.item.ItemWrapper
import xyz.xenondevs.invui.window.Window

/**
 * The shop window of one player: in the upper part what the shop sells, each with its price; the
 * lower part shows a copy of the inventory, what the shop buys back with its price. A click moves
 * the items at once, left click a whole stack and right click one; anything else does nothing. The
 * prices are lore of the copies alone, so closing the window returns every item to normal.
 */
@LocalBean
internal class ShopWindows(
    private val settings: TradeSettings,
    private val texts: TradeTexts,
    private val money: Money,
    private val identities: ItemIdentities,
) {
    fun open(active: ActiveShop, sessions: ShopSessions): ShopWindow {
        val view = View(active)
        val upper = Gui.empty(9, 6)
        view.shop.offer.forEachIndexed { index, entry -> upper.setItem(index, item({ stockStack(view, entry) }) { click -> buy(view, entry, click, sessions) }) }
        val divider = settings.icons.getValue(WindowIcon.DIVIDER).let { model ->
            ItemStack.of(Material.PAPER).apply {
                setData(DataComponentTypes.ITEM_MODEL, model)
                setData(DataComponentTypes.TOOLTIP_DISPLAY, TooltipDisplay.tooltipDisplay().hideTooltip(true).build())
            }
        }
        DIVIDER_SLOTS.forEach { upper.setItem(it, Item.simple(divider)) }
        upper.setItem(BALANCE_SLOT, item({ balance(view) }))
        val lower = Gui.empty(9, 4)
        for (index in 0 until LOWER_SLOTS) lower.setItem(index, item({ sellStack(view, index) }) { click -> sell(view, index, click, sessions) })
        val window = Window.builder()
            .setUpperGui(upper)
            .setLowerGui(lower)
            .setTitle(Component.text(view.shop.title))
            .setViewer(view.player)
            .build()
        window.addCloseHandler { sessions.closed(view.player) }
        window.open()
        return ShopWindow(window, listOf(upper, lower), view)
    }

    /** An item drawn by [draw] whenever its window redraws, null drawing an empty slot; [click] gets the click's type. */
    private fun item(draw: () -> ItemStack?, click: (ClickType) -> Unit = {}) = Item.builder()
        .setItemProvider { _: Player -> draw()?.let(::ItemWrapper) ?: ItemProvider.EMPTY }
        .addClickHandler { _, event -> click(event.clickType()) }
        .build()

    private fun stockStack(view: View, entry: ShopItemEntry) =
        withPriceLore(entry.stack, texts.lines("shop.stock.lore", arg("money", view.format(entry.buy))))

    private fun sellStack(view: View, index: Int): ItemStack? {
        val stack = view.remaining[storageSlot(index)]?.takeIf { !it.type.isAir } ?: return null
        val entry = view.shop.buyback.firstOrNull { identities.same(it.stack, stack) }
            ?: return stack.clone()
        return withPriceLore(stack, texts.lines("shop.sell.lore", arg("money", view.format(entry.sell!!))))
    }

    private fun balance(view: View): ItemStack {
        val funds = money.funds()
        val lore = funds?.let { listOf(texts.get("shop.balance.name", arg("money", view.format(funds.balance(view.player))))) }.orEmpty()
        return ItemStack.of(Material.PAPER).apply {
            setData(DataComponentTypes.ITEM_MODEL, settings.icons.getValue(WindowIcon.STATUS))
            setData(DataComponentTypes.ITEM_NAME, texts.get("shop.balance.title"))
            if (lore.isNotEmpty()) setData(DataComponentTypes.LORE, ItemLore.lore(lore.map(::upright)))
        }
    }

    private fun buy(view: View, entry: ShopItemEntry, click: ClickType, sessions: ShopSessions) {
        sessions.buy(view.active, entry, amountOf(click, entry.stack) ?: return)
    }

    private fun sell(view: View, index: Int, click: ClickType, sessions: ShopSessions) {
        val stack = view.remaining[storageSlot(index)]?.takeIf { !it.type.isAir } ?: return
        val entry = view.active.shop.buyback.firstOrNull { identities.same(it.stack, stack) }
            ?: return texts.play(view.player, TradeSound.REFUSED)
        sessions.sell(view.active, entry, amountOf(click, stack) ?: return)
    }

    /** A left click moves the whole stack, a right click one item; other clicks, number keys and drops say, nothing. */
    private fun amountOf(click: ClickType, stack: ItemStack) = when {
        click.isLeftClick -> stack.amount
        click.isRightClick -> 1
        else -> null
    }

    private fun upright(line: Component) = line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)

    /** What one window shows of the shop, worked out once per redraw. */
    inner class View(val active: ActiveShop) {
        val player: Player = active.player
        val shop: Shop = active.shop

        lateinit var remaining: Array<ItemStack?>
        lateinit var status: Component

        init {
            update()
        }

        fun update() {
            remaining = player.inventory.storageContents
            status = money.funds()?.let { texts.get("shop.balance.name", arg("money", format(it.balance(player)))) }
                ?: texts.get("shop.no-economy")
        }

        fun format(amount: BigDecimal) = money.funds()?.format(amount) ?: amount.toPlainString()
    }

    companion object {
        /** How many stacks a shop shows and so may sell. */
        const val STOCK_SLOTS = 45
        private const val LOWER_SLOTS = 36
        private const val BALANCE_SLOT = 49
        private val DIVIDER_SLOTS = (45 until 54).filter { it != BALANCE_SLOT }

        /** The storage slot a slot of the lower part shows: its three upper rows the inventory, its last row the hotbar. */
        private fun storageSlot(index: Int) = if (index < 27) index + 9 else index - 27
    }
}

/** One player's shop window. */
internal class ShopWindow(private val window: Window, private val guis: List<Gui>, private val view: ShopWindows.View) {
    fun redraw() {
        view.update()
        guis.forEach(Gui::notifyWindows)
    }

    fun close() = window.close()
}

/** A copy of [stack] for display, its own lore followed by [lines]. */
internal fun withPriceLore(stack: ItemStack, lines: List<Component>): ItemStack = stack.clone().apply {
    if (lines.isNotEmpty()) setData(DataComponentTypes.LORE, ItemLore.lore(getData(DataComponentTypes.LORE)?.lines().orEmpty() + lines))
}
