# Testing

Headless checks run with `./gradlew runGameTestServer`. The sections below are the in-game checks, one per task, newest at the bottom.

## 2026-11-16: WP-0, the project (unreleased)

Headless: 1 GameTest passes (`mod_is_loaded_with_its_required_mods_and_a_mock_player_can_be_made`).

In game:
- [ ] Put `bsp-weapons-0.1.0.jar` in a client's and a server's `mods` folder beside BSP-Core 1.36.0 and GeckoLib 4.7.3. The game and the server start, and the mod list shows "BSP-Weapons 0.1.0".
- [ ] Remove BSP-Core or GeckoLib from a test server: Forge refuses to start with a message naming the missing mod (both are required).
- [ ] On a Mohist server, the log shows "BSP-Weapons loaded".
- [ ] In the pack's client (295 mods), the game reaches the title screen with the mod in the list.

## 2026-11-17: WP-1, the part system's data model (unreleased)

Headless: 7 GameTests in the `parts` batch: the data files load and every material keys to a forge ingot or gem tag (gems for optics only); the sheet follows the layers in order (base, core tier the right way for every stat, parts, the weapon's roll, chips); a part's own roll scales only that part's change; piercing and range stop at their caps and nothing goes negative; the spec survives its tag, ignores forged numbers, caps forged lists and turns junk into something validation refuses; validation names an empty slot, a type in the wrong slot, a gem on a barrel, unknown ids, a bad tier, too many chips and a doubled chip; rolls follow the catalysts' odds over 4,000 draws.

In game (nothing is visible yet: no items exist until WP-2):
- [ ] Start a world with the mod: the log shows "BSP-Weapons: 1 patterns loaded", "105 materials loaded", "5 bands loaded", "14 part_types loaded", "9 augments loaded", "4 catalysts loaded".
- [ ] `serverconfig/bsp_weapons-server.toml` appears in the world with the `[sheet]` section (tier and rarity multipliers, augment slots, caps).
- [ ] Add a datapack with a broken file at `data/bsp_weapons/weapons/materials/test.json` (for example `{"tag": 5}`): the log shows one "skipped" line naming it and the server still starts; `/reload` with the file fixed loads it.

## 2026-11-17: WP-2, the part items (unreleased)

Headless: 6 GameTests in the `part_items` batch: every part type in the data is an item of its kind and the Weapon Core is registered; a part remembers only its material and roll (two tag keys), a bare stack is an unknown material tinted grey; a core keeps its tier within the config's tiers and its tooltip names the tier; a part's tooltip shows rarity and material first and then its own changes, one line for an unknown material; the part data packet round-trips every material, band and part type under 64 KB; a pistol assembled from items is the same weapon as its spec.

In game (the first things to see):
- [ ] The BSP-Weapons creative tab shows five Weapon Cores (Tier I to V, each glowing its colour: grey, teal, blue, violet, gold) and fourteen parts in iron. Every icon is a small three-quarter view of the part's voxel model with pixel shading (D48); nothing is a flat picture or a missing-texture square.
- [ ] `/give @s bsp_weapons:focused_barrel{Material:"bsp_weapons:illyrium",Rarity:"epic"}`: the barrel's metal turns pale gold; the tooltip reads "Focused Barrel", then "Epic · Illyrium" in violet, then grey stat names with teal numbers (Damage, Range, Spread, Durability, Heat capacity). Try `bsp_weapons:magnatite` (blue-violet) and `bsp_weapons:steel` (grey).
- [ ] `/give @s bsp_weapons:scope{Material:"bsp_weapons:diamond"}`: tinted cyan. `/give @s bsp_weapons:focused_barrel{Material:"bsp_weapons:diamond"}`: the barrel tints, but the tooltip and the assembler (later) refuse a gem barrel; a bare `/give @s bsp_weapons:focused_barrel` shows "Normal · Unknown material" and a grey tint.
- [ ] The icons read at GUI scale 2 and 3 in a hotbar and a chest; note any part that turns to mush at scale 1, and whether the gui scale per model (a long barrel draws smaller than a cell) looks right.
- [ ] Hold a part: it draws in the hand as a small voxel object; drop it: it lies on the ground as one.
- [ ] On a dedicated server, join with a client: the log shows the join and the client's tooltips show real material names and numbers (the part data packet arrived); `/reload` on the server keeps them.
- [ ] With Oculus and a shader pack on, the tinted parts still show their colours in the inventory.

## 2026-11-18: WP-3, the Weapon Assembler (unreleased)

Headless: 6 GameTests in the `assembler` batch: placing the machine puts its companion on the viewer's right (facing south, east; facing east, north) and breaking either block removes both and drops exactly one machine; assembling makes the weapon with the right spec, uses the Core, the parts and one catalyst, keeps the Engram, and rolls Normal without a catalyst; assembly is refused with an empty slot, a missing Engram or Core, and the slot rules take only the right items; taking apart costs a catalyst, returns the Core and parts with their own rolls, is refused without a catalyst or with a needed slot full; the weapon item tints each slot from its material and the Core from its tier and shows its sheet; patterns and catalysts reach the client. No menu, screen or packet-handling code runs headless.

In game:
- [ ] Place a Weapon Assembler while facing north: the pod (glass dome) is on your left, the console on your right, and the machine is two blocks wide, a block and a half tall, one deep; the second space is solid but draws nothing of its own. Place one facing each way; the companion never overwrites a block, and placing against a wall is refused.
- [ ] Break the companion space: the whole machine goes and exactly one Weapon Assembler drops. Break the master: the same. Items left inside drop.
- [ ] Right-click either space: the WEAPON ASSEMBLER screen opens, 256 x 232, dark panel, the rail across the middle, the empty slots named faintly (ENGRAM, OPTIC, CORE, BARREL, GRIP, CELL, ROLL, WEAPON), the bars at the right, BUILD lit and PLAN dim. At GUI scale 1 in a 320 x 240 window the whole screen shows.
- [ ] Put in a Laser Pistol Engram, a Weapon Core, a barrel, cell, grip and optic (any materials from `/give`, see WP-2): the status line names what is missing until all are in, the bars grow as parts go in (teal), ASSEMBLE lights teal. Click it: the pistol appears in the WEAPON slot with gold bars, the Core and parts are gone, the Engram stays. The pistol's tooltip shows its rarity and Core tier, seven stats and four part lines; its icon is the pistol with each part in its material's colour.
- [ ] With a Lapis Catalyst in ROLL, the odds line reads "roll: Normal 70 · Rare 25 · Epic 5 · S 0" and one catalyst is spent per assembly; with an Illyrium Catalyst every weapon comes out Epic or S Tier; the Illyrium Catalyst's motes are turquoise.
- [ ] TAKE APART is grey until a weapon you have just assembled sits in WEAPON and a catalyst in ROLL (the WEAPON slot takes no weapon from your inventory); then it spends the catalyst and puts the Core and parts back in their slots. With no catalyst it stays grey and does nothing.
- [ ] Hold the Laser Pistol: it draws in the hand as the voxel pistol, about two thirds of a block long, barrel forward, grip down (the first-person transform is a guess until seen: note which way it points). On the ground and in an item frame it draws as the pistol too.
- [ ] Shift-click moves parts between the inventory and their slots; wrong items are refused by the slots.
- [ ] On a dedicated server the screen's numbers and odds match the server's (the pattern and catalyst data arrive with the rest).

## 2026-11-18: WP-4, firing the Laser Pistol (unreleased)

Headless: 6 GameTests in the `firing`, `firing_hit` and `firing_range` batches: a shot spends a charge, adds heat and wear, spawns one lance that is the shooter's and flies along the look at the config's speed, and the next shot waits for the cooldown; a shot at the heat capacity locks the weapon and costs the overheat durability, an empty weapon starts its reload for the sheet's Recharge and is full after it; the lance hurts the zombie in its path, stops at a wall and is gone after the hit; a lance fades at its range; piercing lets its share through armour whole and never above 100 %, and the Region Guard adapter allows everything when the mod is absent; a weapon takes Unbreaking and Mending and refuses bow and sword enchantments. Nothing client-side runs headless: the lance's look, the rings, the HUD and the held weapon's red tells are unseen.

In game:
- [ ] Assemble a Laser Pistol (WP-3) and right-click: a teal lance leaves the gun and crosses the world at about two and a half blocks a tick, a ring of teal motes opening behind it as it goes; where it lands, a ring opens on the surface. It can be dodged at range (D65). The gun kicks and the vanilla cooldown shade shows on the hotbar between shots.
- [ ] The HUD: while a BSP weapon is held, a HEAT bar at the bottom right and the charge "24 / 24" at the bottom left, above the hotbar's corners and clear of the health and hunger bars (also clear of BSP-Core's Recall and Sentinel overlays, and the Steal overlay during a steal: note any overlap). Nothing with another item held.
- [ ] Fire fast: the bar fills and turns red past three quarters; the Cell's windows and the bore flash red on the held gun (D66); at the cap the bar is full, OVERHEATED blinks over it, the Core breathes red and the gun will not fire for a second and a half; the weapon loses extra durability (watch the durability bar on the item).
- [ ] Empty the charge: RELOADING shows over the bar, the count reads 0, and after the sheet's Recharge (3 s for the base pistol) the count is full again.
- [ ] Shoot a zombie: it takes damage and the death message, if it dies, reads "Zombie was cut down by <you>'s laser" in the log; shoot a friend in a PvP region and in a no-PvP region of Region Guard: hurt in the first, nothing in the second, and a region where only one of you stands in no-PvP also blocks it.
- [ ] Shoot a wall: the lance stops with its ring on the wall and nothing behind it is hurt. Shoot across a long open space: the lance fades at the sheet's Range.
- [ ] A kill with the pistol counts on BSP-RankUp as the player's kill (check the player's `player_kills` count or a rank-up).
- [ ] Enchant the pistol at a table: only Unbreaking (and Mending from a book) go on; Unbreaking cuts the wear per shot; a weapon worn to its last point refuses to fire.
- [ ] With Oculus and a shader on, the lance still draws bright (it uses the lightning render type).

## 2026-11-18: WP-5a, energy cells (unreleased)

Headless: 3 GameTests in the `energy` batch: a weapon with an energy cell offers a Forge Energy store of Capacity shots' worth (full from the assembler by config), gives nothing out, and a magazine weapon offers none; charging is limited to a full store per Recharge time, a simulation stores nothing, and a full store takes nothing; a shot costs one shot's energy, an empty store refuses without the free reload of a magazine, and a charged one fires again.

In game:
- [ ] Assemble a Laser Pistol with an Energy Cell: its tooltip shows "Energy 6,000 / 6,000 FE" (24 shots at 250 FE); fire it empty and the HUD reads 0 with NO CHARGE in red, and nothing refills on its own.
- [ ] Put the empty pistol in a Mekanism Energy Cube's charge slot, a Flux Plug's charger or a Thermal charger: it fills over about three seconds at a strong source (the base Recharge), slower at a weak one; the tooltip's FE count rises; it fires again.
- [ ] A pistol built with a Magazine cell shows no FE line and cannot be charged; it still reloads for free when empty (rounds come with WP-5b).

## 2026-11-18: WP-5b, magazines and rounds (unreleased)

Headless: 2 GameTests in the `rounds` batch: an empty magazine weapon starts its reload when the player carries rounds and at the end takes Capacity rounds from the inventory, or fewer when fewer are there; with no rounds it neither reloads nor fires until rounds arrive, a holder that is not a player refills freely, and rounds stack to 64.

In game:
- [ ] The Energy Round is in the BSP-Weapons creative tab as a small capsule icon (gunmetal, teal cap, gold band) and stacks to 64. No recipe yet (the parts machine, WP-7).
- [ ] Assemble a Laser Pistol with a Magazine: its tooltip reads "Rounds 29 / 29" (the magazine's +20 % capacity) and no FE line; fire it empty with rounds in your inventory: RELOADING shows, and after the Recharge the count is full and the rounds are gone from the inventory. With three rounds carried it loads three.
- [ ] With no rounds carried, the empty weapon shows NO ROUNDS in red and does nothing on right-click; pick up rounds and the next right-click starts the reload.

## 2026-11-18: WP-6b, augment chips (unreleased)

Headless: 8 GameTests in the `enhancement` batch: the augment data carries a colour, points and whether a chip is available (seven are; Breacher and Ricochet are not); a chip remembers its augment, roll and points in three tag keys, is named and tinted by the augment, a bare chip is unknown, grey and plain; the chip tooltip shows the roll with its multiplier, each effect scaled (Overcharge at S reads +23 % damage, -23 % heat capacity), the points and what it fits, and a Breacher chip says it cannot be fitted yet; a chip's roll scales only its own effect by the part multipliers and its points change nothing; fitting spends a point and is refused for a stick, a bare chip, Breacher, a doubled augment, a chip with one point or none, a full weapon and an invalid weapon, while an S roll's extra socket takes one more; removing returns the chip with its points and swapping returns the old chip and seats the new one a point down in the same socket; wear takes a point from every chip and burns out the one at zero; the weapon tooltip counts the chips and lists each with its points. The `parts` and `part_items` batches now carry chips with rolls and points, clamp forged points, ignore the old string chip list, and check the augments arrive with the part data.

Not tested in game or headless: no screen or block exists yet, so FIT, REMOVE and swap have only been called as code; a chip refused for the weapon's kind (no second kind of weapon exists); the look of the chip icon and the tints in the inventory.

In game:
- [ ] The BSP-Weapons creative tab shows seven Augment Chips after the Energy Round: Piercing (gold), Knockback (orange), Quick-draw (teal), Stabiliser (blue), Overcharge (red), Coolant (ice), Extended Cell (violet); no Breacher or Ricochet chip. Each icon is the Shard Key: a gunmetal clasp with gold teeth and band, a tapering crystal in the augment's colour with brighter edges, read at GUI scale 2 and 3.
- [ ] A chip's tooltip reads "Piercing Chip", then "Normal · effect ×1" in violet, then "Armour piercing +10 +15%" in teal, "Points 10 / 10", "Fits any weapon", and the wear line in dark grey. `/give @s bsp_weapons:augment_chip{Augment:"bsp_weapons:overcharge",Rarity:"s",Durability:8}`: "S Tier · effect ×1.15", "Damage +23%" teal, "Heat capacity -23%" red, "Points 8 / 8".
- [ ] `/give @s bsp_weapons:augment_chip{Augment:"bsp_weapons:breacher"}`: a copper crystal and "Cannot be fitted yet" in red. A bare `/give @s bsp_weapons:augment_chip`: grey, named "Augment Chip", one red line.
- [ ] Hold a chip: it draws in the hand as the Shard Key; drop it: it lies on the ground as one.
- [ ] A Laser Pistol's tooltip now shows "Chips 0 / 2" (a Tier III core) under its roll line; give one with a chip in its tag and the chip is listed in its colour with "9 / 10".
- [ ] On a dedicated server, a client on the old jar is refused for the protocol (2); a matching client sees the chip names and colours after joining and after `/reload`.

## 2026-11-18: WP-6c, the Weapon Enhancer block (unreleased)

Headless: 6 GameTests in the `enhancer` batch: placing the machine puts its companion above facing the same way and breaking either removes both and drops exactly one machine, and a lower block with no room above cannot survive; the slots take a weapon, a chip, a Core and an ingot or gem and nothing else; FIT through the machine is refused without charge, a chip or a weapon and passes the rules' refusals through, and a fit takes one chip from the stack, burns the fit charge and keeps the weapon's own charge; REMOVE puts the chip in CHIP IN with its points for no charge and waits for CHIP IN to be emptied, and a swap needs the fit charge and one chip, seats the new chip a point down and returns the old one whole; the energy capability is on every side, intake only, takes at most the intake a tick, refuses when full, and the charge survives a save and reaches the update tag; the action packet round-trips. 47 required tests pass in all.

Not tested in game or headless: the menu opening and the stand-in screen's keys (no menu or packet handling runs headless); the Spire model in the world and in hand; charging from a real cable; the drops of the machine's contents when broken.

In game:
- [ ] Place a Weapon Enhancer facing north: the Spire stands one block wide and two high with its charge window and socket toward you, the spine at the back, the drum on top. Try to place it with a block directly above the target space: nothing is placed. Break the upper or the lower block: both go and one Weapon Enhancer drops, with anything that was in it.
- [ ] Right-click either block: a plain WEAPON ENHANCER panel opens with WEAPON, CHIP IN, CORE and REPAIR slots, "0 / 20,000 FE", and FIT and REMOVE keys (the Board comes with WP-6d). Shift-click a Laser Pistol into WEAPON and a chip into CHIP IN; a stick is refused by every slot; an iron ingot or a diamond goes into REPAIR only.
- [ ] Press FIT with no charge: the action bar reads "Not enough charge: 0 of 400 FE." Connect a Mekanism cable, a Flux Plug or any FE source to any side of the lower block: the number climbs by up to 1,000 a tick and stops at 20,000. Press FIT: the chip is gone from CHIP IN, the weapon's tooltip lists it with "9 / 10", and the number drops by 400.
- [ ] Press REMOVE: the chip comes back into CHIP IN with 9 points and the weapon's tooltip reads "Chips 0 / 2"; press it again with CHIP IN full: "Empty the CHIP IN slot first."
- [ ] Leave the world and come back: the charge and the slots' contents are still there.
- [ ] `serverconfig/bsp_weapons-server.toml` gains an `[enhancer]` section (enhancerCapacity, enhancerMaxReceive, fitCharge).

## 2026-11-18: WP-6d, the Board screen (unreleased)

Headless: 1 GameTest added to the `enhancer` batch (7 there now, 48 required in all): the checks the screen shows before a key is pressed name the same reasons as the moves (a doubled augment, CHIP IN full, no chip in the socket, no charge, no chip in CHIP IN) and move nothing. No screen code runs headless.

Not tested in game or headless: everything drawn. In particular the weapon rendered side on with the item-frame transform (R20), whose orientation and size are a guess until seen; the half-size text's legibility at GUI scale 1 and 2; four sockets on a Tier V S-tier weapon.

In game:
- [ ] Open a Weapon Enhancer: the WEAPON ENHANCER panel, 256 x 232, the gold charge gauge beside the title with "0 / 20,000 FE" under it in red, the rail across, three faint sockets numbered 1 to 3 above it wired down to the rail, WEAPON at the rail's end, CHIP IN, REPAIR and CORE in a row under it, FIT and REMOVE grey, UPGRADE and REPAIR grey, the status "Put a weapon in the WEAPON slot.", the right column "no weapon" and empty bars.
- [ ] Put a Laser Pistol (Tier III) in WEAPON: it draws side on over the rail, about 60 px long, barrel one way and grip down; the right column reads its name, "Core III  Normal  2 sockets" in violet, "CHIPS 0 / 2", two "empty socket" rows, and the bars fill teal and gold. The third socket stays faint. A Tier V S-tier pistol shows four sockets, closer together.
- [ ] Put a Piercing chip in CHIP IN: FIT turns teal and the status reads "FIT: 400 FE and a point of the chip." in grey; with no charge it reads "Not enough charge: 0 of 400 FE." in red and FIT stays grey. Charge the machine and press FIT: the chip appears in socket 1 as its Shard Key icon with ten pips over it (nine lit), the chip row names it in gold with "9/10 Rare", the bars gain a violet share on ARMOUR PIERCING, the gauge drops.
- [ ] Put an Overcharge chip in and FIT it: HEAT CAP shows a red mark and a red line where the chip costs; DAMAGE gains violet.
- [ ] Click socket 1: it frames teal and the status reads "Socket 1 chosen: REMOVE takes Piercing."; press REMOVE: the chip is in CHIP IN with 9 points, the socket is empty again. Click a socket twice: it lets go.
- [ ] With socket 2 chosen and a Coolant chip in CHIP IN, the FIT key reads SWAP; press it: Coolant sits in socket 2 and Overcharge is in CHIP IN with its points. With two chips in CHIP IN the status reads "Swap one chip at a time." in red.
- [ ] Hover a socket with a chip: the chip's tooltip. Put a second Piercing chip in CHIP IN with one already fitted: "Piercing is already fitted." in red and FIT grey.
- [ ] The whole panel fits a 320 x 240 window at GUI scale 1 and reads at scale 2.

## 2026-11-18: WP-6e, core upgrade and repair (unreleased)

Headless: 2 GameTests added to the `enhancer` batch (9 there now, 50 required in all): UPGRADE is refused with an empty CORE slot, a Core of the same tier, two Cores at once or too little charge, then gives the weapon the new tier and its sockets, wears every chip a point and burns out the one at zero with a notice naming it, leaves the old Core in the slot, burns the upgrade charge, and the returned Core cannot upgrade it again; REPAIR is refused with an empty REPAIR slot, an ingot of a material on no part, an unworn weapon or too little charge, then takes as many ingots as the wear needs (two for two steps and ten points), restores a step each, wears every chip, burns the repair charge, and the last step takes one ingot and stops at full.

Not tested in game or headless: the two keys on the Board and the burnt-out notice on the action bar; a gem repairing an optic; the weapon's tooltip and bars after an upgrade (durability grows, the damage value stays).

In game:
- [ ] Put a worn Tier II Laser Pistol with a chip at 1 point in WEAPON and a Tier IV Weapon Core in CORE: UPGRADE turns teal and the status reads "UPGRADE: 2,000 FE and a point of every chip."; a second Tier II Core instead reads "The Core must be higher than Tier II." in red. Press UPGRADE: the tooltip reads Core IV with its sockets, the chip at 1 is gone and the action bar reads "<Augment> burnt out.", a Tier II Core sits in CORE, the gauge drops by 2,000.
- [ ] Fire a pistol until its durability bar is well down. Put it in WEAPON and an ingot of one of its parts' materials in REPAIR (iron for an iron grip; a Tetrium ingot for a Tetrium barrel): REPAIR turns teal, and the line says how many ingots, of what and the charge ("REPAIR: 2 × Iron Ingot, 1,000 FE."); a copper ingot reads "Copper Ingot: not on this weapon." Press REPAIR with a stack of ingots: the bar fills by a quarter per ingot taken, the stack shrinks by the number used, the rest stays; at full the key greys with "The weapon is not worn."
- [ ] `serverconfig/bsp_weapons-server.toml` `[enhancer]` now has upgradeCharge, repairCharge and repairShare.

## 2026-11-18: WP-6f, Knockback's push (unreleased)

Headless: 1 GameTest in the `firing_push` batch (51 required in all): a plain pistol and a Knockback pistol fire down two lanes at zombies that cannot walk; after three seconds both are hurt, the Knockback zombie has been thrown back along the shot more than half a block and further than the plain hit moved its zombie; `Firing.pushOf` gives the chip's block scaled by the config. The `enhancement` data test checks Knockback's push is one block and Piercing's none.

Not tested in game or headless: how far "about a block" is on real ground against a walking mob and against a player; the push on a mob with knockback resistance; the Knockback chip's tooltip line.

In game:
- [ ] Fit a Knockback chip (Normal) to a Laser Pistol; its chip tooltip reads "Hits throw the target back about 1.0 blocks" in teal under "Damage -5%" in red. Shoot a zombie on flat ground: it slides back about a block further than a shot from a chipless pistol throws it. An S Knockback chip reads "about 1.2 blocks".
- [ ] Shoot an iron golem: it barely moves (knockback resistance applies to the push as to any knockback).
- [ ] `serverconfig/bsp_weapons-server.toml` `[firing]` gains `pushScale`; at 0 the Knockback chip throws nothing extra, at 3 a zombie flies several blocks.

## 2026-11-19: WP-7b, the Weapon Fabricator's recipes and rules (unreleased)

Headless: 11 GameTests in the `fabricator` batch (63 required in all): the data loads with every part type's cost (barrels 3, cells 2, grips 2, optics 1), every augment's gem and two redstone, the Laser Pistol's four-Tetrium signature, the eleven fabricating recipes and the Blank Engram's table recipe; the catalogue lists the fourteen part types in order, the seven fittable chips and not Breacher or Ricochet, the Laser Pistol Engram on its tab, and on MORE the Cores, catalysts and rounds whose items exist on this server (Core IV and V and the Allthemodium Catalyst are left out where Allthemodium is not loaded); a Focused Barrel from five iron spends three and the Allthemodium Catalyst and rolls Epic or S, a Tetrium ingot is found by its tag, a diamond makes a Scope; a gem for a barrel, a stick, two iron of three and an empty slot are refused each with its own sentence and spend nothing; a Piercing Chip from a diamond and two redstone, refused short of either, Epic or S with an Illyrium Catalyst; a Laser Pistol Engram from four Tetrium and a Blank Engram, refused with three Tetrium, no blank or an ingot for a blank; Core I and Core III (three tiers' charge), a Lapis Catalyst from two lapis and a redstone, eight rounds from an iron and a redstone, the recipe matching the slots as a container; one FE short, anything in OUT and a running job refuse, a product waits while OUT is blocked, a catalyst on a Core job is left alone; the state's chosen row, product and ticks survive their tag; the slots' filters, charges and tabs; the table recipe takes a pane and not a glass block.

Not tested in game or headless: the Blank Engram's look in hand and in the tab; the refusal sentences on a screen (no screen yet); the needs line; charging from a cable (no block yet). Nothing can be fabricated in game until WP-7c adds the block.

In game:
- [ ] On a crafting table, four iron ingots, one redstone dust and one glass pane (any arrangement) make one Blank Engram; a glass block does not. It stacks to 16. Its icon is the Slate: a dark gridded board in a gunmetal rim under glass with a gold tab and pin at one corner; its tooltip reads "Takes a weapon class's glyph at the Weapon Fabricator".
- [ ] The BSP-Weapons creative tab shows the Blank Engram between the Weapon Enhancer and the Laser Pistol Engram.
- [ ] `serverconfig/bsp_weapons-server.toml` gains `[fabricator]` with fabricatorCapacity, fabricatorMaxReceive, partCharge, chipCharge, engramCharge, coreChargePerTier, catalystCharge, roundCharge, otherCharge and fabricateTicks.
- [ ] A client on the previous jar is refused by a server on this one (protocol 3).

## 2026-11-19: WP-7c, the Weapon Fabricator block (unreleased)

Headless: 4 GameTests in the `fabricator_block` batch (67 required in all): placing the tower puts the console on the viewer's right facing the same way, a tower with no room beside it cannot survive, breaking the console removes both and drops one machine and nothing else, breaking the tower removes the console; a job started through the block entity draws its charge, runs on the server's ticks with no screen, is half done half way, lands in OUT at the end and leaves the row chosen, survives a save mid-job with its product, charge and emptied slot, OUT full refuses the next job, and breaking the machine mid-job drops the product under way, the slot items and the machine; the energy capability is on every side, intake only, capped at the config's intake a push; the item capability on a side puts iron, a catalyst and redstone into their slots, refuses a stick and anything for OUT, and takes nothing out, the one below takes only the product, and the sideless one both puts in and takes the product; the menu reads the charge, progress and chosen row live on the server and reads back what it is sent elsewhere; the action packet chooses a row by index, clears it for an index past the catalogue, makes the chosen job, sends refusals back, ignores another position and an unknown action, and survives the wire; rows are named by their product.

Not tested in game or headless: the Gantry Printer model in the world and in hand (150 cubes), its blockstate turns, the stand-in screen (slots, keys, gauge, progress, status line), the console space opening the screen on a right-click, piped automation from a real pipe or AE2 bus, the drop when a pipe would push into OUT.

In game:
- [ ] Place a Weapon Fabricator facing you: the tower (hopper, spool, gauge) on your left and the console on your right; the bed between the four posts with the bridge parked at the back and the head on it. Walk round it: the tray is behind the console. Break the console: the whole machine drops as one item. Place it again and break the tower: the same.
- [ ] Right-click either space: the screen opens (the Catalogue, checked under WP-7d).
- [ ] Power it from a cable on any side of the tower: the gauge fills in gold and FE turns gold. Put 5 iron ingots in MATERIAL with Focused Barrel chosen and press MAKE: three iron are taken, the gauge drops, the progress bar fills over four seconds, then a Normal Iron Focused Barrel sits in OUT and MAKE greys with "Take the product out of OUT first."
- [ ] Put a Lapis Catalyst in ROLL and MAKE again: the catalyst is spent and the barrel is Normal, Rare or Epic. Choose Weapon Core (the Tier I row) with a catalyst in ROLL, 4 iron and 2 redstone: the catalyst stays.
- [ ] Close the screen mid-job and open it after four seconds: the product is in OUT. Start a job, leave the world and come back: the job finishes or has finished.
- [ ] A hopper or pipe on a side of the tower feeds iron into MATERIAL; a hopper under the tower pulls the product out of OUT and nothing else.
- [ ] Shift-click iron from the inventory: it goes to MATERIAL; a catalyst goes to ROLL; redstone to the third slot; nothing can be put into OUT by hand or shift-click.
- [ ] The creative tab shows the Weapon Fabricator after the Weapon Enhancer, drawn as the printer in the slot.

## 2026-11-19: WP-7d, the Catalogue screen (unreleased)

Headless: 1 GameTest added to the `fabricator` batch (68 required in all): the materials a kind cycles through are those that allow it and exist on this server, by id (iron and Tetrium make barrels, a diamond makes an optic and no barrel, Allthemodium only with its mod). The screen itself is client code and runs in no headless test.

Not tested in game or headless: everything drawn (tabs, list, scroll bar and wheel, chosen row, name, needs ghosts and the cycling material name, slots and labels, OUT ghost, progress and percentage, gauge, MAKE and price, odds line, status line), the click on a row reaching the machine, and the text fitting at 320 x 240.

In game:
- [ ] Open the Fabricator: WEAPON FABRICATOR in gold over a rule, the tabs PARTS CHIPS ENGRAM MORE at the top right with PARTS framed teal, the list of fourteen parts with a glyph per kind (barrel, cell, grip, optic) and a scroll bar on its right, the thumb sized to the list; the wheel over the list scrolls it. On the right "nothing chosen", four empty slots labelled MATERIAL ROLL EXTRA OUT in faint, an empty progress bar, the gauge, MAKE grey, and "Choose what to make."
- [ ] Click Focused Barrel: the row is framed teal, the name reads "Focused Barrel", the needs line shows a ghost ingot "×3" whose name changes each second through the materials (Iron Ingot, Tetrium Ingot, ...) with its tint, and a ghost catalyst "×1 optional, the roll"; OUT shows a faint barrel; MAKE's price reads "800 FE · 4 s" with the progress bar at its right; the status "Put 3 of a weapon material in MATERIAL." in red. Close and reopen: the row is still chosen (R27). Break and replace the machine: nothing chosen.
- [ ] CHIPS lists the seven chips with a shard glyph in each augment's colour; ENGRAM lists "Laser Pistol Engram" and the third slot's label reads BLANK, the needs line "×4 Tetrium Ingot" and "×1 Blank Engram"; MORE lists Weapon Core (three to five rows by what the pack has), the catalysts and Energy Round. The chosen row's tab opens when the screen opens.
- [ ] With 5 Tetrium in MATERIAL and 2 Lapis Catalysts in ROLL on Focused Barrel: the status reads "MAKE: 800 FE, 3 Tetrium Ingot." and "Normal 70  Rare 25  Epic 5  S 0" in violet under MAKE; MAKE is teal. Press it: the progress bar beside MAKE fills with the percentage inside it, the status counts "Making Focused Barrel: 3.2 s left.", MAKE grey; the odds line goes when the catalyst is spent. At the end the barrel sits in OUT over no ghost.
- [ ] With no charge: FE in red, the status "Not enough charge: 0 of 800 FE." in red. With a diamond in MATERIAL on a barrel: "Diamond makes no barrel."
- [ ] At 320 x 240 (GUI scale 1 in a small window) every text fits its box: long names in the list end in "..." and the status line never runs past the gauge.

## 2026-11-19: fixes from the first client look (unreleased)

Headless: no new GameTest (both are looks). The build now runs `tools/check_text_widths.py`, which measures 77 of the screens' strings against their boxes with the game's own glyph widths and fails when one is too long.

Not tested in game or headless: everything below.

In game:
- [ ] All three screens are 300 px wide and 232 tall, the player's inventory centred under them, and open whole in a 320 x 240 window at GUI scale 1.
- [ ] The Rail: ENGRAM, BARREL and WEAPON read whole under their slots; TAKE APART · 1 catalyst fits its key; with a catalyst in the roll slot the violet line reads "Normal 70  Rare 25  Epic 5  S 0" whole; the bars sit at the right with their numbers inside the panel.
- [ ] The Board: WEAPON and CHIP IN read whole under their slots; the keys sit clear below the slot labels; the status line runs the full width under both columns ("Socket 1 chosen: REMOVE takes Piercing Chip." whole); the gauge spans the right column; the Core line and chip rows sit in the wider column.
- [ ] The Catalogue: the tabs read PARTS CHIPS ENGRAM MORE whole; ten rows in the list with a pixel between the chosen row's frame and its neighbours; "Laser Pistol Engram" whole in its row; MATERIAL reads whole under its slot; "×16" never touches the need's name; MAKE, its price and the progress bar sit on one row with the percentage inside the bar; the odds line and the two-row status sit under them clear of the inventory.
- [ ] The hotbar and inventory: the Weapon Assembler, Weapon Enhancer and Weapon Fabricator icons fill their slots and sit centred, each recognisable as its machine (pod and console, spire, printer frame); in hand and on the ground they look as before.

## 2026-11-19: WP-7e, the recipe pages and the creative tab's parts (unreleased)

Headless: 4 GameTests in the `recipe_pages` batch (72 required in all): there is a page for every row of the catalogue, in its order, and none for a job this server cannot make or one that names nothing; a part's page runs its materials and its products in step (the right count of each material its kind takes, the part in that same material at a Normal roll, no gem on a barrel's page); a chip's page shows its gem, its redstone and the chip, a Core's, the engram's and the round's page their recipe, and only part and chip pages show catalysts, and only catalysts this server can make; the creative tab's parts are every part type in every material it can be made of, once each, at a Normal roll, in the part types' order.

Not tested in game or headless: everything JEI and EMI draw or do (the plugin loading, the category, its slots, arrow and texts, the cycling and pinning, the tooltips, the click area, the information pages, the item list), the mod starting with JEI absent, and the creative tab's length in a client. The plugin is compiled against JEI 15.74.0.234.

In game, with JEI:
- [ ] The game starts and a world opens with JEI installed, and again with JEI (and EMI) removed; the log names no error from `bsp_weapons`.
- [ ] JEI's item list shows every part in every material (search "focused barrel": one entry a material, each tinted), the seven chips and the Weapon Cores as separate entries. Hovering a part shows its rarity and material and what that material gives it; two materials of one part show different numbers.
- [ ] The BSP-Weapons creative tab: machines, Blank Engram, engram, catalysts, round, chips and Cores first, then every part type in every material, barrels to optics. A part taken from it fits the Assembler.
- [ ] Press R on a Tetrium Focused Barrel: the Weapon Fabricator category opens on one page with the dark board, "Focused Barrel" on top, three Tetrium Ingots in the first slot, a catalyst cycling in the second, a teal arrow filling over four seconds, the Tetrium barrel in OUT, and "800 FE · 4 s" under them. Neither slot cycles to another material.
- [ ] Open the category from the Weapon Fabricator's item (R on the machine, or the category tab): the part pages cycle the material and the product together each second, always the same material in both.
- [ ] Hover the catalyst slot on a part or chip page: the catalyst's own tooltip and, in violet, "Optional: a catalyst here sets the rarity". A Core, engram, catalyst or round page has no catalyst slot; a Core II page has no second slot.
- [ ] Press U on a Lapis Catalyst: the part and chip pages are among its uses. Press R on a Piercing Chip: its page alone (a diamond, two redstone dust). Press R on a Tier III Weapon Core: the Core III page alone.
- [ ] Without Allthemodium installed there is no page for Weapon Core IV, Core V or the Allthemodium Catalyst, and that catalyst never appears in a ROLL slot; with it installed they appear.
- [ ] In the Fabricator's own screen, hovering the progress bar shows JEI's "Show Recipes" and a click opens the category; the rest of the screen behaves as before, and JEI's item list sits clear of the 300 px panel.
- [ ] Press R on each machine's item: an Information page says what the machine does, the text wrapped inside JEI's page.
- [ ] With EMI installed beside JEI: the same pages appear in EMI.
- [ ] After `/reload` with a datapack that adds a material: JEI's pages show it (the creative tab lists it after rejoining).

## 2026-11-19: WP-7f, engrams in loot (unreleased)

Headless: 3 GameTests in the `engram_loot` batch (75 required in all): the two rule files load from the server's data and name the right tables (the ordinary one every chest table of Minecraft and of other mods but the rare ones and our own; the rare one strongholds, bastions, end cities and Better Strongholds; neither a mob's, a block's, fishing or archaeology); a roll keeps the chest's own loot and adds one engram at the chance given, never more, and nothing when engram loot is off or the table is not a chest's; 3,000 rolls each of the real dungeon, stronghold library and end city tables through the game's own loot code give engrams at about the config chances, and never two in one chest.

Not tested in game or headless: a chest placed by world generation actually holding an engram, Lootr's per-player chests, other mods' structures in the full pack, a full chest, the Loot Integrations file in `docs/LOOT.md` (written from that mod's own data files, never run), Mohist.

In game:
- [ ] `/loot give @s loot minecraft:chests/stronghold_library` about thirty times: a few Laser Pistol Engrams among the books, never two from one command. The same with `minecraft:chests/simple_dungeon` gives one far more seldom.
- [ ] Set `rareEngramChance = 1.0` in the world's `serverconfig/bsp_weapons-server.toml`: every stronghold, bastion and end city chest opened for the first time holds exactly one engram beside its usual loot. Set it back.
- [ ] Set `engramLoot = false`: `/loot give @s loot minecraft:chests/end_city_treasure` gives no engram however often it is run.
- [ ] A Lootr chest in a dungeon: two players each open it and each has their own roll.
- [ ] A YUNG's Better Strongholds chest with `rareEngramChance = 1.0` holds an engram; a Better Dungeons chest with `engramChance = 1.0` holds one.
- [ ] `/loot give @s loot minecraft:entities/zombie` and fishing never give an engram.
- [ ] An engram from a chest goes in the Weapon Assembler's ENGRAM slot and works as a made one does.

## 2026-11-19: the Weapon Fabricator's job in the world (unreleased)

Headless: 3 GameTests in the `job_look` batch (78 required in all): an idle machine tells clients no product, a working one tells the product under way with its ticks left and in all and never the slots or the chosen row, a block entity hearing that shows the product as a part's build and nothing once the machine stops, and the product is in OUT when the job ends; every product has its build (part, chip, slate, Core, and rounds and catalysts as a stack), nothing stands at a job's start and everything at its end, steps only add, the head is parked at the start and the end and stays between the posts all the way, and the product's flight starts on the bed and ends in the tray; the model's voxels fall in the tower's or the console's space, front ahead of back, for all four facings.

Not tested in game or headless: everything drawn. The bridge, the head, the growing product, the lamp, the sparks and the product on the tray are client code that no headless test runs, and none of it has been seen in a client: the pieces' places against the body, their shading and brightness against the baked model, the size and lie of the item on the tray, and the look under a shader pack are all unchecked.

In game:
- [ ] A placed, idle Weapon Fabricator looks as before from every side: the bridge across the back with the head near its right end, level with the rails, no gap or doubled piece, and shaded like the rest of the machine. Its item in the hotbar, in hand and on the ground still shows the bridge and head.
- [ ] Place one facing each of the four ways: the bridge and head sit in the same place on the machine each time.
- [ ] Make a Focused Barrel and step back: the head runs out from its corner, the bridge steps forward and back over the bed while the head sweeps left and right, sparks rise from the nozzle, the nozzle and the console's lamp glow in the dark, and the barrel grows in three layers in the material's colour (try iron, then Tetrium). Near the end the head runs home.
- [ ] When the job ends the barrel itself rises from the bed, turns once, lands flat in the tray behind the console, lies there about two seconds and is gone; OUT holds it the whole time. Shift-click it out of OUT at once: the tray still shows it for its two seconds.
- [ ] A chip grows as a gunmetal clasp, a crystal in a gold frame and a tip, lit in the augment's colour. An engram shows the Slate on the bed and the head visiting each teal dot as it is written. A Weapon Core grows as a four-high cube lit in its tier's colour. A catalyst and rounds grow as three small slabs.
- [ ] Start a job, close the screen and walk away until the machine unloads, then come back mid-job: the product is as far along as the progress bar says.
- [ ] A second player who never opened the screen sees the same motion.
- [ ] Break the machine mid-job: the motion ends with the block and the product drops.
- [ ] Look at the machine with only the console half on screen: the bridge and tray pieces are still drawn.
- [ ] With a shader pack (Oculus), if the pack uses one: the moving pieces are lit like the body.

## 2026-11-21: the Weapon Enhancer's work in the world (unreleased)

Headless: 3 GameTests in the `spire_look` batch (81 required in all): an empty machine tells clients no item, a refused operation starts nothing, a weapon in the socket is told and the other slots never, FIT tells one chip flying in and nothing out with the weapon as it then is, a block entity hearing that has the chip in flight, UPGRADE tells Core IV in and Core III out, REMOVE the chip out and nothing in, three seconds on only the weapon is told, and none once it is taken out; the ring is parked when idle and at both ends, stays between the socket and the arm, reaches the weapon's foot, and the drum makes one whole turn and ends square; chips fly at the drum, Cores at the hatch on the left, repair material at the hopper on the right, each operation flies in or out as it should (SWAP out then in with no overlap, UPGRADE both at once), nothing is in the air at either end, and the path runs from the port to the weapon's middle.

Not tested in game or headless: everything drawn. The ring, the drum and its bays, the standing weapon, the lamp, the flights and the sparks are client code that no headless test runs, and none of it has been seen in a client: the pieces' places against the body, the weapon's stance and size in the socket (worked out from the Laser Pistol's model alone), the flown items' size, and the look under a shader pack are all unchecked. The printer's moving pieces are drawn by the same shared code since this change and need their own look again.

In game:
- [ ] A placed, empty Weapon Enhancer looks as before from every side: the gold ring under the arm with a teal mark on each side, the drum on top with its gold cap and four dark bays, no gap or doubled piece. Its item in the hotbar and in hand still shows the ring and a drum with three chips.
- [ ] Place one facing each of the four ways: the ring and drum sit in the same place on the machine each time.
- [ ] Put a Laser Pistol in WEAPON and close the screen: it stands in the socket barrel up under the clamp, about three quarters of a block tall, inside the ring's opening. Take it out: the socket is empty.
- [ ] A pistol with one, two and three chips: the drum's front, right and left bays light in those chips' colours in that order; the back bay stays dark.
- [ ] FIT a chip and step back: the ring runs down the pistol and back twice, the drum turns once and ends square, the socket's lamp and the ring's marks glow, the chip drops from the drum into the pistol with sparks where it enters, and its bay lights.
- [ ] REMOVE: the chip rises from the pistol to the drum and its bay goes dark. SWAP: the old chip leaves, then the new one comes.
- [ ] UPGRADE: the new Core arcs in from the left side's hatch while the old one arcs out to it. REPAIR: an ingot arcs in from the right side's hopper.
- [ ] A refused operation (FIT with no charge): nothing moves.
- [ ] A second player who never opened the screen sees the weapon, the bays and the motion.
- [ ] Break the machine with a weapon in it: the standing weapon goes with the block and the item drops.
- [ ] Look at the machine with only its upper half on screen: the ring and drum are still drawn.
- [ ] The Weapon Fabricator again: idle and during a job its bridge, head and product look as they did before this change.

## 2026-11-21: audit of the animations, the JEI pages and engram loot (unreleased)

Headless: 82 required GameTests in all. Added or widened: the Enhancer's SWAP and REPAIR tell their items (coolant in and piercing out; one ingot in), REMOVE tells the fitted chip, and the flight survives a save; a block entity hearing a printer's job is half way by its own clock half way through, waits at the end, shows the product leaving for the tray when it hears the machine has stopped and a bare tray two seconds later; the printer's nozzle is never inside what stands finished and the head stays inside the block's height; a broken block's and a killed creature's drops are no container roll, so they never hold an engram.

Changed by the audit, each still unseen in a client:
- [ ] The moving pieces' textures: every face of the bridge, head, ring and drum shows the same pixel size as the body beside it, with no stretched stripes on the front, left or underside.
- [ ] The Enhancer's ring where it crosses the spine's dark face plate, parked and running: a steady gold bar with its teal mark, no flicker.
- [ ] The Fabricator's parked bridge where its ends meet the two back posts: no shimmer.
- [ ] During a job the head rises a step with each finished layer and never sinks into the product; it comes down to its parked height only beside its parking place. A Weapon Core job lifts it highest, to the top of the frame.
- [ ] A block set on top of the Fabricator's tower: the bridge, head and product stay lit like the body.
- [ ] The drum's right bay: the chip's tip sits to the back, as on the item.
- [ ] Break a chest block from any mod many times: no engram ever drops from the breaking itself.

## 2026-11-21: breech lamps (unreleased)

Headless: 84 required GameTests in all. The `chip_lamps` batch (2) checks that a weapon lights a lamp for each fitted chip and none for an empty slot, each in its augment's colour in fitting order, that taking the first chip out moves the others up, that no other tint changes, and that the generated pistol models have one model for each count from one to nine whose lamps, and only whose lamps, are full-bright on the tints the code colours.

Not testable headless, so to look at in a client:
- [ ] A Laser Pistol with no chip looks as before from every side, in the hand, in third person and in the hotbar.
- [ ] FIT one chip at the Weapon Enhancer: a lamp in the chip's colour appears at the top left corner of the back block as the shooter sees it, running two pixels along the side. A second chip lights the top right, a third and fourth the pair below.
- [ ] In a dark room the lamps stay at full colour while the metal around them goes dark.
- [ ] REMOVE the first chip: the remaining chips' colours move up a place.
- [ ] The lamps show on the pistol standing in the Weapon Enhancer, on a pistol in an item frame and on the ground, and as a fleck of colour in the hotbar.
- [ ] Another player holding a chipped pistol: the corner lamps show from the side.
- [ ] With `tierAugmentSlots` raised in the server config: chips five and six light the corners at the block's foot, seven and eight the middle pads.

## 2026-11-21: the Weapon Assembler's motion (unreleased)

Headless: 86 required GameTests in all. The `assembler_look` batch (2) checks that an operation's result is in the slots at once and the machine is busy for sixty ticks, that a second operation in that time is refused and spends nothing, that clients hear every slot but the catalyst and, while the arms work, the weapon made or taken apart, that a save keeps an operation under way, and the maths of the arms (folded at rest where the item's model has them, two dips whose tips meet over the weapon without crossing and stay inside the dome), of the parts closing and opening, and of the lamp.

Not testable headless, so to look at in a client:
- [ ] A placed, idle Weapon Assembler looks as before from every side: both arms folded over the dome, no gap at the shoulders and no doubled piece. Its item in the hotbar and in hand still shows the arms.
- [ ] Place one facing each of the four ways: the arms, lamp and weapon sit in the same place on the machine each time.
- [ ] The console's lamp breathes teal slowly when idle.
- [ ] Put a Laser Pistol in the output and close the screen: it lies flat on the lit plate under the dome, muzzle towards the console, seen through the glass from the front and from above. Take it out: the plate is bare.
- [ ] ASSEMBLE and step back: the Core and four parts appear apart above the plate and close together as they sink, the arms dip twice with sparks at their tips, the lamp is gold, and at about two seconds the parts become the finished pistol on the plate. The weapon is in the output slot from the first moment.
- [ ] While the arms work both keys are grey and the status line reads "The arms are at work."; a click does nothing. After three seconds the keys work again.
- [ ] TAKE APART: the pistol on the plate opens into its parts, which rise, drift apart and fade; the Core and parts are in their slots from the first moment.
- [ ] The parts under the dome are the weapon's own (a Heavy Grip shows as a Heavy Grip) in their materials' colours.
- [ ] A second player who never opened the screen sees the weapon on the plate and the motion.
- [ ] The arms pass through the dome's glass top as they dip; say if that reads badly.
- [ ] Look at the machine with only the console half on screen: the arms are still drawn.

## 2026-11-21: the Weapon Assembler's hologram (unreleased)

Headless: 86 required GameTests in all; the `assembler_look` batch now also checks what the hologram shows (five loose pieces with every slot filled, four and no barrel with the barrel out, the finished weapon whole and no loose piece once it is made) and that its turning figure stays over the console, in front of the panel and under the block's top.

Not testable headless, so to look at in a client:
- [ ] An empty Weapon Assembler: no hologram, only the panel's teal checker.
- [ ] Put a Core in: a small Core of teal light appears over the console and turns slowly. Add the parts one at a time: each appears at its place in the weapon (barrel ahead, grip and cell below, optic above), leaving a gap where the frame will be.
- [ ] Take the barrel out: the hologram loses its barrel.
- [ ] ASSEMBLE: the hologram becomes the whole pistol. Take the weapon out: the hologram is gone.
- [ ] The figure is see-through, one colour, bright in the dark, and keeps the model's light and dark so its shape reads. Say if it should be more or less solid.
- [ ] It never touches the panel behind it, the desk under it or the dome beside it as it turns.
- [ ] Look through the hologram at the dome's glass and at water behind the machine: say if either disappears or flickers.
- [ ] A second player who never opened the screen sees it.

## 2026-11-21: the machines' sounds (unreleased)

Headless: 89 required GameTests in all. The new `machine_sounds` batch (3) checks that the server plays the Assembler's sound once for ASSEMBLE and once for TAKE APART, the Enhancer's once for an operation, the Fabricator's start once for MAKE and its finish once when the product reaches OUT, each at the machine's block, and that a refused operation or a press while the arms work plays nothing. The build's text check now also fails when a registered sound has no entry in `sounds.json` or no subtitle.

Not testable headless, so to listen for in a client (turn on Options > Music & Sounds > Show Subtitles):
- [ ] ASSEMBLE and TAKE APART: the arms are heard at once ("Assembler arms move"), then a short hiss at each of the two dips with the sparks ("Assembler welds"), two tips at a time.
- [ ] A refused ASSEMBLE, and a click while the arms work: silence.
- [ ] The Enhancer's FIT, SWAP, UPGRADE and REPAIR: the ring is heard starting ("Enhancer spins up") and a chime as the piece reaches the weapon ("Enhancer fits a piece"). REMOVE brings no piece in, so it has no chime.
- [ ] The Fabricator's MAKE: a tone at the start ("Fabricator starts"), nothing while it prints, a low ding when the product is in OUT ("Fabricator finishes"), also with the screen closed.
- [ ] With OUT full the job waits and the finish is heard only when OUT is emptied and the product moves in.
- [ ] A second player beside the machine hears all of it; the sounds fade by about sixteen blocks and follow the Blocks volume slider.
- [ ] Say which of the six read wrong for the machine: each is one line in `tools/gen_sounds.py` (sample, volume, pitch).

## 2026-11-21: the weapons' sounds (unreleased)

Headless: 89 required GameTests in all; the `firing` batch now also checks that a shot is heard once at the shooter, that the shot which overheats the weapon is heard with one overheat sound, and that a shot refused for cooldown, lock, an empty magazine or a reload plays nothing.

Not testable headless, so to listen for in a client (subtitles on):
- [ ] Fire a Laser Pistol: one short shot sound per lance ("Laser fires"), in time with it, also when held down at the fire rate.
- [ ] Fire until it overheats: a hiss as it locks ("Weapon overheats"); clicking while locked is silent.
- [ ] A second player hears your shots from where you stand, fading by about sixteen blocks; they follow the Players volume slider.
- [ ] Say if either sample reads wrong: each is one line in `tools/gen_sounds.py`.

## 2026-11-21: the Weapon Assembler's PLAN tab (unreleased)

Headless: 91 required GameTests in all. The new `plan` batch (2) checks what a plan starts from (an empty machine, the parts in the slots, a slot left empty, a finished weapon in the output with its roll), that planning moves and spends nothing in the machine, that a type or material the data does not allow for a slot is not taken, the tier's limits, that the plan's sheet is the calculator's for the same weapon and that an S plan rolls every part S, and what the Fabricator needs for it. The build's text check measures the tab's sixteen strings.

Not testable headless, so to look at in a client:
- [ ] Click PLAN: the slots and your inventory disappear and the tab draws over the whole screen; click BUILD: everything is back where it was, nothing moved.
- [ ] With parts in the BUILD slots, PLAN opens showing them; with an empty machine it opens with every part row "Empty" and NOT COMPLETE in red.
- [ ] Click each row: PATTERN lists the Laser Pistol, CORE the five tiers with their multipliers, a part row its types and under them its materials with a colour, a name and a band, ROLL the four rolls.
- [ ] The mouse wheel moves the material list; its bar shows where you are; names too long end in "...".
- [ ] Carry some ingots: those materials have a gold dot after their name.
- [ ] Choose a type and a material: the row shows the part's own icon in the material's colour with both names, the bars move, each changed stat shows its difference (green better, red worse; a higher Spread or Recharge is red) and a thin mark where it stood before.
- [ ] Click the chosen type again: the slot is empty, the status turns to NOT COMPLETE with the reason, and the weapon's picture at the foot of the sheet goes.
- [ ] With every part chosen: THE FABRICATOR NEEDS lists each material with its count on at most two lines, and the finished weapon is drawn under the bars.
- [ ] FROM BUILD takes the BUILD slots again. Close the screen and open it, and open another Assembler: the plan is still there. Leave the world and come back: it starts from the slots again.
- [ ] Nothing of the tab overlaps or is cut at GUI scales 1 to 4, and the screen fits a 320 x 240 window at scale 1.
- [ ] Shift-clicking or number keys while PLAN is open move no item.
- [ ] Hold the pointer over a material whose name ends in "...": its whole name shows (the two Unobtainium alloys read apart).
- [ ] Pick an item up on BUILD, click PLAN, then click beside the window: the item stays on the pointer and is not thrown out.
- [ ] Resize the game window with PLAN open: the chosen row, the list's place and the marks stay.
- [ ] From an empty plan, choose a barrel that adds Armour piercing where there was none: the difference reads as the new number with a plus.

## 2026-11-22: stocks and the Assembler's Stock slot (unreleased)

Headless: 94 required GameTests in all. The new `stock` batch (3) checks the three stock types (rifle only, their costs, listed by the Fabricator), that a stock is made of every metal a grip is and never a gem, the band's 0 to 12 % on Spread, the Assembler's ninth slot with every older slot where it was, an eight-slot save loading into nine slots with its items in place, that the pistol's Engram offers no Stock slot by hand or shift-click while a stock left in the slot can still be taken out, and, for a five-slot weapon put into the data for the check, that it needs a stock, each stock's effect on the sheet and the stock in a plan.

No weapon has a Stock slot until the rifle itself is in, so in a client today:
- [ ] The three stocks are in the creative tab in every metal, each with its own shape and its material's colour, and their tooltips list their changes.
- [ ] The Fabricator's PARTS tab lists the three stocks with a stock glyph; a Skeleton Stock takes two ingots, a Braced Stock three; a gem is refused.
- [ ] JEI shows the stocks' pages with the other parts.
- [ ] An Assembler placed before this version still holds its Engram, parts, catalyst and weapon.
- [ ] With the Laser Pistol's Engram in the Assembler no Stock slot is drawn, and a shift-clicked stock stays in your inventory.

To look at once the rifle is in (the next task):
- [ ] The Stock slot at the rail's rear, between ENGRAM and GRIP, and its label.
- [ ] The PLAN tab's eight rows at 20 px with two lines of text in each, and the lines under them.

## 2026-11-22: the Pulse Repeater Rifle (unreleased)

Headless: 97 required GameTests in all. The new `rifle` batch (3) checks the rifle's five slots and sheet, its Engram and item, that it fires and that one without a stock does not, which stock and whose colour its model is told to show, building it at the Assembler (refused without a stock, the Stock slot open to a stock alone, a shift-click filling it, the stock used and returned by TAKE APART) and that it and its loose parts stay under the dome and in the hologram's space at the pistol's length.

Not testable headless, so to look at in a client (the Engram is in the creative tab for now):
- [ ] The Pulse Repeater Rifle Engram: the pistol's cartridge with two teal bars for its glyph.
- [ ] Put the Engram in an Assembler: the STOCK slot appears at the rail's rear between ENGRAM and GRIP with its label; take the Engram out and it goes.
- [ ] Build one with each of the three stocks: the rifle in the output shows that stock's shape, and each of its five parts in its own material's colour.
- [ ] In the hand, first and third person: it is about half again as long as the pistol with voxels of the same size, the grip in the hand, not floating or sunk; say if its place needs moving.
- [ ] In a slot its icon fits the box like the pistol's; on the ground and in an item frame it is the pistol's length.
- [ ] Fit chips at the Enhancer: lamps light on the back block's sides (six) and its top (three); the rifle stands in the Spire's socket without poking through the ring or the base.
- [ ] Under the Assembler's dome the finished rifle lies inside the glass; during ASSEMBLE its six pieces float in apart and close into it, the stock behind the grip.
- [ ] The hologram shows the Core and parts at their places for the rifle, then the whole rifle, turning clear of the panel.
- [ ] The PLAN tab with the rifle's Engram in: eight rows at 20 px, two lines of text in each part's row, the lines under them clear of the FROM BUILD key; "Pulse Repeater Rifle" is cut in its row.
- [ ] It fires on a click and repeats while held, for now no faster than about five shots a second, and overheats quickly: both are the next task.
- [ ] No pixel pattern on the rifle looks stretched or smeared (its model is drawn at three quarters size and held larger).

## 2026-11-22: automatic fire, heat per weapon and the twin muzzles (unreleased)

Headless: 100 required GameTests in all. The new `auto_fire` batch (3) checks that the rifle's data says automatic, 5 heat a shot and two muzzles and that the packet tells clients so, that a press fires the pistol once and holds nothing while a press on the rifle fires and holds it in use, that two seconds of the held button give sixteen shots without an overheat (and that the old 12 heat a shot would have locked it), the three-two-three-two tick wait behind eight shots a second, that nothing is carried over a pause, and that the rifle's lances start a muzzle gap apart, top first, turn about, while the pistol's start at one height.

Not testable headless, so to try in a client:
- [ ] Hold the use button with the rifle: a steady stream, eight shots a second (the sound and the lances keep pace), stopping the moment you let go.
- [ ] While firing you walk at your usual speed, not a bow-drawer's crawl. You cannot sprint while the button is held: say if that should change.
- [ ] The rifle does not dip and rise in the hand with each shot, and neither does the pistol now.
- [ ] Hold it for about six seconds from cold: it overheats, hisses and locks; short bursts never do. The heat bar climbs slowly, not in jumps of a fifth.
- [ ] The lances leave from two heights in turn; say if the gap reads too small or too large from the shooter's view and from the side.
- [ ] The pistol fires as before: one shot a click, its repeat while held unchanged.
- [ ] Switch to another hotbar slot while holding the button: the firing stops, unless that slot holds another Pulse Repeater Rifle, which takes over.
- [ ] Build rifles with each of the three stocks and hold them in turn: the grip sits in the same place in the hand; only the stock behind it differs.
- [ ] A second player sees and hears the stream.

## 2026-11-22: the rifle's Engram: recipe and loot (unreleased)

Headless: 100 required GameTests in all. The `fabricator` batch now checks the rifle's signature (six Magnatite), its Engram's recipe (the signature and a Blank Engram) and that the ENGRAM tab lists both weapons' Engrams; the `engram_loot` batch checks that both rules name both Engrams with weights 2 and 1, that of 3,000 engrams given about a third are the rifle's, that rules with no weights give each as often as the next, and that weights of nought give nothing.

Not testable headless, so to look at in a client:
- [ ] The Fabricator's ENGRAM tab lists the Pulse Repeater Rifle Engram; with a Blank Engram and six Magnatite it is made, and with five it is refused with the count it needs.
- [ ] JEI shows the rifle Engram's page beside the pistol's, and the three stocks' pages with the parts.
- [ ] In the pack, where Magnatite exists, the recipe shows; in a world without BSP-Core's metals it is not listed (as the pistol's is not without Tetrium).
- [ ] Open loot chests in a test world with `engramChance` raised to 1: every chest holds one Engram, about two pistol's to each rifle's.

## 2026-11-22: wear a shot per weapon class (unreleased)

Headless: 103 required GameTests in all. The new `shot_wear` batch (3) checks that the rifle's data names a third of a point a shot and the pistol none, that the packet tells clients so and a wear outside 0 to 100 is refused; that nine rifle shots cost three points, on the third, sixth and ninth, with the tenth shot's third kept on the weapon and followed by a copy of it, while the pistol loses a point a shot; and that any fraction adds up exactly (three thousand shots at a third are a thousand points), a whole number carries nothing, and a tampered carry costs at most one point.

Not testable headless, so to try in a client:
- [ ] Fire the rifle in bursts and watch its durability (F3 + H shows it on the tooltip): it drops a point on every third shot, not every shot.
- [ ] Hold the button through a full cell: about twenty points gone from sixty shots, and the durability bar under the icon moves smoothly.
- [ ] The pistol still loses a point a shot.
- [ ] Overheat the rifle: it loses the overheat's five points at once, on top of the shots' wear.
- [ ] A rifle with Unbreaking III wears about a quarter as fast again (the game's own rule; not run in a test).
- [ ] A client on the previous jar is refused by a server on this one (protocol 5).

## 2026-11-22: scopes, the server's part (unreleased)

Headless: 106 required GameTests in all. The new `scope` batch (3) checks that only a weapon with a Zoom of 1.5 or more can be looked down (a Scope and a Holo Sight, not an Iron Sight), main hand first and the other hand's otherwise, that it ends with another item in the hand, as a spectator and on death, and does not come back by itself; that a class's `hip_spread` widens the Spread only when not scoped, that the packet carries it and a value outside 1 to 100 is refused; and that the glint is caught at fourteen degrees off the aim and not at sixteen, at 127 blocks and not at 129, never through stone or ground and always through glass, with a repeated glint kept as one and an unrepeated one going out.

Not run headless: the server's own round, four times a second, of telling watchers (a test server has no players in its list), and everything a player sees or presses, which is the next task.

## 2026-11-22: scopes, the key, the view and the glint (unreleased)

Headless: 107 required GameTests in all. The `scope` batch (4) now also checks the wheel's steps (2, 3, 4 and no further; 4.3 steps 2, 3, 4, 4.3; a scope weaker than 2 has one setting), that a remembered zoom is kept inside the weapon's range, that the field of view at 4 times makes things four times as large (70 degrees becomes about 20), and that the mouse turns the view a quarter as far at 4 times.

Not testable headless, so to try in a client:
- [ ] Hold a pistol with a Scope and press the middle mouse button: the view glides in, the weapon and crosshair go, the rails slide in above and below with five dark nodes on the upper one, a red dot marks the aim and the upper right reads 2.0x. Press again: it all goes back.
- [ ] Scroll up: 3.0x, then 4.0x, then no further; scroll down to 2.0x and no further. The hotbar slot does not change while scoped, and changes as usual when not.
- [ ] Leave the scope at 4.0x, switch it off and on: it comes back at 4.0x. After leaving the server and rejoining it starts at 2.0x.
- [ ] A Holo Sight scopes at 2.0x only; a pistol with an Iron Sight does nothing on the middle button except pick a block, as before.
- [ ] Turning feels the same on a target at 4.0x as unscoped (the mouse is slowed four times); say if it is too slow or too quick.
- [ ] Walk, jump and sprint while scoped: your usual speed.
- [ ] Switch to another slot, drop the weapon, die: the scope ends each time. Switch between two scoped weapons: it stays on.
- [ ] Open the inventory or chat while scoped: the mouse and wheel work as usual in the screen, and the scope is still on when it closes.
- [ ] Controls lists "Look down scope" under BSP-Weapons; bound to a keyboard key it works the same and the middle button picks blocks again. The Controls screen marks it as sharing the middle button with Pick Block.
- [ ] The hotbar and the heat and charge read-outs sit over the lower rail and stay readable; the zoom figure is clear of the upper nodes on a small window (320 x 240).
- [ ] F5 while scoped: say what the third-person views should do (they zoom as the first-person view does, with the frame).
- [ ] With a second player: one scopes, the other looks towards them from 20, 60 and 120 blocks: a spark at the scoped player's eyes, about the same size on screen at each distance, twinkling; it goes within half a second of the scope being switched off, of looking away by more than fifteen degrees, or of a wall coming between; it shows through glass; never at 130 blocks.
- [ ] The glint shows on a player who is too far to be drawn themselves (server entity range below 128).
- [ ] The scoped player never sees their own glint.
- [ ] A client on the previous jar is refused by a server on this one (protocol 5).

## 2026-11-22: charge-to-fire and the slug, the server's part (unreleased)

Headless: 110 required GameTests in all. No weapon charges or fires a slug until the Longshot Lance exists, so these tests give the Laser Pistol's class a Charge time of a second and the projectile kind for the length of their own steps. The `charge` batch (1) checks that a press starts the charge, is heard and fires nothing, that holding fires nothing, that letting go on the nineteenth tick spends nothing and on the twentieth fires one slug at six blocks a tick and starts the wait between shots, that an overheated, worn-out or empty weapon does not start a charge, and that the pistol as it is still fires its lance on the press. `charge_flight` (1) checks that a slug hurts a zombie standing between two of its tick-to-tick stops, as a slug's hit and the shooter's, and that a wall one block thick between two stops keeps the zombie behind it safe. `charge_range` (1) checks that a slug fades within a tick's travel of its range, is never saved, carries the laser's armour rules, and tells a client its true speed.

Not run headless: a shot ending at ground the server is not running. Nothing here can be tried in a client until the Longshot Lance exists (the last task of this line); its checks are listed there.

## 2026-11-22: the slug's look, its trail and the ready cue (unreleased)

Headless: 110 required GameTests in all. `charge_range` now also checks where the trail's rings fall: every third block of a flight, two a tick at six blocks a tick and none twice, 133 on a 400-block flight at any speed. The flight tests wait until the server is running their whole lane before firing, since a shot ends where it is not.

Nothing here can be seen until the Longshot Lance exists; these are for then:
- [ ] The slug is a dark dart with fins, a gold band and a gold nose, nose forward, about a block long; say if it is too small to catch at its speed.
- [ ] Its trail: a thin teal line the length of the shot and a ring every three blocks that widens and fades in about a second.
- [ ] From 100 blocks to the side the trail is still drawn and points at the shooter. With Particles set to Minimal, say what is left of it.
- [ ] A soft click at the moment the charge completes, heard by the shooter and not by a player standing beside them; the charge's rising tone as it starts is heard by both.
- [ ] While charging you walk at a bow-drawer's pace and cannot sprint.
- [ ] Fire along a line that leaves the area the server is simulating (well past the server's simulation distance with nobody out there): the slug and its trail end there.

## 2026-11-22: block damage (unreleased)

Headless: 113 required GameTests in all. The `block_damage` batch (2) checks that stone needs 12, planks 6 and obsidian 2400; that stone stands after one hit of 8 and breaks on the second, dropping nothing, while planks drop themselves; that planks and glass go in one and obsidian stands after twenty; that the count lasts ten seconds from the first hit and a later hit starts from nothing; that bedrock, barriers and air take nothing; that a Shatter Totem is never broken, by BSP-Core's word and by the tag; that a shot with no player behind it, a spectator's or an adventure-mode player's breaks nothing; and that another mod's refusal of the block-break event keeps the block. `block_damage_shot` (1) fires two slugs and a lance: the slug breaks the planks it hits and stops there with the block behind whole, one slug cracks stone and leaves it, and the lance leaves its planks untouched.

Not run headless: a BSP-Region Guard region that denies `block-break` (the run with the optional BSP mods, `-PwithBsp`, asks Region Guard and gets its yes where no region is drawn; no test draws one) and spawn protection. Nothing here can be tried in a client until the Longshot Lance exists; these are for then:
- [ ] Two shots break a stone block, one a plank or a pane of glass; the first shot on stone leaves mining cracks that are gone ten seconds later.
- [ ] Obsidian only ever shows the first faint crack.
- [ ] A broken block that a bare hand could take (planks, a chest) drops on the ground where it stood, and a chest spills what it held; stone and ores drop nothing.
- [ ] A Shatter Totem takes no cracks and never breaks, whoever owns it.
- [ ] Inside a Region Guard region with `block-break` denied to you, and inside spawn protection, a shot leaves no cracks and breaks nothing; in your own claim it does.
- [ ] With `blockDamage = false` in the server config no block is ever damaged.

## 2026-11-22: the Longshot Lance, its data and items (unreleased)

Headless: 117 required GameTests in all. The new `lance` batch (4) checks the class (projectile, five slots, the sheet as decided, 30 heat and 2 wear a shot, eight times the Spread from the hip, Heavy Slugs, eight Illyrium for its Engram); that its three own parts fit it and no other weapon while every other barrel, optic and stock fits it; that its Damage is 30 at Tier I, about 37.5 at Tier V with plain parts, 50 with a band-5 barrel and S rolls and under 56 with the best of everything, with a chip's change still applied whole; what its own parts do to the sheet, with Range held at the cap of 400; that it holds no energy with an Energy Cell, ignores Energy Rounds, and reloads from Heavy Slugs taking only what it holds; and its slug's and Engram's recipes and the loot weights. The charge, flight and block damage tests now use the Longshot Lance itself.

On a server with a config file from before this change, set `rangeCap = 400.0` in `serverconfig/bsp_weapons-server.toml`, or the Lance reaches 160 blocks.

Not testable headless, so to try in a client (the Lance, its Engram, its three parts and the Heavy Slug are missing-model cubes until the next task; everything below works with them as they are):
- [ ] Make a Longshot Lance Engram at the Fabricator from a Blank Engram and eight Illyrium, then build the Lance at the Assembler with a barrel, cell, grip, optic and stock; the Longshot Rails, Snap Rails and Long Scope are offered for it and refused for the pistol and rifle.
- [ ] Make Heavy Slugs: one Iron and one Tetrium give four. With slugs in the inventory an empty Lance reloads by itself; with only Energy Rounds it reads NO ROUNDS.
- [ ] Hold the use button: the rising tone, a slow walk, a click at a second and a half; let go and the slug flies with its trail. Let go early and nothing happens.
- [ ] Middle mouse: the scope at 2.0x, wheel up to 4.0x (10.0x with a Long Scope); the five nodes fill as it charges and turn gold.
- [ ] Shots from the hip scatter widely at 50 blocks; down the scope they land on the dot.
- [ ] After a shot the hotbar shows a two-second sweep before the next charge can start; at the default config it never overheats (its heat is gone before the next charge is complete).
- [ ] A hit on an unarmoured target kills; on full diamond it leaves a few hearts.
- [ ] The tooltip and the PLAN tab show its sheet; say where a bar runs off its end (Damage and Range are far above the pistol's).
- [ ] No Longshot Lance Engram turns up in ordinary chests; stronghold, bastion and end city chests can hold one.

## 2026-11-22: the Longshot Lance's models and charge nodes (unreleased)

Headless: 118 required GameTests in all. The `lance` batch (5) now also checks that every item of the mod has a model file (the Lance's thirty among them) and that the charge nodes are dark with no charge, light one more for each fifth of it from the breech forward, and are all gold when it is complete. The generated models were measured: every Lance model fits a model's bounds and its muzzle is at the same place whichever stock is fitted.

Not testable headless, so to look at in a client (none of these models has been seen drawn by the game):
- [ ] The Lance in the hand, first and third person: two long prongs, the scope on its left side, the flat cell under the rail. **The grip sits in the hand**: say if the weapon sits too far back or forward, or blocks the view (it is 83 voxels long against the rifle's 63).
- [ ] Each slot's metal shows on its own part: prongs (barrel), cell, grip, scope (optic), stock. The prongs and the side scope are the same shape whichever barrel and optic are fitted.
- [ ] The three stocks each show their own shape, and the grip stays where it is as they change.
- [ ] Fit chips: a breech lamp lights for each, six on the back block's sides and three on its top.
- [ ] Hold the use button: the five nodes between the prongs light one by one from the breech and all turn gold at a second and a half. A second player watching sees the same.
- [ ] In a slot, on the ground and in an item frame the Lance is about the pistol's length and reads as itself.
- [ ] The Longshot Rails (gold fins at the tip), the Snap Rails (a lit coil round each prong) and the Long Scope (three stages) in a slot, in their metal's colour; the two rails are told apart at a glance.
- [ ] The Heavy Slug is a dark dart with a gold nose in a slot; the Lance's Engram shows two upright bars with a gold node between, against the rifle's two bars lying across.
- [ ] The Assembler's dome and hologram still lay the Lance out as a pistol, and the screens' Damage and Range bars run to their ends for it: both are the next task.

## 2026-11-22: the Lance in the Assembler, the stat bars and the tooltip (unreleased)

Headless: 119 required GameTests in all. The `lance` batch (6) now also checks that the Lance lies as long as the pistol under the dome and in the hologram, that the lengths its layout uses are the generated model's own (83 voxels at 0.57 units, inside a model's bounds), that each of its parts stays under the dome when the parts are together and when they are spread, in order from stock to prongs with the scope off to the left, and that the turning hologram stays over the console; that a stat's bar is empty for nothing, full at the most, half at a quarter of the most, and that the pistol's Damage and Range still show beside the Lance's; and that the Lance's tooltip names its Charge time and Block damage while the pistol's is unchanged.

Not testable headless, so to look at in a client:
- [ ] ASSEMBLE a Longshot Lance: its six pieces float in apart and close into it under the glass, none of them through the dome; the finished Lance lies on the plate, muzzle towards the console.
- [ ] The hologram shows the Core and each part at its place for the Lance (the scope beside the rail, not above it), then the whole Lance turning clear of the panel.
- [ ] TAKE APART: the same in reverse.
- [ ] The Enhancer: the Lance stands barrel-up in the socket and does not poke through the clamp or the drum (it is fitted to the pistol's length there too).
- [ ] BUILD tab's bars with a pistol, a rifle and a Lance in turn: each has readable bars; the Lance's Range fills its bar, its Damage is the longest of the three. Say if the bars now read too alike between weak and strong parts.
- [ ] PLAN tab: the same bars, and the mark of the build you are comparing against sits where that build's bar would end.
- [ ] The Lance's tooltip lists Charge time and Block damage above Damage; the pistol's and the rifle's tooltips are as before.

## 2026-11-22: after the audit of the Longshot Lance (unreleased)

Headless: 122 required GameTests in all. The `lance` batch (9) now also fires the Lance twenty times from the hip, twenty times just after asking for the scope and twenty times down a raised scope, and checks that only the last stay within the sheet's Spread; that an assembled Lance holds no slug, that the slugs loaded in a weapon are what taking it apart gives back (never more than it holds, none for an energy weapon), and that a finished reload is settled for the weapon in the hand and not for one put away, after which the first press starts the charge; and that Snap Rails cost their whole 15 % of Damage at Tier I, at Tier V and in every metal; that a pistol with an Energy Cell leaves the machine full and one with a Magazine empty; and that a loaded rifle taken apart at a placed Assembler drops every round, none in a stack above the round's own size, with the game's block-drop rule switched off. The `scope` batch checks the ten ticks between asking and a scoped shot, that asking again does not restart them, and that an invisible player gives off no glint. The `block_damage` batch checks that stone drops nothing and planks drop themselves, that a different block set where a damaged one stood has taken nothing while a trapdoor opened between two hits keeps what it took, that a block another mod refuses to let break stays fully damaged, that the mod is not asked again about that player until the seconds run out, and that a player it allows still breaks the block, and that a block outside the world border stands. The `scope` batch also checks that a second scoped weapon taken up while looking has to be raised in its turn.

Not run headless: a shot ending short of something past its Range; BSP-Region Guard's answers, as before.

To try in a client:
- [ ] Empty a Lance with slugs in the inventory: when the reload ends the HUD shows it loaded without a click, and the next press starts the charge.
- [ ] ASSEMBLE a Lance: it comes out with no slugs and reloads from the inventory. Load it and TAKE APART: its slugs pop out on top of the Assembler.
- [ ] Press the scope key and fire at once: the shot scatters as from the hip; wait half a second and it lands on the dot.
- [ ] Drink a Potion of Invisibility and look down the scope: a friend sees no glint.
- [ ] Shoot stone until it breaks: nothing drops. Shoot planks: they drop.
- [ ] Hover Snap Rails made of a metal that adds Damage: two Damage lines, "-15% from the part" and the metal's gain "from the metal". Snap Rails of iron, and every other part, show one line as before.
- [ ] TAKE APART a loaded weapon: the rounds land on or beside the Assembler, none lost inside it.

## 2026-11-22: the test run with the optional BSP mods (unreleased)

`./gradlew runGameTestServer -PwithBsp` starts again. It loads BSP-Region Guard, BSP-RankUp and BSP-InventorySync and, because their own test classes name LuckPerms' types, the LuckPerms dev jar BSP-Region Guard keeps in its `libs/` (`luckperms_dev_jar` in `gradle.properties`; a warning is printed if it is missing). All 122 required GameTests pass in that run and in the plain one. In that run the `firing` batch also checks that Region Guard's api answers the PvP and the block-break question for a player outside every region, with a yes to each.

The `region_guard` batch (1) draws a protected region of its own in that run, checks that a stranger's shot breaks no block inside it and breaks one outside, sets its `pvp` flag to deny and checks that a shot is stopped when the shooter, the target or both stand inside, then removes the region. Without the mod that test only checks that everything is allowed. Not run: a real slug hitting a real player inside such a region (a test's player is not in the world for a shot to find); the adapter the shot asks is what is tested.

## 2026-12-05: Fortify, Ward and the dev build (unreleased)

Headless: 125 required GameTests in all, in the plain run and with `-PwithBsp`. The new `base_powers` batch (2) checks that a shot's block damage is multiplied by what is left of the shooter's mining speed at that block (a listener of the test's own slows one player at one block to 0.45, as Fortify V does: a hit of 8 counts 3.6 and stone takes four hits, where the owner's hits and hits elsewhere count whole), that a rule which speeds mining adds nothing and one which forbids it stops the damage; and that Weakness I to VI on the shooter leaves 80, 60, 40, 20, 0 and 0 % of the sheet's Damage on the shot of a Laser Pistol and of a Longshot Lance, while another effect takes nothing.

Not run headless: a real BSP-Core totem with Fortify or Ward. The tests stand in for it with a break-speed listener and a Weakness effect, which are the two things those powers do. To try in a client:
- [ ] Place a totem with Fortify and have a player outside your team shoot a plank wall beside it with a Longshot Lance: it takes more shots than the same wall away from the totem (five times as many at Fortify X). Your own shots break it at the usual rate.
- [ ] The raider presses the Siege key and shoots: the wall goes at the usual rate until Siege ends.
- [ ] Stand inside a stranger's Ward (the Weakness icon shows) and shoot a zombie with a pistol: it takes more shots than outside the Ward.

The dev build compiles and runs against the sibling mods' current jars (BSP-Core 1.36.0, BSP-Region Guard 0.11.4, BSP-RankUp 0.6.4, BSP-InventorySync 0.8.4). BSP-RankUp 0.6.2 and 0.6.3 cannot be loaded in a dev run (the comment in `gradle.properties` says why). At run time the mod asks for BSP-Core 1.36.0 or later; what it asks of the others is unchanged.

## 2026-12-05: the PLAN tab as a workbench (unreleased)

Headless: 127 required GameTests in all, in the plain run and with `-PwithBsp`. Two more in the `plan` batch: every part type and the Core has a seat on every weapon it fits (a barrel begins where the rail ends, a stock ends where the back block begins, grips and cells hang under the rail, the Core sits on it), each weapon has a frame model among the mod's files, and the Lance's own rails and Long Scope take places of their own; and the tab's layout and figures (ten rows for the pistol and twelve for the Lance in the decided order, both fitting the card; no piece of the tab overlapping another or leaving the 340 by 240; any number of pictures fitting the tray; Firepower; pips; which way a change is a gain; the metals' order with a carried one first; the strip never moved past its ends; a change tried on a copy leaving the plan alone).

Nothing of the tab's drawing runs headless, and none of it has been seen in a client. The weapon in the window is the part most likely to need a correction: it is drawn by new code (`client/WeaponPreview`) that no test can run. To look at:
- [ ] Open PLAN: the window is wider and taller than BUILD's and stays centred; the BUILD and PLAN tabs sit at its top right; going back to BUILD restores the smaller window and its slots.
- [ ] **The weapon shows in the window**, the right way up, muzzle to the right at first, turning slowly, lit and coloured like the items, and not cut off or spilling outside the window's frame. Say what you see if it is upside down, mirrored, dark, tiny, huge or missing.
- [ ] Each piece sits where it belongs: barrel at the rail's end, Core on the rail, optic behind it, grip and cell under it; on the rifle and the Lance also the stock behind the back block. Say which piece floats or overlaps.
- [ ] Drag the window: the weapon turns with the mouse and stops turning by itself.
- [ ] Hold the pointer over another barrel's picture: the barrel on the weapon changes shape, the line in the window reads TRYING IT ON: CLICK TO KEEP in gold, and the card's numbers turn green or red with pips to match. Move away: it goes back. Click: the new barrel flies in and stays.
- [ ] Hold the pointer over an ingot: the part changes colour, the line under the strip names the metal in gold with its band and what it adds. The metals you carry come first with a gold corner. The wheel and the two arrows move along the strip; the count at the right follows.
- [ ] The CORE tab: five Cores; choosing one changes the glow on the weapon and every figure. The ROLL tab: four gems. The WEAPON tab: a picture for each weapon; choosing the Longshot Lance gives it a STOCK tab, its rails among the barrels, and Charge time and Block damage on the card.
- [ ] A Lance with a Focused Barrel shows that barrel in the window; with Longshot Rails or Snap Rails, the prongs; with a Long Scope, the scope at its left side.
- [ ] Click the chosen part's own picture: the slot empties, the foot reads NOT COMPLETE in red with what is missing, and the piece leaves the weapon.
- [ ] Pictures are the items' own icons at twice their size; say if any name under a picture is cut short in a way that reads badly (the whole name shows under the pointer).
- [ ] FROM BUILD takes what is in the BUILD slots again.

## 2026-12-06: the Test Dummy's rules (unreleased)

Headless: the `dummy` batches (ten tests) and one more in `region_guard`. They check what a burst counts (the rate from the second hit, the quiet time, the hearts and how long they lasted), a hit written down and named and never taken from the dummy, the half-second rule, armour's share by the game's own formula, a shot of this mod's shown before and after armour, a lance fired at it, a critical hit marked, an effect ticking as hits, worn armour keeping its durability and being saved, dressing, swapping, stripping and clearing by hand, picking up with its item and armour dropped, staying put beside a blast, placing and its facing, eight a chunk, and with `-PwithBsp` a region that lets a stranger hit it but not place, dress, strip or pick it up.

Not run headless, to try in a client. Its recipe is in the last section. Its look is in the next section.
- [ ] Take a Test Dummy from the BSP-Weapons tab and use it on the ground: it stands there facing you. You cannot walk through it.
- [ ] Hit it with a sword, a bow, a Laser Pistol and something from another mod (a Tinkers' tool, a Create potato cannon): each time a line over its head names the weapon, the hit and, from the second hit, damage a second. It never dies and never moves.
- [ ] Use an iron chestplate on it: it wears it, and the same hit reads lower. Sneak and use an empty hand: the piece comes back. Use an empty hand without sneaking: the line goes.
- [ ] Hold fire on it with a Pulse Repeater Rifle and compare damage a second with the rifle's sheet (Damage times Fire rate). A living thing takes a second hit inside half a second only for what it adds over the first, so the figure may be far below the sheet's: say what you see.
- [ ] Set it alight or splash it with Poison: the hits tick and are named.
- [ ] Sneak and punch it: it drops as its item with its armour beside it.
- [ ] Place nine in one chunk: the ninth is refused with a line over the hotbar.
- [ ] In single player, all of the above once (the headless tests run on a dedicated server only).

## 2026-12-06: the Range Target's rules (unreleased)

Headless: the `target` batches (six tests). They check the signal by nearness to a face's centre and the sum of a swing, a shot of this mod's read with its Block damage, its distance and its signal, no block damage ever breaking the target, the figures reaching a client whole, the signal ending a second after the last hit, arrows (plain and fully drawn), a trident, a snowball, a projectile that cannot be read, clearing with an empty hand, a swing with a diamond sword, a lance fired at it, placing and its facing, and mining with a pickaxe.

Not run headless, to try in a client. No recipe yet (creative tab). Its look is in a later section.
- [ ] Place a Range Target with redstone dust beside it. Shoot its centre with a bow or a Laser Pistol: the dust lights its whole length for a second. Hit near the edge: only the first dust or two.
- [ ] Punch it with a sword: the dust lights. In creative a punch breaks it at once; try this in survival.
- [ ] Shoot it with a Longshot Lance until a plank wall beside it has broken: the target still stands.
- [ ] Mine it with a pickaxe: it breaks about as fast as an iron block and drops itself. By hand it drops nothing.
- [ ] The machines (Assembler, Enhancer, Fabricator): mine one with a pickaxe in survival and say whether it drops. They ask for the right tool and this mod names no tool for them, so they may drop nothing.

## 2026-12-06: the Test Dummy's look (unreleased)

Headless: one more test in `dummy_numbers` (where on the dummy a hit is said to have landed, the hit's packet read back whole, nonsense refused, and the figures a client keeps: 64 at most, each for 900 milliseconds).

None of the drawing runs headless and none of it has been seen in a client: the frame, the plate and the jumping figures are drawn by new code (`client/TestDummyRenderer`, `SparringFrame`, `VoxelMesh`) that no test can run. Compare with the mock-up (`tools/preview/dummy_target_refined.html`) and say what differs:
- [ ] **The frame shows**, the right way up and facing you when placed: a base plate with a teal ring, a gold-ringed post, a body with a lit core and gold frame in the chest, shoulders and arms, a head with a lit visor and an aerial. Say if it is upside down, facing away, dark, inside out (you see into it), tiny or huge. It should be a player's height.
- [ ] A turning ring of lit pieces hangs just over its head.
- [ ] Hit it: the body rocks back from the post and swings upright; the base stays still. Say which way it rocks.
- [ ] Put on a helmet, chestplate, leggings and boots one at a time: a shell on the head (the aerial goes), a chestplate with shoulder plates and a window over the core, a hip guard, two boots on the base. Each is roughly the armour's own colour (iron light grey, diamond teal, netherite dark, another mod's its own).
- [ ] **The plate** floats a block over its head and turns to face you from any side: a dark panel with a teal edge. Before a hit it reads the dummy's name, two dashes and "Hit me" over ten full hearts.
- [ ] After hits: the weapon's name on top; the last hit large on the left (gold after a critical hit); damage a second large in teal on the right with "/s"; the hearts emptying; under them the count on the left and the total on the right, which becomes "Down 2.4s" in red when the hearts are gone; and "Unarmoured 30.0" in gold on the last row when it wears armour. Say if text is mirrored, upside down, behind the panel, or runs off it.
- [ ] Each hit throws a figure up from where it struck; it rises and fades in under a second, gold and larger for a critical hit.
- [ ] Walk more than 32 blocks away: the plate and the figures are gone, the frame still shows.
- [ ] With several dummies in view, the frame rate stays steady.

## 2026-12-06: the Range Target's look (unreleased)

Headless: one more test in `target` (a hit leaves a mark where it struck, the last twelve are kept, they reach a client as they are, a longer or wilder list from a server is cut and brought inside the block, an empty hand clears them, the plate's space is drawn with the block).

The block's model is generated (`tools/gen_block_models.py`) and the plate, the lens light and the marks are drawn by new code (`client/RangeTargetRenderer`, `Plate`) that no test can run. None of it has been seen in a client. Compare with the mock-up (`tools/preview/dummy_target_refined.html`):
- [ ] **The block**: a dark cased block with its twelve edges cut, and on the side facing you when placed a red centre, a gold ring and a teal ring. The red and teal glow in the dark. Vents and gold studs on the two sides, a small lens on top, a port behind. Nothing behind the cut edges looks see-through from the wrong side (no holes into the world).
- [ ] Its item in the hand and in a slot looks like the block.
- [ ] **The plate** floats over it, turned to you, reading "Range Target", two dashes and "Shoot me". A faint teal light widens up from the lens to it.
- [ ] Shoot it with a Longshot Lance: the Lance's name, the hit large, "Block 8.0" in gold and "Signal" with its number in red, then the count and "12.0 blocks". Damage a second shows from the second hit.
- [ ] A gold spot shows where each shot struck and fades in two seconds; spray it with a Pulse Repeater and the spread shows as a cloud of spots, never more than twelve.
- [ ] Punch it with a sword in survival: the sword's name and its damage.
- [ ] Hit it with another mod's gun: if the plate reads "?" and "No figure", that projectile cannot be read by a block; use the Test Dummy for it.
- [ ] Walk more than 32 blocks away: the plate, the light and the spots are gone.

## 2026-12-06: the Test Dummy's and the Range Target's recipes (unreleased)

Headless: batch `crafting` (each grid makes one of its item; a grid short of a piece or with the wrong piece makes nothing; a mix of the two grids makes nothing). The tooltips and the JEI pages are text only and have not been seen in a client.

- [ ] On a crafting table: a hay bale over an armour stand between two iron ingots, redstone dust under it, makes a Test Dummy.
- [ ] On a crafting table: the game's Target between two iron ingots, an iron ingot over it, redstone dust under it, makes a Range Target.
- [ ] In survival, pick up an armour stand or a hay bale: the Test Dummy's recipe appears in the recipe book. Pick up a Target: the Range Target's does. Both show in JEI with the grid laid out as above.
- [ ] Each item's tooltip has one grey line saying what it does, and its JEI information page reads whole, with no line cut off.

## 2026-12-06: the audit's fixes to the Test Dummy and the Range Target (unreleased)

Headless: the dummy's armour test rewritten so a wrong figure fails it (it could not fail before), with a worn piece that breaks put back whole; one test in `dummy` (creative gets the old piece back, adventure changes nothing, the space the dummy is drawn for covers its plate); one in `crafting` (each recipe has its recipe-book unlock).

- [ ] Stand a block or two from a dummy and look up at its plate: the plate, the ring over the head and the jumping figures stay in view. Say if they blink out as you look up.
- [ ] In creative, put a chestplate on a dummy that wears one: the one it wore is in your inventory.
- [ ] In adventure mode (`/gamemode adventure`): armour does not go on, sneaking takes nothing off, a sneaking punch is a hit.
- [ ] Put a Thorns chestplate with almost no durability on a dummy and hit it many times: the chestplate stays on.
- [ ] Hit a Range Target with a projectile it cannot read: the plate's bottom line reads "No figure" whole, with no distance beside it.
- [ ] Shoot a Range Target from 100 blocks or more with someone near it: the distance reads "100 blocks", not cut.

## 2026-12-07: the audit's decisions on the Test Dummy and the Range Target (unreleased)

Headless: three tests in the `dummy` batches (a kill command leaves the armour, a dummy's Thorns is refused, a mob's damage by difficulty; nothing lifts it and it still falls; four shots of this mod's in one tick each land whole) and the `target` tests changed (a snowball and an arrow that is not the game's own have no figure, a spectral arrow has one, a swing leaves the cooldown as it was). Not covered headless: a bubble column and a slime block under a dummy, and a dummy fallen out of the world (what it wore is dropped there and falls after it, so it is lost all the same).

- [ ] Dress a dummy and run `/kill @e[type=bsp_weapons:test_dummy]`: the armour lies where it stood.
- [ ] Set off TNT beside a dummy, and stand one on a bubble column or a slime block on a piston: it stays down.
- [ ] Dig out the block under a dummy: it falls and lands.
- [ ] On Hard, let a zombie hit a dummy, then on Easy: the figure is larger on Hard.
- [ ] Put Thorns armour on a dummy and punch it: you take no damage.
- [ ] Hold fire on a dummy with a Pulse Repeater: every shot throws its figure and the count rises with each, with damage a second near the weapon's sheet.
- [ ] Punch a Range Target with a sword, then hit a mob at once: the hit on the mob is as strong as the attack indicator shows.
- [ ] Throw a snowball at a Range Target: "?" and "No figure", with the signal still given.

## 2026-12-07: the machines' drop (unreleased)

Headless: batch `machine_drop` (a wooden pickaxe is the right tool for the three machines and their second halves, an axe and a bare hand are not; mined with a pickaxe each machine drops itself once; a second half has no drop of its own). It failed before the change: no tool was right, so a machine mined at its main block dropped nothing.

- [ ] In survival, mine each machine at its main block with a pickaxe: it breaks at a steady pace and drops itself, with whatever was in it.
- [ ] Mine each at its other half (the Assembler's console side, the Enhancer's top, the Fabricator's console space): one machine drops, never two.
- [ ] Mine one by hand at its main block: slow, and nothing drops.

## 2026-12-07: the machines' recipes (unreleased)

Headless: one more test in `crafting` (the Fabricator from the game's own materials and not with a sticky piston; the Assembler round a Core of Tier I, Tier III and one with no tag, and not without a Core; the Enhancer round a Tier II Core and Tetrium, and not with a Tier I Core, a Core with no tag, or iron), and the unlock test covers all six recipes.

- [ ] Craft a Weapon Fabricator: iron, redstone block, iron / iron, piston, iron / iron, crafting table, iron.
- [ ] Make a Tier I Weapon Core in it, then craft a Weapon Assembler: iron, glass pane, iron / iron, the Core, iron / iron, crafting table, iron.
- [ ] Make a Tier II Core, then craft a Weapon Enhancer: Tetrium, amethyst shard, Tetrium / Tetrium, the Core, Tetrium / Tetrium, redstone block, Tetrium. A Tier I or Tier III Core in its place makes nothing.
- [ ] The three show in JEI as crafting recipes, the Enhancer's with a Tier II Core in the middle.
- [ ] In survival the recipe book gains the Fabricator when you pick up a piston, the Assembler with a Weapon Core, the Enhancer with a Tetrium ingot, the Blank Engram with an iron ingot and redstone dust in the inventory together.

## 2026-12-07: a slug that goes through what it hits (unreleased)

Headless: four batches of one test each. `pass_through_line`: five husks in a line and a slug of 16 that goes through three, a quarter weaker after each: they take 16, 12 and 9, the fourth stops it unhurt, the fifth is never reached. `pass_through_wall`: it goes through one husk, a plank wall stops it and loses one block to its whole block damage, and the husk behind the wall is unhurt. `pass_through_dummy`: a Test Dummy behind one husk reads 12 and stops it. `pass_through_data`: counts outside 0 to 8 and losses outside 0 to 1 are refused, a shot holds no more than the cap, and the Longshot Lance's slug goes through nothing.

The Mag Driver is the weapon that names a count: its checks are in its own section below.

## 2026-12-07: a shot let go early, the shove, the kick, no sprinting (unreleased)

Headless: batch `early_shot` (4). A sixteen-tick charge fires a whole shot at sixteen, three quarters at twelve, half at eight and nothing at seven; a class with no early shot fires only when full; a shot of half from a Longshot Lance carries Damage 15, Range 200 and block damage 4 with its piercing whole, and costs the round, wear and heat of any shot; no share fires nothing. A class's shove is added to its chips' push; a full charge pushes the shooter back along the level of the aim and a weaker one, a class with no kick, or an aim straight up does not. A class that forbids it stops a sprint and the Lance does not. The packet carries a class's six figures, and figures outside their ranges are refused.

The Mag Driver names these: its checks are in its own section below. The Longshot Lance should behave exactly as before: let go a tick early it fires nothing, and it can be sprinted with.

## 2026-12-07: the Mag Driver's data, barrels, Engram and rules (unreleased)

Headless: 169 required GameTests in all. Batch `mag_driver` (3): the class's sheet and figures, its item and Engram, the Engram's recipe and its place in the rare chests only at the Lance's weight, what fits it (every barrel, optic and stock the Lance takes; the Breach Head and Skewer Head fit only it), and what the packet tells clients; Damage 20 at Tier I, about 30 at Tier V and about 48 at the top, under the Lance's; the Breach Head's block damage 20 and its tenth of the Damage counted whole at any tier; the Skewer Head's fourth target and twenty ticks of charge; 8 rounds with a band-1 stock and one more a band for a stock metal of every band; through the item, nothing let go at seven ticks, a half shot at eight (half the Damage, Range, block damage and shove, the piercing whole, a whole slug and two points spent, no push), a whole shot at sixteen with the shooter pushed back, and no sprinting with it in either hand. Batch `mag_driver_hit` (1): a hit on a bare husk is 19.84 (20 with half past its 2 armour), dealt as `bsp_weapons:rail`, the shooter's.

- [ ] Write a Mag Driver Engram at the Fabricator from a Blank Engram and eight Charged Magnatite; assemble a Mag Driver with any barrel, cell, grip, optic and stock. 
- [ ] Carry Heavy Slugs and hold use: it charges in under a second. Let go at once: nothing. Let go about halfway: a weaker shot. Hold to the full: you are pushed back about half a block.
- [ ] Stand three mobs in a line and fire a full charge down it: all three are hit, each for less; a fourth behind them is not.
- [ ] Fire a full charge at stone: it breaks in one shot. With a Breach Head, end stone does too.
- [ ] Hit a Test Dummy: it reads the hit and the slug stops in it.
- [ ] With the Mag Driver in hand you cannot sprint; with it only in the hotbar you can.
- [ ] Its tooltip reads "Goes through 3 targets", and 4 with a Skewer Head; the Skewer Head's own tooltip reads "Goes through 1 more".
- [ ] Fit a stock of a better metal: the tooltip's Capacity rises by one for each band.
- [ ] Die to one: the death message names the Mag Driver.

## 2026-12-07: the Mag Driver's look and carry (unreleased)

Headless: 170 required GameTests in all; one more in `mag_driver`: the class is a shoulder weapon and the Lance is not; its three models are among the mod's files and its fit on the shoulder and the back is read; the magazine's windows (none for an empty magazine, all for a full one, any round lighting at least one, five on the short hook); its unused lamps dark; across the back only from the hotbar and out of both hands, the first such weapon, told as its build with no charge, heat or wear; the packet; what a client keeps and drops. None of the drawing can be run headless: every check below is by eye, and the placing on the shoulder, on the back and in first person was worked out on paper.

- [ ] Hold a Mag Driver and look at yourself (F5): it rests on your right shoulder, the hook down behind it, the muzzle forward, both arms raised to it; it tips up and down with your look and follows a crouch.
- [ ] With the main hand set to left in the options, it rests on the left shoulder.
- [ ] In first person it sits raised at the right of the view, the sight near your eye, and does not cover the middle of the screen.
- [ ] Put it in the hotbar and select another slot: it hangs across your back, muzzle up at the right shoulder. Another player sees the same within half a second, and sees it leave your back when you take it in hand or move it out of the hotbar.
- [ ] Fit each of the three stocks: a short hook, an open-ribbed one, a full one with a keel.
- [ ] Charge it: the five lights run forward along the beam, the hook's vents and the bore light, all gold when full.
- [ ] Fire until empty: the magazine's windows go dark from the far end; reload and they light again.
- [ ] Fit chips at the Enhancer: lamps on the jacket take their colours; the unused ones are dark.
- [ ] In a slot, on the ground, in an item frame and in the machines it is whole and of a size with the other weapons.
- [ ] With shaders on (Oculus), it still draws on the shoulder and the back.

## 2026-12-07: the Mag Driver's barrels, the machines and the texts (unreleased)

Headless: 171 required GameTests in all; one more in `mag_driver`: the two barrels' own shapes (26 and 24 voxels long); on the Assembler the weapon is fitted to the pistol's length by its model's own length and units, and each kind of part has a place of its own along it; a band-3 stock's tooltip says "Mag Driver: +2 rounds" once, an iron stock says nothing, and the Skewer Head says it goes through one more.

- [ ] The Breach Head and the Skewer Head in a slot, in the creative tab and in the Fabricator's list: the ram and the crown, tinted by their metal.
- [ ] On the Assembler's PLAN tab choose the Mag Driver: the whole weapon turns in the window; picking metals recolours its beam, magazine, hook, sight and grip, and picking a stock changes the hook. Choosing another weapon goes back to the part-built view.
- [ ] Put a Mag Driver Engram, a Core and parts in the Assembler: the hologram shows each part along the weapon; assemble it: the weapon lies under the dome, as long as the others, and the hologram shows it whole.
- [ ] Stand a Mag Driver in the Enhancer: it stands in the socket without reaching out of the machine.
- [ ] Hover a stock of a better metal: "Mag Driver: +N rounds".
- [ ] In JEI press U on a Mag Driver or its Engram: the information page.

## 2026-12-07: the Mag Driver's audit, its fixes (unreleased)

Headless: 172 required GameTests in all. One more batch, `pass_through_unhurt`: a target that cannot be hurt is gone through and counted and is not thrown, and the one behind takes the weakened hit and is. The lane tests stand husks, which the day does not burn; the plank wall is hit with a block damage that three quarters of would not break; the fifth in the line stands a whole step past the fourth. In `mag_driver`: Armour piercing 50 at Tier I and at Tier V with an S roll, and a Lance's 20; no build past 48 before chips, and an Overcharge chip's fifth on top of it; the hit on a bare husk is 19.84; no shot sooner than thirty ticks after the last while the hand is free after fourteen, and a Lance's hand held for its whole wait; a flying player's sprint left alone; of 2,500 engrams drawn from the rare rule about a fifth each are the Mag Driver's and the Lance's; a weapon on a back told with its chips' points as some or none and nothing else its tag held.

Not run headless: every drawing change below, the server telling watchers of a weapon on a back, and a respawn.

- [ ] Hold each of the four weapons: in first person and in F5 the muzzle points forward, not to the side, in either hand. (The first-person and in-hand places were set before the turn was corrected: say where each sits.)
- [ ] Hold a Mag Driver in F5 and turn your head without turning your body: the weapon turns with your look. Crouch and look level: it stays level.
- [ ] Put it in the other hand: it rests on the other shoulder.
- [ ] Give one to an armour stand with arms, or let a zombie pick one up: it shows in the hand.
- [ ] Fire full charges one after another, pressing as soon as you can: about a shot every second and a half.
- [ ] Shoot a creative-mode friend standing in front of a mob: the friend is not thrown and takes nothing; the mob behind is hit for less.
- [ ] With it in hand you can swim at full speed and, in creative, fly at full speed; on foot you cannot sprint.
- [ ] A Tier V Mag Driver's tooltip reads Armour piercing 50 %, and a Tier V Lance's 20 %.
- [ ] Die to each kind of weapon held by another player: the message names them; rename the weapon at an anvil and it names the weapon.
- [ ] Die with a Mag Driver in the hotbar (not keeping your inventory): after respawning, no weapon shows on your back.


## 2026-12-08: the Mag Driver's second audit, its fixes (unreleased)

Headless: 172 required GameTests in all, none more; the existing ones try more. In `pass_through_line` each of the three husks hurt is thrown along the shot by more than a plain hit and the fourth is not. In `mag_driver`: no build with a Breach Head or Snap Rails passes the ceiling less that barrel's cost (43.2 and 40.8); a Breach Head or Skewer Head on a Lance or a rifle is no weapon; a kind of damage the server does not know gives no source; the weapon told from a back carries its rounds, a round more or less is told, and its windows show them; a Mag Driver item with no build is not drawn on a shoulder; a dead shooter's weapon does not fire or spend a round.

Not run headless: every drawing change below, and wading.

- [ ] Give yourself a Mag Driver by command with no build (`/give @s bsp_weapons:mag_driver`) and look in F5: it shows in the hand like any item, not nowhere.
- [ ] Hold a built one and swim, crawl under a slab, and glide with an elytra, in F5: it lies along your body with the muzzle past your head.
- [ ] Left-click with it on the shoulder in F5: the swing does not turn the weapon aside.
- [ ] Load one, then switch to another hotbar slot and look at your back in F5: the magazine's windows stay lit as they were; fire some rounds, switch away again: fewer are lit.
- [ ] Drink a Potion of Invisibility with one on the shoulder and one on the back: both still show, as a held sword does.
- [ ] Wade through ankle-deep water with it in hand: you cannot sprint. Dive and swim: full speed.
- [ ] With two players each carrying one on the shoulder and one on the back, the colours and lamps of all four stay right from frame to frame.

## 2026-12-08: the shove, and tests at night (unreleased)

Headless: 172 required GameTests in all. The test server's worlds are set to midnight with the clock stopped before the first test (`gametest/TestNight`), so no mob a test stands under the sky burns; `pass_through_data` asserts the hour and the stopped clock. A game's own server is not touched.

- [ ] Shoot a zombie on flat ground with a full charge: it is thrown about two blocks. Say if that reads as right for the weapon.


## 2026-12-09: Disrupted and Shocked (unreleased)

Headless: 177 required GameTests in all, five more (`gametest/EmpGameTests`, batches `emp_data` 1 and `emp` 4): both kinds of EMP damage are known, and armour, Protection and Resistance count against them; nothing cures either effect; a Disrupted player's energy pistol is refused, fires nothing and spends nothing, while a pistol with a Magazine is not locked; a second hit while it lasts neither renews nor lengthens it; a Disruption is never longer than thirty seconds; a creative player is not Disrupted; a husk cannot be Disrupted again until five seconds after its Disruption ended, and can then; a Shocked husk is slowed, loses half a heart a second for five seconds less its armour, and milk ends neither effect; a shock is its shooter's hit while the shooter is in the world and nobody's when not.

Not run headless: the scope dropping on a Disrupted player; a shock on a player where a region forbids PvP; the HUD's word. The checks below are met in play with an Arc Disruptor.

- [ ] `/effect give @s bsp_weapons:disrupted 10` with a charged Laser Pistol in hand: it will not fire, and the HUD blinks DISRUPTED above the heat bar. A pistol built with a Magazine fires.
- [ ] `/effect give @s bsp_weapons:shocked 5`: you walk a little slower and lose half a heart each second. Drink milk: both effects stay.
- [ ] Each effect shows its icon at the top right of the screen and in the inventory: a broken teal bolt for Disrupted, a gold arc for Shocked.


## 2026-12-09: the EMP's ball, its burst, and a class's own overheat (unreleased)

Headless: 182 required GameTests in all, five more (`gametest/PulseGameTests`, batches `pulse_data` 2 and `pulse` 3). A class may name a pulse and an overheat, wild figures are refused, clients are told both, and the four weapons there are name neither and keep the config's cooling, lock and cost. With capacity 100, 25 a pulse and eighty seconds of cooling, the fifth pulse in a row overheats and a pulse every twenty seconds never does. A burst hits a husk two blocks off, one behind a stone wall and its own shooter, each hurt as the shooter's EMP, Disrupted and Shocked, and leaves one five blocks off alone; a second burst at once hurts again and Disrupts nobody anew; a player whose shooter may not hurt them is passed over; twenty husks in the burst, sixteen acted on. A ball thrown at a block a tick crosses eight blocks in about eight ticks, bursts on the husk it meets and on the one beside it, not on one six blocks behind nor on its shooter; a ball with a Range of five fades without bursting.

Not run headless: a player hurt by another player's burst (a test's player cannot be hurt); a weapon firing a ball, its heat and its overheat through the item (tried in the Arc Disruptor's own tests further down).

The Arc Disruptor's sections below carry the in-game checks for this.


## 2026-12-09: an EMP on powered gear, jetpacks and the suit (unreleased)

Headless: 186 required GameTests in all, four more (`gametest/DrainGameTests`, batch `emp_drain`). An energy pistol loses a quarter of its store, one with a Magazine and plain armour lose nothing, a share above the whole is the whole; a player loses half from each hand and none from the same weapon in their pack; a Forge store that gives a hundred a call gives its quarter in two calls, one that lets nothing out loses nothing, one that drips is asked sixteen times and no more; a burst drains with every hit that lands, on one already Disrupted too, and a burst that names no drain takes none; a Disrupted player is grounded for ten seconds whatever the Disruption's length, plain armour is left alone, and after the ten seconds nothing of it is kept. In a run with Mekanism loaded (`-PwithMek`): an Energy Tablet and a MekaSuit chest piece lose a quarter through Mekanism's api and can be emptied; a Mekanism Jetpack is held at disabled each tick whatever its wearer switches it to, and hovers as before afterwards.

Not run headless (neither mod is in a test run): a Create Jetpack on cooldown not flying; a Modular Powersuit kept empty and its perks off; a MekaSuit with a Jetpack Unit fitted; a suit or jetpack worn in a Curios slot; a player who logs out while grounded and comes back.

In game, with an Arc Disruptor:

- [ ] Wear a Create Jetpack and be hit: it will not lift you for ten seconds (its icon shows the cooldown sweep), then flies again.
- [ ] Wear a Mekanism Jetpack in hover mode and be hit: you drop; switching its mode does nothing for ten seconds; afterwards it is in hover again without your touching it.
- [ ] Wear a charged Modular Powersuit with a jetpack module and be hit: its energy reads zero for ten seconds and none of its powered modules work; after that it stays empty until you charge it.
- [ ] Wear a charged MekaSuit and be hit: it loses a quarter of its energy a hit.


## 2026-12-09: machines in an EMP's burst (unreleased)

Headless: 190 required GameTests in all, four more (`gametest/MachineStopGameTests`, batches `emp_machines` 2, `emp_machines_mek` 1, `emp_machines_rg` 1). A cooking furnace that is stopped for three seconds cooks nothing while stopped and cooks again after (this is the mixin at work), and a shorter stop does not shorten a longer one. A burst stops the Weapon Enhancer within its reach for ten seconds and empties it, leaves one ten blocks off running with its energy, and leaves a furnace and a chest alone; no block is broken; hit again, it is stopped for ten seconds from then. With Mekanism loaded (`-PwithMek`): an Enrichment Chamber is emptied and a Basic Energy Cube keeps nine tenths, both stopped. With the BSP mods loaded (`-PwithBsp`): the `emp` flag is registered with Region Guard, a stranger's burst does nothing to a machine inside a protected region and stops one outside it, and with the flag set to allow it stops the one inside.

Not run headless: any other mod's machine (only Mekanism is in a test run); a multiblock; the mixin on a Mohist server; the mixin in single player; the game's spawn protection without Region Guard; Region Guard's Shatter Totem rule for this flag (whether a raider near a totem passes it).

In game, with an Arc Disruptor:

- [ ] Fire at a running Mekanism, Thermal or Powah machine: it stops for ten seconds, its energy bar reads empty, and it starts again by itself once it has energy.
- [ ] Fire at an energy cube or cell full of energy: it loses a tenth a hit, and gives nothing out for ten seconds.
- [ ] Fire at a Create contraption turned by a water wheel: nothing happens to it.
- [ ] Fire beside a Shatter Totem, a Projector and a plasma battery: none is affected.
- [ ] Fire at a machine in another player's claim: nothing happens. In your own claim: it stops.
- [ ] A stopped machine's screen can still be opened and its items taken; nothing in it is lost.
- [ ] On a Mohist server, the log at start-up names no error for `bsp_weapons.mixins.json`, and a machine still stops.


## 2026-12-09: the Arc Disruptor as an item (unreleased)

Headless: 193 required GameTests in all, three more (`gametest/ArcDisruptorGameTests`, batch `arc_disruptor`), and six older tests updated for a fifth weapon, two more parts and a sixteenth Fabricator recipe. The class, its sheet, its pulse and its overheat are as decided; Disruption and Drain are 3 seconds and 25 % at Tier I, between at Tier V, and at their ceilings of 6 seconds and 50 % at Tier V with an S roll; Burst and the ball's speed never grow; a Flood Cage gives a burst of four and three quarters of the Range, a Needle Coil a burst of two and half again of Range and speed, and neither fits a pistol; an EMP Cell makes three seconds four and a half and never passes the ceiling. Fired: one ball with the sheet's figures at a block a tick, four shots' worth of energy a pulse and six pulses to a Cell; fired five times two seconds apart it overheats on the fifth, is locked until it has room for another pulse and has lost fifteen durability more; Disrupted hands cannot fire it. An EMP Cell pistol's lance Disrupts a husk and does not Shock it; a plain pistol's Disrupts nobody. An empty Assembler's PLAN tab still starts on the Laser Pistol.

Not run headless: the weapon charged and let go through the item's own use; anything drawn.

- [ ] Write an Arc Disruptor Engram at the Fabricator (a Blank Engram and six Charged Magnatite), build one at the Assembler with a stock, charge it in any charger.
- [ ] Hold right-click for a second and let go: a ball flies out, slower than a laser, and bursts where it lands. Let go early: nothing fires.
- [ ] Hit a zombie: it takes about a heart, then half a heart a second for five seconds, and walks slower.
- [ ] Hit a friend who holds a charged Laser Pistol: they cannot fire it for three seconds (their HUD blinks DISRUPTED) and its charge has dropped by a quarter; their Mag Driver still fires.
- [ ] Fire five pulses as fast as it lets you: the fifth overheats it and it is locked for about half a minute, until it has room for another pulse. Fire one every twenty seconds: it never overheats.
- [ ] Its tooltip lists Disruption, Drain and Burst; a Tier V one with an S roll reads Disruption 6.0 and Drain 50%.
- [ ] Fit a Flood Cage, then a Needle Coil: the burst is visibly wider, then narrower with a faster ball.
- [ ] You cannot sprint with it in hand.
- [ ] Build a Laser Pistol with an EMP Cell and shoot a friend holding an energy weapon: it is locked for one second; they are not slowed.
- [ ] With an empty Assembler, the PLAN tab opens on the Laser Pistol, not the Arc Disruptor.


## 2026-12-09: the Arc Disruptor's model (unreleased)

Headless: 193 required GameTests in all, none more: a model is nothing a headless test can see. The nine models (three stocks by three emitters) were generated and measured: every one lies inside the 48 units a model may span, placed by the longest, so the grip stays in the hand whatever is fitted.

Not run headless: everything below.

- [ ] Hold an Arc Disruptor in first and third person: the Coil Cage, muzzle forward, top up, the grip in the hand.
- [ ] Swap its stock for each of the three and its barrel for a Flood Cage and a Needle Coil: the model changes to match each time, and the grip does not move in the hand.
- [ ] Hold right-click: the three gaps light in order and the ball last; at full charge they are white-teal, not gold.
- [ ] With no chips its nine breech lamps are dark; fit a chip and one lights in the chip's colour.
- [ ] In a slot, on the ground and in an item frame it is fitted to the pistol's length like the other weapons.

## 2026-12-09: the effect icons, the emitters' parts, the Engram's mark (unreleased)

Headless: 193 required GameTests in all, none more. The PLAN tab's own check (every barrel begins where its weapon's rail ends) failed on the two emitters as first drawn, which began at nought; they now begin where every barrel does.

- [ ] A Flood Cage and a Needle Coil in the inventory each show their own shape, tinted by their metal: a wide cage of six ribs, and a narrow cage with a long tip.
- [ ] The Arc Disruptor Engram shows a small cage round a dot in its window.
- [ ] On the PLAN tab, choosing a Flood Cage or a Needle Coil for an Arc Disruptor puts it at the end of the rail.

## 2026-12-09: the turning ball, the pulse in flight, its burst, the static (unreleased)

Headless: 193 required GameTests in all, none more; none of this can be seen by a headless test. The weapon's item model is drawn by code (`client/ArcRenderer`): nine body models and three ball models, all in the jar.

- [ ] Hold an Arc Disruptor: the ball in the cage turns slowly. Charge it fully: it spins fast and is white-teal.
- [ ] The weapon shows whole and upright in the hand, in a slot, on the ground, in an item frame, under the Assembler's dome and in the Enhancer; nothing is missing and nothing is drawn twice.
- [ ] Each stock and each emitter still changes the model, and the ball sits in the middle of its cage with every emitter.
- [ ] An enchanted Arc Disruptor shows the glint on its body and on the ball.
- [ ] Fire it: a white-teal core in a turning wire cube flies out with sparks coming off it.
- [ ] Where it lands a shell of teal motes shows the burst's reach (wider with a Flood Cage, narrower with a Needle Coil), with a ring at the height of the burst.
- [ ] While Disrupted, thin flecks of static flicker across your whole view, and you can still see through them.

## 2026-12-10: the Arc Disruptor across the back, in the Assembler and on the PLAN tab; the spell of safety by length (unreleased)

Headless: 195 required GameTests in all, two more: `an_emp_cells_spell_of_safety_stops_no_pulse_and_a_pulses_spell_stops_every_disruption` and `it_hangs_across_the_back_in_the_hotbar_and_lies_under_the_dome_as_long_as_the_pistol`. The tests cover which weapon the server tells others is on a back and the layout's figures; where it is drawn on a player cannot be seen by a headless test.

- [ ] Put an Arc Disruptor in the hotbar and hold something else, in third person (F5): it hangs across the back on its side, the muzzle up behind the right shoulder, the stock by the left hip, clear of the body.
- [ ] Select it: it leaves the back and is in the hands. Move it out of the hotbar: nothing is on the back.
- [ ] A second player sees the same, with the stock and the emitter fitted, and the ball turning.
- [ ] With a Mag Driver earlier in the hotbar and an Arc Disruptor later, the Mag Driver is the one on the back; hold the Mag Driver and the Arc Disruptor is.
- [ ] With a Flood Cage fitted the wide cage stands above the shoulder and does not cut into the body or the head.
- [ ] Sneak, swim and glide with one on the back: it stays on the back.
- [ ] Put an Arc Disruptor Engram in a Weapon Assembler and open the PLAN tab: the weapon shows whole and turning, not built on the rifle's frame; changing the stock, the emitter and each metal changes it, and it fits the window with a Braced Stock and a Needle Coil.
- [ ] ASSEMBLE one: under the dome it lies as long as a pistol, muzzle to the console, inside the glass; the hologram shows it whole and inside the console's width.
- [ ] TAKE APART one: its six pieces hang apart in order from back to front (stock, grip, Core, cell, sight, emitter) and stay under the dome.
- [ ] Shoot a mob or a second player with an EMP Cell pistol, and within five seconds of that second ending hit them with an Arc Disruptor's pulse: they are Disrupted and Shocked. A second pulse within five seconds of the first ending does not take, from a stronger rifle either.

## 2026-12-10: the Faraday Warden and the Damping Rings (unreleased)

Headless: 200 required GameTests in all, five more: four in `WardenGameTests` (the rings' unbroken run and the slots' rules; ingots into charges, the reserve, what a pipe may do, the container, saving, what it drops; a covered machine back after 7, 5 and 3 seconds, still emptied, one charge a pulse, nothing covered without a ring or a charge; the reach as a box, and which of two Wardens answers and pays) and one in `CraftingGameTests` (the Warden's and the three rings' recipes; the Grounding Charm's is tried in the same test). The block's look, its screen and the reach lines cannot be seen by a headless test.

- [ ] Craft a Faraday Warden (four Illyrium at the corners, four Charged Magnatite at the sides, a Tier IV Weapon Core in the middle) and the three Damping Rings (a Core with an ingot above, below, left and right: Tier II and Magnatite, Tier III and Charged Magnatite, Tier V and Illyrium). Each recipe shows in the recipe book once its unlock item has been held.
- [ ] Place the Warden: its top is dark, its eight lamps and six ring seats are dark, and it gives no light. It looks the same from the front and the back.
- [ ] Open it: the screen is 300 wide like the other machines', the block turns in the middle, the ring slots show a faint ring each, and the foot reads NO CHARGE: COVERS NOTHING and A HIT COSTS 10 s in red.
- [ ] Put in one Charged Magnatite ingot: it is taken at once, one lamp lights on the screen and on the block (front and back), the top glows and the block gives light. The foot reads NO RING: COVERS NOTHING.
- [ ] Put in a stack of ingots: the lamps fill to eight and the rest stays in the slot as a reserve.
- [ ] Fit Damping Ring I: the first seat on each side lights teal, the foot reads COVERING 4 BLOCKS EACH WAY and A HIT COSTS 7 s in gold. Ring II (blue) gives 5 s, ring III (gold) 3 s. Take ring I out with II and III in: it covers nothing again.
- [ ] A ring cannot be put in another ring's slot or in the ingot slot; shift-click sends each thing to its own slot.
- [ ] Nothing in the screen's text runs out of its place at GUI scale 2 and at the smallest window.
- [ ] Look at the block: faint lines mark a box nine blocks wide, long and high round it, teal while it covers, grey while it does not.
- [ ] A hopper above, beside or below it puts Charged Magnatite in and nothing else; a hopper under it takes nothing out. An item pipe or logistics tube from the pack does the same.
- [ ] Stand a powered machine three blocks from a Warden with ring I and a charge, and another machine ten blocks away. Hit each with an Arc Disruptor: the near one works again after 7 seconds, the far one after 10; both are emptied; the Warden loses one lamp and is not itself stopped.
- [ ] One pulse over three covered machines costs one charge.
- [ ] Two Wardens by one machine, one with ring I and one with all three: the machine is back after 3 seconds and only the three-ring Warden loses a charge. Empty that one: the other answers at 7 seconds.
- [ ] Break the Warden with a pickaxe: it drops itself, the ingots in reserve and the rings. Place it again: it holds no charge.
- [ ] A piston does not move it.
- [ ] On a server with Region Guard, a player who may not open a chest in a region cannot open a Warden there.

## 2026-12-10: the Grounding Charm and Curios (unreleased)

Headless: 203 required GameTests in all, three more in `CharmGameTests` (the item, its slot file and tag; the halved Disruption, shock and grounding, a point a pulse, breaking at none; the halved loss of energy, one point for one burst, none for a pulse that softened nothing). They pass without Curios, where the charm counts in the off hand, and with it (`./gradlew runGameTestServer -PwithCurios`), where it counts in the charm slot. Unbreaking's and Mending's effect on it is the game's own and Curios' own and is not tested here.

- [ ] Craft a Grounding Charm: four Illyrium at the corners, four Charged Magnatite at the sides, a Nether Star in the middle. It shows as a small cage with a lit bead on a gold loop, and its tooltip says where it is worn.
- [ ] With Curios: the inventory's Curios screen shows one charm slot, and the charm goes in it. In the off hand it does nothing.
- [ ] Without Curios (a test instance): held in the off hand it works; its tooltip says "Held in the off hand".
- [ ] Wearing it, be hit by an Arc Disruptor: Disrupted and Shocked last half as long (a second and a half and two and a half seconds at Tier I), a jetpack comes back after five seconds, and a held energy weapon loses half of what it would have. The charm loses one point.
- [ ] After 30 softened pulses the charm breaks with the sound of a tool breaking. Its bead dims in three steps on the way.
- [ ] Unbreaking from an anvil makes it last longer; with Mending it is repaired by experience while worn in the charm slot.
- [ ] A dead player's charm drops or stays as Curios' own rules say (`keepCurios`).
- [ ] With Curios, a Create jetpack or a Mekanism jetpack worn in a Curios slot (if the pack lets one be worn there) is off for ten seconds after a pulse, and an energy item worn in a slot loses its share.
- [ ] A client with the mod and no Curios joins a server with both, and the other way round: both connect.

## 2026-12-10: the EMP line's tooltips and recipe pages (unreleased)

Headless: 203 required GameTests, none more; the tooltips' lines are checked inside `an_emp_cell_on_another_energy_weapon_disrupts_for_a_second_and_no_more`. The recipe pages need a client with JEI.

- [ ] Hover an Arc Disruptor: under its energy it reads "Throws a pulse that bursts where it lands", then Disruption, Drain and Burst with their figures (3.0, 25%, 3 at Tier I), then the usual lines.
- [ ] Hover an EMP Cell: it reads Disruption +50% and "On a weapon with no pulse: a hit Disrupts for 1 s".
- [ ] Hover a Laser Pistol built with an EMP Cell: it reads "A hit Disrupts for 1 s". One built with an Energy Cell does not.
- [ ] In JEI, look up the uses or recipes of an Arc Disruptor or its Engram: an information page describes how it fires and what its pulse does. The Faraday Warden and the three Damping Rings share a page; the Grounding Charm has its own. No page's text is cut off.
- [ ] The crafting recipes of the Faraday Warden, the three Damping Rings and the Grounding Charm show in JEI, with the right tier of Weapon Core in each.
- [ ] In EMI the same pages show.
- [ ] Each death line reads rightly: killed by a pulse, by a shock while its shooter is near, and by a shock after the shooter has left.

## 2026-12-10: the EMP line after its audit (unreleased)

Headless: 205 required GameTests in all, two more (`a_ball_whose_shooter_has_gone_leaves_machines_alone_and_a_shared_store_pays_once`, `armour_stands_round_a_target_do_not_use_up_the_burst`); the Region Guard test also tries a Warden inside a region against a pulse on a machine beside it, and the Warden's container test a shift-click onto its reserve. An Induction Matrix is in no test run.

- [ ] Fire an Arc Disruptor at a machine and leave the server before the ball lands (a second player watching): the machine is not stopped. The same with the shooter killed while the ball flies.
- [ ] With Mekanism: pulse a formed Induction Matrix through one of its ports. It loses about a tenth once, however many of its blocks are in the burst, and the log shows no error. Afterwards a MekaSuit hit by a pulse still loses its Drain share.
- [ ] Pulse a large multiblock battery of another mod (an RFTools Power Cell stack, an EnderIO Capacitor Bank): it loses about a tenth, not most of its energy.
- [ ] Stand behind a cluster of armour stands and have a pulse burst on them: you are still hit.
- [ ] On a server with Region Guard, put a Warden just inside a protected region and a powered block just outside it. A stranger's pulse on that block costs the Warden no charge.
- [ ] Watch a pulse fired by someone forty blocks away: the ball is drawn all the way to where it lands.
- [ ] The Warden's screen: RINGS stands over the ring slots, A HIT COSTS stays where it is as rings go in and out, the empty ingot slot shows a faint ingot, and "Inventory" stands over the player's slots.
- [ ] Wear a Grounding Charm down: its bead dims at 10, 20 and 25 points gone.
- [ ] Shift-click ingots onto a Warden's reserve, leave the area and come back: they are still there.
- [ ] Fire an Arc Disruptor five times in a row: it overheats and stays locked for about half a minute. When the lock ends the next pulse fires and it does not overheat again at once. Kept firing whenever it lets you, it gives no more than a pulse every twenty seconds over a few minutes.

## 2026-12-10: the EMP line after its second audit (unreleased)

Headless: 209 required GameTests in all, four more (`a_parts_roll_does_not_stretch_the_burst_the_pulse_speed_or_the_disruption`, `a_warden_whose_contents_are_read_in_after_it_is_placed_shows_them`, `a_ball_that_flies_into_a_machine_stops_and_empties_it_unless_its_shooter_has_gone`, `what_is_emp_proof_is_left_alone_and_bsp_cores_energy_blocks_are_not`), and the Arc Disruptor's firing test now drives it forty pulses as fast as it allows. Not in any run: an Induction Matrix; a Create jetpack; a player hurt by a burst (a test's player cannot be hurt), so the charm in its Curios slot is tried on Disruption and not inside a burst.

- [ ] Fire an Arc Disruptor whenever it lets you for three minutes and count the pulses: no more than about nine after the first five.
- [ ] Build a Flood Cage, a Needle Coil and an EMP Cell with S rolls: the weapon's Burst reads 4 with the cage and 2 with the coil, and Disruption with the Cell is half again, the same as with Normal rolls.
- [ ] A Longshot Lance or Mag Driver built with an EMP Cell does not Disrupt what it hits, and its tooltip says nothing of it.
- [ ] With Create Jetpack: get hit while wearing one jetpack, then swap to a second kind carried in the pack: the second does not fly either until the ten seconds are over.
- [ ] `/clone` a charged Faraday Warden with rings in it (or save and place it with a structure block): the copy's top, lamps and ring seats are lit like the original's within a moment.
- [ ] With the Warden's screen open, click a ring onto the slot that already holds one: an observer beside the block does not pulse.
- [ ] Stand in your own burst inside a region that forbids PvP: you are Disrupted and Shocked, and the shock runs its five seconds.
- [ ] Shoot a pulse into a large animal (a horse, a ravager): the burst is centred where the ball met it, not at its feet.
- [ ] Pack more than sixteen animals round a player and burst a pulse on them: the player is still hit.
- [ ] With Mekanism: after a pulse on an Induction Matrix (port and cells in the burst), break and re-form the matrix: its energy has dropped by about a tenth and no more.
- [ ] Fire a pulse and unload its chunk before it lands (teleport away at once); come back: no burst happens on return.

## 2026-12-16: the Arc Grenade and its Engram (unreleased)

Headless: 215 required GameTests in all, six more (`the_grenade_stacks_to_four_and_its_engram_fits_roll_alone`, `the_two_recipes_load_and_sit_on_their_tabs`, `no_engram_no_grenades_and_the_engram_is_never_used_up`, `the_engram_is_written_from_a_blank_and_never_spent_on_a_parts_roll`, `a_pipe_puts_the_engram_in_and_never_takes_it_out`, `the_recipe_page_shows_the_engram_in_roll`); the Engram loot tests count the grenade's Engram with the weapons'. Not tried in a client, on Mohist or in single player.

- [ ] In the creative tab: the Arc Grenade Engram follows the weapons' Engrams and the Arc Grenade follows the Heavy Slug; both have an icon (the grenade a caged teal ball, the Engram a Data Chip with an arc to a gold dot), not the purple and black square.
- [ ] Pick up five Arc Grenades: four share a slot.
- [ ] At a Weapon Fabricator, choose the Arc Grenade on MORE with four Charged Magnatite and four redstone in and ROLL empty: MAKE is grey and the status reads "Needs the Arc Grenade Engram in ROLL." Put the Engram in ROLL: four grenades come out and the Engram stays.
- [ ] Hover the Engram: "In a Weapon Fabricator's ROLL slot, opens the Arc Grenade job; never used up".
- [ ] Try to put the Engram in the Assembler's engram slot: it does not go in.
- [ ] Feed a Fabricator with the Engram in ROLL from a hopper above with Charged Magnatite and redstone: it keeps making grenades; a hopper below never pulls the Engram out.
- [ ] Write the Engram on ENGRAM from a Blank Engram and four Charged Magnatite.
- [ ] In JEI, look up the Arc Grenade: its page shows the Engram in the ROLL slot with "Stays in ROLL while the job runs; never used up" on hover.

## 2026-12-16: throwing the Arc Grenade (unreleased)

Headless: 220 required GameTests in all, five more (`the_wind_up_runs_from_a_tap_to_a_full_second`, `a_tap_lobs_it_about_six_blocks_and_a_full_second_about_twenty`, `a_throw_takes_one_and_nothing_more_is_thrown_for_twenty_seconds`, `the_wait_outlasts_leaving_and_dying_and_a_stale_one_is_none`, `the_grenade_is_gone_when_its_fuse_ends_and_one_that_meets_a_creature_drops_at_its_feet`). Not tried in a client, on Mohist or in single player.

- [ ] Hold right-click with an Arc Grenade: your arm goes back over your shoulder in third person (F5), as with a trident, and you walk slowly while winding.
- [ ] Tap right-click on flat ground looking level: it lands about six blocks off. Hold for a second or more and let go: about twenty. Look up: further; look down: shorter.
- [ ] After a throw the slot shows a white wash that drains over twenty seconds; right-click does nothing until it is gone. Other grenades in the hotbar show the same wash.
- [ ] Throw, leave the server at once and come back: the wash is still there for what is left of the twenty seconds. The same after dying.
- [ ] Throw in creative: the grenade is not used up and the wait still starts.
- [ ] Wind up, then scroll to another slot before letting go: nothing is thrown and no grenade is used.
- [ ] Throw at a cow or a friend: it does not hurt them and drops at their feet.
- [ ] Another player standing near sees a thrown grenade fly.
- [ ] On a server with InventorySync, throw a grenade and move to another server: the hotbar shows no error and the grenade can be wound up there once twenty seconds have passed.

## 2026-12-17: the Arc Grenade's bounces and burst (unreleased)

Headless: 226 required GameTests in all, six more (`it_bounces_up_to_three_times_rolls_on_and_comes_to_rest_on_the_floor`, `off_a_wall_it_comes_back`, `three_seconds_after_the_release_it_bursts_as_a_tier_one_pulse_reaching_four_blocks`, `with_its_thrower_gone_it_leaves_machines_alone_but_still_bursts_on_creatures`, `lying_on_the_ground_a_blow_an_arrow_or_a_lance_sets_it_off_and_nothing_else_does`, `one_read_back_from_a_save_fades_without_bursting`); the throw's distance test measures to where the grenade first lands. Not tried in a client, on Mohist or in single player. Not tested headless: Region Guard and the Faraday Warden against a grenade's burst (they are the rifle's code, tested there), an explosion setting a grenade off, fading after a portal or `/summon`, and falling when the block under it is broken; a player inside a grenade's burst (its thrower, another player, the `pvp` rule, the Grounding Charm), since a test's player cannot be hurt; and the thrower who has gone through a real respawn, logout or change of world.

- [ ] Throw a grenade along flat ground: it bounces two or three times, rolls a little and stops; a full throw stops about four blocks past where it first landed. It bursts three seconds after it left your hand, with the Arc Disruptor's shell of light and ring, four blocks wide.
- [ ] Throw it at a wall a few blocks off: it comes back off the wall.
- [ ] Throw one beside a friend (on a server that allows PvP) and a powered machine: they take 2, are Disrupted, slowed and shocked; the machine stops for ten seconds and is emptied; a battery loses about a tenth; a water wheel turns on.
- [ ] With a Faraday Warden (rings fitted, charged) beside the machine: the machine is back after its shortened time and the Warden spends a charge.
- [ ] Inside a region where you may not build, a grenade you throw does not stop the machines; where PvP is off it does not touch other players.
- [ ] Punch a grenade lying on the ground, or shoot it with a bow or a BSP weapon: it bursts at once. Swinging at one in the air does nothing; you cannot target it there.
- [ ] Throw one and leave the server at once: a second player beside a machine and a cow is not hit and the machine keeps running; the cow is hit. The same if the thrower is killed before it bursts and respawns at once.
- [ ] Throw one, then save and quit before it bursts; load the world: the grenade is gone and nothing burst.
- [ ] Throw a grenade onto a pillar and break the block under it before it bursts: it falls.

## 2026-12-17: the Arc Grenade's look and sounds (unreleased)

Headless: 229 required GameTests in all, three more (`the_blink_quickens_and_the_ball_turns_faster_over_the_fuse`, `the_throwers_arc_lands_where_the_grenade_lands`, `the_arc_stops_at_a_wall_and_a_grenade_in_the_air_is_drawn_by_its_own_box`). Everything below is drawn or heard on a client and none of it has been seen: try it all.

- [ ] In a slot, in the creative tab and in the hand: the Cage Orb, its ball turning slowly on a tilted axis, a darker band showing the turn. The picture in a slot is seen from three-quarters above. In first person it sits low at the right.
- [ ] Hold right-click: a dotted teal line runs from a little in front of you to where it would land, with a small ring there; it grows as you wind up and stops at a wall. Nobody else sees it. Let go: the grenade lands on the ring.
- [ ] As it leaves the hand: a click, and the tab on its cap stands out sideways.
- [ ] In the air it tumbles end over end; once still it stands upright on its foot.
- [ ] Within sixteen blocks: its ball and four band lamps blink, slowly at first and fast at the end, with a soft glow while lit, and it beeps at each blink, higher towards the end. From further off it is drawn dark and silent.
- [ ] Once it has landed, a faint teal ring on the ground four blocks round it follows it as it rolls, seen from within sixteen blocks; the ring is still drawn while the grenade itself is just off screen.
- [ ] The burst: the EMP burst sound (the same as the Arc Disruptor's) and the Arc Disruptor's shell of light and ring, reaching four blocks.
- [ ] Subtitles on: "Grenade armed", "Grenade beeps" and "EMP bursts" show.
- [ ] The Arc Grenade Engram's chip shows a teal arc to a gold dot in its window.
- [ ] In the dark, a lit grenade glows; an unlit one is as dark as its surroundings.
- [ ] With shaders or a resource pack that replaces the grenade's models: the body and ball pieces (`arc_grenade_body`, `arc_grenade_ball`, `arc_grenade_thrown_on`, `arc_grenade_thrown_off`, `arc_grenade_ball_off`) are what to replace.

## 2026-12-17: the Arc Grenade's texts, and the ball's burst sound (unreleased)

Headless: 231 required GameTests in all, two more (`the_tooltip_tells_the_throw_the_fuse_the_reach_and_the_wait`, `a_grenade_is_heard_leaving_the_hand_and_bursting_and_the_rifles_ball_bursts_alike`). Not seen in a client.

- [ ] Hover an Arc Grenade: "Hold to wind up, let go to throw", "An EMP: bursts 3 s after it leaves the hand, reaching 4 blocks", and "20 s before you can throw another" in a darker grey.
- [ ] In JEI, press the information key on the Arc Grenade and on its Engram: one page tells both, and fits the JEI window without being cut.
- [ ] The Weapon Fabricator's JEI information names Heavy Slugs and Arc Grenades, and says an Engram in ROLL is never used up.
- [ ] Hover a Blank Engram: "Takes an Engram's glyph at the Weapon Fabricator".
- [ ] Fire an Arc Disruptor at a wall: its burst makes the same sound as a grenade's, with the "EMP bursts" subtitle.

## 2026-12-17: the Arc Grenade after its audit (unreleased)

Headless: 236 required GameTests in all, five more (`a_thrower_who_died_or_came_back_as_a_new_player_is_gone`, `the_arc_disruptors_ball_has_the_same_rule_for_a_shooter_who_has_gone`, `a_throw_another_mod_refuses_costs_nothing`, `a_fabricator_job_waits_while_its_engram_is_out`, `in_the_air_between_bounces_it_cannot_be_set_off_and_a_still_one_moved_regains_its_weight`); three older tests made stricter. Not tried in a client, on Mohist or in single player.

- [ ] A blinking grenade is never hidden by its glow: the cage and foot stay in view through every blink, and only the ball and the band lamps light up, not the whole grenade.
- [ ] While it bounces, its ring stays flat on the ground under it.
- [ ] Walk or jump while winding up and let go: it lands on the ring.
- [ ] Start an Arc Grenade job and take the Engram out of ROLL at once: the job stops where it was and goes on when the Engram is put back.
- [ ] Throw a grenade at a Range Target, a bell or a sculk sensor: one hit is recorded, the bell rings once, the sensor sounds once, however long it rolls there.
- [ ] Shoot or punch a grenade while it is in the air after a bounce: nothing happens. Once it lies on the ground it goes off.
- [ ] A grenade lying in flowing water is carried along and drops off ledges.
- [ ] Look at an Arc Grenade or an Arc Disruptor item breaking (or the log at start-up): no missing-texture warning for their particle.
- [ ] Fire an Arc Disruptor at a friend beside a machine and a cow, and be killed (respawning at once) before the ball lands: the friend is not hit and the machine keeps running; the cow is hit.

## 2026-12-17: the EMP line after a second audit (unreleased)

Headless: 237 required GameTests in all, one more (`a_dead_throwers_grenade_and_a_dead_shooters_ball_burst_as_nobodys`); the grenade's burst test also checks a husk and a machine 3.5 blocks off and that nobody is pushed; two EMP tests expect the shooter as the hit's source. Not tried in a client, on Mohist or in single player. Not tested headless: a burst whose caps are reached by things it may not touch, a grenade rolling off a ledge, a fishing hook on a grenade, and a grenade frozen in ground that stopped ticking.

- [ ] Stand in a friend's Arc Disruptor burst or grenade burst: you are Disrupted and shocked but not pushed, not even once a second while shocked.
- [ ] Kill a named animal with a grenade whose thrower has left: its owner's death message reads "... was shocked to death".
- [ ] On Fabulous graphics: a grenade's glow and ring, and the thrower's arc, show against the ground and walls, and are hidden by what stands in front of them.
- [ ] Cast a fishing rod at a grenade lying on the ground: it does not catch it.
- [ ] A grenade rolling off a ledge cannot be shot or struck while it falls; once it lies below it can.
- [ ] Throw a grenade at a wall and then onto a bell: the bell rings once, when it is hit.

- Headless only: the test server turns natural mob spawning off along with daylight, so a monster that wanders into a test's shot at midnight cannot fail it; a game's own server is untouched.

## 2026-12-17: energy cables in an EMP's burst (unreleased)

Headless: 240 required GameTests in all, three more (`cables_are_stopped_on_top_of_the_64_machines_and_take_none_of_their_places`, which also checks that a spectator's burst stops no cable, `a_burst_stops_no_more_than_256_cables_the_nearest_first`, `a_warden_shortens_a_cables_stop_and_only_machines_spend_its_charge`), which try Mekanism's Universal Cables in the run with Mekanism (`-PwithMek`); without it they check only that a furnace and an Enhancer are no cables. Thermal's, Powah's and Ender IO's cables are not in the test run: they are cables only by the tag. That a cable keeps its energy is not tested headless: a lone Universal Cable takes no energy in a test. Not tried in a client, on Mohist or in single player.

- [ ] Build a room of a dozen machines joined by Universal Cables, with cables running past and under them, and throw an Arc Grenade into the middle: every machine within four blocks stops and is emptied, as many as there are, however many cables lie nearer.
- [ ] Fill a line of Universal Cables, Powah Energy Cables or Thermal Energy Ducts from a cell outside the burst and set a burst off over them: the cables lose no energy.
- [ ] A Flux Plug or Point, a Crafts & Additions connector and an XNet connector in a burst are stopped and emptied like machines.
- [ ] A Faraday Warden with Ring I near a cable and no machine: a burst stops the cable for seven seconds and the Warden keeps its charges.

## 2026-12-17: the recipe pages on cables (unreleased)

Headless: 241 required GameTests in all, one more (`the_recipe_pages_tell_of_cables`), which reads the shipped English texts. Not seen in a client.

- [ ] In JEI, the Arc Grenade's and the Arc Disruptor's information pages say "Energy cables in the burst stop for ten seconds too, and lose nothing.", and the Faraday Warden's says "It also shortens the stop of the energy cables it covers, without spending a charge."; each page still fits its JEI pages without a cut word.

- Headless only: the test of a ball flying into a machine fires its balls once the ground they cross is running, since a shot ends without a burst where the server is not running the world; it had failed now and then when its ground was still loading.

## 2026-12-17: tests wait for their ground (unreleased)

Headless only, nothing to see in a client: 241 required GameTests, none added. A shot ends where the server is not running the world, and a grenade, an arrow or a test dummy stands still there, while a test's ground can come up a few ticks after the test starts. 53 tests that fire, throw or move something across their area now begin once all of their ground is running (`TestGround.whenRunning`); seven more, which fire along one lane, already waited for that lane's ground and keep doing so. In a first run seven of the 53 had started on ground still coming up, by 2 to 19 ticks.

## 2026-12-17: a Fabricator job held for its Engram (unreleased)

Headless: 242 required GameTests in all, one more (`a_job_whose_engram_leaves_roll_shows_as_held_and_goes_on_when_it_is_back`): with the Engram out the job is held, clients are sent that once and told which Engram it needs, its time and the progress a client runs on both stand, and nothing more is sent or heard; with it back the job runs again and the start is heard once more, but not again when the Engram goes out and back within the second; four grenades reach OUT. The amber look is not seen in a client.

- [ ] Start an Arc Grenade job and take the Engram out of ROLL half way: the head stops over the bed where it was, the nozzle goes dark, no sparks fly, and the console's lamp blinks amber twice a second; the half-made grenades stay on the bed.
- [ ] On the screen meanwhile: the progress bar is amber and reads, say, "55% held" inside the bar without touching its edges; the ROLL slot's frame blinks amber with the Engram's outline in it; the status line, in amber, reads "Waiting for the Arc Grenade Engram in ROLL."; MAKE stays grey.
- [ ] Put the Engram back: the start sound plays (once, however quickly you take it out and put it back again), the bar turns teal and runs on from where it stood, the head moves on from where it stopped (no jump ahead), and four grenades land in the tray.
- [ ] Hold a job, leave the area until the machine unloads, come back: it is still held and shown held; with the Engram back it finishes.
- [ ] A second player who opens the screen while the job is held sees the same amber bar, ROLL frame and status line.

## 2026-12-17: a burst fired by no player spares machines (unreleased)

Headless: 243 required GameTests in all, one more (`a_burst_whose_shooter_is_no_player_stops_no_machine_and_no_cable`): a mob's burst stops and empties no machine and, with Mekanism, stops no Universal Cable; a burst nobody fired, and with no Region Guard a player's, still does. The test of a ball flying into a machine now fires it from a player instead of a husk. Not seen in a client.

- [ ] If the pack has a mod whose NPCs can carry and fire an Arc Disruptor, let one fire it at a powered machine: the creatures in the burst are shocked as before and no player is hit, while the machine keeps running and keeps its energy.

## 2026-12-17: a refused shock runs out by its time (unreleased)

Headless: 244 required GameTests in all, one more (`a_refused_shock_runs_out_by_its_time_and_the_other_effects_tick_on`): a player shocked by a husk, which the rules refuse, keeps the shock for its five seconds with no damage, even once the husk is gone, and each of eight other effects loses exactly one tick a tick, the refused second's tick included; a new shock clears the refusal and hurts, and a Shocked put on after a refusal has ended is not held to it. With the old removal put back the test failed at the first refused second, where one of the other effects missed a tick (which one varies from run to run, and in about one run in nine none comes after the shock, so the old fault would pass unseen). Not seen in a client.

- [ ] With BSP-Region Guard, shoot a player outside a PvP-denied region with an Arc Disruptor and let them step inside before the first second: the Shocked icon stays for its five seconds and they are still slowed, but they take no more shock damage, and their other effects (a potion's timer, say) count down without a hitch.

## 2026-12-17: a jetpack taken off while grounded comes back on (unreleased)

Headless: 245 required GameTests in all, one more (`a_jetpack_taken_off_while_grounded_comes_back_on_afterwards`; with Mekanism, otherwise it checks only that nothing is touched): a hovering Mekanism jetpack held off by a hit and taken off into its wearer's pack hovers again within a second of the ten seconds' end; a second one held and handed to another player, who switched it on, keeps their mode and loses the mark; a third, worn throughout, stays off for the whole hold and hovers again at its end; and one with an old-style mark that has no end is freed. Driven through the mod's player-tick handler, called by the test (the test's players are not ticked by the server); the handler's registration is not exercised. With the once-a-second release taken out, the test fails. Not seen in a client.

- [ ] With Mekanism, wear a jetpack set to hover, get hit by an Arc Disruptor's pulse and take the jetpack off at once into your inventory; after the ten seconds, put it back on: it hovers again without being switched.
- [ ] The same, but drop the jetpack for a friend to pick up during the ten seconds: afterwards it is on in their hands in its old mode, or in the mode they set.

## 2026-12-18: machines moved whole by /clone (unreleased)

Headless: 250 required GameTests in all, five more (`CloneMoveGameTests`):
- the Faraday Warden and the three two-block machines, each holding five diamonds and the Fabricator a job under way, are moved with a real `/clone … move` and arrive with everything while nothing is dropped where they stood;
- each two-block machine in each of the four facings does the same, the Fabricator with its job, and the EMP's test of what is a machine says yes to the main block and no to the second (no burst is fired);
- breaking a two-block machine by its second block still drops the machine and its five diamonds;
- a `/setblock` on an Assembler's second block alone, and a `/clone … move` of a Fabricator's console alone, leave the machine standing with its diamonds (and job) and drop nothing; a plain `/clone` leaves the original as it was; and a `/setblock` that cleared a second block but set nothing changes nothing: broken two ticks later, the Assembler drops itself and its diamonds;
- clearing each block, taking its block entity away and only then replacing it, second block first (as a ship being assembled does), drops nothing; and a `/fill` over a whole Enhancer empties it with no drops.

With the second block's mark ignored, two of these fail (an Assembler facing north left itself and its diamonds behind; a `/setblock` on the second block broke the machine); with the mark kept past its tick, the fourth fails (nothing dropped); with the mark kept in the block entity, the fifth fails. Not tested: `/fill` and `/setblock` on a main block alone, destroy mode, a destination over a machine, filtered and masked clones, a real explosion. Region Guard's plot moves clear blocks the same way and are not tested here. Structures placed over a machine are not tested: they clear only where they place a block with saved data, and a machine under plain blocks breaks with its drops as before. Not seen in a client.

- [ ] In a world with cheats, fill an Assembler facing north with parts, then `/clone` the box round it elsewhere with `replace move`: nothing lies on the floor where it stood, and the moved Assembler opens with its parts.
- [ ] Break a Weapon Fabricator by its console with a pickaxe while it holds things: the Fabricator and its contents drop, as before.
- [ ] Load a world saved before this change with the three two-block machines in it: they open and work as before, and breaking one by its second block drops it as before.

## 2026-12-18: the Fabricator's slots keep their rules from every side (unreleased)

Headless: 251 required GameTests in all, one more (`pipes_reach_the_slots_only_by_the_rules_from_every_side`): from no side and from each of the six, the Fabricator's item handler is a plain one, nothing goes into OUT, and nothing comes out of ROLL or the second slot. The earlier pipe test (`pipes_put_inputs_in_from_any_side_and_take_the_product_out_below_and_charge_from_any_side`) still passes. With the old handler, the new test fails. Not seen in a client.

- [ ] With a pipe mod (Mekanism's logistical transporters, say), feed a Fabricator from the side and pull from below: inputs go in, the product comes out below, and an Engram in ROLL stays.

## 2026-12-18: a Range Target is no machine to an EMP (unreleased)

Headless: 252 required GameTests in all, one more (`a_range_target_is_no_machine_to_an_emp`): a burst over a Range Target and a machine stops the machine alone, and a Warden covering only a target keeps its charges. With the old rule, the test fails. Not seen in a client.

- [ ] Throw an Arc Grenade at a Range Target beside a Faraday Warden with Damping Ring I and a charge, and no machine near: the target reads the grenade as ever, and the Warden keeps its charge.

## 2026-12-18: a stopped Weapon Assembler waits (unreleased)

Headless: 253 required GameTests in all, one more (`a_stopped_assembler_refuses_its_keys_until_the_stop_ends`): while an EMP has it stopped, the Assembler refuses ASSEMBLE and TAKE APART with nothing used; its menu sends the stop to the client (the data slot reads 1 while stopped, and a menu with no world, as on a client, says stopped once told); once the stop ends it assembles and takes apart. With the stop check taken out, the test fails. The screen's side (both keys dark, the status line) is not tested headless. Not seen in a client.

- [ ] Open a Weapon Assembler with a full set of parts and have an Arc Grenade burst beside it: both keys go dark and the status line reads "Stopped by an EMP." for ten seconds, then the keys light again by themselves.

## 2026-12-18: an Arc Disruptor's ball is read by a Range Target (unreleased)

Headless: 254 required GameTests in all, one more (`a_ball_that_bursts_on_a_range_target_is_read_by_it`): a ball that bursts on a Range Target is read by it once. With the old ball, the target read nothing. Not seen in a client.

- [ ] Fire an Arc Disruptor at a Range Target: it reads the hit (one hit, the ball's figures) and gives its redstone signal, as for a Laser Pistol shot.
- [ ] Fire one at a bell and at a vanilla target block: the bell rings and the target block gives its redstone signal, as for an arrow. (A wooden button is pressed by arrows alone, as with the lance.)

## 2026-12-18: a stopped Enhancer and Fabricator wait (unreleased)

Headless: 256 required GameTests in all, two more (`a_stopped_enhancer_refuses_its_keys_until_the_stop_ends`, `a_stopped_fabricator_refuses_make_until_the_stop_ends`): while an EMP has it stopped, the Enhancer refuses every key and the Fabricator MAKE, with "Stopped by an EMP." and nothing used or spent (the Enhancer's chip waits, its charge whole); each menu reports the stop, and a menu with no world, as a client's is, says stopped once told; once the stop ends, the Enhancer fits the chip and the Fabricator's job starts. With the server's check taken out, both tests fail. The screens' side (keys dark, the status line) is not tested headless. Not seen in a client.

- [ ] Open a charged Weapon Enhancer with a pistol and a chip in it, and have an Arc Grenade burst beside it: every key goes dark and the status line reads "Stopped by an EMP." until the stop ends, even if power is piped in meanwhile.
- [ ] The same with a Weapon Fabricator and a job chosen: MAKE goes dark with the same line (with no job chosen the line shows too); a job already under way stands in the screen and goes on when the stop ends. The printer in the world is not told of the stop and may run on in its look meanwhile.

## 2026-12-19: shots never catch fire (unreleased)

Headless: 260 required GameTests in all, four more (`a_lance_through_lava_primes_and_lights_nothing`, `a_slug_through_lava_primes_and_lights_nothing`, `an_arc_disruptor_ball_through_lava_primes_and_lights_nothing`, `an_arc_grenade_through_lava_primes_and_lights_nothing`): each shot is sent through a lava block in its path at TNT, an unlit campfire and an unlit candle; it never catches fire, it ends beside what it was sent at, and all three are left as they were. With the shots able to burn, each test fails. Not seen in a client.

- [ ] Fire a Laser Pistol, a Pulse Repeater Rifle, a Mag Driver, a Longshot Lance and an Arc Disruptor along a lava pool at least seven blocks long (a slug covers six blocks a tick) at TNT, an unlit campfire and a candle standing more than three blocks past the lava's end (lava can set flammable blocks nearer than that alight by itself): nothing is primed or lit, and no shot is drawn burning as it leaves the lava.
- [ ] Throw an Arc Grenade through fire burning on netherrack onto TNT at least four blocks beyond it (fire nearer than that can spread to the TNT by itself): it lands, bursts as ever and primes nothing.
- [ ] A Flame-enchanted bow's arrow still primes the same TNT, as in plain Minecraft.

## 2026-12-19: the Siege Launcher's parts and data (unreleased)

Headless: 268 required GameTests in all, eight more in `LauncherDataGameTests`:
- the class (slots with a warhead in the optic's place, rounds, shoulder, no sprint, steel Engram) and the packet that tells clients of its blast and cell rule;
- the Blast radius by roll and barrel, untouched by the Core's tier and a part's roll, and the drum of four whatever the parts and the tier, while the Range grows with the tier;
- the warheads' Damage and Block damage, the Frag's gain whole, and the ceiling of 40;
- an energy cell and the Extended Cell refused, while the Mag Driver still takes both; a class with both an optic and a warhead refused;
- a warhead in the optic's slot, assembled and taken apart;
- the Rocket Casing's and Blast Powder's crafting recipes; at the Fabricator, the casing in MATERIAL alone, the powder in the second slot alone, TNT in neither, and two rockets made from two of each; the warheads and the Engram;
- a launcher that fires nothing and spends nothing until its rocket exists;
- the PLAN tab offering a launcher the Magazine alone, dropping an Energy Cell when a plan switches to it, and its card showing the Blast radius.

Each fails with its rule taken out. Counts in six older tests follow the new items, and the model and seat checks list the launcher's items, parts and frame as still to be drawn (they fail if one is drawn while still listed). The dev build runs on BSP-Region Guard 0.11.2. Not seen in a client.

Until its rocket, blast, model and icons are built, the Siege Launcher, its Engram, the Blast Rocket, the Rocket Casing, Blast Powder and its five parts show the game's missing-model look, its PLAN tab draws no weapon, its warhead's slot is labelled OPTIC, and it does not fire. The Fabricator lists its Engram only where some mod adds steel; without one its Blast Rocket job is listed but no Rocket Casing can be crafted.

- [ ] The creative tab lists the Siege Launcher's Engram, the Blast Rocket, the Wide Bore, the Long Tube and the Standard, Breacher and Frag Warheads in every metal (no gem); their names and tooltips read right.
- [ ] On a crafting table (with a mod that adds steel): four steel round a copper ingot with a redstone below make two Rocket Casings; a Charged Magnatite ingot and two gunpowder make two Blast Powder; both show in the recipe book once you hold steel or gunpowder, and in JEI.
- [ ] At a Weapon Fabricator: a warhead of any metal costs two ingots; Rocket Casings go in MATERIAL and Blast Powder in the second slot, by hand, by shift-click and by hopper, and two of each make two Blast Rockets; a Blank Engram and eight steel make the Siege Launcher Engram.
- [ ] At a Weapon Assembler with the Siege Launcher Engram: a warhead goes in the slot marked OPTIC, an Iron Sight there gives "An optic is no warhead."; an Energy Cell gives "A siege launcher takes only a cell that holds rounds."; with a Magazine it assembles, and its tooltip reads Blast radius 4.0 at a Normal roll (4.5 with the Wide Bore) and four rounds. At the Weapon Enhancer an Extended Cell does not fit it, and the chip's tooltip reads "Fits any weapon but the Siege Launcher". Loaded with rockets and fired, it does nothing and spends nothing.
- [ ] The PLAN tab with the Siege Launcher Engram opens and draws no weapon, without an error; its CELL row offers the Magazine alone, and its card shows Blast radius under Block damage.
- [ ] JEI shows the new recipes; the other weapons' tooltips are unchanged and show no Blast radius.
- [ ] A client and a server of this build connect (network protocol 9); an older client is turned away.

## 2026-12-19: Shot speed (unreleased)

Headless: 268 required GameTests in all, none more (the change is a language line). Not seen in a client.

- [ ] The Needle Coil's and the Long Tube's tooltips read "Shot speed" (+50 % and +25 %); no weapon's tooltip or PLAN card shows the figure.

## 2026-12-19: the Siege Launcher fires its rocket (unreleased)

Headless: 270 required GameTests in all; `RocketGameTests` (three) replaces the test that the launcher fired nothing:
- four rockets from the drum at a block a tick with their blast's reach, Damage and Range, the shooter's and never alight; a fifth refused, and the reload begun only with Blast Rockets carried;
- a rocket bursting where its Range of 12 ends (on its course though shoved on its way), at a target block's face (which is told of the hit), at a Range Target (which reads nothing) and at a husk (unhurt by its touch);
- a lance, an arrow and a blow each setting a rocket off where it hangs, fire with nobody behind it not, and no blow in its first four ticks.

Each fails with its rule taken out. Not seen in a client. Until WP-13c and WP-13d, a burst has no blast and the rocket is drawn as a lance in its Core's colour; it is not steered yet, and its holder's walk is not slowed yet.

- [ ] With a Siege Launcher and Blast Rockets: right-click fires a rocket that flies straight and visibly slower than a slug, one every second and a half, four before a reload of about three and a half seconds; with no rockets carried the drum stays empty.
- [ ] A rocket ends with a ring of motes on the first block or creature it meets, or in the air after its Range (160 blocks at Tier I); nothing is hurt or broken.
- [ ] Shoot a rocket in flight with a Laser Pistol, hit it with an arrow, or strike it as it passes: it ends there. The shooter's own shots and blows set it off too, but a left-click just as it leaves the launcher does not.
- [ ] Cast a fishing line at a rocket, or fire one through flowing water or past a bed set off in the Nether: it keeps its straight course.
- [ ] Fire one at a Range Target: the target reads nothing and gives no signal.
- [ ] Fired through lava, a rocket is not drawn burning and lights nothing where it lands.


## 2026-12-19: the Siege Launcher's rocket is guided, and its holder slowed (unreleased)

Headless: 275 required GameTests in all; `SteeringGameTests` (five):
- the turn itself (a way within 4° taken exactly; at right angles and straight back, 4° with the speed kept); a rocket fired with the trigger held and the aim turned at right angles to it turning a full 4° on its first tick, never more than 4° a tick, its speed kept, and bursting on the wall the aim was turned to;
- a rocket let go flying straight on, its course unchanged after the let-go though the aim turns away and the trigger is pressed again, and bursting on the wall straight ahead;
- the point under the aim: on a husk's side at eye height (not at its feet), on a stone's face, past a husk the shooter stands inside, or the end of the reach with nothing in it;
- a quick let-go and second press between two of a rocket's ticks: the first rocket is let go and keeps its course, the second follows the aim;
- the holder's speed: their own empty-handed or with anything else, seven tenths with the launcher in either hand, half while guiding a rocket, seven tenths again once let go, their own once it is put away; and no sprint with it (the class's no-sprint rule, tested before).

Each fails with its rule taken out. Untested headless: the walk set on each player tick (the tests set it directly), the view, and ground not yet loaded under the aim. Not seen in a client. Until WP-13c and WP-13d the burst has no blast and the rocket is drawn as a lance.

- [ ] Fire a Siege Launcher and keep the use button held: the rocket follows the crosshair round in a wide curve (nearly a right angle in a second) and hits the block or creature under it when it has room to turn; one aimed close beside it circles.
- [ ] Let go while it flies, then look away and press again: it flies straight on and is not taken back.
- [ ] Walk with the launcher in hand: slower than with a pistol, and sprinting does not start; with the launcher in the off hand the same. The view does not narrow as it does under Slowness, nor widen, at FOV Effects 100 %, 50 % and 0 %.
- [ ] While guiding a rocket, walk: slower still (half the usual walk); once the rocket has burst or the button is let go, back to the launcher's walk. Watch for no rubber-banding at either change.
- [ ] Stand inside a tall mob or an armour stand and guide: the rocket goes on to what lies beyond, not back to the shooter.
- [ ] Guide a rocket towards ground far off at the edge of the view distance: it flies on there; nothing stutters while it is guided.
- [ ] In single player, the same: the walk and the steering behave as on a server.

## 2026-12-19: the Siege Launcher's blast (unreleased)

Headless: 282 required GameTests in all when this section was written; `BlastGameTests` (seven, eight after the audit below):
- the hit's fall from whole within a block to a quarter at the edge, and the throw's from 3.5 to 1 blocks; pigs whole at the burst, five eighths three blocks off and untouched past the edge, the shooter taking half of their share, each thrown away from the burst; dealt as the shooter's blast, an explosion to every rule that asks, with the blast's own death line; an armour stand standing where its shooter may not break blocks;
- a pig on stone thrown by the blast coming to rest within half a block of the distance asked;
- a blast into obsidian cracking its nearest 128 blocks only, bedrock among them taking none of the 128; a full store of block damage dropping its oldest eighth for a new hit, and emptied when the server stops;
- a crowd of more creatures than the most nearer the burst than a player, and the player hurt all the same;
- with the server's `blockDamage` switch off nothing broken or cracked and a Range Target reading no Block damage; an armour stand broken where its shooter may break blocks; then stone, cobblestone, planks and TNT broken and dropped (stone as cobblestone, merged into one stack, the TNT not set off), a waterlogged slab broken leaving its water, a stone another mod refuses standing, obsidian cracked by its share, a full chest cracked to its last crack and still full (the next hit that may break it does), bedrock and a stone past the edge standing;
- a blast with nobody behind it hurting a husk as a plain explosion, no pig and no player, and breaking or cracking nothing;
- a blast stopped where it goes off doing nothing and heard by nothing, and a block, a creature and a Range Target another mod takes out of it spared and unread while the ones beside them are not; the blast heard as an explosion;
- a rocket setting its blast off where it bursts, as its shooter's, breaking the stone it met, and a Range Target in reach reading the hit it deals there.

Each fails with its rule taken out. The rocket tests of 13b1 use rockets with no blast or shooters in adventure mode, and the steering tests' shooters are in adventure mode. Untested headless: a player another player's blast spares where Region Guard's PvP says no (with no second region in the test, only the shooterless case is tried), the burst at the edge of running ground, spawn protection. Not seen in a client; BSP-Core's real Fortify and Region Guard's real `other-explosion` are stood in for by a test's own explosion listener. Until WP-13d and WP-13e the blast shows only a ring of motes and makes no sound.

- [ ] Fire at a stone and planks hut: a hole of about the Blast radius (4 blocks at a Normal roll), every broken block dropped as items in a few stacks; a chest inside it stands, cracked, with everything still in it, and a pickaxe or a slug then breaks it at once.
- [ ] An obsidian wall in the blast cracks; a second rocket within ten seconds cracks it further.
- [ ] On a server with PvP on, stand within the blast of your own rocket: you take half of what a bystander would, and are thrown away from it about as far as a pig beside you (with PvP off you take nothing, as from any of your own shots).
- [ ] An armour stand in the blast is broken where you may build, and stands in someone else's region.
- [ ] Fire a rocket at a radius-8 roll into solid stone underground, then into an obsidian wall: the server keeps up, and the cracks of a block a slug cracked before vanish when the blast breaks it.
- [ ] A friend in a region with PvP off is neither hurt nor thrown; a pig beside them is.
- [ ] In a region with `other-explosion` denied, a rocket bursting inside does nothing at all; one bursting outside spares the region's blocks and creatures.
- [ ] Near a fortified Shatter Totem, some blocks in the blast stand; the totem is never touched.
- [ ] TNT in the blast drops as an item and is not lit.
- [ ] Die to a blast: "<you> was blown up by <shooter>'s Siege Launcher". Log out with a rocket in flight: its blast hurts only hostile creatures and breaks nothing.
- [ ] A Range Target near the blast reads the hit at its distance and the Block damage.
- [ ] Fire into a big mob farm: the server does not stall.

## 2026-12-19: the Siege Launcher's look (unreleased)

Headless: 286 required GameTests in all; `LauncherLookGameTests` (four):
- a model for each of the nine barrel shapes and warheads, each with the copy the shoulder layer draws for a player, every element inside a model's room and every tint one the item colours;
- the model picked by the barrel and warhead fitted (an ordinary barrel, the Wide Bore, the Long Tube; Standard, Breacher, Frag);
- the drum's pips, chamber caps and lights, and the rocket in the mouth following the rockets loaded (two in: two lit; none: the rocket dark, its gold too), the Frag's ember, the warhead's metal on the optic's tint, the strakes bright only while the trigger is held, and no other weapon working out these tints;
- its fit on the shoulder and across the back known (upright across the back, mirrored on the left shoulder), its length under the dome the pistol's, the first-person transform bringing the saddle's underside to where the Mag Driver's sits in the right hand and a little further out in the left, and no element of any of the nine models on the crosshair in first person in either hand (the nearest at least two degrees off it, any part ahead of the eye counted); the overrides in the order that keeps a player's launcher out of the hand, rising within each group.

Each fails with its rule taken out, but the first-person placement check works the placement out the generator's way, so it catches a model and fit that disagree, not a wrong sum. Not seen in a client: none of the looks below has been seen in game. The rocket and the blast are still drawn as a lance and a ring of motes until WP-13d2; the launcher's icon in a slot is its model (its icons come with WP-13f).

- [ ] Hold a Siege Launcher in third person (F5): the tube over the right shoulder, clear of the head, the drum behind the shoulder on the outer side, the guide box by the head, the breech lamps on the outer side ahead of the drum, pointing where you look, up and down too; turn the head well to each side and watch how far the jacket and guide box go into the head. In the off hand (or as a left-handed player), over the left shoulder mirrored: the drum still outboard, nothing inside out.
- [ ] First person: the tube from the right edge of the screen, the guide box's reticle facing you just right of the crosshair, the crosshair itself clear, with each barrel; in the off hand from the left edge, clear too; turn and look up and down, and walk, sprint-key and jump.
- [ ] Guide a rocket out to 100 blocks: it stays drawn all the way.
- [ ] Put it in another hotbar slot: it hangs upright across the back, its underside (saddle, grip, stock) on the back and its top away, muzzle up over the right shoulder, the exhaust just above the feet; nothing pokes through the body, the arms or the ground; crouch too.
- [ ] Fire the four rockets one by one: one pip and one chamber goes dark each time, and the rocket in the mouth, its gold too, goes dark with the last; reload and they light again.
- [ ] Keep the trigger held after a shot: the four strakes brighten, and dim again on letting go; another player sees them too.
- [ ] Fit a Wide Bore, then a Long Tube: the tube is wider with a flared mouth, then longer; fit each warhead: the rocket in the mouth changes shape and takes the warhead's metal; change the Cell's metal: the rocket's body and the drum change colour.
- [ ] Fit chips: the breech lamps on the jacket's outer side light in their colours.
- [ ] Look at it in a slot, on the ground, in an item frame and under the Weapon Assembler's dome: whole, about the pistol's length.
- [ ] Watch for the frame rate with several players holding launchers.

## 2026-12-19: the Siege Launcher after its audit (unreleased)

Headless: 288 required GameTests in all. Added or widened, each failing with its fix taken out:
- `RocketGameTests`: a rocket another mod stops at a block ends there, unburst, and goes no further; a rocket is never saved; once its shooter has gone its blast is nobody's;
- `BlastGameTests`: a crowd of more creatures than the most, all nearer the burst than a player, and the player hurt all the same; a waterlogged slab leaving its water, a refused break standing, a Range Target reading no Block damage with the switch off; the store dropping its oldest eighth and emptied when the server stops; the blast heard as an explosion;
- `SteeringGameTests`: no sprint with the launcher in the off hand;
- `LauncherLookGameTests`: the left hand's first-person place, both hands clear of the crosshair, the overrides rising within each group, the fit upright and mirrored on the left.

Any shot a mod stops where it meets something (as BSP-Core does at frozen ground) ends there; one a mod lets pass goes on. Not seen in a client.

- [ ] Fire a lance and a rocket at a structure BSP-Core holds frozen: each ends at it; the rocket does not burst.
- [ ] Fire a rocket at a wall beside a sculk sensor: the sensor fires.

## 2026-12-20: the Blast Rocket in flight and the guide beam (unreleased)

Headless: 289 required GameTests in all; `RocketGameTests` adds one: a fired rocket carrying its launcher's look (the Cell's metal, the Warhead's metal, which warhead), its blast's reach, its Range and its shooter to a client through its spawn data, and its three flight models tinted for body and warhead; it fails without the look given at firing, and without the shooter in the spawn data. `SteeringGameTests`' let-go test also checks that the rocket tells its shooter's client it is guided, and then that it is not. The model, the ember and smoke, and the beam are drawn by the client only and are not seen headless. Until WP-13d2b the blast shows only a ring of motes.

- [ ] Fire a rocket: a finned rocket nearly a block long flies out, its body in the Cell's metal, its warhead in the Warhead's and of its shape; an ember glows at its tail (never ahead of its nose) and it leaves ember sparks and grey smoke.
- [ ] Guide it in a curve: it turns along its course, nose first, and its trail curves with it.
- [ ] While guiding, a thin teal beam runs from beside your eye to what you aim at, with a dot there; let go and it is gone. A second player beside you sees the rocket but no beam and no dot.
- [ ] Fire, let go, press again while the first rocket still flies: no beam for that rocket.
- [ ] Watch a rocket fly out to 100 blocks: drawn all the way; its trail shows within 32 blocks of you, not beyond.
- [ ] Fire, then double-tap the use button quickly: the beam goes when the server lets the rocket go, and the second rocket's beam shows only while it is guided.

## 2026-12-20: the Siege Launcher's blast, seen (unreleased)

Headless: 290 required GameTests in all; `BlastGameTests` adds one: the look's packet keeping its reach and warhead within bounds, and of three rockets (one whose blast goes off, one whose blast is stopped where it goes off, one with no blast) only the first sending its look, once though its blast sets it off again, a tenth of a block back off the face it met, with its reach and warhead; `PulseGameTests` expects protocol 10. It fails without the look sent, with it sent for a stopped blast, without the bounds, and without the once. Only the hook is tried: the packet's delivery to players within 128 blocks needs a client. Everything the look draws is the client's and is not seen headless.

- [ ] Fire at a wall from each side (north, south, east, west): a flash and gold and white cubes burst out about as far as the Blast radius, smoke rolls up, bits of the ground fly up and out, and a gold ring on the ground in front of the wall at the radius fades in about a second and a half; broken blocks pop out as items. With Particles on Decreased, about half as much; on Minimal, a tenth, and the flash.
- [ ] Watch a friend's blast from 60 blocks and from 120 (with a view distance of 8 chunks or more): you see it; from 140 you do not. Beyond your view distance its ring may hang in the air.
- [ ] Fire with a Frag (more sparks) and a Breacher (more debris), and at an S roll (a ring of 8).
- [ ] A blast over a drop: the ring lies on the ground below, or at the burst's height if there is no ground within its radius.
- [ ] Fire into a region that forbids mod explosions: only a small ring of motes.
- [ ] A client on protocol 9 (an older build) cannot join a server on 10, nor the other way round.

## 2026-12-20: the Siege Launcher's sounds (unreleased)

Headless: 293 required GameTests in all; `LauncherSoundGameTests` (three): the thump heard to 48 blocks, the whistle within 32 and the boom to 96 (fixed ranges); a shot thumping at the shooter and not making the laser's sound, and its blast booming where it burst; a reload clicking and clunking four times with a full drum's worth carried and twice with two, the drum taking two. Each fails with its rule taken out. The whistle is played by the client and is not heard headless; how far a client hears each comes from `sounds.json`.

- [ ] Fire: a deep thump, with the subtitle "Siege Launcher thumps"; a friend 40 blocks off hears it, one 60 off does not.
- [ ] The rocket whistles as it flies, rising in pitch, and the whistle follows it as it turns; it stops as the rocket bursts; heard within about 32 blocks.
- [ ] The burst booms ("Blast booms"), heard clearly at 60 blocks and faintly at 90.
- [ ] Empty the drum with rockets carried: four click-and-clunks over the reload (about three and a half seconds); with only two rockets carried, two.
- [ ] Every one of these with subtitles on shows its line (the whistle's only for a rocket that first appears within 32 blocks, at its launch point).
- [ ] With the Players volume at 0, fire many rockets: the game stays smooth (no whistle lingers).

## 2026-12-20: the Siege Launcher's icons, WARHEAD slot and texts (unreleased)

Headless: 296 required GameTests in all; `LauncherTextsGameTests` (three): the Assembler's optic slot named WARHEAD for the launcher's class and OPTIC for any other or none, the class on the bench taken from the Engram or else from the weapon in the output; the launcher's tooltip line, and none on a weapon with no blast; the five parts' icons tinted by their metal and the rocket, casing, powder and Engram in fixed colours. The checks that every item has a model and every part a shape on the PLAN tab now hold for the launcher's nine items, its five parts and its frame, with nothing left waiting for a look. Each fails with its rule taken out. The icons themselves are the confirmed page's voxels, compared one by one when they were made; how they look is below.

- [ ] In the creative tab and JEI: the Wide Bore, Long Tube, Standard, Breacher and Frag Warheads, Blast Rocket, Rocket Casing, Blast Powder and Siege Launcher Engram each show their picture, none the purple and black cube.
- [ ] A Wide Bore or warhead of copper, iron, steel and netherite: the tube or head takes the metal's colour; the gold, teal and ember stay as they are.
- [ ] Each of the nine fills its slot about as much as the other parts and rounds do; none is cut off or tiny.
- [ ] Each in the hand (first and third person) and dropped on the ground looks as on the confirmed page (the rocket, casing and heap lie along their length, as drawn there) and is not huge.
- [ ] The Blast Powder's sparks and the Frag Warhead's ember ring glow in the dark.
- [ ] Weapon Assembler, BUILD tab: with no Engram the slot above the rail reads OPTIC; put a Siege Launcher Engram in and it reads WARHEAD, the whole word; take it out and it reads OPTIC again. A finished Siege Launcher in the output with no Engram: WARHEAD.
- [ ] PLAN tab with the Siege Launcher: the WARHEAD tab lists the three warheads with their pictures; BARREL shows the Wide Bore and Long Tube with theirs, beside the ordinary barrels that fit any class.
- [ ] Hover a Siege Launcher: the line about its rocket, above its stats.
- [ ] JEI, the Siege Launcher or its Engram, the information page: it reads whole and nothing on it is wrong in play.

## 2026-12-20: an audit of the Siege Launcher line (unreleased)

Headless: 297 required GameTests in all. Added: the launcher's whole sheet and its heat and wear a shot; the blast's damage being an explosion that also hurts a creature hit a moment before; a fired rocket carrying the launcher's Block damage to its blast (and its Range exactly); no boom for a blast stopped where it goes off or a rocket with no blast; a launcher's tints filled all at once matching them one at a time, and its parts' own places under the dome, back to front and inside it. Each fails with its rule taken out. Server rules no headless test covers: a block a datapack makes `shot_proof` inside the blast (only bedrock is tried), the fishing hook passing a rocket by, steering let go when the shooter dies, leaves or changes world, Blast Protection and knockback resistance shortening the throw, spectators left out of the blast, the half speed ending when the rocket bursts with the trigger still held.

- [ ] A Siege Launcher on the left shoulder (off hand, or a left-handed player): shaded like the one on the right, faces away from the light darker, not flat and bright.
- [ ] Assemble and take apart a Siege Launcher: its parts fly to and from places along the whole tube (warhead at the mouth, the drum and stock behind), not bunched in the middle; the same in the hologram.
- [ ] A friend's blast 60 and 120 blocks away: smoke rolls up with the cubes; on Decreased particles about half of it, on Minimal a little.
- [ ] Six or more Siege Launchers in view (a chest, a hotbar, other players): the frame rate holds and every drum shows its rockets.

D596 (answered after the audit): a rocket a mod stops bursts there. Headless: 298 required GameTests in all; `RocketGameTests` stops a rocket at a block and at a creature, the stopping mod also taking it out of the world as Region Guard does: each bursts where it met the thing, the blast hurts what is near where nothing forbids it, and where a mod forbids explosions the blast is stopped too. Both fail without it. A rocket stopped and taken away whose blast is stopped shows its ring of motes, sent by place; not seen in a client.

- [ ] With BSP-Region Guard, in a region where you may not build and PvP is on: hang a painting on a wall and a friend behind it; fire a rocket at the painting. It bursts at the painting and the friend is hurt through the wall; the painting and the wall stay.

## 2026-12-20: a weapon's moves told to clients (WP-14a, unreleased)

Headless: 302 required GameTests in all; `MotionGameTests` (four): a shot told once to its holder and those who see them, with the hand that holds it (main, off, or neither), and a refused shot told to nobody; a reload told once as it begins, with its length (the weapon's Recharge), and none with no rounds carried; an overheat lock told after its shot, with its length; the packet bringing a hand, move or length out of bounds within them, and the protocol 11. Each fails with its rule taken out. Who receives a move (the holder and the players tracking them) is not seen headless: the tests note what is sent, not to whom. Nothing is drawn from the moves yet (14b), so there is nothing new to see in a client.

- [ ] A client and a server of this build connect (network protocol 11); a client of the build before is turned away.

## 2026-12-20: the weapon in first person moves (WP-14b, unreleased)

Headless: 306 required GameTests in all; `MotionCurveGameTests` (four): the kick up in three hundredths of a second and settled by 0.15 s, slower at a slower pace, mostly a push back with a small rise; the reload dip eased in, held for the reload's length and eased out, nothing outside it; the locked glow pulsing between teal and red and the sway under half a degree, the setting on by default; every class's own bore (from `first_person.json`, written by the generator) turned to meet the crosshair's point in either hand from 8 to 128 blocks, its display placed as the game places it, the turn a few degrees at most; and the Siege Launcher's crosshair clearance (two degrees) now checked with that turn too, at the 16 blocks a shoulder weapon aims no nearer than. Each fails with its rule taken out. Nothing of how it looks in the hand runs headless, nor the distance to the block under the crosshair, which only a client measures.

- [ ] Hold each weapon in first person: it sits where it did, its barrel pointing at the crosshair (look at a far hill, then at a wall 10 blocks off: it turns a little to meet each).
- [ ] Fire the pistol: it jolts straight back towards you with a slight rise, and settles at once; the rifle on automatic kicks each shot, never drifting off.
- [ ] Fire the Mag Driver and the Siege Launcher, and reload them: their own kick and dip are checked under WP-14c below; the tube never comes into the middle of the view.
- [ ] With the rifle on automatic, hold the trigger: each shot kicks and the weapon never snaps forward between shots.
- [ ] A trident's riptide with a weapon in the other hand: the game's own spin pose.
- [ ] Empty a Magazine with rounds carried: the weapon dips, rolls inward and drops while it reloads, holds there, and comes back as it is ready; switch to another weapon mid-reload: the new one does not dip.
- [ ] Overheat the pistol: its glow pulses red and it trembles until it unlocks.
- [ ] Stand still: a slow, small sway. Swing at something: the game's own swing still plays. Switch weapons: the usual lowering and raising.
- [ ] Set `weaponMotion = false` in the client config: no sway, no kick; the reload dip and the overheat still show.
- [ ] Hold a weapon in the off hand, or play left-handed: the same moves, mirrored.

## 2026-12-20: each weapon moves with its own weight (WP-14c, unreleased)

Headless: 314 required GameTests in all; `MotionFigureGameTests` (seven): each class's kick and pace, and a class with none moves as the pistol; the kick a fifth larger on the rifle and twice on the Mag Driver and the launcher, none with the setting off; every move of the launcher three times as slow (kick, reload ease, sway, tremble, the red pulse, the drum's snap); a shoulder weapon dipping as far as a held one about its own middle and rolling a fifth as far, a held one turning about the hand; the drum resting a quarter turn a rocket spent, the next rocket always at the same place, snapping the short way round, and only for a shot or a reload's end just seen on a launcher drawn a moment before; each weapon's own locked glow at its class's pace; a shoulder weapon turning about its model's middle. `LauncherLookGameTests`: the launcher drawn by code from nine bodies and three drums, the pips on the body; the drum turning about its own ring's middle and sharing no room with the body at any quarter turn; and the two-degree crosshair clearance now checked on body and drum (turned in eighths) through the kick, the full reload and both, with the sway and the tremble at their furthest, in either hand. Each fails with its rule taken out. Nothing of how it looks in a client runs headless: the renderer, the snap's timing on screen and the drawing on the shoulder are untested in game.

- [ ] Fire the pistol, then the rifle: the rifle kicks a little harder and settles a little slower.
- [ ] Fire the Mag Driver and the Siege Launcher: a heavy shove back, about twice the pistol's, settling slowly (the launcher's takes almost half a second).
- [ ] Reload each weapon with rounds carried: the Lance and the Arc Disruptor ease in more slowly than the pistol; the Mag Driver and the Siege Launcher dip their muzzles well down, turning about their middle (the tube's back rising behind you), leaning in only a little, and never cross the middle of the view.
- [ ] Overheat the rifle and then the Mag Driver: the heavier weapon's glow pulses and trembles more slowly.
- [ ] Stand still with each: the heavy weapons sway more slowly.
- [ ] Fire the Siege Launcher: with each shot its drum snaps a quarter turn round, the loaded chambers' caps moving on and a dark one coming round; the four pips beside it go out one a shot and do not turn.
- [ ] Watch another player fire a launcher on their shoulder (or yourself in third person, F5): the drum snaps round there too.
- [ ] Look at a launcher in the hotbar, on the ground, in an item frame and across a player's back: the drum shows turned as far as its rockets spent, a full one as before; its icon is otherwise unchanged.
- [ ] Hold a launcher in each hand, fire one: only its drum turns. Switch between two launchers with different rockets left: the drum is simply there, without a snap.
- [ ] Put the launcher on the Weapon Assembler and the Weapon Enhancer: it shows whole, drum included.

## 2026-12-20: a weapon as others see it (WP-14d, unreleased)

Headless: 320 required GameTests in all; `MotionThirdPersonGameTests` (six): one arm for the pistol, both for the rifle, the Lance and the Arc Disruptor, only for a player, and none for a Mag Driver or Siege Launcher with no build; a raised arm pointing where the head looks at any pitch and turn, the holding arm a touch inward and the steadying one well inward, lifted and pushed back by a shot and lowered by a reload; every held class's own third-person display, with the quarter turn at the wrist, lying along the raised arm in either hand, muzzle along it and top up, rolling inward as it reloads; three fifths of the kick and the dip seen, the roll whole; a shoulder weapon pushed back and lifted about where it rests; the hand on a shoulder weapon's grip, pitched and turned with the head; the weapon laid along an arm only while that arm is still where the pose raised it this frame. Each fails with its rule taken out. Nothing of it is drawn headless: the arm poses, the in-hand turn (a client mixin), each hand's kick kept apart, the shot without a swing and the shoulder kick are untested in game.

- [ ] Watch another player (or yourself in third person, F5) hold the Laser Pistol: one arm raised straight out where they look, the pistol along it, muzzle ahead, top up; look up and down: the arm follows.
- [ ] The same with the rifle, the Lance and the Arc Disruptor: both arms raised, the other hand reaching in to the weapon; the weapon sits in the hand, not floating off it.
- [ ] Fire each: the arms jolt up and back a little with each shot, the rifle on automatic shot after shot; the heavy weapons' kicks settle more slowly.
- [ ] Reload each with rounds carried: the arms lower and the weapon rolls its top inward, then rises as the reload ends.
- [ ] Hold the Mag Driver and the Siege Launcher, in the main hand and in the off hand: the weapon on that shoulder, the hand on its side reaching forward and down to its grip, turning with the head; the other arm free. Fire: the weapon jolts back and its muzzle lifts on the shoulder; reload: it dips.
- [ ] Hold a pistol in each hand: both arms raised, each with its own pistol; fire them in turn: each arm kicks only with its own shots.
- [ ] Fire the pistol, the Arc Disruptor and the Mag Driver, in first person and as others see you: no punching swing with the shot, only the kick.
- [ ] Hold a rifle in the off hand and eat or drink with the main hand: the rifle's arm hangs as the game has it and the rifle points as before, not at the ground; swim or crawl holding a pistol: the weapon is not turned across the arm.
- [ ] In first person with the main hand empty and a rifle in the off hand: your bare arm is drawn as always, not twisted, and does not kick.
- [ ] A zombie or skeleton holding a weapon, and an armour stand: as before (only players aim).
- [ ] Swing at something while aiming: the game's own swing still plays; crouch, swim and ride: nothing breaks.
- [ ] Set `weaponMotion = false`: your own first-person kick and sway stop; others' kicks still show.

## 2026-12-20: a hit at both ends (WP-14e, unreleased)

Headless: 324 required GameTests in all; `HitMarkGameTests` (four): the marker's fade (full at the hit, gone at three tenths of a second), its ticks clear of the crosshair, eight sparks (four at decreased particles, one at minimal) that come to rest their reach away within their third of a second, always flying back against the shot; the two messages read back whole and kept within bounds, protocol 12; a shooter marked once for a hit on any number of others, never for a hit on themselves alone, nor for a shooter who is no player, a machine's stand-in player or one lying dead; the sparks sent on their own to a shooter beyond 32 blocks, never to a machine's player; and in flight: a lance, an Arc Disruptor's ball and a Siege Launcher's rocket that land each mark their shooter once in their own colour (the rocket's blast once for the two it hurt), while a lance on a wall, a pig's lance, a hit refused by an invulnerable target, shots a mod stopped and the lance of a shooter who has died and come back mark nobody; a lance sparks on the target's own side where it went in, on the wall's face and where a mod stopped it, and the ball (stopped by a mod too) and the rocket throw no sparks. Each fails with its rule taken out. Nothing of it is drawn headless: the marker and the sparks are untested in game.

- [ ] Shoot a zombie with the Laser Pistol: four short ticks flash round the crosshair in the shot's colour and fade quickly; eight sparks of that colour fly back off the zombie where the lance went in. Shoot a block: sparks, no marker.
- [ ] Change the Core's tier: the marker and the sparks change colour with the shot.
- [ ] The rifle on automatic: the marker flashes with each hit; a Longshot Lance slug passing through two zombies: sparks at each, the marker for each hit.
- [ ] The Arc Disruptor's ball bursting on a crowd, and the Siege Launcher's blast: one marker, no sparks (the burst and the blast are their look).
- [ ] Look through the scope and hit: the marker shows in the scope's view, its ticks evenly round the aim dot; hit something more than 32 blocks off: you still see the sparks there.
- [ ] Shoot a player where PvP is off: no marker, no sparks, no ring of motes (D616); a player in creative: sparks, no marker. Throw an Arc Grenade into mobs: no marker (D615).
- [ ] Watch another player shoot: you see the sparks where their shots strike (within 32 blocks), never their marker.
- [ ] Sparks on a floor shot at a shallow angle, and on a wall: they fly back the way the shot came, in the shot's own colour (a few on a floor shot very low may lie on the floor).
- [ ] F5 to third person, F1 to hide the interface: no marker. Particles decreased and minimal: fewer sparks.
- [ ] Set `weaponMotion = false`: the marker and the sparks still show.

## 2026-12-20: an audit of the weapon motion line (WP-14f, unreleased)

Headless: 326 required GameTests in all. Added:
- the reload's length carried by the weapon and read back as the dip (begun, halfway, over), gone as the reload settles;
- an empty energy cell with rounds carried begins no reload and tells nothing;
- the moves sent to the holder and everyone who can see them;
- the sway under half a degree, seen, a figure-eight, and still with the setting off;
- an arm raised this frame keeps its weapon laid along it through a swing or a crouch, but not swimming;
- the crouch taken back out of the aim;
- a zombie and an armour stand never aim; a built Mag Driver is gripped on the shoulder;
- a lance refused at a player shows nothing (D616), a grenade's burst marks nobody (D615), and a lance whose shooter has gone to another world marks nobody;
- the Mag Driver kept two degrees off the crosshair through its moves, as the launcher is.

Each fails with its rule taken out. Untested headless (client only):
- the animation clock;
- no drop out of view on a click (a third, client-only mixin);
- the own bare arm told by the game's arm event;
- the marker's centre as the scope opens;
- the aim's look along the crosshair done only with a weapon in hand;
- a launcher on a display entity;
- the warning for a replaced item drawing.

- [ ] Fire the Laser Pistol a few times, and click with an empty magazine: the pistol stays in view and kicks; it never drops out of sight and rises again.
- [ ] On a lagging server (or a heavy farm), fire and reload: each kick plays once; the launcher's drum snaps once a shot, never back and round again.
- [ ] Two pistols, both emptied a moment apart: each dips and rises with its own reload.
- [ ] Watch a player begin a reload, then walk away and back, or join while they reload: their weapon is still dipped until its reload ends. Change worlds mid-reload: your own dip carries on.
- [ ] Sneak while aiming (F5 or another player): the arms still point where the head looks; the hand stays on a Mag Driver's grip.
- [ ] Punch or mine while holding a pistol (F5): the weapon swings with the arm, never flicking to point at the sky.
- [ ] In first person, open the inventory holding a rifle or a Mag Driver: the figure aims or grips as others see it.
- [ ] Sleep and glide with a rifle: it is simply held, the arms not raised.
- [ ] Open the scope and hit at once: the marker is centred on the crosshair, then on the aim dot.
- [ ] An item display entity showing a launcher as held in a hand: its drum does not follow yours.

## 2026-12-20: taking apart a used weapon, the slot (WP-15a, unreleased)

Headless: 330 required GameTests in all; `TakeApartGameTests` (four), and the Assembler's audit test turned round:
- the WEAPON slot takes a weapon put in by hand or shift-clicked, nothing else, one at a time;
- no item handler on any side of the machine;
- a weapon put in by hand is taken apart by the machine;
- held back while overheat-locked or reloading, and taken apart once it settles;
- a lock stamped by a clock far ahead holds it back no longer than its own lock;
- a used weapon (heat, a last shot, wear) with nothing pending is taken apart;
- the machine refuses a locked weapon by the world's clock, its arms still, and takes apart one whose lock ended a tick ago;
- a weapon put in with a lock stamped by a clock far ahead has it brought back to its own length as it goes in.

Each fails with its rule taken out. Untested headless: the screen's status line and the key lighting as the weapon settles.

- [ ] Put a used weapon from your inventory in the Assembler's WEAPON slot, by hand and by shift-click: it goes in; a Core or a part does not go there.
- [ ] With a catalyst in the roll slot, TAKE APART: the arms work, the Core and parts come back, loaded rounds drop out; the roll is lost.
- [ ] Fire a weapon until it overheats and put it in at once: the status line says it is overheated and TAKE APART stays grey; as it cools the key lights by itself.
- [ ] Empty a magazine weapon with rounds carried so it starts reloading, put it in: the status line says it is reloading, until the reload ends.
- [ ] A hopper or pipe against the machine takes nothing out of the WEAPON slot and puts nothing in.
- [ ] With a barrel left in its slot, or no catalyst, put a weapon in: the status line says why TAKE APART is grey.
- [ ] A weapon that overheated on another server (InventorySync) and was never fired here: in the WEAPON slot it is held back no longer than its own lock, then the key lights.

## 2026-12-20: taking apart a used weapon, what comes back (WP-15b, unreleased)

Headless: 337 required GameTests in all; seven more in `TakeApartGameTests`:
- each part comes back carrying the weapon's wear, rounded up, and the Core carries none;
- a weapon built again from them is as worn or more, round after round with a fresh roll each time, never mended;
- a weapon that no longer fires gives worn-out parts, and one built from them does not fire;
- a whole weapon gives parts with no wear, which stack with whole parts out of another weapon, not with ones made at the Fabricator, and one built from them is whole; a part's wear out of range is brought back into it;
- a weapon built from parts of different wear is as worn as the most worn;
- a pistol built from unused parts leaves full; drained, taken apart and built again, it leaves empty, and one part out of a weapon is enough;
- the machine drops each fitted chip on top of it with its own roll and points, and nothing else from an energy weapon; a spent chip does not come back, and none comes back with more points than its augment's data gives;
- enchantments are lost, on the parts and on a weapon built from them;
- a weapon's wear is its share of life used, rounded up, at every point of a pistol's durability, and a weapon built from it is as worn;
- the Enhancer's UPGRADE keeps a weapon's share of wear as the durability rises, and cycling Cores (take apart, build with a Tier I Core, upgrade with the Tier V one) three times over never mends it; a lower durability keeps the share too, and a whole weapon stays whole.

Each fails with its rule taken out. Untested headless: nothing shows a part's wear yet (its tooltip line comes with WP-15e).

- [ ] Fire a weapon until it is about half worn and take it apart: build it again from the same parts; its durability bar stands where it stood, or a sliver lower.
- [ ] Take apart a weapon with two chips fitted: both drop out on top of the machine, with the points they had.
- [ ] Take apart a charged energy weapon and build it again: it leaves empty and needs charging.
- [ ] Take apart two unused weapons of the same parts: their parts stack with each other, not with ones made at the Fabricator.
- [ ] Upgrade a half-worn weapon's Core at the Enhancer: its durability bar stays at half, the number of points left rises.

## 2026-12-20: EXTRACT at the Weapon Enhancer (WP-15c, unreleased)

Headless: 342 required GameTests in all; `ExtractGameTests` (five), and the stopped Enhancer refusing EXTRACT too:
- EXTRACT takes the chosen enchantment into an Enchanted Book of it at its level in BOOK, for 400 FE;
- the rest stay on the weapon in order, and its wear, charge, chips (no point worn), roll and every other tag are as they were;
- a filled book waits to be taken out; then the next is taken, and with only a curse left nothing is;
- the weapon's list is edited in place: every entry of the chosen enchantment leaves, the book taking the level the weapon used, and an entry of an enchantment the game no longer knows stays; the last one taken, no list is left;
- refused, changing nothing: no weapon, no Book, paper, two Books, nothing chosen, an enchantment it does not hold, an id naming nothing, a curse, too little charge (naming 400 FE);
- BOOK takes a plain Book and nothing else, an Enchanted Book included, and no other slot takes one; a shift-clicked stack puts one in and keeps the rest, and the machine's store takes one of five; no item handler on any side; a broken machine drops the Book;
- a machine saved with four slots loads into five, keeping what it held;
- the action packet carries the enchantment by its id (protocol 13); the machine runs it, the ring runs, a second EXTRACT while the ring is at work is refused, and after it runs.

Each fails with its rule taken out. Untested headless: the screen (BOOK and its wire, the rows, the curse's lock, the key and the status lines); the ledge and the work's look come with WP-15d.

- [ ] Put a weapon with Unbreaking III, Mending and Curse of Vanishing in the Enhancer: three rows under ENCHANTMENTS, the curse red with a lock.
- [ ] Click Unbreaking: it is framed teal, the status line says to put a Book in BOOK; put one in: the wire to BOOK lights violet, EXTRACT lights and the line names 400 FE.
- [ ] Press EXTRACT: the ring runs, the line says it is taking Unbreaking III, then that it is in the book; BOOK holds an Enchanted Book of Unbreaking III; the weapon's row is gone.
- [ ] Click the curse (listed last): the line says a curse cannot be taken off, in red, and nothing is chosen; it clears when a slot changes.
- [ ] With a Book in BOOK and nothing chosen, put a Core in CORE: the line gives UPGRADE's cost; take the Core out: it asks you to choose an enchantment.
- [ ] Shift-click a stack of Books: one goes in BOOK. With the Enchanted Book still in BOOK, EXTRACT stays grey and the line says to take it out first.
- [ ] Drain the machine below 400 FE: EXTRACT stays grey and the line says it needs 400 FE.
- [ ] Put the Enchanted Book on another weapon at an anvil: it takes it.

## 2026-12-20: the ledge and the look of EXTRACT (WP-15d, unreleased)

Headless: 345 required GameTests in all; `LedgeGameTests` (three):
- the ledge folds out in a third of a second and away the same, from where it was if turned back half way; 90 degrees hanging down the front to level, eased;
- the book lies on it once nearly level: on the tray, inside the rims, not past its front; the ledge hangs clear of the ground folded;
- each of the fourteen motes leaves the weapon's middle wide, stays between the weapon and the book, and ends in the middle of the book, only inside its own window; half way through all are in the air;
- the chime sounds at the book four fifths through, as it shuts; at the weapon for the other operations; a filled book lies shut, open only while EXTRACT still takes into it;
- a change in WEAPON or BOOK is told to everyone near, the other slots not; the update tag tells what lies in BOOK (none, plain, filled) and nothing of the other slots; a machine come into view rests its ledge where it belongs; a book taken out folds it away in a third of a second; a book put back or changed leaves it level.

Each fails with its rule taken out. Untested headless: everything drawn (the ledge, the book open and shut, the glow, the motes), the chime, and the block update itself going out.

- [ ] Put a Book in BOOK: the ledge folds out of the base's front, gold rim and teal pins, the book open on it; another player nearby sees it too.
- [ ] Take the Book out: the ledge folds away flat against the front.
- [ ] EXTRACT: the ring runs down the weapon and back twice, the drum turns, violet motes spiral off the weapon down into the book; at four fifths the book shuts, glowing violet, and the chime sounds at it with sparks.
- [ ] Walk away and come back (or relog) with an Enchanted Book in BOOK: the ledge is out, the book shut and glowing, nothing replays.
- [ ] Turn the Enhancer to each facing: the ledge is always on its front.
- [ ] With the Fabulous graphics setting: the filled book's glow still shows.

## 2026-12-20: what taking apart and EXTRACT tell the player (WP-15e, unreleased)

Headless: 348 required GameTests in all; `TakeApartTextsGameTests` (three):
- what TAKE APART loses: a charged pistol its charge; with Unbreaking, Mending and Curse of Vanishing two enchantments (not the curse) and the FE it holds; drained, no energy; a weapon of rounds no energy, whatever its tag claims (its rounds come back); no weapon, nothing;
- a part's wear in whole percent rounded up; a part from the Fabricator says nothing of wear; a worn part out of a weapon gives its percent and that it came out of a weapon; a whole one only the latter; a part of a metal the server does not know says both too;
- the Enhancer's tooltip tells of EXTRACT; its JEI page names EXTRACT, the Book and the curse; the Assembler's names the wear, the chips, the enchantments and stored energy lost and the Weapon Enhancer; none of these lines is worded as a recent change.

Each fails with its rule taken out. Untested headless: the Assembler's status line itself (gold, long or short, when it shows), and how the tooltips and JEI pages look.

- [ ] Put a charged, enchanted weapon in the Assembler's WEAPON slot with a catalyst: the line under the keys reads, in gold, "Loses roll, 2 enchantments, FE."; drained, "Loses its roll, 2 enchantments."; with no enchantments, "Loses its roll, … FE." with the figure; with only a curse, the curse is not named.
- [ ] Fire it a few times first, then take it apart: hover a part: it says how worn it is and that it came out of a weapon.
- [ ] Hover the Weapon Enhancer in the inventory: a line on EXTRACT. Open both machines' JEI pages: EXTRACT and what taking apart gives back and loses.

## 2026-12-21: an audit of taking apart and EXTRACT (WP-15f, unreleased)

Headless: 352 required GameTests in all. Among them:
- EXTRACT reads a weapon's enchantment entries through the registry: an entry under a renamed id is taken at its own level and leaves the weapon, and a click naming the old id takes the enchantment off the weapon, never a copy;
- the Enhancer's action as the server runs it: nothing with no screen open or for another position, the named enchantment off with it;
- a machine whose work ends further off than one look (brought from a world whose clock ran ahead) is not at work, on the Enhancer and the Assembler, and a client a couple of ticks behind still sees the look just begun;
- the Assembler refuses an action that is neither ASSEMBLE nor TAKE APART, the weapon left whole;
- a weapon whose durability passes through one keeps its wear;
- a shift-click that merges part of a stack into or out of the Assembler, the Enhancer or the Fabricator marks the machine to be saved;
- every mote is down in the book before it shuts.

Each fails with its rule taken out. Untested headless (client only): the Assembler's grey take-apart reasons and the loss line's two forms; the Enhancer's status line putting a clicked row first and its choice cleared when the weapon changes.

- [ ] Put 10 barrels in the Assembler's barrel slot, shift-click 10 more from your inventory, leave until the chunk unloads (or restart the server), come back: the slot holds 16, your inventory 4.
- [ ] Build a weapon with the last catalyst: the line under the keys says, in grey, to put a catalyst in the roll slot; no red.
- [ ] A charged weapon with Unbreaking in the WEAPON slot: "Loses roll, 1 enchantment, FE."; drained, "Loses its roll, 1 enchantment." Overheat a weapon and put it in: "Overheated: wait for it to cool.", whole.
- [ ] With a chip in the Enhancer's CHIP IN, click a curse row: "A curse cannot be taken off."; click Unbreaking: the EXTRACT line, not FIT's.
- [ ] Choose Unbreaking, take the weapon out and put in another with Unbreaking: no row is chosen.
- [ ] EXTRACT: every mote is in the book before it shuts and the chime sounds; the book never shows shut before it opens.

## 2026-12-21: no pair of weapons at an anvil, a grindstone or the crafting grid (D640, unreleased)

Headless: 355 required GameTests in all. Among them, in the `weapon_pairs` batch, through the game's own menus and recipes:
- two worn pistols at an anvil make nothing; a pistol and an Enchanted Book make a result, and swapping the book for a second pistol leaves no result and no cost; one pistol alone is renamed, or takes Unbreaking from a book, as worn as it was;
- two pistols at a grindstone make nothing, alike or not, and the grindstone's own event refuses the pair; one enchanted pistol has its enchantments ground off, as worn as it was;
- two pistols in a crafting grid match no recipe.

Each fails with its rule taken out. Untested headless: the anvil's and grindstone's screens showing an empty result (the client runs the same rule).

- [ ] Two worn Laser Pistols at an anvil, at a grindstone and in the crafting grid: no result in any.
- [ ] A pistol and an Enchanted Book at an anvil: a result; swap the book for a second pistol (click or number key): the result and its cost are gone, nothing can be taken.
- [ ] One pistol at an anvil: it is renamed, and takes an Unbreaking or Mending book; at a grindstone its enchantments are ground off.

## 2026-12-23: the game's own placement of a weapon in first person (14f F5, unreleased)

Headless: 356 required GameTests in all. Among them, in the `access_transformer` batch: the mod's file carries `META-INF/accesstransformer.cfg`, opening the two methods of the game's placement in the hand and nothing else of the game's. The build fails without it (the first-person driver calls them).

Untested headless: the placement itself (client only). It is the same as before, number for number; only where it comes from changed.

- [ ] With the built jar (not a dev run), hold each weapon in first person, swing, use, and riptide with a trident in the other hand: each sits, swings and kicks as before, and nothing fails as it is drawn.
- [ ] With a mod that moves held items in first person (an item-position tweak): the weapon moves with it; its barrel aims at the crosshair from the game's own hand position.

## 2026-12-23: the job card, the CARD slot and WRITE (WP-16a, unreleased)

Headless: 360 required GameTests in all. Among them, in the `job_card` batch:
- a card names its job and is named for it ("Job Card: Focused Barrel", a chip's and a recipe's alike, a Core's as its row is, "Weapon Core IV"); cards stack to 16, of one job together and never of two; a blank card, paper and a card with no job name none;
- paper, a redstone dust and an iron nugget make one Blank Job Card; a written card alone comes back blank;
- CARD takes a blank or written card and nothing else, one at a time; a shift-click puts one in and keeps the rest; no pipe takes the card out of it or puts one in an empty one, from any side; a Fabricator saved with four slots loads with five, its items where they were;
- WRITE: refused with no card, no row chosen, or a row no longer in the catalogue; punches the chosen row's job for nothing, keeping however many cards sat there, and a blank card put in after it takes another row's; through the action for a player with the screen open; refused while an EMP's stop holds the machine.

Each fails with its rule taken out. Untested headless: the screen (the CARD slot's faint card, the key's three words, WRITE's status line, the price beside the slot and the job's seconds in the idle bar).

- [ ] Craft a Blank Job Card from paper, redstone dust and an iron nugget; check JEI shows the recipe.
- [ ] Open a Fabricator: an empty CARD slot right after MAKE shows a faint card; the price sits right of it ("800 FE") and the job's seconds show faint in the idle progress bar ("4 s").
- [ ] Put a blank card in: the key reads WRITE, grey until a row is chosen; choose Focused Barrel: the status line reads "WRITE: this card makes Focused Barrel."; press WRITE: the card is "Job Card: Focused Barrel" and the key reads AUTO; with WRITE showing, no price shows beside it. Write a card from the Weapon Core IV row: it is "Job Card: Weapon Core IV".
- [ ] Shift-click a stack of blank cards: one goes in. A hopper or pipe against the machine never takes the card nor puts one in.
- [ ] Put a written card alone in a crafting grid: a Blank Job Card comes out.
- [ ] A Fabricator placed before this version, loaded: it has the CARD slot and still holds its items.

## 2026-12-23: a written job card at work, AUTO (WP-16b, unreleased)

Headless: 369 required GameTests in all. Among them, in the `auto_job` batch:
- a written card's job starts by itself from piped inputs, not the player's row, at MAKE's price; waits short of inputs, with OUT full, short of charge (and starts within ten ticks of it), under an EMP's stop; the next starts as OUT is emptied from below; with no card or a blank one nothing starts by itself;
- a catalyst is spent for the roll; an Engram job waits for its Engram, which a pipe can bring;
- a card taken out or swapped leaves the job under way be; a save keeps the card and the job;
- the card's row is the chosen one, CHOOSE and MAKE refused with why, the player's row back without it; WRITE refused on a written card;
- pipes put a Heavy Slug's iron and Tetrium each in its own slot, whichever comes first, and nothing the job has no use for; nothing at all for a job this server does not have or offer;
- every input of every job goes in its slot by hand and by pipe;
- what AUTO says for each wait, and for a card that names no job here.

Each fails with its rule taken out. Untested headless: the screen (AUTO lit, the held list and its message, the lines' colours, "Making" naming the product) and a real AE2 network, which comes with WP-16d.

- [ ] Put a Focused Barrel card in and three iron ingots: the barrel is made with no key pressed; AUTO is lit while it runs, dim while it waits.
- [ ] Click another row with a written card in: "The card holds the job: take it out to choose another." in red for a couple of seconds; take the card out: the row you had chosen is back.
- [ ] Read the line as it waits: teal for inputs, red for charge, amber for a full OUT, amber for an Engram, red for a wrong item in a slot.
- [ ] Swap the card while a part is being made: the line goes on naming that part, then the next card's job starts.
- [ ] Put Tetrium ingots in MATERIAL by hand: they go in. A hopper above, with iron and Tetrium mixed and a Heavy Slug card in: slugs come out below.
- [ ] Close the screen, leave the Fabricator running between a chest of ingots and a hopper below: it empties the chest.

## 2026-12-23: REPAIR takes every weapon material (D660, unreleased)

Headless: 370 required GameTests in all. Among them, in the `enhancer` batch: every item of every weapon material on the server goes in the Weapon Enhancer's REPAIR slot; Tetrium ingots shift-clicked go in, and one mends a pistol with Tetrium in it. It fails with the rule taken out. Untested headless: the drag of an ingot by hand, and the metals other mods bring.

- [ ] A worn weapon with a Tetrium part in the Enhancer: Tetrium ingots go in REPAIR by hand and by shift-click, REPAIR lights and mends it.
- [ ] The same with a metal of another mod in the pack (Ludicrite, say). An ingot that is on none of the weapon's parts goes in, and the status line says it is not on this weapon.

## 2026-12-23: REPAIR says what it will take (D662, unreleased)

Headless: 371 required GameTests in all. Among them, in the `enhancer` batch: the number of ingots the line gives is the number a repair takes and the wear it mends, each as worked out by hand: a point of wear (1), exactly one ingot's worth (1), just over it (2), three with two there (2), and a weapon at its last point (4); the line's words, with chips and without. It fails with the count or the line changed. Untested headless: the line on the screen, by itself and while pointing at REPAIR, and a long metal name shortened to leave the numbers whole.

- [ ] A worn weapon and an ingot of one of its metals in the Enhancer: the status line reads "REPAIR: 2 × Iron Ingot, 1,000 FE."; press REPAIR: that many go.
- [ ] With a Core in CORE, a chip in CHIP IN or a socket chosen the line speaks of that; point at the lit REPAIR key: it says what REPAIR takes.
- [ ] The same with a chip fitted: ", a point a chip" at its end. With Charged Magnatite Ingots and a chip the name is shortened and every number stays.

## 2026-12-23: the card reader on the Fabricator's console (WP-16c, unreleased)

Headless: 377 required GameTests in all. Among them, in the `reader` batch:
- the lamp: teal waiting (an Engram job held too), gold running, red short of charge; dark with no card, a blank one or a job this server does not have;
- everyone near is told as a card goes in or out, an EMP's stop or not, and as the lamp changes, once each, a player's chunk sent meanwhile or not; a charge that falls short or comes back with no slot touched is told within ten ticks; an idle machine sends nothing;
- WRITE dips the card for those who see it; a card put in by hand, a machine come into view and a second hearing do not, and a card taken out as it dips ends it;
- the dip goes out of sight, and the holes come at its bottom;
- the drawn card and lamp stand where the block model's reader is, on the console, in both models, and nothing of the machine stands between the lamp and a player ahead of the console.

Each fails with its rule taken out. Untested headless: the drawing itself (card, holes, lamp), the click, and the reader on the item's icon.

- [ ] Look at a placed Fabricator from each facing: a small reader with a gold back edge stands on the console, its lamp dark. The item's icon has it too, small and from behind.
- [ ] Put a blank card in: it stands in the reader, ruled and without holes; press WRITE: it dips out of sight, clicks, and comes up punched. A second player nearby sees and hears the same.
- [ ] The lamp on the reader's front, seen from two to eight blocks ahead: teal while it waits, gold while a part is made, red with the charge run out. Take the card out: the reader is empty and dark.
- [ ] Walk away until the machine is out of view and back: the card and the lamp are there, with no dip and no click.
- [ ] While a finished part flies to the tray it does not pass through the card.

## 2026-12-23: Applied Energistics 2 (WP-16d, unreleased)

`./gradlew runGameTestServer -PwithAe2` loads AE2 15.4.11 (from modmaven.dev, once) and the GuideME it needs, which is taken from `libs/guideme-20.1.15.jar`: copy it there from the pack's mods folder; the build says so if it is missing.

Headless: 391 required GameTests in all with WP-16f's, with AE2 and without. Those of the `ae2` batch look at AE2 only with the flag:
- a powered pattern provider on a Fabricator with a card in feeds it, a Heavy Slug's Tetrium first, and what comes out is the very item the pattern names; a rolled part is another item to AE2;
- a burst on one drive of two: it is off, its items gone from the network, the other's still there, and back by themselves as a machine's stop ends;
- an import bus takes nothing while stopped and takes again afterwards, untouched, nothing lost; a bare cable is no device;
- a stopped provider pushes nothing and pushes again after; an energy cell and a controller lose a tenth;
- a charger, which never asks AE2 whether it has power, does nothing while stopped and works again after; a crafting CPU of two blocks is one device and stops whole;
- seventy-five drives in a burst: sixty-four stop, and so does a Fabricator behind them;
- a controller that holds all of a network's power: hit, it is off and a tenth down, and the network runs on;
- a Faraday Warden with one ring: a drive is back at the Warden's time for one charge, and a crafting CPU is too when the Warden reaches only one of its blocks;
- a growth accelerator, which asks its network and not its own place on it, is off as well; an interface with work to do is back at it as its stop ends;
- an energy tunnel: a burst on the far end takes nothing from the battery behind the other.

Each fails with its rule taken out. Untested headless: a terminal's screen as it goes off, an ME tunnel, a protected region over an AE2 block, a crafting job under way through a burst, addons' blocks, and the AE2 15.4.12 of the pack instance.

- [ ] Fire an Arc Disruptor at a base's drives with a terminal open out of reach: the items of the drives in reach vanish from it and come back after ten seconds; the lights of the drives go out and on.
- [ ] A burst on the terminal: it closes or shows offline, and works again after. On the controller: the rest of the network goes on.
- [ ] A crafting job under way when its provider or its crafting CPU is hit: it stands still, then goes on; nothing is lost.
- [ ] An ME P2P tunnel with a burst on one end: what is behind it goes dark, and is back after the stop with nothing touched.
- [ ] A Faraday Warden beside the drives: they are back sooner and the Warden is a charge down.
- [ ] Autocraft a barrel at a Fabricator with its card in, without a catalyst in the pattern: it completes. With one it may wait for ever, since the roll makes another item.

## 2026-12-23: what the job cards and the EMP pages tell (WP-16e, unreleased)

Headless: 385 required GameTests in all. Among them, in the `job_card` batch: the blank card's tooltip, a written card's, and one for a job this server cannot make; the JEI pages of the Weapon Fabricator, the cards, the Arc Disruptor, the Arc Grenade and the Faraday Warden tell of cards, of patterns with a catalyst and of Applied Energistics 2. It fails with a line taken out. Untested headless: how the tooltips and pages look.

- [ ] Hover a blank card and a written one: each says what to do with it. Open their JEI pages: the crafting recipe, the page of text, and for a written card the way back to a blank one.
- [ ] Open the JEI pages of the Weapon Fabricator, the Arc Disruptor and the Faraday Warden: the lines on cards and on Applied Energistics 2 read right and fit.

## 2026-12-23: the audit of WP-16 (WP-16f, unreleased)

Headless: 391 required GameTests in all. The AE2 ones are listed above. Besides them: a card's row is brought into view and one already in view moves nothing; both cards' models face who looks at them in a slot and in an item frame; the reader's lamp is told to everyone near after a packet for one player alone; a part on its way to the tray stays there as the next job starts; a catalyst stays with the pipe for a job with no roll; what lies in the second slot is in no part's way. Untested headless: how each looks.

- [ ] A blank and a written card in the inventory and in an item frame: each faces you, its cut corner top left; the written one's holes show.
- [ ] Put a card for a part far down PARTS (a stock or a warhead) in CARD: the list jumps to its row, framed.
- [ ] AUTO's word is grey while it waits and teal while the job runs, and so is the frame of the CARD slot.
- [ ] With a hopper under the machine and a stack of ingots in, each finished part flies to the tray and lies there while the next one starts.

## 2026-12-27: jobs that take plasma (WP-17a, unreleased)

Headless: the `plasma_job` batch (six tests), on a recipe of the tests' own. They check that a job takes its plasma once, as it starts, and leaves the cell and its powers; that a cell too low, an empty one, two at once, a raid kit's, no cell or no charge refuse the job with nothing spent; that every cell and battery works with exactly one batch in it; that a pipe brings a cell only with enough plasma for the machine's job and takes one from below only when it is too low for it; that a full raid kit's cell stays for its player; a shift-click of a cell in and out and MAKE itself; that a job for more plasma than any battery holds is not offered; a line with a Job Card fed cells by pipes; and the recipe's `plasma` read, sent to a client and on its JEI page. Not run headless: the screen and the JEI page as drawn, and real pipes. No job of the mod itself takes plasma until the Plasma Grenade's recipe is in, so there is nothing to try in a client yet.

## 2026-12-27: the Plasma Grenade's making (WP-17b, unreleased)

Headless: 404 required GameTests in all. Seven in the `plasma_grenade` batch: four are made from four Charged Magnatite and 8,000 mB only with their own Engram in ROLL, which stays with the empty cell, and with another Engram, a catalyst or nothing there no plasma, metal or charge is spent; the Engram is written from a Blank Engram and four Charged Magnatite, opens no Arc Grenade job and names the Plasma Grenade; a cell's Damage goes to the grenades and stays on the cell, another power, an unstamped cell and a battery make plain ones, and the level is the cell's as the job starts, through a swap of the cell and a save, while a job that takes no plasma never looks at a cell in the slot; plain grenades have no tag and stack whatever they came from, others only with their own level; a tag past 0 to 10 is held to it, and the burst's damage (6, and 5% more a level) is worked out from it; and both recipe pages.

The throw and the burst are in the section after this one; its moving parts, lamps and sounds come later. To try in a client:
- [ ] The Fabricator's MORE tab lists the Plasma Grenade and ENGRAM its Engram. With the grenade's row chosen the second slot reads PLASMA and the needs name 8,000 mB.
- [ ] Make a batch from a plain cell and one from a cell stamped with Damage: the second batch's tooltip names the level, and the two do not stack.
- [ ] The grenade's picture is a glass tube of blue plasma between two dark caps, with a gold lever; the Engram's mark is a dome over a line with a gold heart.
- [ ] JEI shows both recipes, the grenade's with its Engram in ROLL and full cells in the second slot.

## 2026-12-27: the Plasma Grenade thrown (WP-17c, unreleased)

Headless: 418 required GameTests in all. Fourteen in the `plasma_throw`, `plasma_burst`, `plasma_pool`, `plasma_burn`, `plasma_burn_players` and `plasma_region` batches: a throw takes one grenade, which carries its Damage level, and starts a wait of its own beside the Arc Grenade's, each outlasting death and leaving; it bursts three seconds after the throw, or at once when struck where it lies; the burst's damage at the centre and near the edge for levels 0 and 10, its thrower's half, the push, armour and the death line; stone and planks break and drop, obsidian takes 10 Block damage, a machine keeps its charge and runs on, a burst another mod stops does nothing, and a Range Target names the grenade, by its burst and by a bounce; the pool lies on every floor within four blocks, past a wall the burst broke, over a chest, a slab and a carpet, round the foot of a pane and a fence and all over the floor of its own hole, and not behind an obsidian wall, in water or on a slab under water; plasma whose floor is dug away, flooded or built over by a slab or more is gone, a pane, a fence or a carpet set in it does not put it out, and a pool is never saved; a pig caught by the burst and a husk in enchanted netherite who steps in later are each burnt eight times, a heart each time, a second apart; two pools on one spot burn as one; the thrower is burnt in full, another player only while PvP lets it (with `-PwithBsp` a region with PvP denied is drawn while the pool lies); with the thrower dead or gone the pool and a burst harm hostile creatures only; a burn neither shields its victim from the next blow nor lets a second heavy one through; with `-PwithBsp`, none of it lies or burns where a region denies `other-explosion`; a Test Dummy names the pool; and a client is sent where the plasma lies.

To try in a client:
- [ ] Throw one in the open: the throw and the bounces are the Arc Grenade's, and an Arc Grenade can be thrown while the Plasma Grenade's slot still cools down.
- [ ] On grass or stone it digs a hole about four blocks deep, the drops lie in it, and plasma covers the hole's floor for eight seconds.
- [ ] Stand in the pool in full armour: a heart a second, no fire, no push, and none once you step out; a ladder or a carpet set in it does not help, a slab does.
- [ ] Two players, one behind an obsidian wall: the wall shelters them from the pool.
- [ ] Beside a fortified Shatter Totem, some blocks in the burst stand and the totem is never touched.

## 2026-12-27: a raider's blasts under Siege, on BSP-Core 1.36.0 (unreleased)

Headless: 419 required GameTests in all, on BSP-Core 1.36.0, the least version accepted. One in the `siege_blast` batch, beside a real Shatter Totem with Fortify X: a rocket and a Plasma Grenade in the midst of five blocks of stone break none of them without a Siege, all of them while the raider who fired runs one, none for another player meanwhile, none for the raider beside a totem of their own, and none once the Siege is over.

To try in a client:
- [ ] Fire a Siege Launcher at a wall beside an enemy's totem with Fortify: many of its blocks stand. Press the Siege key and fire again: the wall goes as one away from any totem.
- [ ] The same with a Plasma Grenade; a teammate without a Siege still leaves many blocks standing.

## 2026-12-27: the Plasma Grenade's look and sounds (WP-17d, unreleased)

Headless: 425 required GameTests in all. One in the `test_ground` batch: the test world's own gravel and water stay out of a test's area (`TestGround.shelter`). Five in the `plasma_look` batch: over the fuse the flask is lit and dark with the blink, nearly white only in the last second, dark from further off than sixteen blocks, turns faster and faster and springs its lever, and a lamp is lit for every two Damage levels; every piece's model is there, the plasma turns about the tube's axis and the lamps' models have as many lit as their name says; the dome's size reaches the burst's and falls before it is gone, and every patch of the pool is there from a second after the burst until its last moments, never deeper than it burns; a client told of a pool two seconds late sees it two seconds old, sixteen patches a block, none past its edge, none where a block covers it, on top of snow and soul sand; the pool is drawn to 96 blocks off; and the burst shows its dome and thumps once, not as the Siege Launcher's, while one that was stopped is silent and shows none.

How it is drawn and how it sounds run in no headless test. To try in a client:
- [ ] In a slot, in the hand and on the ground the plasma turns inside the glass, and the lever hangs shut. One made from a cell with Damage X has all five lamps lit gold, front and back.
- [ ] Wind one up: the arc and its ring are plasma blue. Throw it: the lever stands open, the plasma blinks, spins up and turns nearly white in the last second, and one whine climbs to the burst with no beeps, quieter as you walk away.
- [ ] The burst is a dome out to the ring, which falls into the hole, and one deep thump. The pool follows it, heaving and sparking and crackling, and dries from its edge.
- [ ] Two pools side by side meet without flickering. Set a block in one: the plasma there goes and the rest stays.
- [ ] The same on Fast, Fancy and Fabulous graphics, by day on snow and under water's surface.
- [ ] The Arc Grenade in a slot, in the hand and thrown looks as it did.

## 2026-12-27: the Plasma Grenade's texts, JEI page and loot, and the rocket's whistle (WP-17e, unreleased)

Headless: 426 required GameTests in all. In the `grenade_text` batch: the Plasma Grenade's tooltip tells how it is thrown, its fuse and reach, the damage of its own Damage level (6 plain, 6.3 at level 1, 9 at level 10), its pool's eight seconds and its wait, each figure read from the grenade's own. In the `engram_loot` batch: the Plasma Grenade Engram is in both loot rules, 1 in the rare chests and 0 in the ordinary ones, and of 3,000 engrams from the rare chests about as many are the Plasma Grenade's as the Arc Grenade's. In the `job_card` batch: the JEI pages of the Weapon Fabricator and the cards tell of the cell to leave out of a pattern, of the one that leaves from below and of Damage, and the Plasma Grenade's page of its figures. In the `test_ground` batch: a block of the test world's gravel that is half way through the shelter's roof as it goes up stays out of a test's area too. Each fails with its rule taken out. That JEI shows the Plasma Grenade's page at all is seen only in a client. `tools/gen_sounds.py` refuses a sound file it names itself that has more than one channel, since the game does not quieten one with distance.

How the texts look and how the whistle sounds run in no headless test. To try in a client:
- [ ] Hover a plain Plasma Grenade: "Hold to wind up, let go to throw", "Bursts 3 s after it leaves the hand, reaching 4 blocks", "6 damage at its centre, then a pool that burns for 8 s", and "20 s before you can throw another" in a darker grey. One made from a cell with Damage V reads 7.5 damage, with its level in blue under it.
- [ ] The Arc Grenade's tooltip reads as it did.
- [ ] In JEI, press the information key on the Plasma Grenade and on its Engram: one page tells both, and its text fits. The Weapon Fabricator's and the job cards' pages tell of plasma jobs.
- [ ] Write a Job Card for the Plasma Grenade and leave it in CARD, put the Engram in ROLL and an unstamped, full Power Cell I in the second slot by hand, and pipe what comes out below back into the network. Autocraft Plasma Grenades from an Applied Energistics 2 processing pattern of four Charged Magnatite to four grenades: the job completes, and the emptied cell comes out below too.
- [ ] Open stronghold, bastion and end city chests: a Plasma Grenade Engram turns up once in a while, and never in a dungeon's or a village's.
- [ ] Fire a Siege Launcher rocket past another player: its whistle comes from the rocket, rises in pitch, grows quieter as it flies away and is gone past about 32 blocks.

## 2026-12-27: the audit of the whole Plasma Grenade (WP-17f, unreleased)

Headless: 439 required GameTests in all, eleven of them in `PlasmaAuditGameTests`. In the `plasma_throw` batch: the hotbar is told of a grenade's wait again after a death and in another world; a grenade whose ground stood still past its fuse is gone without a burst; one thrown straight down bounces three times and no more. In `plasma_burn`: a burst too high to leave a pool still counts as that second's burn in another pool; Resistance softens a burn. In `plasma_burn_crowd`: a pool burns sixty-four living things in a tick, players first. In `plasma_pool`: a thrower in another world owns neither their grenade nor their pool; no ground is loaded for a pool. In `plasma_burst`: a block that holds things takes its share of 10 Block damage and stands; where the server has PvP off, a burst neither hurts nor throws its own thrower, and an EMP does nothing to its own. In `plasma_region`, only with `-PwithBsp`: a player where a region denies PvP is not even tried by the burst, and a burst inside a region that denies such explosions does nothing. In `plasma_job`: a raid kit's cell never leaves by a pipe, whatever is in it, and is never called too low; a job asked for again while one runs, or with OUT full, takes no plasma. Each fails with its rule taken out. The Applied Energistics 2 charger's test waits for as long as the charger takes, which AE2 leaves to chance, where it waited a set time.

Raid kit gear: the `machine_kits` batch tries every item that a slot of the Weapon Fabricator, Weapon Assembler, Weapon Enhancer or Faraday Warden takes, marked as a raid kit's, in that slot: refused by hand, by shift-click and, for the two machines that take pipes, from every side. Each slot takes the same item by hand when it is no kit's, and a plain ingot goes into the Weapon Fabricator by shift-click and by pipe. The `rounds` batch gives four weapons that load rounds (a Laser Pistol with a Magazine, the Longshot Lance, the Mag Driver and the Siege Launcher) a raid kit's: a weapon of the player's own starts no reload for them and takes only the player's own beside them, and a kit's own weapon loads both, the kit's first.

Drawing runs in no headless test. To try in a client:
- [ ] In a slot, in the hand and in an item frame the plasma turns behind the glass with no part of it blinking out.
- [ ] Look through a Plasma Grenade's dome at a dropped sword and at a player holding a weapon: both show faintly through it.
- [ ] Throw a grenade, then die and come back, and throw another and go through a portal: the hotbar still shows what is left of the wait each time.
- [ ] In a raid with a kit that holds ingots or a Power Cell, try to put them in each of the four machines: the slot does not take them, and nothing flickers or is lost.
- [ ] In that raid, carry only a kit's rounds and try to fire an empty weapon of your own: it does not reload and the HUD says there are no rounds. The kit's own weapon reloads with them.
- [ ] In JEI, the pages of the Siege Launcher, the Arc Disruptor and the Arc Grenade say whom a burst works on where PvP is off, and fit.

## 2026-12-28: a raider's EMP near a totem (unreleased)

Headless: 440 required GameTests in all. With `-PwithBsp`, on BSP-Region Guard 0.11.4, the `emp_machines_totem` batch draws a protected region with two machines in it: a stranger's burst stops neither; near another player's placed Shatter Totem it stops the machine within the steal radius and not the one beyond it, also with `emp` denied in the region; beside the stranger's own totem it stops neither. On 0.11.2 the test fails.

To try in a client, with BSP-Region Guard:
- [ ] In a protected region with your totem and a running machine beside it, have a player outside your team burst an Arc Grenade there: the machine stops. More than the steal radius (16 blocks) from the totem, inside the region, a machine runs on.

## 2026-12-28: BSP-Core's metals by its own tags (unreleased)

Headless: 441 required GameTests in all. BSP-Core 1.36.0 tags its Tetrium, Magnatite, Charged Magnatite and Illyrium ingots as `forge:ingots/` itself, so this mod's own four tag files are gone. The `fabricator` batch checks that each tag holds its ingot and that the ingot is the weapon material of that name. Nothing changes for a player, so there is nothing to try in a client.

## 2026-12-28: the Damage power and Fortify's own share (unreleased)

Headless: 444 required GameTests in all. In the `totem_damage` batch each of the six weapons fires with Damage I, III and X on a totem in the offhand and its shot carries 5% more a level; half a charge and Weakness take their share of that; a Mag Driver at its most Damage, 48, does 72; a totem in the pack, another power and a Wave Emitter that is off give nothing, and a running one gives its cell's levels. In `totem_damage_grenades` an Arc Grenade and a Plasma Grenade hurt a husk the same with Damage X carried and without. In `totem_fortify` a raider with Mining Speed X keeps 0.8, 0.5, 0.45 and 0.2 of a shot at Fortify I, IV, V and X, the owner all of it; at Fortify X stone takes five hits of 14; a mod that slows or forbids the mining is still heard; and a Siege lifts it while it runs. Each fails with its rule taken out.

To try in a client:
- [ ] Shoot a Test Dummy, then hold a Shatter Totem with the Damage power in the offhand and shoot again: the numbers are 5% higher for each level.
- [ ] As a raider with Mining Speed on the totem in the offhand, fire a Mag Driver at stone beside an enemy totem with Fortify X: it takes five hits. Under Siege it takes one.

## 2026-12-28: the turret's parts (WP-18b, unreleased)

Headless: 459 required GameTests in all, fifteen of them in the `turret_parts` batch. Each part has its kind, cost, weight and uses; a plain build's figures are the listed ones for both chassis and all six barrels; each other part changes what it should and nothing else; the Core, the metal and the roll raise what they should, and a roll never makes a part's cost worse; damage stops at four times the plain build's, short of which each better roll adds to it, and reach at 48 blocks; in every metal, tier and roll a Siege Bore's shot is stronger than two barrels' together and does less over time; a build is refused, with the reason, for each rule it breaks; no turret part or Engram goes into the Weapon Assembler and no gun part into a turret; a build's tag gives the build back and a forged one is refused; the Fabricator makes every part, the Engram and the rounds; the packet carries it all; bad data files are refused; the tooltips tell the weight. All eighteen items have a model of their own, with every texture there, no two alike and none above 900 faces; a part shows its metal on less than a fifth of its faces, the round and the Engram show none, and the autocannon barrels have no cell that glows; a glow keeps its metal's hue and is bright whatever the metal's shade.

The models are written by `tools/gen_part_models.py`, voxel for voxel the shapes of `tools/preview/turret_icons_concepts.html` (Machine Pieces, the Belt, the Turret Glyph), the two chassis with their left side made the same as their right. Nothing places, builds or fires a turret yet.

To try in a client:
- [ ] In the Weapon Fabricator choose a turret part, put in the ingots its row asks for and make it: its tooltip tells its changes and, in gold, what it weighs or carries.
- [ ] Put gunpowder in the second slot and make Turret Rounds: sixteen come out.
- [ ] In JEI look up Turret Rounds, the Anti-Personnel Turret Engram and a turret part: each has its Fabricator page.
- [ ] Put all sixteen parts in a chest, some of iron and some of copper: each is told apart at a glance, its inlay and its glowing cells are of its metal, and its cells and a barrel shield's tiles stay bright in the dark.
- [ ] Hold a chassis, a barrel and a barrel shield in each hand, drop them and put them in a frame: none hides the crosshair or stands out of the frame.

## 2026-12-28: the Turret Assembler (WP-18d, unreleased)

Headless: 474 required GameTests in all, fifteen of them in the `turret_assembler` batch. Each slot takes its own kind, one at a time, and nothing of a raid kit's, and no pipe reaches any; a build is refused, with the reason and with nothing taken, without its Engram, chassis, barrel, Core or charge, over a turret still in OUT and for each rule a turret keeps; it draws its whole charge as it starts and gives the turret, each part with its own roll, at the 32nd tick of its last part and not before, both keys and every slot but the Engram's waiting meanwhile; taking one apart needs no power and gives back exactly what went in; a forged turret is refused; an EMP holds a job and it goes on afterwards; broken at work by any of its eight blocks the machine drops itself, the Core and every part once; a job is saved, and moved by `/clone … move`; the machine stands in eight spaces facing each way, only where all are free, and a cable on any of them fills it and takes nothing out; its keys work only for a player with that machine's screen open and in reach; a clicked part goes to its slot and pushes out what it replaces; every turret there can be is drawn from shapes there are, each barrel once; the arms reach every point the job asks of them, move without a jump and carry each part once; its recipe takes a Tier II Core and no other. Each server rule fails a test with the rule taken out.

The machine, its arms and the turret's shapes are written by `tools/gen_turret_models.js` from `tools/preview/turret_assembler_refined.html`. Nothing places or fires a turret yet.

To try in a client:
- [ ] Place the machine facing each way: its console faces you, and nothing of it flickers or shows through.
- [ ] Open its screen from each side: point at parts in your pack and see each on the turret, its line to where it sits, and the figures it changes.
- [ ] On EVERY PART plan a whole turret in a metal you do not have: the line lists what to make, and BUILD stays dark.
- [ ] Make those parts, come back to YOUR PACK: they go into their slots by themselves.
- [ ] BUILD, and watch the arms from every side; take it apart again.
- [ ] Fire an Arc Disruptor at it in the middle of a build: arms and lamps stop, and go on afterwards.

## 2026-12-28: the turret's base (WP-18e, unreleased)

Headless: 494 required GameTests in all, 20 of them in the `turret_base` batch. A base is placed on every side of a block, its front away from the player or down a wall, only with the space before it free and no other base touching it, corners too; each of its 48 ways to stand is drawn as the server says it stands; pipes put only Turret Rounds in, none of a raid kit's, 512 at most, and take none out; cables fill it and take nothing; a standing turret draws 10 FE a tick and an empty base none; a turret is set from the hand and lifted off exactly as it was, the base keeping its rounds and charge; a turret with no build, a raid kit's, or one with a block or a creature in its place is refused and stays in the hand; TURN and LIFT TURRET OFF run only in that base's own open screen and in reach; only the owner, their team and an admin in creative may use a base; a stranger cannot mine, shoot or blow up a base under a turret, or the turret as a block, and can mine an empty one; mined by its owner it drops itself, its turret and its rounds once, and by its upper half the turret alone; a command that replaces it doubles nothing; a save keeps everything; an EMP stops and drains it as one machine; without a Drive a turret covers the half before it, and none shoots through what it stands on; the map tells open ground, walls, ground behind them, the blind side and the end of its reach apart; and the time it keeps firing goes by what runs out first.

The base's shapes are written by `tools/gen_turret_models.js` and its blockstates by `tools/gen_block_models.py`; the screen follows B, Field of Fire, of `tools/preview/turret_base_concepts.html`. Nothing fires a turret yet. Many turrets together have not been measured.

To try in a client:
- [ ] Place a base on a floor, a wall and a ceiling and set each chassis on it: the turret sits on its base, points where the map says, and is lit from the right side.
- [ ] Stand a base right beside a wall, and try to put a second one next to it: the first stands, the second is refused with the reason.
- [ ] Open the screen: the map matches the ground round you, north up; TURN swings the gold round and the turret with it.
- [ ] Load rounds by hand and by a hopper or pipe, and power by a cable; take the power away and see the cells go dark and the barrels droop.
- [ ] Have a player of another team right-click it, mine it and throw a grenade at it.
- [ ] Look at a turret from 20 and from 40 blocks: past 24 only its outer shape is drawn.

## 2026-12-28: a turret fired by hand (WP-18f, unreleased)

Headless: 529 required GameTests in all, 35 of them in the `turret_gunner` batches. A click on the turret gives its controls and one on its base, or a sneaking one, its screen; a stranger, a machine that clicks in the owner's name and a second gunner are refused, as is a turret without charge or under an EMP; one player holds one turret; sneaking, death, leaving, ten blocks of distance, spectating, an EMP, the last of the charge, and the turret lifted off or broken let go, and a hit or two blocks of distance do not; a gunner can hit, use and mine nothing else. The gun turns no faster than its sheet says, points at what is under the crosshair within a tenth of a degree, a creature before the wall behind it, stops at its sides without a Drive and goes round with one, and clients are told of it only while it changes. It fires a quarter faster by hand, spends what its barrels ask, fires and heats only with enough for every barrel and only by its gunner's finger; ten seconds overheat it, five lock it, and it cools with nobody on it; a save keeps its aim and heat. Both barrels hit for the sheet's Damage in the gunner's name, less with Weakness and more with a totem's Damage power; seven Scatter bolts share one shot's damage, on a creature and on a Range Target; each stops at the first thing it meets and at its Range, at a wall its barrel is in, passes its own gunner, breaks no block and no chorus flower, and heeds a mod that stops it; a player is hurt only where both the gunner and the turret may fight; a client works out the same flight. Each rule was taken out in turn and a test failed for it, but for three that another check repeats: that only the gunner has a trigger, that a shot passes its own gunner, and PvP where the gunner stands.

The display and the view follow A, the Sight Ring, of `tools/preview/turret_gunner_concepts.html`. The view, the ring, the recoil, the muzzle flash and the shots are drawn by a client, which no headless test opens. The ring shows no health, as a turret has none yet, and an overheat costs none.

To try in a client:
- [ ] Take the controls of each chassis on a floor, a wall and a ceiling: the view is over the barrels, the barrels do not hide the crosshair, and your body stands where it stood.
- [ ] Swing the view quickly: the gold corners lag and catch up, and turn grey with TOO FAR past the turret's reach; END OF ITS TURN shows at its sides without a Drive.
- [ ] Fire one, two and heavy barrels, lasers and rounds: the bolts leave the muzzles and land where the corners are, and the barrels kick straight back.
- [ ] Fire a Scatter barrel at a wall: seven sparks in a ring.
- [ ] Hold fire for ten seconds: the ring fills to red, the muzzles glow, OVERHEATED blinks, and it goes on after five.
- [ ] Have a second player watch and be shot at: they see the turret turn, flash and glow, and its bolts from as far as it can shoot.
- [ ] Fire with a barrel shield and with a full shield fitted: your own shield is faint to you.

## 2026-12-28: a turret that works by itself (WP-18h, unreleased)

Headless: 559 required GameTests in all, thirty of them in the `turret_ai` batches. A base on its AI block is joined to it, on a floor, a wall and a ceiling, and one beside it is not; cable joins them with the block and the whole way within five blocks of the base and no further; a cut cable stops the turret at once and a mended one starts it; a block runs one turret and only its owner's side's. A fresh block shoots strangers and hostile mobs; the team, allies, names and every kind can be turned; the owners, admins in creative, spectators, armour stands and the owner's pets never can; a save keeps it all. The turret takes the weakest it can see, passes over many hidden ones, keeps to its reach and its half circle, does not see an invisible player further off than five blocks until they strike or shoot, and hits a sprinting runner with at least half its shots. It fires at its sheet's rate with no heat, each shot for the sheet's Damage; shots pass those it spares; a kill has no player behind it and names the turret's owner; players are safe where the server or a region denies PvP. A gunner, no charge, no rounds and an EMP on either block hold it. Nobody but the owner's side mines, breaks or blasts the block while its turret stands; its lights and the cable's follow what it does; only the owner's side opens the screen, every click is checked by the server, and names are looked up there. Of five turrets near a totem three shoot who comes for it, the nearest that are ready and the defenders' first; one lost during a steal has no successor until it is over; and a steal runs on past three Tier V turrets of S-roll iron parts from behind a wall of dirt, and for a thief they cannot see. In a scratch copy 100 turrets in one room took 0.1 ms of a server tick with nobody about and 0.9 ms with all of them shooting; what they cost a client is not measured.

The block and the cable are written by `tools/gen_block_models.py` after C, the Logic Stack, and B, Twin Lines, of `tools/preview/turret_ai_refined.html`; the screen follows its Two Trays. The screen, the lights and the turret's turning are drawn by a client, which no headless test opens.

To try in a client:
- [ ] Set a base on an AI block on a floor, a wall and a ceiling, and join another by cable round a corner: the block has a socket where the cable meets it, and the lights go from one amber strip to blue.
- [ ] Open the screen: move cards between the trays, find a mob by name, spare a player by name, and read the line in gold after each.
- [ ] Let a zombie come: the lights turn orange, the turret swings to it smoothly and its bolts leave the muzzles.
- [ ] Have a player it spares stand in its line of fire: the bolts pass through them.
- [ ] Take the controls while it shoots, then let go: it goes on by itself.
- [ ] Cut the cable, then mend it.
- [ ] Look through the trays with the whole modpack loaded: every mob has its picture, and one that has none shows its name.

## 2026-12-29: a turret's health, its wreck and the Turret Wrench (WP-18i, unreleased)

Headless: 586 required GameTests in all, 27 of them in the `turret_health` batches. A shot hurts a turret by its Damage and Block damage together, on its base as on itself; armour takes its share; a full shield takes hits from every side first and passes on what it cannot take; a barrel shield covers the front alone, its open middle lets a shot through and no blast; a shield fills in ten seconds after eight without a hit, for 50 FE a point, and is down without power. An EMP drops the shield, empties the base and stops it for ten seconds, seven under a Faraday Warden with one ring, which does not save the power. The owner, their team, allies and an admin in creative never hurt it; a stranger, a mob and a blast with nobody behind it do; no player where the server or the region denies PvP, and any that may fight there in a region that protects blocks. An arrow, any other shot, an explosion (less further off, none behind obsidian), a rocket once by both its damages, a blow by how rested it is, and another player's turret all hurt it; a snowball does not. Out of health it stays with every part, lets its gunner go, aims at nothing, draws nothing and is none of a totem's three; a raider then mines its base and AI block; the wreck lies where only its owner's side picks it up, survives lava, blows, blasts, an hour, a save and the void. Within ten seconds of a hit it is neither repaired, lifted off, picked up nor mined by its owner, and a wreck moved to another base waits there; an overheat costs a twentieth and never the last; damage goes along when it is lifted off, taken apart, built again and saved. The wrench turns, takes the turret and then the base with its rounds, one use a press; repairs a quarter for one ingot of the chassis's metal, never a raid kit's, and names what is missing; does nothing for a stranger; and changes its mode only while sneaking.

The wrench follows A of each choice in `tools/preview/turret_wrench_concepts.html`: the Spanner, the Dial, Smoke and Sparks, and the Ripple. The dial, the smoke, the scorched wreck, the ripple and the ring's health are drawn by a client, which no headless test opens.

To try in a client:
- [ ] Hold the wrench, sneak and turn the wheel: the dial turns, the hotbar stays where it is; look at a turret and the line under the dial says what a click would do.
- [ ] Turn, pick up and set a turret on a floor, a wall and a ceiling.
- [ ] Shoot a turret as another player: smoke below half health, sparks below a quarter, and at none it leans, scorched and dark.
- [ ] Try to repair it at once, then after ten seconds, with the right ingot, with another metal and with none.
- [ ] Shoot each shield: a ring of light runs from the hit, and it opens from there when it breaks; shoot through the open middle of a barrel shield.
- [ ] Mine the base from under a wreck as a raider, walk over the wreck, then have its owner do so.
- [ ] Fire by hand while someone shoots the turret: the ring shows its health and shield going down.
- [ ] Hit a turret with an EMP, with and without a Faraday Warden near it.

## 2026-12-29: a turret's motion, sounds and many together (WP-18j, unreleased)

Headless: 595 required GameTests in all, nine of them in the `turret_motion` batches. The 16 nearest of a crowd are drawn in full by the frame before, without flicker at the edge and with none where the config says none; the sweep goes from side to side in six seconds with no jump, each turret from its own place in it; clients are told once when a turret starts watching, finds someone, stops or is held by an EMP, and one who comes later is told the same; every word of a turret's packet comes through whole; losing its power and getting it back is heard, at most once in five seconds each time it changes; the wrench is heard as it lands and only for work done; a shot's sound is left to each client; what is stored as one shape moves as one; and every model and sound the code asks for is there.

The motion follows `tools/preview/turret_motion_concepts.html`: Sweep, Clean Kick, Tap and Gun Portrait.

Seen in a client, in a scratch copy of the mod: turrets of both chassis on a floor, a wall and a ceiling, a wreck, one without power, the Turret Assembler, the item in the pack and in the hand, the wrench's Tap, the Sweep, and 64 turrets firing; the stored shapes against the plain drawing they replace.

Frames a second in that client on one machine, at 1708 x 960 with Embeddium and Entity Culling, the mean of two rounds of five seconds; "drawn plainly" is every turret in full, each face sent every frame:

| | No turrets | 64 in view, drawn plainly | 64 in view | 64 firing, drawn plainly | 64 firing | 64 behind a wall |
|---|---|---|---|---|---|---|
| No shader pack | 1,020 | 111 | 510 | 102 | 456 | 1,014 |
| Bliss shaders | 166 | 32 | 57 | 30 | 53 | 154 |

To try in a client:
- [ ] Leave a turret with an AI block alone: its head sweeps slowly; let a zombie come and it snaps round with a chirp.
- [ ] Hear a laser, a round and the Siege Bore, the motor as the head turns, a shield hit, a shield break, a wreck and the power going and coming back; the subtitles name each.
- [ ] Use the wrench on a turret in each mode: it is raised, lands with sparks and a knock, and its worm wheel turns.
- [ ] Look at turrets of different builds in the pack, in the hand and on the ground: each shows its own head and barrels.
- [ ] Walk up to a crowd of turrets: the nearest fill in their detail with no flicker.
- [ ] With a shader pack: a shield is its lines alone, and the turret inside it shows.

## 2026-12-29: the turrets' texts, JEI pages and loot (WP-18k, unreleased)

Headless: 598 required GameTests in all, three of them in the `turret_texts` batch. The base, the AI block and the cable each have two lines of their own on their tooltip, the cable's with this server's reach; the pages for the base, the AI block and the wrench say the rounds, power, distances, times and numbers the game goes by as it is shipped, and the Weapon Fabricator's names turret parts and Turret Rounds; the turret a page shows is one the server can build. The two loot rules draw from nine Engrams, the turret's at 1 in the rare chests and 0 in the ordinary ones, and of 3,000 drawn from the rare chests about a tenth are the turret's.

In a client with JEI 15.74: the base, the finished turret, the AI block, the cable, the wrench and the Weapon Fabricator each have one information page, and the wrench's and the turret's were read on the screen.

The figures on the pages are the ones the mod ships with: a server that changes its config does not change the words.

## 2026-12-29: the turrets looked over once more (WP-18l, unreleased)

Headless: 609 required GameTests in all, 11 more than before. Water and lava, from a bucket or flowing for four seconds, leave a base, a turret, an AI block and a cable standing. A machine that asks how hard a block is finds a standing turret, its base and its AI block as hard as bedrock, while their owner mines them as fast as any machine; under a wreck they are blocks like others. The turret's blocks and the Turret Assembler are in `forge:relocation_not_supported`. A gun's wait for its next shot runs out while it sees nobody, and is no shorter for a turret lifted off and set again; a tapped trigger heats a gun as much as a held one. A turret turned by its base keeps its barrels where they pointed. No working turret is set on a base within ten seconds of a hit there. Each steal has its own three turrets, picked as it begins, and one set in the place of another is none of them. TNT lit by redstone and an end crystal hurt a turret; a player's blows count at most twice a second. A gunner who changes dimension or leaves has their hands back at once. Rounds put in by a shift-click are saved. A card clicked twice in the AI block's screen stays where the first click put it, and the block says WRECKED over a wreck.

With Create 0.5.1j in a scratch copy: a mechanical drill at full speed worked for fifty seconds on a standing turret and on its base and broke neither, while the drills beside it broke stone in under five seconds and an empty base in ten.

Three older tests that failed at times do so no longer: one did not wait for its ground, one counted ten seconds while something else could hit its turret, and one looked for a dropped turret too close by.

In a client, from pictures: the base screen draws its map in one go; the AI block's screen says WRECKED over a wreck and keeps each creature's picture on its own card; a scope that is open closes as a turret's controls are taken, and its key does nothing there; 64 turrets look the same before and after `/reload`, and with fewer shapes kept stored than are in view.

- [ ] Turn a turret with the wrench while it aims: the base turns under it, and the barrels swing back at their own speed.

## 2026-12-29: turret components and the Component Factory (WP-18m, unreleased)

Headless: 629 required GameTests in all, 20 of them for this. The seven components cost and give what the changelog says, and a client hears the same; a datapack's recipe the machine has no spaces for is refused. Each space takes only what its line asks for, an upgrade goes only in its own, and a raid kit's items go nowhere. The three ports are on the back alone in all four facings, and a cable fits every side; the ingredient port refuses all else, keeps a space for each kind, gives nothing back and shares what both lines want; an output port gives what it is set to. A job takes its ingredients and charge at its start and gives its piece after 200, 140 or 100 ticks for 1,000, 1,500 or 2,000 FE. A line stands without ingredients or power, at 64 finished, on a redstone signal at any of the four spaces, and while an EMP holds it, and goes on from where it stood. Another component gives back all that the last one held, a job under way and its charge too. Broken by any of its spaces in the middle of a job it drops all that went in, once; saved, loaded and moved by `/clone` in every facing it keeps its jobs and drops nothing. The screen's clicks count only from that machine's own open screen, in reach. Each of these rules was taken out in turn, and a test failed each time.

The look follows `tools/preview/component_factory_refined.html` and `tools/preview/turret_components_concepts.html` (Loose Pieces).

Seen in a client, in a scratch copy of the mod: the factory in all four facings and from behind, bare, with one Speed Upgrade and with every upgrade; the shutter rolling up; both chambers at work; the screen with one line, with two and out of power; the nine items in the pack and one in the hand; and the chambers with a shader pack.

Frames a second in that client on one machine, at 1708 x 960 with Embeddium and Entity Culling, the mean of two rounds of five seconds, each factory with both lines and every upgrade:

| | No factories | 64 at work in view | 64 standing in view | 64 behind a wall |
|---|---|---|---|---|
| No shader pack | 1,013 | 560 | 599 | 1,018 |
| Bliss shaders | 157 | 149 | not measured again | 153 |

On the server 100 factories take about 0.05 ms a tick or less, at work or standing.

To try in a client:
- [ ] Put pipes of Mekanism, Ender IO or AE2 on the three ports: ingredients go in above, components come out below, and a pipe anywhere else finds nothing.
- [ ] Set a row of factories to make a Servo Motor from raw metal, one to a component, with pipes between them.
- [ ] Hear the shutter as a Second Line goes in and the welders at work, and see their subtitles.
- [ ] Set each port in turn to line 1, line 2, both and shut, and see what comes out.
- [ ] Shift-click ingredients and upgrades in, and finished components out.
- [ ] Hit a factory at work with an EMP: its lamps go dark, and the job goes on afterwards.

## 2026-12-29: turret parts from components (WP-18n, unreleased)

Headless: 636 required GameTests in all, seven of them for this. Every turret part asks for the components the changelog names, no other part asks for any, and a client hears the same. Without its components, or with one too few, a part is not made, nothing is spent and the machine says what is missing; with them it takes exactly that many, its metal and its charge. The second slot takes the components turret parts ask for, and with a job card in, a pipe brings only the one its part wants. A part whose component nothing on the server can be is not offered. The Turret Base and the Turret AI Block are crafted from components, the AI block with a Tier II Weapon Core alone. A turret part's recipe page shows its components, each component has a page of its own in the order of the factory's screen, one whose ingredient the server lacks has none, and the Component Factory's information page tells the server's own figures and names all seven. Each of these rules was taken out in turn, and a test failed each time.

Seen in a client with JEI, in a scratch copy of the mod: the Weapon Fabricator set to a Heavy Chassis with its Servo Motors missing, the recipe pages of a Heavy Chassis and of the components, and the start of the factory's information page.

To try in a client:
- [ ] Make a turret from raw materials alone, through factories and the Weapon Fabricator, and take it apart: the parts come back, not the components.
- [ ] Click the gold bar under the chambers in the factory's screen: its recipes open in JEI.
- [ ] Plan a turret in the Turret Assembler with EVERY PART: the line of what is still to make names the metal and the components of each part.
- [ ] Set an Applied Energistics 2 pattern for a turret part, its components with its metal.
- [ ] Look up the Turret Plate in JEI with a mod that brings steel.

## 2026-12-29: the Turret Controller Hub's console (WP-19a, unreleased)

Headless: 649 required GameTests in all, thirteen of them for this. The console stands in six spaces and only where all are free, takes power in each of them, goes as a whole and drops itself once, with its upgrades. Each upgrade goes in its own hollow, two Radius Upgrades and one of the others, only from the owner's side, shows on the console and comes out again. The Hub draws 400 FE a second and 200 more for each turret it reaches wirelessly; without that, or under an EMP, it is dark, commands nothing and keeps its turrets. Its cable meets it from behind, beside and below, reaches 64 blocks and joins turrets at their base or at their AI block, never another side's. It takes eight turrets, the nearest first, and a turret answers to one Hub at a time. Wirelessly it needs an upgrade at both ends and reaches 32, 48 or 64 blocks. A base set on its AI block keeps it on a shared cable. The Hub is saved and moved with a clone command whole. Each rule was taken out in turn, and its test failed each time.

On the server one look at what a Hub reaches takes about 0.16 ms with 100 turrets on one cable, and 1.4 ms in a solid heap of cable; a Hub looks when something changed or every ten seconds. Between looks thirteen Hubs take less than 0.001 ms a tick.

Seen in a client, in a scratch copy of the mod: the console bare, with every upgrade, dark, and orange after an attack, from the front, both sides and the back; its cable; an AI block with and without its aerial; the icons in the pack. 64 Hubs in view with every upgrade: 450 to 464 fps, against 455 to 466 without them. Not measured with a shader pack.

To try in a client:
- [ ] Place a Hub: its keys face you, and it stands only where three blocks side by side and the three above them are free.
- [ ] Put each upgrade in with a right-click: it shows in its hollow. Sneak with an empty hand to take them out again.
- [ ] Lay Turret Cable from behind, beside and below the Hub to a turret's base and to an AI block, right-click the Hub, and see how many turrets it reaches; cut the cable and mend it.
- [ ] Put a Wireless Upgrade in the Hub and in an AI block without cable between them: the AI block carries an aerial, and the Hub counts its turret.
- [ ] Attack one of its turrets: the Hub's lights and screens turn orange, and blue again a few seconds later.
- [ ] Stop the Hub with an EMP or take its power: it goes dark, and its turrets go on shooting by their AI blocks.

## 2026-12-29: the Turret Controller Hub's screen and its orders (WP-19b, unreleased)

Headless: 658 required GameTests in all, nine of them for this. The screen opens for the Hub's own side alone, shows each turret with its state, health, rounds and power, is told again only when something changed and at once after an order, and closes for a player who walks off or when the Hub is gone. A turret that holds its fire has no target and lets one go at once; it is free again when the Hub is cut off from it, has no power, or is mined. All hold fire asks each turret with an AI block. An order needs its own screen open, a player of the side of the Hub, the turret and the AI block, and a turret in reach. A name is cleaned, twelve letters long at most, saved, and stays when the turret is lifted off. Copied AI settings are each turret's own from then on. The AI settings opened at the Hub close when the Hub no longer reaches the turret, and the block's own hollow cannot be used from there. Upgrades go in and out once a click, the player's own and never a raid kit's. Volley marks need the upgrade, are saved, and go with a turret that leaves the Hub's list.

Seen in a client, in a scratch copy of the mod: a row of seven different turrets, one hurt, one wrecked, one out of reach, one without an AI block; an attack; held and marked turrets; settings being copied; a name being typed; the AI settings opened at the Hub and at the block; the Hub without power and under an EMP. With the screen open and JEI's list beside it: 159 to 190 fps, against 264 with no screen. Not seen: a turret reached wirelessly in the row, and the screen with a shader pack.

To try in a client:
- [ ] Right-click a Hub with several turrets on it: they stand in a row as they were built and turn as the real ones do.
- [ ] HOLD FIRE one of them with a mob near: it stops, the others go on; FREE FIRE, and it shoots again. Then ALL HOLD FIRE.
- [ ] AI TRAYS, move a card, BACK TO THE HUB; then COPY AI TO, click two other turrets and COPY TO 2.
- [ ] RENAME a turret, typing the letter of your inventory key: the screen stays open.
- [ ] Click each hollow with and without its upgrade in your inventory, on the Hub's screen and on an AI block's.
- [ ] Cut the cable, and stop the Hub with an EMP, with its screen open.

## 2026-12-29: turrets fired from the Turret Controller Hub (WP-19c, unreleased)

Headless: 675 required GameTests in all, 17 of them for this. TAKE CONTROL gives a turret of the Hub to a player with its screen open and closes the screen, and refuses one that is manned, unpowered, held by an EMP, wrecked, out of the Hub's hands or on ground the player's game does not have. At the Hub a gunner holds on through a push and a hit, and lets go by sneaking, by death, by going more than eight blocks from the Hub, and when the Hub has no power, is held by an EMP, is cut off or is mined. The wheel goes round the row past turrets that cannot be taken, and nobody fires faster by going from one to the next. In a volley the marked turrets turn to the point under the crosshair, fire only on the trigger, from their own rounds and with their own heat, and hold their fire where they cannot hit it; it needs its upgrade, goes on from turret to turret, takes in one marked or powered later and none that another player fires. Against someone close enough to steal a totem a volley and turrets that work by themselves share one limit. Players are hurt only where the Hub too may fight.

Seen in a client, in a scratch copy of the mod: TAKE CONTROL by its key, the view over the barrels with the turret's name, the wheel, the jump key, six turrets hitting one mob with a gold mark for each of the five that fire along, and the view back at the console after sneaking. Not seen: a turret 64 blocks away, a volley with a shader pack.

To try in a client:
- [ ] TAKE CONTROL of a turret, turn it, fire, and sneak: you look at the console again.
- [ ] The wheel goes to the next turret and back, past one without power.
- [ ] Mark three turrets with ADD VOLLEY, take one and press the jump key: they turn to your crosshair and fire together; turn to where one cannot reach and its mark goes grey.
- [ ] Have someone hit you at the console while you fire: you see your hearts go down, and can go on.
- [ ] Take a turret near the edge of the Hub's reach with a short render distance.

## 2026-12-30: the Turret Controller Hub's motion and sounds (WP-19d, unreleased)

Headless: 681 required GameTests in all, six of them for this. Within 20 blocks of a Hub a player is told who fires from it, each shot and whether a volley is on; its turrets are told only to those who may use it, and no longer once they may not, and what a client gets with the ground says only whether it hums. A turret's place, heading, health, rounds or power and target are told as they are, and of one out of reach only its place. The hum is turned off and on at the Hub's screen by its own side, and stays so when the ground is loaded again. Each sound is heard once at what it belongs to, and several orders at once as one. Each of 25 rules was taken out in turn, and its test failed.

Seen in a client, in a scratch copy of the mod, without a shader pack and with Bliss: the pictures of seven turrets, one hurt and one wrecked, at rest and in a fight; the plain pictures of a player who may not use the Hub; the pictures opening and closing; a player drawn at the levers from behind and from the side; the hum key. Counted there, not listened to: the hum starts beside the Hub and not when it is turned off, five blocks further away or without power, and taking control, the wheel and the jump key each play their sound once to the gunner.

64 Hubs in view with every upgrade, measured on battery: 342 fps, against 309 to 424 without them; with Bliss 136 to 150 fps, against 154 to 156. Hubs behind the viewer cost nothing that could be measured. The four nearest within 16 blocks move, and the others stand at rest; with a shader pack the levers and the other small pieces are drawn on the eight nearest within 12 blocks.

To try in a client:
- [ ] Stand at a Hub with turrets around it: each is on the middle picture where it stands. Hurt one, and empty one of its rounds.
- [ ] Look at the same Hub as a player of another team: the pictures are plain.
- [ ] Have someone fire from the Hub and watch them: both hands are on the levers, and what they hold is not drawn. From further back than half a block they stand as they are.
- [ ] Take its power and give it back.
- [ ] Listen to each sound and to the hum; turn the hum off and on at the screen, with someone else beside you.

## 2026-12-30: the Turret Controller Hub's texts, and the Hub looked over once more (WP-19e, unreleased)

Headless: 688 required GameTests in all, seven of them for this. Water around a Hub for four seconds leaves its six blocks standing, and no block of the mod is one that a flood takes away. A turret held by its Hub holds its fire from the moment the Hub is loaded, unless the Hub was dark when it was saved. It takes no place among the three at a totem. Another player's turret takes no damage from a shot fired from a Hub that stands where PvP is denied. An AI block filled where it stands, as by a clone, is reached wirelessly at once, and one that is mined drops its upgrade. The wheel and the jump key each count at the pace a player turns and presses them. The Hub's page in JEI says the figures the server's settings begin with. Each rule was taken out in turn, and its test failed.

Seen in a client, from pictures, in a scratch copy of the mod: the Hub's page in JEI, for the Hub and for the Volley Upgrade; the view of a turret 46 blocks from a gunner whose render distance is two chunks, with the line that says so, and of one close by, without it. Counted there, not listened to: a turret that overheats is heard once by the one who fires it from the Hub. The button let go just as the wheel turns was not tried there.

To try in a client:
- [ ] Fire from a Hub, turn the wheel and press the button in the same moment, then let go: the turret stops. On a server with some delay it shows best.
- [ ] Listen to a turret overheat while you fire it from the Hub.

## 2026-12-30: the hidden turret bases stand and hide (WP-20a, unreleased)

Headless: 699 required GameTests in all, eleven of them for this. One item places all eight or all twenty-seven spaces on a floor, a wall or a ceiling, about the space that is clicked, and in a hole of its own size wherever the bottom is clicked. It is refused with something or someone in the way, touching any other base even by a corner, and with one space in a region closed to its placer. Broken in any space it goes whole and drops one item, and none by hand or in creative; a clone or a fill doubles nothing; no piston moves it. A full block disguises the clicked face, or with a sneak the whole side, and is not used up; glass, leaves, slabs, stairs, chests, furnaces and the bases themselves are no disguise. To a player of another team a middle click and the name shown are the disguise's, and their block goes against it; its owner's team and an admin in creative see what it is. It sounds, maps and takes joined textures like its disguise, and is the same after the ground is loaded again. Both recipes craft it.

Seen in a client, from pictures, in a scratch copy of the mod with Embeddium, and in part with Bliss: both sizes bare on the ground, on a wall and under a ceiling; a small one in a wall of planks, a large one in a wall of stone and one in the grass, none to be told from the blocks around it; one with four looks; both items in the hotbar and one in the hand; Jade and the debug screen naming grass to another team, and Jade the base to its own side; the dust of a hit.

64 large ones in view, measured on battery: 844 to 849 fps bare and 823 to 842 disguised, against 828 to 846 on empty ground and 825 to 836 with plain stone in their place; with Bliss 147 to 148 fps in each case. They are drawn with the ground, like any block.

To try in a client:
- [ ] Place both on a floor, a wall and a ceiling, and in a hole of their size.
- [ ] Disguise one face, then a whole side with a sneak, with a log, a plank and grass.
- [ ] Have someone of another team look at it in survival, with Jade and with the debug screen, and place a block against it. An admin in creative sees the base.
- [ ] Walk over it and break it: it sounds like what it shows.

## 2026-12-30: the hidden turret bases open, fight and shut (WP-20b, unreleased)

Headless: 714 required GameTests in all, fifteen of them for this. A base stays shut for its owner's side, for whom its AI block spares, for an invisible player and for anyone more than eight blocks from its middle; it opens for a raider behind a wall, takes five seconds, waits with its turret up without a shot, shoots them once it sees them, stays five seconds after they are gone, sinks and shuts. One hit from far away brings it all the way up. A slab over any space of its doors keeps them shut, and one put there while they open shuts them; without power or under an EMP they stay where they are, half open or up, and go on afterwards. An EMP reaches the base by its nearest block. In all six directions the turret rises to its own size and with nothing of its base in its shots' way. Whoever stands on the doors is lifted. Shut, a hit on any space does half, past the shield, and opens it; up, the shield takes it whole. Others make no headway on any space while a working turret is in it, and no blast, Wither or machine takes one; with a wreck in it anyone mines it. Mined while up, it drops one base, one turret and its rounds. The small one refuses a Heavy Chassis; a wrench does nothing on a shut one for anyone but its side. AI blocks, cables, pipes and the Hub join it on every side but the doors. Told to hold its fire by the Hub it opens for nobody; controls taken from the Hub open it, and it fires only once up. Of four turrets near a totem it is counted open or shut, and as the fourth it does not open for a thief. A client is told nothing of the turret while it is shut, and never whose it is. With Region Guard, no turret goes in that would rise into ground closed to its owner.

Seen in a client, from pictures, in a scratch copy of the mod with Embeddium: both sizes shut, half open and with the turret up, on the ground, on a wall and under a ceiling, bare and in grass, stone and planks; the seam round shut doors in the grass from two blocks off.

64 large ones in view, measured on battery: shut 796 to 824 fps, against 795 to 855 on empty ground; all half open or all with their turrets up 334 to 340. With Bliss: shut 146, on empty ground 146 to 147, open or up 44. The sixteen nearest show their pipes and lift (the client setting `inFull`; with a shader pack only within twelve blocks); the others a plain well.

To try in a client:
- [ ] Put a turret in each size by a click, load it, power it, and set an AI block under it. Come near as a player of another team, and from behind a wall.
- [ ] Watch it from the side it opens to: the doors slide into the walls and nothing passes through anything.
- [ ] Stand on the doors as it opens. Put a block on them.
- [ ] Take its controls from the Hub while it is shut: the view is over the barrels as it rises.
- [ ] Shoot its wall from more than eight blocks away.
- [ ] Look for the seam in grass, stone and planks, from two blocks and from eight.
- [ ] Two players of different teams: the other one's Jade and debug screen name the disguise while it is shut.

## 2026-12-30: the hidden turret bases' screen and upgrades (WP-20c, unreleased)

Headless: 726 required GameTests in all, twelve of them for this. Each hollow takes one upgrade of the kind it is for: four for either kind in the small base, two Detection Upgrades at most; four and two in the large one; nothing of a raid kit's. The base opens in five seconds, and in four, three, two and one with one to four Deployment Upgrades, and shuts as fast. It senses 8, 16 and 24 blocks, or as far as its owner sets it below that; set to all it can, it goes on doing so with a further upgrade, and the setting is saved. TEST DOORS opens it for a second and shuts it, with a turret or empty; someone it would open for, or a hit, keeps it up as ever; without power, under an EMP, with a block on the doors or with a wreck in it nothing moves and it says why. Only its owner's side opens the screen, from any of its spaces, and only from an open screen near the base is anything asked of it. A turret goes in from the cursor and by a shift-click if it fits and stays where it was if not. A shift-click sorts rounds and upgrades and brings them back. Pipes reach no upgrade. Mined, picked up by the wrench or cleared by a command, no upgrade is lost or doubled. Shut, no client is told what is in it but one with its screen open. Both recipes make their upgrade.

Seen in a client, from pictures, in a scratch copy of the mod with Embeddium: the screen of both sizes, shut, opening and up, in the ground, standing on it, in a wall and under a ceiling, with a block on the doors, without power and without a turret; the upgrades' icons in the hotbar; the upgrades in the hollows of an open base. With the screen open 334 to 433 fps. With Bliss the screen of a large base in the ground was looked at too, shut and up: 101 to 135 fps with it open, 152 without.

To try in a client:
- [ ] Open the screen of a base in a floor, a wall and a ceiling: the blocks beside it in the picture are those beside it in the world.
- [ ] Put each upgrade in and take it out with the screen open: it shows in its hollow at once, and the seconds and blocks follow.
- [ ] TEST DOORS with none and with four Deployment Upgrades, and watch the base itself too.
- [ ] Drag the bar under SENSES WITHIN, close the screen and open it again.
- [ ] Drop a turret on the picture; try one with a Heavy Chassis on the small base: the screen says why it does not go in.
- [ ] TURRET OUT within ten seconds of a hit: the screen says to wait.
- [ ] BARE WALLS, then disguise it again.

## 2026-12-30: the hidden turret bases move and sound (WP-20d, unreleased)

Headless: 730 required GameTests in all, four of them for this. The doors slide only once they have dropped and bounce a little at the bottom; the lift comes up only once the doors are out of its way, in three pulls with a rest between them; up, all has moved. Each moment that has a sound or a knock comes once and in order, opening and shutting, with none and with four Deployment Upgrades. A client hears a base it sees move from the start, and none it comes upon half open; the machine shakes at a knock and is still again after it. The sounds are heard within 16 blocks. An upgrade fitted to a shut base, and a Turret Wrench used on one, are heard by that player alone; at an open base by everyone near.

Seen in a client, from pictures, in a scratch copy of the mod with Embeddium: a base opening and shutting in the ground, in a wall and under a ceiling, with the grit of grass and of planks; which sounds were played, and in what order, from a log; the screen, shut, opening and up. 64 large bases in view, plugged in: 775 to 785 fps with none, 780 to 783 shut, 314 to 319 with their doors open or their turrets up. With Bliss 140 with none or shut, 49 to 51 open.

To try in a client:
- [ ] Listen to a base open and shut, with none and with four Deployment Upgrades, close by and from 15 blocks.
- [ ] Set off five bases together: the nearest are heard, and it is no din.
- [ ] Particles on Decreased and on Minimal: less grit, and none.
- [ ] Fit an upgrade and use the Turret Wrench on a shut base with another player beside you: they hear nothing.

## 2026-12-30: the hidden turret bases' page and audit (WP-20e, unreleased)

Headless: 740 required GameTests in all, ten of them for this. The information page says the figures the game goes by. A Turret Controller Hub gives no control of a base with a block on its doors and says why, leaves it out of a volley, and lets its gunner go when its doors are blocked as they open. A Faraday Warden answers for a hidden base by whichever block of it is in reach. Shut, a base tells a stranger nothing: not one who digs at it, holds a Turret Wrench to it or sets a base beside it. A hit on one that cannot open is not heard. A turret knocked off falls before the doors. Stopped by an EMP as it opens, clients are told that its doors stand, and that they go on after it. Shut, it sends nothing as its charge changes. In the ten seconds after its turret's last hit a base, hidden or not, is neither mined nor picked up by its own side; a raider can mine it, and the wreck comes off at once.

Seen in a client, from pictures, in a scratch copy of the mod: the information page, from the upgrades and by its tab from the bases; the Turret Wrench's dial on a shut base of one's own, on a stranger's, on plain stone and on an open base.

To try in a client:
- [ ] Two players of different sides: one hides a base, the other looks for it with a Turret Wrench, a pickaxe and a base in hand.
- [ ] Set off an Arc Grenade by a base as it opens: the doors stop, and go on after it.
- [ ] Take control of a base from the Hub, and have someone set a block on its doors as it opens.
- [ ] Knock the turret off a base in a ceiling: it lies below.

## 2026-12-31: the two alarms watch, go off and hide (WP-22a, unreleased)

Headless: 758 required GameTests in all, eighteen of them for this. A turret that finds someone sets a joined alarm off, a hit on one without an AI block does, and a hidden base does while it is still on its way up, but not for a test of its doors; it stops ten seconds after. Cable joins it on any side but its front, to a base or to its AI block, and only to its owner's side; standing beside a base does not, and a cut cable joins nothing. Of ten turrets on its cable it has the nearest eight. A Turret Controller Hub joins it to all its turrets, by cable or with a Wireless Upgrade in both, within the Hub's reach and while the Hub has power. Redstone at its back sets it off for as long as it is there, at a side it does nothing; its own signal, on every side but its back, does not hold it on when it is led round; redstone that came while it sounded counts two seconds after. Its owner's side silences it, for five minutes, and has it heard again; a stranger does not. It draws 2 FE a tick quiet and 40 sounding, is dark and gives no signal without, and does not stutter on a trickle. An EMP stops it at once and it goes on after. Anyone can mine it, and it drops once, with its upgrade. A block before the Fold-out Alarm keeps it shut while it sounds. A full block disguises it on every face; a stranger is told that block, their click passes over it, and no game is told more than its look. It is saved with all it knows. Both are set on whichever side is clicked, and are made as agreed.

Seen in a client, from pictures, in a scratch copy of the mod: both alarms, quiet and set off, on the ground, on a wall and, the Beacon, under a ceiling; the Fold-out Alarm disguised as grass and as stone bricks, not to be told from what is round it while it is shut; both in hand.

To try in a client:
- [ ] Join an alarm to a turret by cable and have someone of another side walk up: it lights and folds out, and doors or lamps beside it switch.
- [ ] Disguise a Fold-out Alarm in a wall; a player of another side finds only the wall, by its name, its sound and with a block in hand.
- [ ] Set an alarm off by a lever behind the wall it is on, and silence it with a click.
- [ ] Set off an Arc Grenade by one that sounds: it goes dark, and comes back.

## 2026-12-31: the alarms' looks, motion and sirens (WP-22b, unreleased)

Headless: 762 required GameTests in all, four of them for this. The Fold-out Alarm's lamp climbs only once its plates are out of the way, never goes back as it comes out, and no plate goes through its stop; it is out in nine tenths of a second and in in one and four tenths. The lamp turns quickly while it sounds, slowly while it is silenced, not before it is out, and stands when it is quiet. A client that comes upon one that is out finds it out; without power it stands half out, and goes on after; its front is the wall's again only once it is all the way in. Each siren keeps its time, stays within the pitches the game plays, and is made to fade out by 32 blocks. Which siren an alarm sounds is saved and told to who is near. Every shape the game draws of them is there.

Seen in a client, from pictures, in a scratch copy of the mod: the Beacon on the ground, on a wall and under a ceiling, quiet and sounding; the Fold-out Alarm shut, half out and out, plain and disguised as grass and as stone bricks, and its seam from two blocks; the beams with and without the Bliss shader pack; the Fold-out Alarm in hand. The game was told to play each siren in its time. Nobody has listened to them yet.

To try in a client:
- [ ] Listen to an alarm's Wail near by and from 30 blocks, and to two alarms at once.
- [ ] Watch a Fold-out Alarm come out of a wall and go back in, plain and disguised.
- [ ] Set off an Arc Grenade by one that is half out: it stops there, and goes on after.

## 2027-01-01: the alarms' screen (WP-22c, unreleased)

Headless: 768 required GameTests in all, six of them for this. An alarm's screen opens for its owner's side alone, from within eight blocks, and a disguised one tells a stranger nothing of it. A click silences one that sounds; sneaking opens its screen and silences nothing. Orders are taken only from a player who has that very screen open: each siren, silencing and being heard again, a test, the disguise coming off, an upgrade from the inventory and back, once; an order there is none of, or that does not fit how the alarm stands, does nothing. A test sounds for three seconds with its signal, no longer for a second click, and not at all without power. The screen says which turret set it off and how, or that it was redstone, and that a block before it keeps it shut; it shows eight turrets, those that set it off first, and how many more there are. What it shows arrives as it was sent.

Seen in a client, from pictures, in a scratch copy of the mod: the screen of both alarms on the ground, on a wall and under a ceiling, quiet, sounding, without power, disguised, with five turrets joined and one of them hit. A made-up mouse picked a siren, set the volume, took a disguise off, ran a test and fitted an upgrade, and the server did each.

To try in a client:
- [ ] Pick each siren and listen; set the volume to silent, half and full while an alarm sounds.
- [ ] Two players by one alarm, one with the volume turned down: the other hears it as before.
- [ ] Silence an alarm from its screen and watch the time run down.
- [ ] Join an alarm to a Hub by a Wireless Upgrade in both, and see the Hub's turrets in its screen.

## 2027-01-01: the alarms' page and audit (WP-22d, unreleased)

Headless: 771 required GameTests in all, three of them for this. An alarm that was set off still says why on its screen after it was saved and loaded, and a quiet one says nothing of it. Water and lava take no alarm's place. An alarm's light stops at a wall, whichever of the six sides the alarm faces, goes through glass, and goes on again when the wall is gone. The alarms' page in JEI says the figures the game goes by.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack and with Bliss: live Arc and Plasma Grenades with their rings, a turret's muzzle flash, the Range Target's light and an Alarm Beacon's beams are faint in both, where the pack drew the grenades, the flash and the target's light solid or black. The start of the alarms' page in JEI, which scrolls.

Frame rate with 64 alarms (half Beacons, half disguised Fold-out Alarms) in view, on a Mac on battery, two readings each: without a shader pack 696 and 693 with no alarms, 680 and 689 quiet, 453 and 456 all sounding, 905 and 914 all sounding behind a wall; with Bliss 143 and 145 with no alarms, 117 and 116 all sounding. Quiet and behind a wall with Bliss were read in another run, whose empty ground gave 103 and 110: 97 and 100 quiet, 137 behind a wall. The wall figures are with Entity Culling, which a wall close before the view also helps by hiding the ground. With a shader pack an alarm more than eight blocks away is drawn from fewer faces. The server's tick did not measurably change.

To try in a client:
- [ ] The alarms' page in JEI, from both alarms.
- [ ] Listen to each siren, alone and with two alarms at once.
- [ ] Two players on different sides by a disguised Fold-out Alarm: what each sees of it, shut and out.
- [ ] Shoot a Range Target with a shader pack on: each hit leaves a gold mark that fades.

## 2027-01-01: the Siege Turret built, carried, placed and unfolded (WP-21a, unreleased)

Headless: 793 required GameTests in all, twenty-two of them for this. Each of the three Siege Turrets takes its own parts alone and no more than its chassis carries; its figures, its parts' costs and the shells' recipe are as written. The Turret Assembler builds one with three barrels and a lens and takes it apart again, and keeps what an older save of it held. One fits a slot, and its carrier is slowed once, however many they carry. It is set down whole on a floor with solid ground under its middle, never where a block, a player or another turret's base stands in the way, where a region forbids it, or from a forged item. It takes ten seconds to stand, can be hurt meanwhile, and has its shield only after. The Turret Wrench folds it in three seconds and hands it over with its shells; it stands up again if it is hit, or the one who asked walks away or leaves. An EMP stops it. Nobody else can mine or blow up a working one; a wreck can be mined, or mended and taken up by its owner's side ten seconds after the last hit. Pipes and cables reach its store through any of its blocks, and it takes Siege Shells only. Its armour, its full shield and its front shield, open before each barrel, count as written. All of it is saved. Water and pistons do not move it.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack: the three turrets folded, half out and standing, from the front, the side and behind, with both shields, and from 40 blocks; one in hand; the parts, the shell and the turrets in the inventory; the Turret Assembler's screen with three barrels and a lens, and the machine at work.

To try in a client:
- [ ] Build each of the three in the Turret Assembler, and take one apart.
- [ ] Carry one: walking is slower. Set it down and watch it unfold; fold it with the Turret Wrench, and walk off halfway once.
- [ ] Shoot one that is unfolding, and one with its front shield up from the front and from behind.
- [ ] Two players on different sides: the other can neither mine it nor fold it while it works.
- [ ] A pipe of Siege Shells and a power cable at a corner of it.

## 2027-01-01: the Siege Turret's shells (WP-21b, unreleased)

Headless: 809 required GameTests in all, sixteen of them for this. An empty hand of its owner's side takes the controls of a standing Siege Turret with Siege Barrels, nobody else's does, and they are let go as it folds, without power or under an EMP. Its barrels follow the look at 20 degrees a second, between 5 down and 45 up. A shell's reach at 45 degrees is its sheet's, 96 or 128; one thrown over a wall comes down where the mark said, when it said. One, two and three barrels spend a shell each every 80, 120 and 160 ticks, neither sooner by a tapped trigger nor at all when a shell is short. Shells leave the mouths along the barrels, closer together with a Rangefinder, and pass each other; a blow sets one off. A barrel in a wall bursts its shell at the wall. The blast hurts by the rocket's rules, breaks stone and spares a chest; five shells leave obsidian whole and the sixth breaks it, only right where they burst, only within the time, only where every mod allows it and not under Fortify. A gunner's shells break blocks while they hold the controls; their hands do not. The rules that are the shells' own were each taken out once and a test seen to fail; how far its gunner may stand from it has no test.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack: the gunner's view level, at 28 degrees and at 44, with the ring near and far and turning; three shells and two leaving their barrels; one close by; a blast; the turret reloading.

To try in a client:
- [ ] Fire each of the two shell turrets at a wall 30, 60 and 90 blocks off, and over a wall at what stands behind it.
- [ ] Break an obsidian wall with six shells.
- [ ] Listen to it fire, from beside it and from where the shells land.
- [ ] Two players: one fires, the other stands where the shells come down, and sees no ring.
- [ ] A server with a short simulation distance: shells burst in the air at its edge.

## 2027-01-02: the Siege Turret's beam (WP-21c, unreleased)

Headless: 827 required GameTests in all, eighteen of them for this. An empty hand takes the controls of a Siege Turret with Beam Barrels; the beam burns while the trigger is held, and an EMP puts it out at once; players near by are told when it starts and when it ends. The Trident's three beams meet on what its gunner looks at, the Dreadnought's lie side by side. It ends where the world stops running, and its gunner looks from below a low ceiling. Each barrel uses 1,000 FE a tick; it goes out with less than that and takes a second's charge to light. It burns 200 ticks, 300 with a Coolant Jacket, cools in 200, 100 for the Trident, and too hot it goes out for 100 and costs health; its heat cools at the same pace meanwhile. Three barrels do 60 damage in two seconds, to the first creature met and nothing behind it, and push nobody. Players are hurt only where the gunner, the turret and they may fight, and never the gunner. It hurts a turret and mines none of it, sets off a rocket, and reaches through no wall its barrel stands in. Stone, a block of iron and obsidian take the ticks they should with no lens and with each of the three, and with three barrels on one block. Stone drops as cobblestone, ore with its experience once, and snow nothing. Chests, furnaces and bedrock stand, and everything does with block damage switched off. A block it leaves is whole again, and so is another put in its place. Another mod's refusal keeps a block and is asked for once; Fortify slows it. The beam's own rules were each taken out once and a test seen to fail, but for these: the leave asked for where the gunner stands, which Region Guard also keeps by itself, and grenades that lie in its way, which have no test.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack and with Bliss: the gunner's view; the beam with its turret out of view; the beam from the side and into the sky; three beams meeting on obsidian, and three side by side on iron with cracks and dust; holes mined through iron. Without a pack only: the gunner's display as it heats and too hot.

To try in a client:
- [ ] Mine through a wall of stone, of iron and of obsidian with each lens, and watch the drops.
- [ ] Hold the trigger until it is too hot, and until its charge runs out.
- [ ] Mine something more than 32 blocks off: it breaks as fast, though the game shows no cracks at that distance.
- [ ] Two players: one fires, the other watches from the side, then steps into the beam.
- [ ] Listen to it, from beside it and from where it ends.

## 2027-01-02: the Siege Turret by itself, at a Hub, and its screen (WP-21d, unreleased)

Headless: 849 required GameTests in all, twenty-two of them for this. An AI block runs a Siege Turret from under a corner of it, before a turret on a cable, and from beside it not at all without cable; cable joins it on its sides, five blocks at most, and not on its top. By itself it lobs a shell a barrel at a raider, and its blast spares its owner beside them and every block; the hit is nobody's, and the death line names its owner. Its beam burns a raider past its owner, mines nothing, overheats and costs it health. It shoots nobody nearer than 16 blocks, sees 64, and 80 with a Rangefinder. Where players may not fight it shoots none of them and its blast harms none. It takes one of a totem's places, and without one shoots no thief. Its barrels are laid so that a shell comes down on its mark, and their line goes through the mark whichever way it is turned, for all three chassis; a wall over the straight line is seen. At a Hub it holds its fire, is fired from afar and then breaks blocks, and in a volley its shells come down where a laser points; its reload holds up no turret of another kind. Its screen opens for its own side while sneaking or with a stone in hand, and for no raider, and closes when its viewer is too far off; TAKE CONTROL, FOLD UP and UNFOLD do as they say; shells go in by shift-click; the reload and the mining are told as they stand. Twenty-one of these rules were each taken out once and a test seen to fail.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack: the Gun Deck of a Dreadnought with a shield, of one that unfolds, of a Trident and of an Open Breech; the ring round the crosshair while a beam mines obsidian; the Hub's screen with all three; a Dreadnought and a Trident firing at husks by themselves. No button was pressed with a mouse there.

To try in a client:
- [ ] Press TAKE CONTROL, FOLD UP and UNFOLD on the Gun Deck, and turn its picture with the mouse.
- [ ] Fire from a Hub, change between a Siege Turret and a laser with the wheel, and fire both in a volley.
- [ ] Mine something more than 32 blocks off and watch the ring round the crosshair.
- [ ] An Alarm joined to it, and its AI block's screen.
- [ ] Two players on different sides: one walks up to it, the other is its owner and stands between.
- [ ] All of it with a shader pack.

## 2027-01-02: the Siege Turret moves and sounds (WP-21e, unreleased)

Headless: 858 required GameTests in all, nine of them for this. A shot throws the barrels straight back along themselves, and barrels and house are home before the next shot for every build, the quickest reload included; the house never tips forward, stays within its own space and above its foot, and tips back whichever way it is turned. A burning beam's house slides and does not tip, so its barrels keep their line. The loading wheel turns one chamber a shot, only on, never past its stop, and lies still by the next shot. Unfolding and folding pass each moment that is heard once, in order; a client hears one it sees unfold and nothing of one it comes upon. Each of the twelve sounds reaches as far as it should and has a subtitle; a shell lands with its own sound and not a rocket's; the server plays neither shots nor beams itself. Sixteen of these rules were each taken out once and a test seen to fail.

Seen in a client, from pictures, in a scratch copy of the mod, without a shader pack and with Bliss: a Dreadnought, an Open Breech and a Trident firing by themselves, with the recoil, the dust, the smoke and the glowing muzzles; the gunner's own view just after a shot. Unfolding was seen without a shader pack. Nobody has listened to the sounds.

Frame rate with 64 Siege Turrets in view, a third of each machine with three barrels, on a Mac on mains power, two readings each: without a shader pack 452 and 465 with none, 332 and 335 standing, 277 and 281 all firing; with Bliss 111 and 109 with none, 49 and 49 standing, 46 and 47 all firing. With Bliss it was 31 and 30 before faces that look away were left out. 64 of them firing by themselves at 30 husks took the server 0.3 ms a tick with shells and 0.8 with beams, 5.8 at the most.

To try in a client:
- [ ] Listen to a shell from beside the turret, from 60 blocks and from 120, and where it lands.
- [ ] Listen to the beam light, hum, climb and overheat, and to one unfolding and folding up.
- [ ] Watch the Open Breech's loading wheel from behind as it reloads.
- [ ] Three or more firing at once: the nearest are heard, and none cuts out.

## 2027-01-02: the Siege Turret's pages, loot and audit (WP-21f, unreleased)

Headless: 864 required GameTests in all, six of them for this. A Siege Turret fits in no shulker box, and a smaller turret does. One so close to a totem that it could shoot nobody there takes none of the three places, and one counts as far as it sees by itself. Asking any space of a Siege Turret, a hidden turret base or a Turret Controller Hub for its store, as a pipe does each tick, loads no chunk beside it. A hit on a Siege Turret sets off an alarm joined to it by cable. No information page in JEI is longer than 520 letters, and what the turrets' pages say is what the game does. Its Engram is drawn from the rare chests, about one in eleven, and from the ordinary ones, about one in four. The rules of the audit were each taken out once and a test seen to fail.

Corrected: `breaking_the_second_block_still_drops_the_machine_and_its_contents` failed in some runs because it looked for the drops before the server ran entities in that chunk, where the game lists none. The five tests of that class wait for their ground.

Seen in a client, from pictures, in a scratch copy of the mod: the Siege Turret's page in JEI.

To try in a client:
- [ ] A backpack of the pack with a Siege Turret put into it: whether it takes it.
- [ ] Two players on different sides, one with a Siege Turret before the other's base.
- [ ] A pipe of another mod on a Siege Turret, for shells and for power.

## 2027-01-02: the Siege Hidden Turret Base stands and hides (WP-23a, unreleased)

Headless: 866 required GameTests in all, two of them for this, and ten of the smaller bases' tests run on it as well. One item places all 75 spaces in a floor or a ceiling, about the space that is clicked and in a hole of its own size; a wall refuses it, and it is not used up. Something or someone in the way, a region closed to its placer in one space, or any other base touching it keeps it out. Broken in any of its 75 spaces it goes whole and drops one item. It is disguised a face or a whole side at a time, 25 faces on top and 15 on a side, and is named as its disguise to another team. It holds 500,000 FE, which a cable fills from any side but its doors'; no pipe, hand or other way puts rounds, shells or a turret in yet. It is crafted round a Large Hidden Turret Base and not round a small one. Twelve of its rules were each taken out once and a test seen to fail.

Seen in a client, from pictures, in a scratch copy of the mod without a shader pack: bare on the ground, in the ground and under a ceiling; disguised in grass, where it could not be told from the ground; the item in the hand, the hotbar and a frame. 64 of them in view, half disguised: 524 fps against 547 on empty ground, one reading each, on mains power.

To try in a client:
- [ ] Place one in a floor and in a ceiling, and in a hole of its size.
- [ ] Disguise its top with one sneaking click, and have someone of another team look at it.
- [ ] With a shader pack.

## 2027-01-02: the Siege Hidden Turret Base opens (WP-23b, unreleased)

Headless: 880 required GameTests in all, fourteen of them for this. The base takes a Siege Turret, by a click, and no smaller turret; no smaller base takes a Siege Turret. It takes only what its turret fires, by hand or by pipe: no shells before its turret is in, none for one that burns a beam, and never Turret Rounds. From shut to up takes 160 ticks, 20 less for each Deployment Upgrade, and it senses 32 blocks, 16 more for each Detection Upgrade; told to sense less far it keeps to it. It opens for someone seventeen blocks off behind a wall and stays shut for one eleven blocks off, fires as soon as it is up, and shuts again. Without shells, with any block over its doors or in its turret's place, or for a thief at a totem where it has no place, it stays shut. Up, its turret fills three blocks by three and two high, in a floor and in a ceiling, lifts whoever stood on the doors, and is fired by hand from any of its eighteen blocks. Shut, a hit does half, and another player mines nothing of it. In a ceiling, shells and a beam hit a target on the ground, and of several hundred marks around a turret, standing and hanging, each in reach is met within 0.3 blocks. At a totem, turrets are ranked by where the turret stands. Fifteen of its rules were each taken out once and a test seen to fail.

Seen in a client, from pictures, in a scratch copy of the mod without a shader pack: shut in grass with its seam from close by, the leaves opening, the turret rising and unfolding, and up, in a floor and in a ceiling; the gunner's view from both. 64 of them in view, one reading each, on mains power with other programs running: 522 fps on empty ground, 532 all shut, 167 all up.

Corrected: in a floor the inside of an open one was not drawn, and the sky showed through.

To try in a client:
- [ ] Walk over one in a floor and under one in a ceiling, with an AI Block behind it.
- [ ] Fire it by hand from a ceiling, at a target near and one far off.
- [ ] Two players on different sides.
- [ ] With a shader pack.
