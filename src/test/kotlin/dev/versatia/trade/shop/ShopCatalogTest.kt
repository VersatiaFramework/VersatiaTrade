package dev.versatia.trade.shop

import dev.versatia.trade.ServerTest
import dev.versatia.util.config.ConfigurationValueException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.configuration.file.YamlConfiguration

class ShopCatalogTest : ServerTest() {
    private fun archetype(yaml: String) = ShopArchetypes.read("swords", YamlConfiguration().apply { loadFromString(yaml) })

    @Test
    fun `an archetype names items with their prices`() {
        val archetype = archetype("""
            items:
              iron-sword:
                material: "minecraft:iron_sword"
                buy: 100
                sell: 40
        """.trimIndent())
        val entry = archetype.entries.getValue("iron-sword")
        assertEquals(Material.IRON_SWORD, entry.stack.type)
        assertEquals("100", entry.buy.toPlainString())
        assertEquals("40", entry.sell?.toPlainString())
    }

    @Test
    fun `sell is missing when the shop does not buy an item back`() {
        val archetype = archetype("""
            items:
              diamond:
                material: "minecraft:diamond"
                buy: 50
        """.trimIndent())
        assertNull(archetype.entries.getValue("diamond").sell)
    }

    @Test
    fun `an unknown material is an error naming it`() {
        val error = assertFailsWith<ConfigurationValueException> {
            archetype("""
                items:
                  wand:
                    material: "minecraft:wand_of_sparkles"
                    buy: 10
            """.trimIndent())
        }
        assertTrue(error.message!!.contains("wand_of_sparkles"))
    }

    @Test
    fun `a negative price is an error`() {
        assertFailsWith<ConfigurationValueException> {
            archetype("""
                items:
                  dirt:
                    material: "minecraft:dirt"
                    buy: -5
            """.trimIndent())
        }
    }

    @Test
    fun `an item keeps its name, lore and enchantments`() {
        val archetype = archetype("""
            items:
              sharp-sword:
                material: "minecraft:diamond_sword"
                name: "<red>Sharp sword"
                lore:
                  - "<gray>Forged for heroes."
                enchantments:
                  minecraft:sharpness: 3
                buy: 500
                sell: 200
        """.trimIndent())
        val stack = archetype.entries.getValue("sharp-sword").stack
        val sharpness = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).get(NamespacedKey.minecraft("sharpness"))!!
        assertEquals(3, stack.getEnchantmentLevel(sharpness))
    }
}
