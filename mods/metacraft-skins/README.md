# METAcraft Skins

Claimable, tradeable item skins for METAcraft: server-side, Fabric + Polymer, Minecraft 26.3. Players
need nothing but the resource pack the server sends them.

An admin hands out **Skin Tokens**. A player right-clicks one and confirms, which **Claims** the skin:
they become its **Owner**, and the token is used up. `/itemskins` opens the **Skin Menu**, where they put the
skin on any item of its **Kind** they carry, which makes it a **Skinned Item**. The Skin Menu lists every
skin on the server, oldest release first: theirs with its Look, the rest greyed out behind a pane of grey
glass until they own it (and a skin players can't get any more as a grey dye named **???** saying
"Unobtainable"). A skin has a **Look** (a
Blockbench model sent in the skins resource pack) and may have **Perks**, small effects for its Owner
while they hold or wear the item. A skin works only while its item is with its Owner; anywhere else the
item is **Away**, drawn plain. Each skin is on one item at a time: applying it elsewhere makes the old
item plain again, wherever it is. An Owner who no longer wants a skin can **Extract** it
(the Extract button in the Skin Menu), which turns it back into its Skin Token to trade or give away. A **Skin
Box** is an item a player opens to **Roll** for a Skin Token, drawn by chance from the skins the box
lists; the Classic Hats Box and the Winter Skin Box ship with the mod.

This README is the admin guide. Players get a short summary from the "How skins work" book in the Skin
Menu.

- [Installing](#installing)
- [Files](#files)
- [Writing a skin](#writing-a-skin)
- [Perks](#perks)
- [Skin Boxes](#skin-boxes)
- [Reloading and the pack](#reloading-and-the-pack)
- [Settings](#settings)
- [Commands and permissions](#commands-and-permissions)
- [Dormant skins and permanent ids](#dormant-skins-and-permanent-ids)
- [Ownership data](#ownership-data)
- [Moving servers](#moving-servers)
- [How items behave](#how-items-behave)
- [Development](#development)

## Installing

Needs metacraft-core (Polymer and sgui come with it), metacraft-config and Polymer's resource-pack
module. Two mods are optional, and used when present:

- **metacraft-resource-packs:** the skins pack is a pack of its own, served by that mod and sent at join
  with the server's other packs, so adding a skin never changes the main pack's hash. Without it the
  skins' files go into the Polymer pack.
- **moredyes:** its colours (Cerise, Laserviolet, the animated RGB and the rest) dye a Dyeable Hat on any
  helmet, as they dye leather (**Dyeable Hats** in [Writing a skin](#writing-a-skin)). Without it, only
  vanilla's dyes do.

The mod adds two mixins, on the packet encoder (`PacketEncoder.encode`) and on menus' slot syncing
(`AbstractContainerMenu`), so it can tell where an item is drawn: in its Owner's inventory, on their
head, in a chest, on the ground. The pack is required
exactly when the server's packs are.

## Files

Everything is under the server's root folder:

```
config/
  metacraft-skins.json5            the settings
  metacraft-skins/skins/<skin-id>/  one folder per skin: skin.json5 and its Blockbench export
  metacraft-skins/boxes/<box-id>.json5  one file per Skin Box
skins-data/players/<uuid>.json     who owns what, one file per player
world/metacraft-skins.json         the world's stamp (see "Ownership data")
```

Each skin is a folder the admin adds, as below. The mod ships a starter set of Look-only skins and puts
them in `config/metacraft-skins/skins/` the first time the server starts without that folder. In the jar
they're sorted into groups, `skins/default/`, `skins/winter/` and `skins/event/`, but every skin lands right in the
skins folder, so a skin id may only be in one group:

- `default`: the test skins `testblockhat` and `test_cap`, and the MCC hats
  `banana_hat_peeled`, `cat_ears`, `cowboy_hat`, `fishing_hat`, `flight_helmet`, `hard_hat`,
  `headphones_gaming`, `knight_helmet`, `leaf_crown`, `mobster_hat`, `pirate_hat`, `plunderers_bandana`,
  `propeller_hat`, `safari_hat`, `sensei`, `shades_cool`, `spartan`, `sun_hat_bow`, `sun_visor`,
  `traffic_cone_roadworks`, `trucker_hat` and `witch_hat` (`fishing_hat`, `leaf_crown`, `spartan` and
  `sun_visor` are Unobtainable, and in no box), and the helmets `double_vision_hat` (Duplication Magic)
  and `glitch_beetle_hat` (Bug Finder), Unobtainable, undated, in no box and not extractable;
- `winter`, Winter Wonderland, all Obtainable, in the Winter Skin Box but for the last three: the helmets `christmas_tree_hat`, `frozen_head`, `gift_box_head`,
  `gingerbread_head`, `hot_cocoa_mug`, `lucia_crown`, `nutcracker_shako`, `penguin_hat`, `polar_bear_hat`,
  `reindeer_antlers`, `santa_hat`, `snow_globe`, `snowed_in`, `trapper_hat` and `yeti_head`,
  `candy_cane_pickaxe` (a pickaxe), `candy_sword` and `icicle_blade` (swords), `jingle_bell_mace` (a mace), and
  `candy_cane_axe`, `candy_cane_hoe` and `candy_cane_shovel` (an axe, a hoe and a shovel), in no Skin Box: they come from
  winter-dungeons' loot chests;
- `event`, event prizes, all Unobtainable, in no Skin Box and none extractable: Museum Showdown: 2026's helmets
  `collector_chest_1` to `collector_chest_5` (legendary, for places 1 to 5) and `chest_lid_hat` (common, for taking part), and the
  legendary helmet `ender_chest_lid_hat` (Ender Chest Lid, released 2026/11/16), with ender chest particles around the head while walking.

Each fits every Material of its Kind. The two test skins are Dyeable Hats, and so are the MCC hats with
Tint faces: `cat_ears`, `cowboy_hat`, `fishing_hat`, `flight_helmet`, `headphones_gaming`, `knight_helmet`,
`mobster_hat`, `pirate_hat`, `plunderers_bandana`, `safari_hat`, `shades_cool`, `spartan`, `sun_hat_bow`,
`sun_visor`, `traffic_cone_roadworks`, `trucker_hat` and `witch_hat`. Their Tint faces are painted near
white, so each has a starting `color` (the traffic cone's is orange). After that
first start the folder is yours: delete a skin's folder and it stays gone. The Skin Token's own model and texture ship in the jar and go into the pack on their own.

The mod also ships two Skin Boxes, the jar's `lootboxes/classic.json5` (the Classic Hats Box, every obtainable MCC hat) and
`lootboxes/winter.json5` (every Winter Wonderland skin but the candy cane axe, hoe and shovel), and puts them in `config/metacraft-skins/boxes/`
the first time the server starts without that folder. After that the folder is yours too: a deleted box stays deleted.

## Writing a skin

A skin is a folder, `config/metacraft-skins/skins/<skin-id>/`. **The folder name is the skin's id, for
good** (see [Dormant skins and permanent ids](#dormant-skins-and-permanent-ids)). It may only hold `a-z`,
`0-9`, `_`, `-` and `.`, and may not be `box` (the pack keeps Skin Box looks there).

```
config/metacraft-skins/skins/emerald_pick/
  skin.json5            the definition
  emerald_pick.json     the Blockbench model ("Export > Java Block/Item Model")
  emerald_pick.png      every texture the model uses
  emerald_pick.png.mcmeta   optional: animated textures are copied along
```

Drop the export in as it is, then run `/itemskins reload`. The mod cleans it up as it builds the pack:

- every texture reference is rewritten by its file name to `skins:item/<skin-id>/<name>`, so
  Blockbench's paths (`minecraft:block/gold_block`, `item/foo`, `foo.png`) all find the `.png` beside the
  model. A reference with no matching `.png` in the folder rejects the skin;
- a missing `particle` texture is filled in with the model's first texture;
- `.png.mcmeta` files are copied with their textures;
- missing display transforms are warned about, never invented. No `gui` (and, on a helmet, no `head`)
  is a prominent warning: the item will look wrong in inventories (or on heads). No `fixed` (item frames)
  or `on_shelf` is a minor one. Models with a `parent` aren't checked; they may inherit them.

### skin.json5

```json5
{
	name: "&lEmerald Pick",             // shown on tokens, menus and items; formatting codes allowed
	gradient: { colors: ["#1E8449", "#7DFFB0"], mirror: true },   // optional: colours the name
	// rarity: "rare",                  // optional, instead of a gradient: colours the name by tier
	kind: "pickaxe",                    // the Kind it fits, below
	released: "2026/10/31",             // optional: shown as "Released: 2026/10/31"
	obtainable: false,                  // optional: "Obtainable" (default) or "Unobtainable"
	extractable: false,                 // optional: false keeps Owners from Extracting it into a token
	// materials: ["diamond", "netherite"],   // optional: only these Materials of the Kind
	look: { model: "emerald_pick.json" },
	description: "Mined from a creeper's dream.",   // optional: gray lore; \n starts a new line
	perks: [ /* optional, see Perks */ ],
}
```

| field | |
| --- | --- |
| `name` | required; may use Minecraft's formatting codes, below |
| `gradient` | optional: `{ colors: ["#RRGGBB", ...], mirror: true }` colours the name, below; `mirror` is optional |
| `rarity` | optional: `common`, `uncommon`, `rare` or `legendary`; colours the name bold by tier, below. Not with `gradient` or colour codes |
| `kind` | required: `sword`, `axe`, `pickaxe`, `shovel`, `hoe`, `mace`, `spear`, `helmet`, `chestplate`, `leggings`, `boots` or `elytra` |
| `materials` | optional: a list of one or more of the Kind's Materials, below; leave it out to fit every Material |
| `look` | required: `{ model: "<file>.json" }`, except a spear, which takes `{ icon: "<file>.json", in_hand: "<file>.json" }`. A helmet may add `dyeable: true` to be a Dyeable Hat, below (`false` is the same as leaving it out), and a Dyeable Hat may add `color: "#RRGGBB"`, its colour until it's dyed |
| `description` | optional: lore lines, shown first, right under the name; gray, but they take the same formatting codes as `name` (`&6&l#1` is bold gold); write `\n` to start a new line |
| `released` | optional: the date the skin came out, written `"2026/10/31"` (year/month/day) |
| `obtainable` | optional: `true` (the default) or `false`, whether players can still get the skin |
| `extractable` | optional: `true` (the default) or `false`, whether an Owner can Extract the skin back into its Skin Token |
| `perks` | optional; leave it out for a Look-only skin |

Any other field rejects the skin. The files `look` names must be `.json` files in the skin's folder.

**Names.** A name takes Minecraft's formatting codes, with `&` or `§`: `&0`–`&9` and `&a`–`&f` for
the 16 colours, `&l` bold, `&o` italic, `&n` underlined, `&m` strikethrough, `&k` obfuscated, `&r` to
reset, and `&#RRGGBB` for any colour (`&#FF8C00` is pumpkin orange). As in vanilla, a colour clears the
formats before it, so put the colour first: `&6&lCowboy Hat` is bold gold, `&l&6Cowboy Hat` only gold.
Text before any colour is yellow. An `&` that isn't followed by a code is just text (`Salt & Pepper`),
but `R&D` would read `&D` as a colour. Chat messages, menu titles and `/itemskins info` use the name
without its codes. A name must have some text besides its codes.

**Gradients.** `gradient` colours the name letter by letter through its `colors`, two or more, left
to right: the first colour on the first letter, the last on the last. List them the other way round to
run right to left. With `mirror: true` they run to the middle and back, so the first colour is on both
ends and the last in the middle. A name with a gradient keeps its formats (`&lCowboy Hat` is bold) but
may not have colour codes, since the gradient colours every letter. No shipped skin uses one: they all
have a `rarity` instead. A gradient looks like this:

```json5
	name: "&lSanta Hat",
	gradient: { colors: ["#D62828", "#FFFFFF"], mirror: true },   // red to white and back
```

**Rarity.** `rarity` colours the name bold in its tier's colour: `common` white, `uncommon` green,
`rare` blue and `legendary` gold (the same as writing `&f&l`, `&a&l`, `&9&l` or `&6&l` before the name).
It does nothing else: a Skin Box's chances are still its own weights. The name keeps any other formats
(`&o` italic) but may not have colour codes, and a skin with a `rarity` may not have a `gradient`.
The colours are set in the mod (`Rarity`), so changing a tier's colour changes every skin of it.

```json5
	name: "Bug Finder",
	rarity: "legendary",
```

**Release.** Skinned Items and the menus show `released` and `obtainable` as one line,
"Released: 2026/10/31 - Obtainable" (Unobtainable in red). Without `released` the line is just
"Obtainable" or "Unobtainable". Change either and `/itemskins reload`: every item shows the new line.
`released` also sets the order of the Skin Menu: oldest first, then by name, with undated skins last.
Give each new skin a later date than the ones before it and it lands after them, moving none.

**Kinds.** A Kind is one family of items: a `sword` skin fits any sword, wood to netherite, unless
`materials` limits it. Membership is the vanilla item tag (`#minecraft:swords`, `#minecraft:head_armor`
and so on), so other mods' items count when they are tagged; the mace is anything in
`#minecraft:mace_enchantable` and the elytra is anything that glides from the chest slot. Anything that
stacks never fits, and nor do bows, crossbows, tridents, shields, fishing rods, shears, flint and steel,
brushes and the on-a-stick items. Helmet skins fit all head armour, the turtle shell included.

**Materials.** `materials: ["diamond", "netherite"]` limits a skin to those Materials of its Kind. The
names are nouns, as in vanilla's material ids (`wood` and `gold`, not `wooden` and `golden`):

| Kind | Materials |
| --- | --- |
| `sword`, `axe`, `pickaxe`, `shovel`, `hoe`, `spear` | `wood`, `stone`, `copper`, `iron`, `gold`, `diamond`, `netherite` |
| `chestplate`, `leggings`, `boots` | `leather`, `chainmail`, `copper`, `iron`, `gold`, `diamond`, `netherite` |
| `helmet` | the armour seven, and `turtle` (the turtle shell) |
| `mace`, `elytra` | none: these skins take no `materials` |

An item's Material is read off the item itself: one of the vanilla items above. Any other item of the
Kind (another mod's ruby sword) has no Material the mod knows, so it fits only skins with no
`materials`. Listing every Material of the Kind is allowed, but it isn't the same as leaving the field
out: the full list doesn't fit such an item. Materials aren't part of the Look, so changing them never
changes the pack. Narrowing the list makes the items that no longer fit plain at once, and the skin
comes off each one, going Unapplied for its Owner, the next time the server tidies that Owner's items
(see [How items behave](#how-items-behave)); items that still fit keep it. Widening the list again
before an item is tidied leaves it as it was. (Changing `kind` is different:
see [Dormant skins and permanent ids](#dormant-skins-and-permanent-ids).)

Players read a limited skin's Materials as vanilla's item names do, in the table's order whatever
order you list them in: tokens and menus say "Fits diamond and netherite swords" or "Fits wooden, stone
and iron pickaxes" (an unlimited skin says "Fits any sword"). Menus show the skin on its Kind's diamond
item if it fits diamond, and otherwise on its item of the skin's last Material in the table's order: an
iron-only sword skin shows on an iron sword, a leather-only hat on a leather helmet.

**How a Look shows:**

- **Helmets** show their model on the wearer's head, and the helmet keeps its armour and abilities.
  Give the model a `head` display transform.
- **Chestplates, leggings, boots and elytra** change only the look in the hand, in inventories, on the
  ground and in frames. Worn, they look vanilla.
- **Spears** use the `icon` model in inventories, on the ground, in item frames and on shelves, and the
  `in_hand` model everywhere else, with vanilla's `swap_animation_scale` (1.95). Keep the in-hand
  model's display transforms close to vanilla's `item/spear_in_hand`. The charge and jab animations
  are the spear's own.
- **Everything else** (the mace too) uses one model everywhere.

The item's own name (an anvil rename too) is never touched. A working Skinned Item never glints, even
enchanted, so the glint doesn't wash over the Look; Away, it glints as usual.

**Dyeable Hats.** A helmet skin can follow the helmet's dye. In Blockbench, tick "Tint" on the faces
that should take the colour (the felt of a hat, say, but not its band), then set
`look: { model: "cowboy_hat.json", dyeable: true }`. There is nothing else to paint:

- undyed, the hat shows its natural colours, exactly as exported. With a `color`
  (`look: { model: "cowboy_hat.json", dyeable: true, color: "#8B5A2B" }`) its Tinted Parts are that colour
  instead, everywhere it's shown (tokens and menus too): use it for Tint faces painted white or grey, made
  to be coloured. `color` without `dyeable: true`, or one not written `"#RRGGBB"`, rejects the skin;
- dyed, its Tinted Parts take the helmet's colour wherever the hat is drawn (inventories, hands, the
  ground, frames, the wearer's head), and every other face keeps its painted colours;
- players dye it as they dye leather armour, on any helmet the skin fits (leather, chainmail, copper,
  iron, golden, diamond, netherite or a turtle shell): the helmet and dyes in the crafting grid, mixed as
  vanilla mixes them. A water cauldron washes the colour off. The helmet keeps the skin throughout. A
  plain helmet other than leather still refuses dye;
- with moredyes installed, its colours dye the hat on any of those helmets exactly as they dye leather:
  mixed with each other and with vanilla's dyes, and an animated colour (RGB) on its own in the grid,
  replacing the old colour, and then animated on the hat.

Leather uses vanilla's dye recipe (and moredyes' own for its colours). Every other helmet uses the mod's
own special recipe, `metacraft-skins:dye_skinned_item`, which takes only a helmet carrying a live
Dyeable Hat (working or Away), never a plain one, a skin that isn't dyeable or a Dormant hat. For
washing, the mod adds the seven other vanilla helmets to `#minecraft:cauldron_can_remove_dye` (by name,
so another mod's helmets keep their own cauldron behaviour). A modded helmet carrying a Dyeable Hat with
no `materials` dyes, but washes only if its own mod adds it to that tag.

**Saved tints.** A Dyeable Hat's colour is saved on the Owner's skin, its **tint**, so it isn't lost
when the hat comes off: applied again, to any helmet, the hat comes back in it. The server saves the
colour of an Owner's hat that's on an item with them whenever it tidies their items (as the Skin Menu
opens), before every apply, and every tick for the helmet they wear. A washed (or never dyed) hat saves
no tint. In the Skin Menu, an owned Dyeable Hat shows in its tint, and its Apply screen has **Clear
tint** (a water bucket, showing the tint), which puts the hat back in its starting colour: its natural
colours or its `color`, on its item too. Clear tint is refused while the hat is on an item that isn't
with its Owner (lent out, in a chest), which would keep the colour; bring it back first. Extracting or
revoking a skin forgets its tint.

A helmet other than leather keeps a colour only while it carries a Dyeable Hat. When the hat leaves it
(removed, moved to another item, revoked, overwritten by a skin that isn't dyeable, or `dyeable` turned
off), the colour goes with it, when the server tidies the Owner's items (see
[How items behave](#how-items-behave)), and the hat's tint keeps it. Applying a Dyeable Hat puts its
tint on the helmet, a leather one too; a hat with no tint takes the colour off any helmet but leather,
which keeps its dye, as in vanilla. Away, a dyed hat other than leather is drawn as a plain helmet,
without its colour or its "Dyed" line.

The mod makes the dyed version itself. It writes a grey copy of every texture a Tint face uses, at
`skins:item/<skin-id>/dyed/<name>` (an animated texture's `.mcmeta` goes along), shading each pixel
around one light grey by its brightness, with one average across all the hat's tinted textures. It
also writes a dyed model, `skins:item/<skin-id>/dyed/<model>`: a full copy of yours in which only the
Tint faces use the grey copies, so a texture that tinted and untinted faces share stays natural on the
untinted ones. The item definition shows your model until the helmet has a colour, and the dyed model
from then on. A Tint face is any face with a `"tintindex"` of 0 or more, in the model's own `elements`
(Tint faces that are only in a `parent` don't count). Without `dyeable`, such faces keep their painted
colours, and the reload warns about them. Tokens, the Claim screen and the Skin Menu show the starting
colour (the natural colours, or the `color`), with "Dye the helmet to recolour it" under "Fits …"; the
Owner's own hats in the Skin Menu show their saved tint. With a `color`, the item definition is always
the dyed model, its tint defaulting to that colour.

## Perks

A Perk is a **Trigger** and the effects it sets off:

```json5
perks: [
	{ trigger: "held", effects: [ { type: "potion", effect: "minecraft:haste", level: 1 } ] },
	{ trigger: "block_break", chance: 0.10, effects: [
		{ type: "particle", target: "other", particle: { type: "minecraft:happy_villager" }, count: 12 },
		{ type: "sound", target: "other", sound: "minecraft:block.amethyst_block.chime" } ] },
]
```

| Perk field | |
| --- | --- |
| `trigger` | required: `held`, `worn`, `hit`, `kill`, `block_break` or `hurt` |
| `effects` | required: a list of at least one effect |
| `chance` | optional, 0 to 1 (default 1): rolled each time the event happens. Event Triggers only |
| `cooldown` | optional, seconds (default 0): the player's, kept per player (see below). Event Triggers only |
| `tooltip` | optional: the Perk's line on tokens, menus and items, in place of the generated one |

**Triggers each Kind allows.** Any other rejects the skin.

| Kind | Triggers |
| --- | --- |
| sword, mace, spear | held, hit, kill |
| axe, pickaxe, shovel, hoe | held, hit, kill, block_break |
| helmet, chestplate, leggings, boots, elytra | worn, hurt |

**When each fires:**

- `held`: while the item is in the main hand. The offhand never counts.
- `worn`: while it's in an armour slot, whatever it looks like (a hat counts).
- `hit`: a melee hit with it in the main hand that does damage: a swing (each mob a sweep catches
  counts), a mace smash, a spear's jab or charge. Arrows, tridents and thorns don't count. The killing
  blow is a hit too: its `hit` Perks fire, then its `kill` Perks.
- `kill`: a melee killing blow with it. Player kills count.
- `block_break`: a block actually broken with it, in survival or adventure. The block that breaks a
  worn-out tool still counts.
- `hurt`: any damage taken while wearing it, from any armour slot. The attacker, if there is one, is
  the target (an arrow's shooter, not the arrow). Damage that kills the wearer fires nothing.
- Event Perks (`hit`, `kill`, `block_break`, `hurt`) never fire for a player in creative or spectator.

`held` and `worn` are **lasting** Triggers; the other four are **events**.

**Effects each Trigger allows.** Any other rejects the skin. `target` is `self` (the holder) or
`other`: the victim on hit or kill, the attacker when hurt, the block's position on block break.

| Trigger | Effects |
| --- | --- |
| held, worn | `potion` on self, `attribute`, `particle` aura around self, occasional `sound` around self |
| hit | `potion` on the target or self, `fire` and `knockback` on the target, `heal` self, `particle` and `sound` at the target |
| hurt | `fire`, `knockback` or `potion` on the attacker; `potion` or `heal` on self; `particle`; `sound`. Self effects still fire when there is no attacker |
| kill, block_break | `potion` on self, `heal` self, `particle` and `sound` at the victim or block |

**Effect fields.** Ids are vanilla ids; values are vanilla data-pack units: health in points (2 points =
1 heart), times in seconds except `interval`, which is in ticks. Potion levels start at 1 (`level: 1` is
Haste I). Any field not listed for its type rejects the skin.

| type | fields | notes |
| --- | --- | --- |
| `potion` | `effect` (id), `level` (default 1), `duration` (seconds), `target` | lasting: no `duration`. Event: `duration` required. `target: "other"` on hit and hurt only |
| `attribute` | `attribute` (id), `amount`, `operation` | lasting only. `operation`: `add_value` (default), `add_multiplied_base`, `add_multiplied_total`. Max health of 4 is +2 hearts |
| `fire` | `duration` (seconds) | sets the target alight. Hit and hurt |
| `knockback` | `strength` (default 0.5), `lift` (default 0) | pushes the target away. Hit and hurt |
| `heal` | `amount` (health points) | heals the holder |
| `particle` | `particle` (vanilla particle options), `count` (default 1), `interval` (ticks, default 20), `speed` (default 0), `at`, `while_moving`, `target` | `interval`, `at` and `while_moving` for lasting auras only. `speed` gives each particle a random motion, as `/particle`'s speed does. `at`: `body` (default) or `head`, below. `while_moving: true` plays it only while the holder walks. `target`: `self` while lasting, `other` on hit, kill and block break, either when hurt |
| `sound` | `sound` (id; may be a resource pack's), `volume` (default 1), `pitch` (default 1), `interval` (ticks, default 100), `target` | `interval` for lasting sounds only. `target` as for `particle` |

**Head auras.** `at: "head"` plays the aura around the top of the holder's head instead of their body.
Other players see it all round the head. The holder sees their own copy **just behind their head**, by
where they face, with no particle moving forward: in first person it stays behind the camera, so it
never gets in their view (only looking almost straight up shows it), and in third person they see it
at the back of the head. The Ender Chest Lid's ender chest particles while walking:

```json5
{ trigger: "worn", effects: [
	{ type: "particle", particle: { type: "minecraft:portal" }, at: "head", while_moving: true, count: 3, interval: 2, speed: 0.4 } ] }
```

"Moving" is more than 0.03 blocks sideways in a tick: walking, sprinting, sneaking along, swimming,
riding or flying all count; jumping or falling straight down doesn't.

Where a type allows only one target, `target` defaults to it (`fire` and `knockback` are always
`other`, `heal` and `attribute` always `self`, and `particle` and `sound` are `other` on hit, kill and
block break); otherwise it defaults to `self`. `particle` takes the same
options as a data pack: `{ type: "minecraft:wax_on" }`, or `{ type: "minecraft:item", item:
"minecraft:sugar" }`. A rejection names the place, as in `perks[0].effects[1].effect: there's no
effect "minecraft:hast"`.

**How Perks behave:**

- Perks work only for the Owner, while the item is with them. Lent to another player, the item gives
  them nothing: no held, worn or event Perks. Back with its Owner, it works again.
- Lasting potions are topped up while the item is in place: their HUD icon shows, without swirl
  particles, and they end the moment the item is put away. They never weaken an effect from elsewhere:
  a stronger or equal one is left alone, and a weaker one comes back afterwards with its time left.
- Attribute Perks from several items add up. Potions don't: the strongest wins, as in vanilla.
- Timed potions use their own level and duration, and reset to full when they fire again: no added
  time, no added levels. A stronger effect the target already has wins, as in vanilla.
- `chance` is rolled each time the event happens. A `cooldown` starts when the Perk fires, and it's the
  player's: handing the item over and taking it back doesn't reset it. Cooldowns live in memory, so a
  restart clears them.
- With `perks-affect-players` off, `other` effects skip a target that is a player (its particles and
  sounds too): only mobs get them. The holder's own effects still fire. With `perks-enabled` off, no
  Perk works and none is listed; Looks stay. See [Settings](#settings).
- There are no set bonuses and no caps: strengths are the admin's call.

**Perk lines.** Tokens, the Skin Menu and Skinned Items list each Perk in blue, written from its
definition: "While held: Haste I", "While worn: +2 max hearts and a particle aura" ("a particle aura while moving" with `while_moving`), "On hit (25%, 5s
cooldown): Slowness I on the target for 3s", "On kill: heals 2 hearts". Set `tooltip` to word it yourself.

### Worked examples

```json5
{ name: "Candy Sword", kind: "sword", look: { model: "candy_sword.json" },
	perks: [ { trigger: "hit", chance: 0.25, cooldown: 5, effects: [
		{ type: "potion", target: "other", effect: "minecraft:slowness", level: 1, duration: 3 },
		{ type: "particle", target: "other", particle: { type: "minecraft:item", item: "minecraft:sugar" }, count: 8 } ] } ] }

{ name: "Crown", kind: "helmet", look: { model: "crown.json" },
	perks: [ { trigger: "worn", tooltip: "While worn: +2 max hearts and a golden shimmer", effects: [
		{ type: "attribute", attribute: "minecraft:max_health", amount: 4 },
		{ type: "particle", particle: { type: "minecraft:wax_on" }, count: 1, interval: 20 } ] } ] }

{ name: "Frost Spear", kind: "spear", look: { icon: "frost_spear_icon.json", in_hand: "frost_spear_in_hand.json" } }
```

### What rejects a skin

The whole skin is set aside (Dormant) and the others load as usual. Each rejection is logged with the
file and the reason, shown to whoever ran `/itemskins reload`, and listed by `/itemskins list`:

- broken json5, or an unknown field anywhere;
- a missing `name`, `kind` or `look`, an unknown Kind, or the wrong `look` shape for the Kind;
- a `name` that is only formatting codes, a `released` that isn't a year/month/day date, or an
  `obtainable` that isn't `true` or `false`;
- a `gradient` with fewer than two colours, a colour not written `#RRGGBB`, a field other than
  `colors` and `mirror`, or colour codes in the name it colours;
- `dyeable` on a skin that isn't a helmet (a spear's look too), a `dyeable` that isn't `true` or
  `false`, or `dyeable: true` on a model that marks no Tint faces in its own `elements` (ones only in a
  `parent` don't count);
- a `materials` that isn't a list of names, an empty list, an unknown Material (`wooden` and `golden`
  get a hint), a Material the Kind doesn't come in (`turtle` on a sword, `wood` on boots), the same
  Material twice, or any `materials` on a mace or elytra skin;
- a Trigger the Kind doesn't allow, an effect the Trigger doesn't allow, an unknown effect, attribute
  or particle id, or a value out of range;
- a model file that isn't in the folder, or isn't a model;
- a texture reference with no matching `.png`;
- a folder with no `skin.json5`, or a folder name with characters an id can't hold.

## Skin Boxes

A **Skin Box** is an item that a player opens to **Roll** for a Skin Token: a reel of the box's skins
spins and lands on one, and the player gets that skin's token. A box gives a token, never ownership:
the token is Claimed and traded like any other, and its Owner can Extract the skin again later. Gamemasters hand boxes out with
`/itemskins givebox`.

### The box file

Each box is one file, `config/metacraft-skins/boxes/<box-id>.json5`. **The file name (without `.json5`)
is the box's id, for good**: it's stored in every box item, like a skin id. It may only hold `a-z`, `0-9`,
`_`, `-` and `.`.

```json5
{
	name: "&lWinter Skin Box",
	gradient: { colors: ["#E8FBFF", "#5AB4E6"], mirror: true },
	description: "Only while the snow lasts.",   // optional
	look: { model: "lootbox_winter.json" },      // optional
	skins: [
		{ skin: "santa_hat", weight: 20 },
		{ skin: "penguin_hat", weight: 20 },
		{ skin: "icicle_blade", weight: 3 },
	],
}
```

| Field | |
| --- | --- |
| `name` | Required. The same rules as a skin's `name`: `&` codes, and some text besides them. |
| `gradient` | Optional. The same as a skin's `{ colors: [...], mirror: true }`; it forbids colour codes in the name. |
| `description` | Optional. One gray line in the box's tooltip. |
| `look` | Optional. The box's own model: `{ model: "<file>.json" }`, a Blockbench export in the box's folder (below). Without it, the box uses the shared Skin Box model. |
| `ominous` | No longer used. Still read (`true` or `false`), so older files load. |
| `skins` | Required. At least one `{ skin: "<skin id>", weight: <n> }`. |

There's no `released` or `obtainable`: a retired box is one you stop giving out.

**A box's own look.** Put the model and its textures in a folder named after the box, next to its file:

```
config/metacraft-skins/boxes/winter.json5
config/metacraft-skins/boxes/winter/lootbox_winter.json
config/metacraft-skins/boxes/winter/lootbox_winter.png
```

The model is cleaned up the way a skin's is: each texture is matched to a `.png` in the folder by file
name (`.png.mcmeta` files come along), and a missing particle texture is filled in. In the pack it sits at
`skins:item/box/<box-id>/`, which is why no skin may have the id `box`. Adding, changing or removing a
look changes the pack, as a skin's Look does.

**Weights and chances.** A weight is a whole number from 1 to 1,000,000. A skin's chance is its weight
divided by the total weight of the box's usable skins (below), so weights that add up to 100 are the
percentages. Players see chances rounded to one decimal place without a trailing `.0` (`20%`, `7.5%`,
`0.3%`), and anything below 0.05% as `<0.1%`; rounded figures needn't add up to 100. Skins are listed
highest chance first, ties in file order.

### What rejects a box, and what only warns

A box is **rejected** (Dormant, while the others load as usual) for: broken json5; an unknown field,
inside an entry too; a missing `name` or `skins`, an empty `skins` list, or an entry without `skin` or
`weight`; a weight that isn't a whole number from 1 to 1,000,000; the same skin listed twice; an
`ominous` that isn't `true` or `false`; a name that's only formatting codes, or a `gradient` error (in
the same words as for skins); a file name an id can't hold; a `look` whose model isn't in the box's
folder, or whose textures aren't (in the same words as for skins). Each rejection is logged with its file,
shown to whoever ran `/itemskins reload`, and listed by console `/itemskins list`.

A skin the box lists that's **unknown or Dormant** only warns: it's left out of the draw, the tooltip and
the reel, and the other skins' chances grow. That's worked out against the skins of the same reload. A
box whose skins are all left out still loads and opens, but can't be rolled.

Files in `boxes/` that don't end in `.json5`, and folders not named after a box file, are ignored with a warning. Names starting
with `.` are skipped quietly.

**Dormant boxes** follow the skins' rule (see [Dormant skins and permanent ids](#dormant-skins-and-permanent-ids)):
a box whose file is missing or fails to load is Dormant. Its items stay where they are, read "Unknown
Skin Box: <id>" and can't be opened, and `givebox` refuses it; nothing is deleted. Fix the file (or put
it back) and run `/itemskins reload`, and every copy comes back. A made-up id behaves the same.

**The Classic Hats Box and the Winter Skin Box** ship with the mod; the Winter one has its own look
(`boxes/winter/`), the Classic one the shared model. Both sort their skins into three rarities, by
weight: common 10, uncommon 5 (half as likely) and rare 2 (a fifth as likely). Each skin has the
matching `rarity` (see [skin.json5](#skinjson5)), which colours its name; the weights are written in the
box file. They're put in `boxes/` the first time the server starts without that folder, and
never again: a deleted box stays deleted. If you deleted some of its skins, those entries are left out with a warning.

### The item

The item is `metacraft-skins:skin_box`, with the box's id in its `metacraft-skins:box` component. To
clients it's a vault, marked as a box by the custom model data string `metacraft-skins:skin_box`
(`metacraft-skins:skin_box/<box-id>` for a box with its own look), named in the box's colours and
followed by "(Right-Click)" in gray. The skins pack overrides vanilla's `minecraft:items/vault.json` to
draw a marked vault with the shared box model (from the jar's `skin-box/`) or the box's own look, and
every other vault as a vault; a player without the pack sees a vault. Its tooltip has the description, a blank line, "**Random Loot** (1 item)",
then a line per usable skin, highest chance first: "* 1x" in white and the skin's name in its colours
("* 1x Santa Hat"). A box with no usable skins says "Every skin in this box is unavailable." instead.
The chances themselves are shown in the Roll menu. Boxes don't stack: each is an item of its own. They can be traded and dropped
like tokens. They never place as a block,
and recipes, villagers, workstations and dispensers don't take them for vaults.

### Rolling

Right-clicking a box in the main hand on air, or on a block that does nothing with it, opens the
**Roll menu**; the offhand does nothing. The middle row previews nine skins of the box, drawn by weight, each with its chance.

- **Leaving before Roll is free.**
- **Roll uses up one box** (in creative too). The reel spins for five seconds, slowing down, with a rising
  click per step, and lands on a skin in the centre with a chime. The player gets that skin's token, in
  their inventory or at their feet if it's full, and reads "You rolled <Skin>!". Nobody else is told.
- **No rerolls.** The menu stays open on the landed reel until it's closed; every Roll needs its own box.
- **Closing mid-spin gives the token at once**, however the menu closes: Escape, another menu, a portal,
  disconnecting, or the server stopping (the token is in the inventory when the player comes back).
- **Dying mid-spin drops the token at the death spot**, even with `keepInventory` on.
- **A server crash mid-spin loses the box**: it was used up at the press, and there's no record of the Roll.
- **Refusals keep the box.** Roll is refused if the box has left the player's main hand (the menu closes),
  if the box became Dormant, or if it has nothing left to roll (the menu stays open).
- The result is chosen at the press, so a reload during the spin never changes it: a skin that went
  Dormant mid-spin is given all the same, and its token reads "Unknown skin token" until it's back.

## Reloading and the pack

Skins are read at server start and by `/itemskins reload`, and never by vanilla `/reload`, so reloading data
packs never pushes a resource pack by surprise. `/itemskins reload`:

1. re-reads every skin folder and the settings file, then every Skin Box file in `boxes/` (against the
   skins it just read, so a box and its skins never disagree);
2. rebuilds the skins pack;
3. if the pack changed, sends it to everyone online (each gets a short loading screen), and otherwise
   sends nothing;
4. if it took a Look away (a skin went Dormant or missing, its `kind` changed, its `materials` list
   narrowed, or `dyeable` was turned off), sends everyone online their items and worn equipment again,
   so the Look leaves every screen at once; any other reload sends no items;
5. reports to you: how many skins loaded, how many are Dormant and why, every model warning, and
   whether the pack changed (with the start of its SHA-1). Besides the display transforms (see
   [Writing a skin](#writing-a-skin)), a model that marks Tint faces on a skin that isn't dyeable gets a
   minor warning: "<model> marks Tint faces but the skin isn't dyeable; they keep their painted colours".
   Then one line for the boxes, "Skin Boxes: <n> loaded, <m> Dormant.", each Dormant box and why
   ("classic is Dormant: <reason> (classic.json5)"), and each warning: a skin a box left out
   ("classic: cat_ears is Dormant, left out"; "classic: cat_ears isn't a skin on this server,
   left out") and each file in `boxes/` that was ignored ("boxes/notes.txt isn't a .json5 file, ignored").

The pack is built the same way every time, so the same skins give the same SHA-1. Only Looks are in
it: **editing a skin's name, description or Perks changes every token and Skinned Item at once, and
doesn't change the pack**, so nobody downloads anything, and nor does editing its `materials`.
Skin Boxes change it only through a box's own `look`: the shared box model is always in it.
Adding, removing or changing a model or texture does, and so does turning `dyeable` on or off. So you
choose when players see a loading screen: batch Look changes into one reload.

Delivery: with metacraft-resource-packs the skins pack is a separate pack, sent at join with the
others; the last three builds stay downloadable, so a player who was sent one just before another
reload still gets it. Without metacraft-resource-packs the files go into the Polymer pack, which a
reload rebuilds and re-sends (if Polymer is already building it, run `/itemskins reload` again once it is
done). The pack is required exactly when the server's packs are (`PolymerResourcePackUtils.isRequired()`).

## Settings

`config/metacraft-skins.json5`. metacraft-config writes it on first start with the defaults. Every key is
required: if one is missing, that is logged and the whole file is ignored (a reload keeps the settings in use, a
server start uses the defaults). `/itemskins reload` re-reads it;
vanilla `/reload` doesn't.

```json5
{
	// Whether Perks that hit a target (on hit, on kill, when hurt) affect players too. Off: mobs only.
	"perks-affect-players": true,
	// Off turns every Perk off; Looks keep working.
	"perks-enabled": true,
	// For each Skin Box, the chance in percent (0 to 100) that a mob that would wear one of its hats spawns wearing one.
	// classic: a zombie, husk, zombie villager, skeleton, stray, bogged, parched or creeper; winter: a zombie,
	// skeleton, stray or creeper in a cold biome. A box left out gets 0%. ...
	"mob-hat-chances": { "classic": 5, "winter": 0 }
}
```

Each box mobs wear hats from has its own chance. A mob first works out which box it would wear a hat
from (Winter for a zombie, skeleton, stray or creeper in a cold biome, while the Winter box isn't
Dormant; Classic otherwise), then rolls that box's chance. So `"winter": 0` means no hats on cold-biome
mobs at all; they don't fall back to Classic. A chance can also be set in game, with
`/itemskins spawnchance <box> <percent>`: it takes at once for mobs spawning from then on, and is
written to this file, so it stays after a restart. Writing the file this way rewrites the whole file
from the settings in use. A chance outside 0 to 100 in the file is logged (by metacraft-lib) and
that box gets 0%; the other boxes keep theirs. The older single `mob-hat-chance` key is no longer read.

**Hat cooldowns.** When a mob spawns wearing a hat, the 3x3 chunks centred on the chunk it spawned in
go on cooldown for a random 1 to 6 hours of real time (picked once per spawn, to the second). A mob
spawning in a chunk on cooldown is 99% less likely to wear a hat (5% becomes 0.05%). The cooldown
belongs to that mob: if it despawns (too far from every player, or the world goes Peaceful), its chunks
come off cooldown; if it dies, however it dies, they stay on. Cooldowns don't stack: a chunk already on
cooldown keeps its end and its owner, and a new hat mob nearby only takes the chunks that are free. The
cooldown is shared by every box. Each dimension has its own. Cooldowns are kept in memory only: a
restart clears them.

**Quote the keys.** They contain `-`, which json5 doesn't allow in a bare key: `{ perks-enabled: false }`
is a syntax error. The error is logged (by metacraft-lib) and the settings stay as they were.

## Commands and permissions

One permission node per command, through Fabric's Permission API (so LuckPerms can grant each), with a
vanilla level to fall back on when no permissions mod is installed. Skin ids and box ids tab-complete.

| Command | Node | Default |
| --- | --- | --- |
| `/itemskins` | `metacraft-skins:menu` | everyone |
| `/itemskins list` | `metacraft-skins:list` | admins |
| `/itemskins give <targets> <skin> [count]` | `metacraft-skins:give` | gamemasters |
| `/itemskins givebox <targets> <box> [count]` | `metacraft-skins:givebox` | gamemasters |
| `/itemskins info <player>` | `metacraft-skins:info` | gamemasters |
| `/itemskins grant <player> <skin>` | `metacraft-skins:grant` | admins |
| `/itemskins grantall <player>` | `metacraft-skins:grant` | admins |
| `/itemskins revoke <player> <skin>` | `metacraft-skins:revoke` | admins |
| `/itemskins revokeall <player>` | `metacraft-skins:revoke` | admins |
| `/itemskins <player>` | `metacraft-skins:view` | admins |
| `/itemskins reload` | `metacraft-skins:reload` | admins |
| `/itemskins spawnchance [<box> <percent>]` | `metacraft-skins:spawnchance` | admins |

- **`/itemskins`** opens the player's Skin Menu. It lists skins by release date, oldest first, whatever
  Skin Box they're in and whether or not they're obtainable; then by name, with undated skins last. A skin the player doesn't own is a light grey dye, "Not owned
  yet", or a grey one, "Unobtainable", for an unobtainable skin. Its **Extract** button, next to the book, turns a skin
  the player owns back into its Skin Token: they pick one of their skins, then a confirm screen shows
  the token; nothing changes until they press Extract, and Cancel or Extract goes back to the Skin
  Menu. A skin on an item in this world, working or Away, says "Remove it from its item first" and
  can't be picked, and so does a skin whose definition says `extractable: false`, with "This skin can't be
  extracted". A skin applied in another world can be extracted, and its item there is plain for
  good. Unobtainable and granted skins extract like any other. The token goes into their inventory,
  or drops at their feet for them alone if it's full. Whoever Claims it later gets a fresh claim date.
  There is no extract command.
- **`give`** gives 1 to 64 Skin Tokens (default 1) to online players. What doesn't fit drops at their feet,
  except for a player in creative, who loses the overflow as with vanilla `/give`. Unknown and Dormant
  ids are refused. You get a confirmation; the players get no message. The item is
  `metacraft-skins:skin_token` with the skin's id in its `metacraft-skins:token` component, so
  `/give @s metacraft-skins:skin_token[metacraft-skins:token="crown"]` should make one too (not tried in
  game yet).
- **`givebox`** gives 1 to 64 Skin Boxes (default 1) to online players, as `give` gives tokens. Boxes
  don't stack, so each takes a slot of its own; what doesn't fit drops at their feet. You get a
  confirmation; the players get no message. Only boxes that loaded tab-complete; an unknown id and a Dormant box are refused (the Dormant one with its
  reason). The item is `metacraft-skins:skin_box` with the box's id in its `metacraft-skins:box`
  component, so `/give @s metacraft-skins:skin_box[metacraft-skins:box="classic"]` makes one too.
- **`info`** shows what a player owns, with claim dates (UTC) and each skin's state: Applied, Unapplied,
  Applied in another world, or Dormant. It can't say which item carries a skin. A damaged file says so.
- **`list`** run by a player opens **All Skins**: the Skin Menu, but with every skin on the server, owned
  or not, each with its Look, release line, Perks and description, in the Skin Menu's order. Dormant skins come last, as barriers
  saying why they didn't load. Nothing in it can be clicked. Run from the console, `list` instead
  shows every skin folder in chat with its Kind and, for a Dormant skin, why it didn't load:
  `candy_sword (sword)`. A skin limited to Materials lists them after its Kind, in the order of the
  Materials table: `crown (helmet: leather, turtle)`. A Dyeable Hat says so last:
  `cowboy_hat (helmet: leather, dyeable)`, or `cowboy_hat (helmet, dyeable)` with no Materials.
  After the skins it lists every Skin Box file, sorted by id, with how many skins it lists and how
  many it left out: `classic (22 skins)`, `classic (22 skins, 1 left out)`, or for a Dormant box
  `classic Dormant: <reason>`.
- **`grant`** makes a player own a skin without a token. Refused if they already own it, or the skin is
  unknown or Dormant. An online player gets the claim message.
- **`grantall`** grants every skin that loaded and the player doesn't own yet, unobtainable ones too, in
  one save. An online player gets one message with the count. A player who owns every skin already is
  told so, and nothing changes.
- **`revoke`** takes a skin away, Dormant ones too. Its skin suggestions are only the skins that player
  owns: the name is looked up among online players, then in the ownership files (by the last name each
  file saw), never online; a selector or a name neither knows suggests nothing. The item carrying it is plain for good, as in
  [How items behave](#how-items-behave): an online player's own items are tidied at once, and the item
  anywhere else is drawn plain. An online player is told "<Skin> was removed from your skins by an admin."
- **`revokeall`** takes every skin a player owns away, Dormant ones too, in one save, as `revoke` does
  for one: an online player's own items are tidied at once, and they get one message with the count.
- **`/itemskins <player>`** opens that player's Skin Menu for you, as they'd see it, online or not:
  their skins with Look, tint and whether they're applied, the rest greyed out or as **???** as in their own menu, in the same order. It's
  for looking at only: nothing can be clicked, there's no Extract button, and their items aren't tidied.
  A player head where the book is says whose skins they are and how many they own. A subcommand's name
  always wins, so a player named `list` can't be looked at this way.
- **`spawnchance`** alone shows a table, to you alone, of each box mobs wear hats from (Classic, Winter)
  and its Mob Hat chance outside a [hat cooldown](#settings), each in its box's colours. Any other Skin
  Box is listed grey, as one no mob wears. Click a row to get `/itemskins spawnchance <box> ` in the chat
  box. With a box and a percent from 0 to 100 (`/itemskins spawnchance winter 0.5`), it sets that box's
  chance: mobs spawning from then on use it, with no reload or restart, and it's saved in
  `mob-hat-chances` in [Settings](#settings). Other admins see a one-line note of the change; you see
  the table again. 0 turns that box's Mob Hats off.
- `info`, `grant`, `grantall`, `revoke`, `revokeall` and `/itemskins <player>` take offline players by name, looked up as `/whitelist` does: the server's
  user cache first, then (in online mode) Mojang.
- There is no force-remove: only the Owner takes a skin off an item. Use `revoke` to take the skin away.

Tokens can come from anywhere that hands out items (a shop, a crate plugin). This mod's own sources are
`/itemskins give`, Extract and Skin Boxes.

## Dormant skins and permanent ids

A skin is **Dormant** while its folder is missing or its definition fails to load. Nothing about it is
deleted:

- its Owners keep it (the Skin Menu hides it; `/itemskins info` shows it as Dormant);
- its Skinned Items keep their marker but look vanilla and have no Perks; a Dormant Dyeable Hat keeps
  its helmet's dye too (drawn without it until the skin is back);
- its tokens read "Unknown skin token: <id>" and can't be claimed, and `/itemskins give` refuses it.

Fix the definition (or put the folder back) and run `/itemskins reload`, and everything comes back
unchanged.

Skin Boxes follow the same rule: a box whose file is missing or broken is Dormant, its items read
"Unknown Skin Box: <id>" and can't be opened, and fixing the file brings every copy back (see
[Skin Boxes](#skin-boxes)). Box ids are permanent too: renaming a box file makes the old id Dormant.

**Ids are permanent.** The folder name is the id stored in every player file, token and Skinned Item.
Renaming a folder doesn't rename a skin: it makes the old id Dormant for everyone and adds a new skin
nobody owns. There is no rename or alias; change `name` instead, which is free.

**Changing a skin's `kind`** is allowed, to fix a mistake, but it's one-way: the skin becomes Unapplied
for every Owner, for good (even if you change the Kind back), and items of the old Kind go plain.
Owners keep the skin and can apply it to an item of the new Kind.

## Ownership data

`skins-data/players/<uuid>.json`, one readable JSON file per player, outside the world:

```json
{
  "uuid": "…",
  "name": "Alice",
  "skins": {
    "candy_sword": { "claimed": "2026-10-24T10:00:00Z", "application": { "id": "…", "world": "…", "kind": "sword" } },
    "crown": { "claimed": "2026-10-24T10:05:00Z", "tint": { "color": "#B02E26" } }
  }
}
```

- It's the only record of who owns what. The name is the last one seen, for display only; identity is the
  UUID. An Unapplied skin has no `application` (older files' `"application": null` reads the same). A
  Dyeable Hat's saved tint is its `tint` (see **Saved tints** in [Writing a skin](#writing-a-skin)), with
  `"animated": "<id>"` beside `color` for an animated moredyes colour.
- **Saved at once** on every Claim, apply, remove, grant, revoke and Extract. A Claim saves first and only then
  uses up the token, so a failed save keeps the token. An Extract saves first and only then gives the
  token, so a failed save keeps the skin and gives nothing. A Roll never touches the ownership file: it
  gives a token.
- **The running server wins.** A file is read the first time its player is needed and kept in memory
  after that, and every change writes it whole. Edit files only while the server is stopped.
- **Damaged files are never overwritten.** A file that doesn't parse, or has a field this mod doesn't
  know, is logged; until it's fixed that player has no skins, and their Claims and applies are refused.
  `/itemskins info` says what's wrong. It's read again on every look, so a fix takes effect at once.
- Each application carries the world's stamp from `<world>/metacraft-skins.json`. In a fresh world (or
  any other world) the stamps don't match, so every skin reads Unapplied there ("Applied in another
  world" in `/itemskins info`) with no admin step, and Owners apply them again.

There are no merge, import or export commands, and no migration between online- and offline-mode
UUIDs.

## Moving servers

With the server **stopped**, copy these folders to the new server:

- `skins-data/` (who owns what);
- `config/metacraft-skins/skins/` (the definitions; and `config/metacraft-skins.json5` for the settings),
  and `config/metacraft-skins/boxes/` (the Skin Boxes) next to it.

Copying the world as well keeps every application: skins stay on their items. A fresh world shows every
skin Unapplied, ready to apply again.

A copied player file **overwrites** the file of the same UUID on the new server; files are never merged.
If a player already has skins on the new server, merge the two files by hand first.

## How items behave

Rules that answer most support questions:

- **One item at a time.** Applying a skin to another item, removing it, revoking it, or another skin
  overwriting it makes the old item plain for good, wherever it is: chests, ender chests, shulker boxes,
  bundles, item frames, the ground, other players. The server never searches for old items. It tidies
  only the Owner's own items (inventory, worn armour, offhand, cursor, ender chest, and the shulker boxes
  and bundles among them): at once after the change if they're online, and whenever they open the Skin
  Menu. The tidy clears the old item's marker, and the game sends the changed slots to the Owner and to
  everyone who sees them. A copy anywhere else keeps its stale marker, which is harmless: it's never
  shown or used, and it was already drawn plain there, being Away. An offline Owner's old item is drawn
  plain from the moment they join.
- **Only with its Owner.** A Skinned Item shows its Look and gives Perks only while it's with its
  Owner: in their inventory or hotbar, worn, in their offhand, on their cursor or in their ender chest.
  Everyone who sees the Owner sees the hat on their head and the sword in their hand. A workstation the
  Owner is using counts as with them too, because its slots aren't storage (what's in them goes back to
  the player when they close it): the crafting table, smithing table, anvil, grindstone, enchanting
  table, stonecutter, loom and cartography table. The item keeps its Look in the input slots and in the
  result slot, unless the result no longer fits the skin (a diamond-only skin's netherite upgrade shows
  plain). The inventory's own 2×2 grid counts as with them as well. Anywhere else the item is **Away**:
  lent to another player, in a chest, barrel, shulker box, hopper, furnace, crafter, brewing stand,
  dispenser or other storage, dropped, in an item frame, on an armour stand, or inside a bundle or
  shulker box item (even one the Owner carries). An Away item keeps its skin, and `/itemskins info` and the
  Skin Menu still say Applied. It's drawn plain and does nothing until it's back with its Owner; then it
  works again at once, with no old Look left on anyone's screen.
- **Duplicated copies** (a creative clone, a dupe) all carry the skin until the Owner moves or removes it;
  then only the new item does.
- **Overwritten skins never come back.** Applying over someone else's skin, an Away one included (a
  sword lent to you), makes theirs Unapplied (still theirs). Removing the new skin later leaves the item
  plain.
- **What keeps a skin:** the anvil (renaming and repairing), the grindstone, enchanting, Mending, and
  dyeing and washing a Dyeable Hat (see [Writing a skin](#writing-a-skin)). The
  smithing table's netherite upgrade keeps it only if the skin allows netherite (it has no `materials`,
  or lists `netherite`): a diamond-only skin falls off the upgraded item. So does a smithing result of
  another Kind (only possible with data packs). A skin that falls off is plain at once and goes
  Unapplied for its Owner the next time the server tidies their items (opening the Skin Menu does).
  **Crafting-grid repair** makes a new item, so the skin is lost;
  the Owner applies it again.
- **Tooltips.** A Skinned Item is named after its skin, in the name's colours, unless the player
  renamed it (an anvil name wins, and an anvil never renames the item to the skin's name). Right under
  the name comes the description and a blank line; after the item's own lines, the release line
  ("Released: <date> - Obtainable"), the Perk lines and "Owned by <player>" (the last known name of an offline Owner). An Away item shows one gray line in
  their place: "<Skin> skin, only works for <Owner>", as in "Candy Sword skin, only works for Alice".
- **Tokens** come from `/itemskins give`, Extract and Skin Boxes. They stack to 64, can be traded and
  dropped, and are paper to recipes, villagers and workstations, none of which accept them. A token for a skin the viewer already owns says so and is kept when
  right-clicked. A Claim starts with a right-click with the token in the main hand, on air or on a block that does
  nothing with it. A block or an entity has its say first, as with any item: a chest opens, an item
  frame takes the token (sneak to skip the block). A token in the offhand does nothing, and the offhand
  isn't used along with one in the main hand.
- **Skin Boxes** don't stack (each is an item of its own), can be traded and dropped, and are vaults to
  clients but nothing to recipes, villagers, workstations and
  dispensers. A box never places as a block. A right-click with it in the main hand, on air or on a
  block that does nothing with it, opens it; a block or an entity has its say first, as for tokens. A box
  in the offhand does nothing, and the offhand isn't used along with one in the main hand. Its tooltip lists its skins, highest chance first. A box whose file is Dormant
  or gone reads "Unknown Skin Box: <id>" and can't be opened, but stays where it is: fix the file and
  every copy comes back.

## Development

```bash
JAVA_HOME=<a JDK 25> ./gradlew :mods:metacraft-skins:build
JAVA_TOOL_OPTIONS="-Dfabric-api.gametest=true" ./gradlew :mods:metacraft-skins:runServer -PrunDir=run/gametest
```

All the rules live in one class, `Skins`, which reads and writes only under the root it's given, so each
game test points it at a temporary folder with fixture skins. Commands (`command/`), menus (`ui/`), the
token item, the pack delivery (`pack/`, `compat/resource_packs/`), moredyes' colours (`compat/moredyes/`) and the event listeners (`MetacraftSkins`) are thin adapters around it. The game tests
are in `gametest/`, registered under `fabric-gametest` in `fabric.mod.json`. Test skin ids end in `_test`, so they never
collide with the test server's own skins (the example skins it installs on its first start).
