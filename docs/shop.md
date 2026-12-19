# Shops

One-sided trading with an NPC: `/shop <id>` opens the shop as a chest window. The upper part
shows what the shop sells, each with its price; the lower part shows a copy of the player's
inventory, what the shop buys back with its price. A left click moves a whole stack, a right
click one item; anything else does nothing. Every click trades at once, and only when the buyer
can pay: buying takes money and gives items, selling takes items and gives money. Closing the
window ends the shop with nothing to give back.

The prices are lore of the copies the window shows. The real items never change, so leaving the
shop returns every item to normal on its own. What the shop buys back is matched by kind (the
same item identities trades use), so enchanted or named stock from an archetype only buys back
matching player items.

## Files

`shops.yml` and `archetypes/*.yml` live in the plugin's data folder; missing ones are written
from the bundled examples on the first start (or reload). `/versatia reload trade` reads them
again. A shop that offers more than 45 stacks is a configuration error, since that is what the
window shows.

`archetypes/<name>.yml` names items with their prices, for selling and buying back alike:

```yaml
items:
  iron-sword:
    material: "minecraft:iron_sword"
    amount: 1
    name: "<red>Sharp sword"      # MiniMessage, optional
    lore:                         # MiniMessage lines, optional
      - "<gray>Forged for heroes."
    model: "minecraft:paper"      # item model, optional
    enchantments:                 # namespaced ids, optional
      minecraft:sharpness: 3
    buy: 100                      # what one costs the player, required
    sell: 40                      # what the shop pays for one, optional; without it the shop does not buy it back
```

`shops.yml` pulls archetypes and edits what it pulled: shops take any number of archetypes for
what they sell (`offer`) and buy back (`buyback`), drop items they do not carry, and change
prices — which is where what an NPC pays for an item is defined:

```yaml
shops:
  blacksmith:
    title: "Blacksmith"
    offer: [swords]
    buyback: [swords]
    overrides:
      swords:
        wooden-sword: { drop: true }
        iron-sword: { sell: 45 }
```

## Command and permissions

`/shop` lists the shops; `/shop <id>` opens one (permission `versatia.trade.command.shop`, and
`versatia.trade.shop` to trade with shops). NPCs open shops two ways: MaRPG-Quests dialogues use the `open-trade-shop` hook (`on-select` with `data: {shop: <id>}`, like the engine's old `open-shop`), and anything else runs `/shop <id>` for the player, such as on a Citizens click. The shop window needs no other plugin; money moves
through Vault, so without an economy shops refuse with `shop.no-economy`.

## Events and logging

`ShopOpenEvent` fires before a shop opens and `ShopTransactionEvent` before every purchase or
sale, both deniable with a reason the player reads (see docs/events.md). Bought and sold stacks
go to `logs/shops-<date>.log` while `trade.log` is on, in the same style as trades.
