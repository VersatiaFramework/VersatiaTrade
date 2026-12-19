package dev.versatia.trade.shop

import dev.versatia.trade.ServerTest
import dev.versatia.util.config.ConfigurationValueException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.bukkit.configuration.file.YamlConfiguration

class ShopOverridesTest : ServerTest() {
    private val archetype = ShopArchetypes.read("swords", YamlConfiguration().apply {
        loadFromString("""
            items:
              iron-sword:
                material: "minecraft:iron_sword"
                buy: 100
                sell: 40
              wooden-sword:
                material: "minecraft:wooden_sword"
                buy: 10
                sell: 4
        """.trimIndent())
    })

    private fun overrides(yaml: String) = YamlConfiguration().apply { loadFromString(yaml) }

    @Test
    fun `a shop drops items it does not carry`() {
        val edited = ShopArchetypes.withOverrides(archetype, overrides("wooden-sword: { drop: true }"), "shops.blacksmith")
        assertTrue("iron-sword" in edited.entries)
        assertFalse("wooden-sword" in edited.entries)
    }

    @Test
    fun `a shop changes prices of what it pulled`() {
        val edited = ShopArchetypes.withOverrides(archetype, overrides("iron-sword: { buy: 120, sell: 45 }"), "shops.blacksmith")
        assertEquals("120", edited.entries.getValue("iron-sword").buy.toPlainString())
        assertEquals("45", edited.entries.getValue("iron-sword").sell?.toPlainString())
        assertEquals("10", edited.entries.getValue("wooden-sword").buy.toPlainString())
    }

    @Test
    fun `editing an item the archetype has not is an error`() {
        assertFailsWith<ConfigurationValueException> {
            ShopArchetypes.withOverrides(archetype, overrides("wand: { drop: true }"), "shops.blacksmith")
        }
    }

    @Test
    fun `dropping and changing prices at once is an error`() {
        assertFailsWith<ConfigurationValueException> {
            ShopArchetypes.withOverrides(archetype, overrides("iron-sword: { drop: true, sell: 45 }"), "shops.blacksmith")
        }
    }

    @Test
    fun `no overrides leave the archetype alone`() {
        assertEquals(archetype, ShopArchetypes.withOverrides(archetype, null, "shops.blacksmith"))
    }
}
