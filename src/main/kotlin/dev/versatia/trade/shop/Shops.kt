package dev.versatia.trade.shop

import dev.versatia.Phase
import dev.versatia.di.LocalBean
import dev.versatia.lifecycle.AutoInvoke
import dev.versatia.trade.TradePlugin
import dev.versatia.util.config.ConfigurationValueException
import dev.versatia.util.config.getConfigurationSectionOrThrow
import dev.versatia.util.config.getStringListOrThrow
import dev.versatia.util.config.getStringOrThrow
import java.nio.file.Files
import java.util.logging.Logger
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration

/** One shop: what it sells and what it buys back, after its own edits of the archetypes it pulls. */
data class Shop(val id: String, val title: String, val offer: List<ShopItemEntry>, val buyback: List<ShopItemEntry>)

/**
 * `shops.yml` and `archetypes/<name>.yml` of the data folder, read at start and at every reload; missing
 * files are written from the bundled examples first. A shop names the archetypes it sells and buys
 * back and edits what it pulled: dropping items and changing their prices. See docs/shop.md.
 */
@LocalBean
internal class Shops(private val plugin: TradePlugin, private val logger: Logger) {
    var all: Map<String, Shop> = emptyMap()
        private set

    fun get(id: String) = all[id]

    fun ids() = all.keys.toList()

    @AutoInvoke(Phase.PLUGIN_RELOAD_OR_START)
    fun load() {
        bootstrap("shops.yml")
        bootstrap("archetypes/example.yml")
        val archetypes = readArchetypes()
        all = readShops(archetypes)
        logger.info("Trade shops: ${all.keys.joinToString()}")
    }

    private fun bootstrap(name: String) {
        val file = plugin.dataFolder.toPath().resolve(name)
        if (Files.exists(file)) return
        Files.createDirectories(file.parent)
        if (plugin.getResource(name) == null) logger.warning("No bundled $name; skipping")
        else plugin.saveResource(name, false)
    }

    private fun readArchetypes(): Map<String, ShopArchetype> {
        val directory = plugin.dataFolder.toPath().resolve("archetypes")
        if (!Files.isDirectory(directory)) return emptyMap()
        return Files.list(directory).use { files ->
            files.filter { it.fileName.toString().endsWith(".yml") }.toList()
        }.associate { file ->
            val name = file.fileName.toString().removeSuffix(".yml")
            name to ShopArchetypes.read(name, YamlConfiguration.loadConfiguration(file.toFile()))
        }
    }

    private fun readShops(archetypes: Map<String, ShopArchetype>): Map<String, Shop> {
        val file = plugin.dataFolder.toPath().resolve("shops.yml")
        if (!Files.exists(file)) return emptyMap()
        val shops = YamlConfiguration.loadConfiguration(file.toFile()).getConfigurationSectionOrThrow("shops")
        return shops.getKeys(false).associateWith { id -> readShop(shops, id, archetypes) }
    }

    private fun readShop(shops: ConfigurationSection, id: String, archetypes: Map<String, ShopArchetype>): Shop {
        val section = shops.getConfigurationSectionOrThrow(id)
        val offer = pulled(section, "offer", archetypes).flatMap { (_, archetype) -> archetype.entries.values }
        val buyback = pulled(section, "buyback", archetypes)
            .map { (name, archetype) -> applyOverrides(section, name, archetype) }
            .flatMap { it.entries.values }
            .filter { it.sell != null }
        if (offer.size > ShopWindows.STOCK_SLOTS) throw ConfigurationValueException("Shop \"$id\" offers ${offer.size} items; the window shows ${ShopWindows.STOCK_SLOTS}")
        return Shop(id, section.getStringOrThrow("title"), offer, buyback)
    }

    private fun pulled(section: ConfigurationSection, key: String, archetypes: Map<String, ShopArchetype>): List<Pair<String, ShopArchetype>> {
        if (!section.contains(key)) return emptyList()
        return section.getStringListOrThrow(key).map { name ->
            name to (archetypes[name] ?: throw ConfigurationValueException("Shop \"${section.currentPath}\" pulls unknown archetype \"$name\""))
        }
    }

    private fun applyOverrides(section: ConfigurationSection, name: String, archetype: ShopArchetype) =
        ShopArchetypes.withOverrides(archetype, section.getConfigurationSection("overrides.$name"), section.name)
}
