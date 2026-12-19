package dev.versatia.trade.shop

import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/**
 * Room and takes counted against the player's inventory, so a shop transaction checks everything
 * before it moves money.
 */
internal object ShopInventories {
    /** What the player holds of [stack], however the stacks lie. */
    fun count(player: Player, stack: ItemStack) = player.inventory.storageContents.filterNotNull()
        .filter { !it.type.isAir && it.isSimilar(stack) }.sumOf { it.amount }

    /** Whether [count] of [stack] fits the player's storage the way `Inventory.addItem` places it. */
    fun fits(player: Player, stack: ItemStack, count: Int): Boolean {
        var rest = count
        val max = stack.maxStackSize
        player.inventory.storageContents.filterNotNull().filter { it.isSimilar(stack) }
            .forEach { rest -= (max - it.amount).coerceAtLeast(0) }
        if (rest <= 0) return true
        val empty = player.inventory.storageContents.count { it == null || it.type.isAir }
        return rest <= empty * max
    }

    /** Takes up to [count] items similar to [stack], the last slots first; returns what it took. */
    fun take(player: Player, stack: ItemStack, count: Int): Int {
        val storage = player.inventory.storageContents
        var rest = count
        storage.indices.reversed().forEach { index ->
            if (rest <= 0) return@forEach
            val found = storage[index]?.takeIf { !it.type.isAir && it.isSimilar(stack) } ?: return@forEach
            val taken = minOf(rest, found.amount)
            found.amount -= taken
            if (found.amount <= 0) storage[index] = null
            rest -= taken
        }
        player.inventory.storageContents = storage
        return count - rest
    }
}
