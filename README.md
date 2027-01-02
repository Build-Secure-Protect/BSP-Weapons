# BSP-Weapons

Sci-fi weapons for the Build Secure Protect (BSP) modpack: Minecraft 1.20.1, Forge 47.4.x. MIT.

Weapons are built from interchangeable parts. A **pattern** names a weapon class and the parts it takes; a **core** sets the weapon's tier; **barrels, cells, grips, optics** and the other parts are made of the pack's metals, alloys and gems, each with its own strengths; an assembled weapon **rolls** a rarity, and **augment chips** are fitted afterwards. The same system covers hand-held guns, grenades and turrets.

Planned contents:

- Hand-held and throwable: laser pistol, rapid-fire laser rifle, rail gun, projectile launcher, sniper rifle, EMP rifle, plasma grenade, EMP grenade.
- Turrets: a mounted turret built from blocks, a remote-controlled turret with a view down the barrel, an automatic turret with per-turret target settings.
- Machines: parts manufacturing, weapon assembly, weapon enhancement, turret base, turret remote, turret AI.
- A test dummy and a target block that show the damage per hit and per second of any weapon.

The mod is in development. Built so far: the part system and the part items; the Weapon Fabricator, Weapon Assembler and Weapon Enhancer; Engrams, catalysts and augment chips; six weapons (the Laser Pistol, the Pulse Repeater Rifle, the Longshot Lance, the Mag Driver, the Arc Disruptor and the Siege Launcher) and two grenades thrown by hand, the Arc Grenade (an EMP) and the Plasma Grenade; the Faraday Warden and the Grounding Charm against EMPs; the Test Dummy and the Range Target; the Component Factory, which makes turret components; the Turret Assembler, which builds the Anti-Personnel turret from its parts, and the Turret Base it stands on, where a player fires it by hand or the Turret AI Block fires it for them, and the Turret Wrench, which turns, picks up and repairs it; the two hidden turret bases, which take the look of the blocks around them and open to raise the turret inside when someone comes near, with a screen that shows the machine cut open and two upgrades to open sooner and sense further; a third and larger one, for a Siege Turret in a floor or a ceiling, whose screen is still to come; and the Turret Controller Hub, to which up to eight turrets are assigned by cable or wirelessly, whose screen shows them and gives them orders, and from which a player fires one of them or several at one point; and two alarms, the Alarm Beacon and the Fold-out Alarm, which go off when a turret joined to them finds someone or is hit and give a redstone signal; and the Siege Turret, a machine of three blocks by three by two with up to three barrels, which is built, carried, placed and unfolded, and throws shells in an arc or burns a beam that mines what it touches, fired by hand, from a Hub or by itself.

## Requirements

- Minecraft 1.20.1 with Forge 47 (built on 47.4.10; the network runs 47.4.23).
- BSP-Core 1.36.0 or newer and GeckoLib 4.7.3 or newer (both required).
- Optional: BSP-Region Guard 0.7.0 (region rules for firing, block damage and turrets), BSP-RankUp 0.6.0 (kills count for ranks), BSP-InventorySync 0.8.0 (weapons follow players between servers), Mekanism 10.4 (an EMP drains its gear and machines), Curios 5.10 (the Grounding Charm's slot), Applied Energistics 2 15.4 (an EMP turns its blocks off; a pattern provider can feed the Weapon Fabricator), JEI 15.20 (recipe pages).

## Building

`./gradlew build` writes `build/libs/bsp-weapons-<version>.jar`. The BSP mods are compiled against the jars in the sibling repositories' `build/libs` folders (`../BSP-Core`, `../BSP-Region Guard`, `../BSP-RankUp`, `../BSP-InventorySync`), so build those first. GeckoLib, Mekanism, Applied Energistics 2 and JEI come from their own Maven repositories, Curios from Curse Maven.

`./gradlew runGameTestServer` runs the headless GameTests. `-PwithBsp` also loads the optional BSP mods, `-PwithMek` loads Mekanism, `-PwithCurios` loads Curios, `-PwithJade` loads Jade, `-PwithAe2` loads Applied Energistics 2 (which needs GuideME: put the pack's `guideme-20.1.15.jar` in `libs/`).

## Documentation

- `CHANGELOG.md`: what changed in each version.
- `docs/TESTING.md`: the in-game checks for each change.
