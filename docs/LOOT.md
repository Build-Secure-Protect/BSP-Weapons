# Engrams in loot

Engrams are made at the Weapon Fabricator from a Blank Engram, and they also turn up in loot chests.

## What the mod does on its own

When a chest's loot is rolled there is a chance of one engram more in it, never more than one a chest.

| Chests | Chance | Server config (`bsp_weapons-server.toml`, `[loot]`) |
|---|---|---|
| Every loot chest of Minecraft and of other mods (any loot table whose path holds `chests/`) | 3 in 100 | `engramChance = 0.03` |
| Stronghold, bastion and end city chests, and YUNG's Better Strongholds | 12 in 100 | `rareEngramChance = 0.12` |

`engramLoot = false` turns both off.

Only a container's loot counts: what a broken block or a killed creature drops never holds an engram, whatever its loot table is called.

Lootr's chests roll the same loot tables, once for each player who opens them, so each player has their own chance.

When a chest gives an engram, which one is drawn by weight. In ordinary chests the Laser Pistol Engram counts 2, the Pulse Repeater Rifle Engram 1 and the Siege Turret Engram 1, so of four engrams found there about two are the pistol's, one the rifle's and one the Siege Turret's: an ordinary chest holds the pistol's about 3 times in 200, and the rifle's and the Siege Turret's about 3 times in 400 each. The Longshot Lance, Mag Driver, Arc Disruptor, Siege Launcher, Arc Grenade, Plasma Grenade and Anti-Personnel Turret Engrams count 0 in ordinary chests and 1 each in the rare ones, where the pistol's counts 2 and the rifle's and the Siege Turret's 1: of eleven engrams found in rare chests about two are the pistol's and one each the other nine's. The two grenades' Engrams are not weapons': each lets a Weapon Fabricator make its grenades from the ROLL slot. Nor are the two turrets': each goes in a Turret Assembler, which builds its kind of turret from it.

## Changing which chests and which engrams

The two rules are data files, so a datapack can replace them:

- `data/bsp_weapons/loot_modifiers/engrams_common.json`
- `data/bsp_weapons/loot_modifiers/engrams_rare.json`

```json
{
  "type": "bsp_weapons:engrams",
  "conditions": [],
  "rare": true,
  "tables": ["minecraft:chests/stronghold_*", "minecraft:chests/end_city_treasure"],
  "contains": "",
  "except": [],
  "engrams": ["bsp_weapons:laser_pistol_engram", "bsp_weapons:pulse_repeater_rifle_engram"],
  "weights": [2, 1]
}
```

- `rare`: `true` uses `rareEngramChance`, `false` uses `engramChance`.
- `tables`: loot table ids; an entry ending in `*` names every table whose id starts that way.
- `contains`: a piece of a loot table's path that marks it whatever mod it is from (`chests/`); leave it empty to name tables only by `tables`.
- `except`: tables taken back out, written as `tables` are. The ordinary rule lists the rare rule's tables here, so a chest is never rolled twice.
- `engrams`: the items one is drawn from.
- `weights`: how likely each engram is against the others, in the order of `engrams`; an engram with no weight written counts 1, and one at 0 is never given.
- `conditions`: Forge's usual loot conditions, if a rule should apply only in some cases.

A third rule needs its own file and a line in `data/forge/loot_modifiers/global_loot_modifiers.json`.

## Through Loot Integrations instead

A pack that hands out all modded loot through Loot Integrations can do the same for engrams. The mod ships a loot table for it, `bsp_weapons:chests/engrams`: one roll that gives an engram one time in ten and nothing otherwise. Neither rule above adds to that table.

1. Set `engramLoot = false` in `bsp_weapons-server.toml`, or engrams come from both.
2. Add a file to a datapack at `data/<your namespace>/loot/bsp_weapons_engrams.json`:

```json
{
  "loot_table": "bsp_weapons:chests/engrams",
  "max_result_itemcount": 100,
  "integrated_loot_tables": {
    "minecraft:chests/simple_dungeon": 1,
    "minecraft:chests/abandoned_mineshaft": 1,
    "minecraft:chests/desert_pyramid": 1,
    "minecraft:chests/jungle_temple": 1,
    "minecraft:chests/stronghold_library": 2,
    "minecraft:chests/bastion_treasure": 2,
    "minecraft:chests/end_city_treasure": 2
  }
}
```

The layout follows the files Loot Integrations 4.9 ships itself (`data/lootintegrations/loot/`): `loot_table` is the table the extra loot is drawn from, each line of `integrated_loot_tables` is a chest table that receives it with a number as that mod's own files use, and `max_result_itemcount` caps what a chest ends up holding. Check the number's meaning against Loot Integrations' own page for the version in the pack before relying on it. To change how often the table gives an engram, replace `data/bsp_weapons/loot_tables/chests/engrams.json` in the datapack.
