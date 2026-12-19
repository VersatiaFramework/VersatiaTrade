package dev.versatia.trade.shop

import dev.versatia.trade.ServerTest
import io.papermc.paper.datacomponent.DataComponentTypes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import net.kyori.adventure.text.Component
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

class ShopInventoriesTest : ServerTest() {
    private val player get() = server.addPlayer("Trader")
    private val diamond get() = ItemStack.of(Material.DIAMOND)

    @Test
    fun `a full stack fits an empty inventory`() {
        assertTrue(ShopInventories.fits(player, diamond, 64))
    }

    @Test
    fun `a stack joins a partial one before empty slots`() {
        val trader = player
        repeat(35) { trader.inventory.addItem(ItemStack.of(Material.DIRT, 64)) }
        trader.inventory.addItem(ItemStack.of(Material.DIAMOND, 60))
        assertTrue(ShopInventories.fits(trader, diamond, 4))
        assertFalse(ShopInventories.fits(trader, diamond, 5))
    }

    @Test
    fun `taking leaves the rest where it lay`() {
        val trader = player
        trader.inventory.addItem(ItemStack.of(Material.DIAMOND, 10))
        trader.inventory.addItem(ItemStack.of(Material.DIAMOND, 3))
        assertEquals(11, ShopInventories.take(trader, diamond, 11))
        assertEquals(2, ShopInventories.count(trader, diamond))
    }

    @Test
    fun `taking more than held takes what there is`() {
        val trader = player
        trader.inventory.addItem(ItemStack.of(Material.DIAMOND, 5))
        assertEquals(5, ShopInventories.take(trader, diamond, 64))
        assertEquals(0, ShopInventories.count(trader, diamond))
    }

    @Test
    fun `a price on lore leaves the real item alone`() {
        val priced = withPriceLore(diamond, listOf(Component.text("Price: 100")))
        val lines = priced.getData(DataComponentTypes.LORE)?.lines().orEmpty()
        assertTrue(lines.any { it.toString().contains("Price: 100") })
        assertTrue(diamond.getData(DataComponentTypes.LORE)?.lines().isNullOrEmpty())
    }
}
