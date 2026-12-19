package dev.versatia.trade.shop

import dev.versatia.util.config.ConfigurationValueException
import dev.versatia.util.config.getBooleanOrNull
import dev.versatia.util.config.getConfigurationSectionOrThrow
import dev.versatia.util.config.getIntOrNull
import dev.versatia.util.config.getStringListOrNull
import dev.versatia.util.config.getStringOrNull
import dev.versatia.util.config.getStringOrThrow
import dev.versatia.util.config.pathOf
import io.papermc.paper.datacomponent.DataComponentTypes
import java.math.BigDecimal
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack

/** One item a shop sells or buys back: what it looks like and what one of it costs. */
data class ShopItemEntry(val id: String, val stack: ItemStack, val buy: BigDecimal, val sell: BigDecimal?)

/** The items of one `archetypes/<name>.yml`, by their ids. */
data class ShopArchetype(val name: String, val entries: Map<String, ShopItemEntry>)

/** `archetypes/<name>.yml`: `items:` mapping ids to what the item is and what it costs. */
internal object ShopArchetypes {
    fun read(name: String, section: ConfigurationSection): ShopArchetype {
        val items = section.getConfigurationSectionOrThrow("items")
        val entries = items.getKeys(false).associateWith { id -> readEntry(items, id) }
        if (entries.isEmpty()) throw ConfigurationValueException("Section \"${section.pathOf("items")}\" names no items")
        return ShopArchetype(name, entries)
    }

    private fun readEntry(items: ConfigurationSection, id: String): ShopItemEntry {
        val section = items.getConfigurationSectionOrThrow(id)
        return ShopItemEntry(id, stack(section), price(section, "buy"), sellPrice(section))
    }

    private fun sellPrice(section: ConfigurationSection): BigDecimal? =
        if (section.contains("sell")) price(section, "sell") else null

    /** A positive amount of money, as `buy` and `sell` hold it. */
    fun price(section: ConfigurationSection, key: String): BigDecimal {
        val raw = section.get(key) ?: throw ConfigurationValueException("Section \"${section.currentPath}\" lacks $key")
        val price = raw.toString().toBigDecimalOrNull()?.stripTrailingZeros()
            ?: throw ConfigurationValueException("Value \"$raw\" at \"${section.pathOf(key)}\" is not an amount of money")
        if (price.signum() <= 0) throw ConfigurationValueException("Value \"$raw\" at \"${section.pathOf(key)}\" must be positive")
        return price
    }

    /** The stack an entry is and shows as: material, amount, name, lore, model and enchantments. */
    fun stack(section: ConfigurationSection): ItemStack {
        val material = material(section.getStringOrThrow("material"), section.pathOf("material"))
        val amount = section.getIntOrNull("amount") ?: 1
        if (amount !in 1..64) throw ConfigurationValueException("Value at \"${section.pathOf("amount")}\" must hold 1 to 64 items")
        return ItemStack.of(material, amount).apply {
            section.getStringOrNull("name")?.let { setData(DataComponentTypes.ITEM_NAME, mini(it).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)) }
            section.getStringListOrNull("lore").orEmpty().takeIf { it.isNotEmpty() }?.let { lines ->
                setData(DataComponentTypes.LORE, io.papermc.paper.datacomponent.item.ItemLore.lore(lines.map { mini(it).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE) }))
            }
            section.getStringOrNull("model")?.let { setData(DataComponentTypes.ITEM_MODEL, model(it, section.pathOf("model"))) }
            enchantments(section).forEach { (enchantment, level) -> addUnsafeEnchantment(enchantment, level) }
        }
    }

    private fun material(value: String, path: String): Material {
        val plain = value.trim().removePrefix("minecraft:").uppercase()
        if (value.contains(":") && !value.startsWith("minecraft:")) throw ConfigurationValueException("Value \"$value\" at \"$path\" is not a vanilla item; an archetype names minecraft materials")
        return Material.getMaterial(plain) ?: throw ConfigurationValueException("Value \"$value\" at \"$path\" is not an item material")
    }

    private fun model(value: String, path: String) = try {
        Key.key(value.trim())
    } catch (e: IllegalArgumentException) {
        throw ConfigurationValueException("Value \"$value\" at \"$path\" is not a namespaced key such as minecraft:paper: \"$value\" (${e.message})")
    }

    private fun enchantments(section: ConfigurationSection): Map<Enchantment, Int> {
        val enchantments = section.getConfigurationSection("enchantments") ?: return emptyMap()
        return enchantments.getKeys(false).associate { key ->
            val namespaced = NamespacedKey.fromString(key.trim()) ?: throw ConfigurationValueException("Value \"$key\" at \"${enchantments.currentPath}\" is not a namespaced key such as minecraft:sharpness")
            val enchantment = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(namespaced)
                ?: throw ConfigurationValueException("Value \"$key\" at \"${enchantments.currentPath}\" is not an enchantment")
            val level = enchantments.getIntOrNull(key) ?: throw ConfigurationValueException("Value at \"${enchantments.pathOf(key)}\" must hold at least level 1")
            if (level < 1) throw ConfigurationValueException("Value at \"${enchantments.pathOf(key)}\" must hold at least level 1")
            enchantment to level
        }
    }

    private val mini = MiniMessage.miniMessage()
    private fun mini(text: String) = mini.deserialize(text)

    /**
     * A shop's own edits of one pulled archetype: dropping items and changing their prices;
     * [overrides] is the shop file's `overrides.<name>` section, if any.
     */
    fun withOverrides(archetype: ShopArchetype, overrides: ConfigurationSection?, shopPath: String): ShopArchetype {
        if (overrides == null) return archetype
        val entries = archetype.entries.toMutableMap()
        overrides.getKeys(false).forEach { id ->
            val current = entries[id] ?: throw ConfigurationValueException("Shop \"$shopPath\" edits \"$id\", which archetype \"${archetype.name}\" has not")
            val edit = overrides.getConfigurationSectionOrThrow(id)
            val drop = edit.getBooleanOrNull("drop") ?: false
            if (drop && (edit.contains("buy") || edit.contains("sell"))) throw ConfigurationValueException("Shop \"$shopPath\" both drops \"$id\" and changes its prices; drop it or change them")
            if (drop) entries.remove(id)
            else entries[id] = current.copy(
                buy = if (edit.contains("buy")) price(edit, "buy") else current.buy,
                sell = if (edit.contains("sell")) price(edit, "sell") else current.sell,
            )
        }
        return archetype.copy(entries = entries)
    }
}
