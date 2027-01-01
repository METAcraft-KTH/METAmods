# Dungeon System Mod: Spec

A server-side Fabric mod for **Minecraft Java 26.3** that runs admin-built Dungeons: players choose a difficulty on a lectern, wait in a Queue Zone during a 15-second countdown, are teleported in together, and play a timed Run that ends on Boss kill, time-out or wipe. When it ends, everyone is sent to an Exit Point.

- **Vocabulary:** [GLOSSARY.md](GLOSSARY.md). Capitalised terms (Dungeon, Run, Participant, Trigger…) mean exactly what the glossary says.
- **Where each decision came from:** the tickets in [wayfinder/](wayfinder/map.md). Each section below links its source.
- **Server-side only:** players use vanilla clients. The mod adds no blocks, items or client screens. The Boss needs a resource pack, which the mod offers to joining players itself (§15).

---

## 1. Dungeon parts

A Dungeon is identified by a name (e.g. `Winter`) and consists of:

| Part | Required for "complete" | Set with |
|---|---|---|
| Queue Zone (box) | yes | `queue pos1` / `queue pos2` |
| Start Point | yes | `setstart` |
| Exit Point | yes | `setexit` |
| Difficulty Board (lectern block) | yes | `board` |
| Boss point (belongs to a Trigger) | yes | `bossspawn <trigger>` |
| Triggers (named boxes) | every Trigger *used* by a spawn point or the Boss needs both corners | `trigger <name> pos1/pos2` |
| Spawn points (numbered; mob type, base count, Trigger) | no | `mobspawn <trigger> <type> <count>` |
| Base time limit | default 60 min | `settime <minutes>` |
| Max players | optional, default none | (part of the setup; see §8) |
| Open / closed | starts **closed** | `open` / `close` |

Points take the admin's current position (and facing for Start/Exit). Several Dungeons may exist and run at the same time without affecting each other.

---

## 2. Queue Zone and countdown

Source: [Core behaviour](wayfinder/tickets/01-core-behaviour.md), [Item restriction](wayfinder/tickets/04-item-restriction.md), [Game mode](wayfinder/tickets/09-participant-game-mode.md), [Admin setup](wayfinder/tickets/12-admin-setup-experience.md).

- **Who counts as "in the zone":** online players inside the box who are in **Survival or Adventure**. Creative and Spectator players are ignored entirely (no countdown, no teleport, no item check).
- **Closed Dungeon:** nothing happens. Players in the zone see `Winter is closed`. An open Dungeon with an incomplete Room is closed to players too (§16).
- **Locked Dungeon** (a Run is active): no countdown. Players in the zone see `Winter in progress – 4:12 left`.
- **Max players:** if a max is set and more players are in the zone, those who entered last aren't counted and see `Winter is full (6/6)`.
- **Cooldown [user, 2026-12-13]:** who has played a Dungeon can't queue for it again for 5 minutes after the Run ended (`cooldownMinutes` in the config; 0 = off), whether they won, lost, fell or left. Not after a cancelled Run. They aren't counted, so the others can start without them; they see `You just played Winter - you can play again in 14:32` and can't use the lectern. It is real time and saved with the world (`cooldowns.dat`).
- **Countdown (default 15 s, configurable)** runs while the zone has ≥ 1 counted player **and every counted player carries only Allowed Items** (§6).
  - It **resets to full** when: the zone becomes empty; the difficulty is changed; a restricted item appears on any counted player (someone walks in with one, or picks one up).
  - It does **not** reset when one of several players leaves. That player simply isn't included.
  - If anyone carries restricted items, no countdown runs. The carrier sees which items, and everyone else sees who is blocking.
  - Shown in the action bar, with a click sound each of the last 5 seconds.
- **At 0:** every counted player becomes a **Participant**, the Run starts (§4), and the Dungeon **locks**.
- The countdown is never saved. After a restart it simply starts again.

---

## 3. Difficulty Board (lectern)

Source: [Board menu prototype](wayfinder/tickets/08-board-menu-prototype.md) and [prototypes/board-menu-prototype.html](prototypes/board-menu-prototype.html) (variant A).

- Right-clicking the Dungeon's lectern opens a **9×3 chest menu** titled `Choose Difficulty – Winter`, instead of the book.
  - Slot 11 **Lime Wool = Easy**, slot 13 **Yellow Wool = Normal**, slot 15 **Red Wool = Hard**. All other slots are grey glass panes. Slot 26 is a **Book** with info.
  - Wool tooltip: name in the difficulty colour, mob health / damage / count multipliers ("+50% per extra player"), this Dungeon's time limit for that difficulty, and `Click to select (restarts the countdown)` or `Currently selected`.
  - The selected difficulty has an enchantment glint and `✔ Selected`.
  - Book tooltip: Dungeon name, current difficulty, players in the zone (count, max, names), and `Only armour, weapons and food may be brought in.`
  - Items can't be taken out of the menu.
- Only players **in the Queue Zone** may open it. From outside: `Stand in the Queue Zone to choose a difficulty`. While locked: it lets them spectate the Run (§25). While closed: `Winter is closed`.
- The default difficulty is **Normal**. After a Run ends, the selection resets to Normal.
- Changing the difficulty broadcasts `Alex set difficulty to Hard – countdown restarted` to the zone and resets the countdown.

---

## 4. The Run

Source: [Core behaviour](wayfinder/tickets/01-core-behaviour.md), [Game mode](wayfinder/tickets/09-participant-game-mode.md), [Dead Participant's items](wayfinder/tickets/11-death-items.md), [Server restart](wayfinder/tickets/07-server-restart.md), [Data model](wayfinder/tickets/10-data-model.md).

### Start
1. A Run gets a unique **Run ID**. Its time limit = base time × (2/3 + 1/3 ÷ Participants) × difficulty time multiplier (§5). With a 60 min base (40 + 20 ÷ players): 60:00 / 50:00 / 46:40 / 45:00 / 44:00 for 1 / 2 / 3 / 4 / 5+ players; more than 5 count as 5. **[user, 2026-12-26]**
2. For each Participant, save the **current game mode** and the **Exit Point coordinates** on the player. Then teleport them to the Start Point and switch them to **Adventure**.
3. Title `Winter` / `Hard · 15:00`.
4. The `start` Trigger fires (§7).

### During
- The action bar shows `Winter · Hard · 8:42 left` to Participants. The last minute is shown in red and bold.
- **Adventure mode** prevents breaking and placing blocks. Doors, buttons, levers and chests work normally.
- Participants' items lose no durability.
- The action bar says `Krampus is invulnerable – kill his minions! (3 left) · 8:42 left` instead while that is so (§15).
- Nothing is item-checked inside. Loot and drops can be kept.
- **No beds [user, 2026-12-16]:** right-clicking a bed does nothing (no sleeping, no spawn point) for a Participant of an active Run, or for anybody in the Snowy Valley. Chat says `You can't sleep or set your spawn in the dungeon` (`mc/run/Beds`).
- Admins changing a Participant's game mode (e.g. `/gamemode`) is not prevented. The saved mode is still restored at the end.

### Falling (no real death)
- A killing blow on a Participant is **cancelled**: there's no death screen and no drops. The player keeps all items, armour and XP.
- The vanilla-style death message is sent **only to that Run's Participants**.
- The player becomes a **Spectator locked onto a living Participant** (camera attached). They can't free-fly, dismount, use the spectator teleport menu, go through portals or open containers.
  - Left-click cycles to the next living Participant. If their target falls or disconnects, they switch automatically.
  - Action bar: `Spectating Sam · click to switch · 5:10 left`.
  - *Fallback if the lock can't be made solid (see §11 step 1):* a free spectator camera that is pulled back to the target whenever it is more than 8 blocks away.
- **Respawn [user]:** 30 seconds after falling, the player respawns next to the Participant they are spectating (Adventure mode, full health and hunger, effects cleared, chat to the Run: `Sam respawned`), but only if another Participant is still living. If nobody else is, the Run ends as Defeated. The timer isn't saved: after a reconnect or restart it starts again. Action bar while waiting: `Spectating Sam · respawn in 0:25 · 5:10 left`.

### Disconnect and reconnect
- A disconnected Participant stays a Participant. Disconnected players don't count as living for Triggers, spectator targets, or the "everyone fell" check.
- On reconnect: if the **same Run** is still active, the player continues as they were. A living player keeps playing, and a fallen one is spectating again (the camera is set again). Otherwise they are sent out as in "End".

### End
The Run ends on the first of:

| Cause | Title |
|---|---|
| This Run's Boss dies | `Victory!` / `Winter cleared on Hard in 6:18` |
| Timer reaches 0 | `Time's up` / `Winter on Hard` |
| No living, online Participant left | `Defeated` / `Winter on Hard` |
| Admin `/dungeon Winter stop` | Cancelled (chat `[Dungeons] …Run was cancelled`) |
| Server stopped or crashed (detected at startup) | Cancelled. Message on next login: `[Dungeons] The server restarted – your Dungeon Run was cancelled.` |

For every Participant (immediately if online, otherwise on their next login):
- Teleport to the **saved Exit Point coordinates**.
- Restore the **saved game mode**.
- **Fallen** Participants also get full health and hunger, and have status effects cleared. Living ones come out as they are.
- Clear the per-player Run data.

Then the Dungeon **unlocks**, all of this Run's mobs lose their no-despawn protection (§7), and the Queue Zone countdown can start again. There are no rewards. Blocks and leftover mobs are not cleaned up.

A Run that was still active when the server stopped is **never resumed**. On startup it is ended as Cancelled, as above.

---

## 5. Difficulty and scaling

Source: [Default numbers](wayfinder/tickets/05-difficulty-values.md). All values are defaults in `config/dungeons.json`.

| | Mob health | Mob damage | Mob count | Time limit |
|---|---|---|---|---|
| Easy | ×1.0 | ×1.0 | ×1.0 | ×1.0 |
| Normal | ×1.5 | ×1.25 | ×1.5 | ×1.0 |
| Hard | ×2.0 | ×1.5 | ×2.0 | ×1.0 |

The Difficulty Board shows each multiplier **against Normal's** (user, 2026-12-12), rounded to 2 decimals: Easy ×0.67 / ×0.8 / ×0.67, Normal ×1 everywhere, Hard ×1.33 / ×1.2 / ×1.33. Only the display; the numbers above apply as they are.

- **Mob count per spawn point** = round(base × count multiplier × (1 + 0.5 × (players − 1))), at least 1, no cap. *players* = number of Participants at Run start.
- **Boss** (Krampus, §15): 200 base health × 5 = 1000 HP, and 12 base damage × 1.5 = 18. Then the difficulty health/damage multipliers apply, then the party's row of `boss.players` (below). Example: 4 players on Hard: 1000 × 2.0 × 5.2 = 10400 HP. Minecraft caps max health at 1024; above it, hits on him do proportionally less instead. He is named `Krampus` and has a boss bar. The world difficulty doesn't change his or his minions' hits.
- **`boss.players`**: one row per party size, 1 player first; meant to be easiest with 3. Bigger parties use the last row, with health growing on by the last step (+1.5).

  | Players | health | per player | minions | damage |
  |---|---|---|---|---|
  | 1 | ×1.45 | 1450 | 3–4 | ×1.0 |
  | 2 | ×2.6 | 1300 | 4–5 | ×1.0 |
  | 3 | ×3.6 | 1200 | 6–7 | ×1.0 |
  | 4 | ×5.2 | 1300 | 8–9 | ×1.05 |
  | 5 | ×7.0 | 1400 | 10–11 | ×1.1 |
  | 6 | ×8.5 | 1417 | 11–12 | ×1.15 |
- Other mobs' damage is multiplied on top of the vanilla world difficulty. If a Run starts while the world is on **Peaceful**, ops get `[Dungeons] Warning: server difficulty is Peaceful – hostile mobs will not spawn.`

---

## 6. Allowed Items

Source: [Item restriction](wayfinder/tickets/04-item-restriction.md).

- Stored as a **data-pack item tag** (e.g. `dungeons:allowed_items`), shared by all Dungeons and editable without rebuilding the mod. Default contents:
  - **Armour:** all helmets, chestplates, leggings and boots (every material, incl. leather, chainmail, turtle shell), plus shields.
  - **Weapons:** swords, axes, spears, maces, tridents, bows, crossbows, and all arrows (normal, tipped, spectral).
  - **Food:** everything edible, including golden and enchanted golden apples, **except chorus fruit**.
  - **Potions [user, 2026-12-16]:** drinkable, splash and lingering potions whose every effect is Speed, Strength, Invisibility, Instant Health or Regeneration, in any strength or length. Not in the tag: potions are checked by their effects (`core/queue/AllowedPotions`). Water and other potions without effects aren't allowed.
  - **Boomboxes [user, 2026-12-26]:** from the `portable-jukebox` mod, if it is installed. They hold only music discs; loose discs stay restricted.
- Everything else is restricted (e.g. elytra, firework rockets, other potions, totems, milk buckets, ender pearls, carved pumpkins, mob heads, shulker boxes, bundles).
- Checked across the main inventory, hotbar, armour slots and offhand of every counted player in the Queue Zone. Empty slots are fine.
- Messages: carrier sees `Remove restricted items: Ender Pearl, Elytra`, others see `Waiting: Alex has restricted items`.
- Deliberate blocking is accepted. No kick-out.

---

## 7. Triggers, spawn points and Run mobs

Source: [Run mobs](wayfinder/tickets/06-mob-spawning.md).

- A **Trigger** is a named box. It fires **once per Run**, the first time a **living, online** Participant is inside it. The special Trigger `start` fires at Run start and has no box.
- When a Trigger fires, each of its spawn points spawns its scaled mob count (§5) of its type at its position. If the Boss point belongs to this Trigger, the Boss spawns too. Mobs behind an unfired Trigger don't exist.
- Spawn points may use **any vanilla mob type**. The Boss, his minions, the bridge's snowmen (§16) and the castle's guards are custom mobs with entity types of their own (§15).
- **Run mobs** (all mobs spawned by a Run, including the Boss):
  - Tagged with the Run ID; the Boss also gets a Boss tag. Only the **current Run's** Boss dying ends that Run.
  - Persistent (never despawn) while their Run is active.
  - Don't burn in daylight, never spawn as babies or with random equipment, can't pick up items, and zombies don't call reinforcements.
  - Normal AI and movement, no leash. Normal vanilla loot and XP.
- **After the Run** (any ending): Run mobs lose persistence, so vanilla despawning removes them when no player is near. Mobs in unloaded chunks are fixed when their chunk loads (recognised by a Run tag whose Run is no longer active). Nothing is actively killed, except that Krampus and his minions vanish.

---

## 8. Admin commands

Source: [Core behaviour](wayfinder/tickets/01-core-behaviour.md), [Data model](wayfinder/tickets/10-data-model.md), [Admin setup](wayfinder/tickets/12-admin-setup-experience.md). All require **op level 2**. Every command confirms in chat, e.g. `[Dungeons] Winter: Start Point set at 120 64 -40`. Tab completion is provided for Dungeon names, Trigger names, mob types and spawn-point numbers.

| Command | Effect |
|---|---|
| `/dungeon create <name>` | New closed Dungeon. Reserved names: `create`, `delete`, `list`, `reload`, `selector`. |
| `/dungeon delete <name>` | Deletes the Dungeon and removes its lectern block. **Refused while a Run is active.** |
| `/dungeon list` | All Dungeons with status (open / closed / running; `open, but closed to players (incomplete)`, §16). |
| `/dungeon reload` | Re-reads `config/dungeons.json`. |
| `/dungeon <name> info` | Status (and time left if running), missing parts, base time, max players, all points with coordinates, Triggers with their numbered spawn points (type × count). |
| `/dungeon <name> open` / `close` | `open` is refused with the missing list if incomplete (`Winter is missing: Exit Point, Boss point`). `close` lets an active Run finish. |
| `/dungeon <name> setstart` / `setexit` | Set or replace the point at the admin's position. |
| `/dungeon <name> queue pos1` / `pos2` | Queue Zone corners. |
| `/dungeon <name> board` | Places the lectern at the admin's position. Running it again moves it and removes the old block. |
| `/dungeon <name> settime <minutes>` | Base time limit. |
| `/dungeon <name> maxplayers <n\|none>` | Optional max party size. |
| `/dungeon <name> trigger <trigger> pos1` / `pos2` | Create or reshape a Trigger box. |
| `/dungeon <name> trigger remove <trigger>` | Refused while spawn points or the Boss use it. |
| `/dungeon <name> mobspawn <trigger> <type> <count>` | Add a spawn point at the admin's position. |
| `/dungeon <name> mobspawn remove <number\|nearest>` | Remove a spawn point. |
| `/dungeon <name> bossspawn <trigger>` | Set or replace the Boss point. |
| `/dungeon <name> show` | Toggle particle outlines **visible only to this admin** until toggled off or logout: Queue Zone green, Triggers yellow, spawn points red, Boss purple, Start blue, Exit white, Gates orange, checkpoints aqua, Slots pink, Variants dark aqua, their markers grey, the bridge's parts dark green, the maze's brown. Standing inside a Trigger (also one of a Variant) shows its name in the action bar. |
| `/dungeon <name> stop` | Ends the active Run as Cancelled. |

Setup changes made during a Run take effect from the next Run. (`maxplayers` was implied by "optional max per Dungeon" in the core decisions; this is its command.)

---

## 9. Messages

Source: [Board menu prototype](wayfinder/tickets/08-board-menu-prototype.md). A = action bar, T = title / subtitle, C = chat. Colours: difficulty names green/yellow/red, Dungeon name gold, labels grey, values white (the default colour scheme; a Dungeon can use another scheme, see §13).

| When | Type | Text |
|---|---|---|
| Countdown | A | `Winter (Normal) – starting in 23s · 3 players` |
| Countdown last 5 s (+ click sound) | A | `Winter – starting in 3` |
| Countdown over, Rooms not ready (§16) | A | `Preparing the dungeon…` |
| Difficulty changed | A | `Alex set difficulty to Hard – countdown restarted` |
| Restricted items (carrier) | A | `Remove restricted items: Ender Pearl, Elytra` |
| Restricted items (others) | A | `Waiting: Alex has restricted items` |
| Zone full | A | `Winter is full (6/6)` |
| Dungeon locked | A | `Winter in progress – 4:12 left` |
| Dungeon closed | A | `Winter is closed` |
| Lectern from outside zone | A | `Stand in the Queue Zone to choose a difficulty` |
| Lectern while locked | A | `Winter in progress – choose difficulty when it ends` |
| Run start | T | `Winter` / `Hard · 15:00` |
| Run timer | A | `Winter · Hard · 8:42 left` |
| Run timer in a Dungeon with Rooms | A | `Winter · Hard · 8:42 left · Maze: Find the ornaments` (nothing added once all Rooms are cleared) |
| In a Run with presents (§16) | A | `… · Presents 5/16 (3 carried)`: the 5 include those turned in; until the end of the Run |
| The cart reaches the gate (§16) | C | `[Dungeons] The cart has blown up the castle gate` |
| Above the cart (§16) | name | `Fuel 12/15`, waiting: `Fuel 12/15 · right-click to turn around`, `Out of fuel`, `Off the rails` |
| In the Bridge (§16) | A | `… · Bridge: Defeat the Evil Snowmen (2 left)`, then `… · Bridge: Solve the jigsaws (1/3)`, then `… · Bridge: Solve the final jigsaw` |
| Jigsaw solved / 5×5 unlocked / 5×5 solved (§16) | C | `[Dungeons] Jigsaw solved (1/3)` / `The final jigsaw is unlocked` / `The final jigsaw is solved – the castle gate opens` |
| 5×5 clicked while locked (§16) | C | `[Dungeons] Solve the other jigsaws first (1/3)` |
| In the Maze (§16) | A | `… · Maze: Ornaments 3/9` |
| Ornaments turned in / all / none carried (§16) | C | `[Dungeons] Alex hung 2 ornaments on the tree (5/9)` / `All ornaments are on the tree – the door in the maze opens` / `You carry no ornaments (5/9 are on the tree)` |
| Presents turned in / nothing at all (§16) | C | `[Dungeons] Alex put 3 presents under the tree (8/16)` / `You carry no ornaments (5/9 are on the tree) and the party carries no presents (8/16 are turned in)`, once the Maze is cleared only `The party carries no presents (8/16 are turned in)` |
| An open Dungeon has an incomplete Room (ops, §16) | C | `[Dungeons] Winter is closed to players until it is complete again. Missing: Rails Variant` |
| Spectating | A | `Spectating Sam · click to switch · 5:10 left` |
| Boss killed | T | `Victory!` / `Winter cleared on Hard in 6:18` |
| Time out | T | `Time's up` / `Winter on Hard` |
| Everyone fell | T | `Defeated` / `Winter on Hard` |
| Run cancelled (stop / restart) | C | `[Dungeons] The server restarted – your Dungeon Run was cancelled.` (for `stop`: `[Dungeons] An admin cancelled your Dungeon Run.`) |
| Peaceful warning (ops) | C | `[Dungeons] Warning: server difficulty is Peaceful – hostile mobs will not spawn.` |

---

## 10. Data and config

Source: [Data model](wayfinder/tickets/10-data-model.md).

| What | Where | Notes |
|---|---|---|
| Dungeon setup | `<world>/dungeons/<name>.json`, one per Dungeon | Written by commands. Can be read, backed up or fixed by hand while the server is stopped. |
| Shared settings | `config/dungeons.json` | Difficulty table, Boss base values, countdown length (15), Trigger defaults. Ships with the defaults above. `/dungeon reload`. |
| Allowed Items | data-pack item tag | §6 |
| Active Runs | world `SavedData` | Dungeon, Run ID, difficulty, Participants, start time. Used to cancel at startup. |
| Per-player Run state | persistent player attachment | Run ID, saved game mode, Exit Point coordinates, fallen flag. Cleared after the player is sent out. |
| Run mobs | entity tags | Run ID tag + Boss tag |
| Variant templates | `<world>/dungeons/<name>/<room>/<variant>.nbt` | §16. Vanilla structure templates; their markers are in the Dungeon's JSON. |
| Variant picks | world `SavedData` (`variant_picks.dat`) | §16. The next and the previous pick of each Room, and what its Slot holds. |
| Run journal | world `SavedData` (`run_journal.dat`) | §16. Blocks to put back; written in the tick of the change. |
| Presents | world `SavedData` (`presents.dat`) | §16. Count of the active Runs, and per ended Run: Dungeon, difficulty, Participants, offered, carried, turned in, cause and time. Written in the tick of the change. The last 1000 Runs. |

---

## 11. Technical approach

Source: [Toolchain](wayfinder/tickets/02-fabric-26-3-toolchain.md) ([research](research/fabric-26-3-toolchain.md)), [Feasibility](wayfinder/tickets/03-server-side-feasibility.md) ([research](research/server-side-feasibility.md)), [Testing](wayfinder/tickets/13-testing-approach.md).

**Toolchain:**
- Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.166.2+26.3, Loom 1.19.x (`net.fabricmc.fabric-loom`), Gradle 9.8.2, Java 25.
- No mappings: Mojang names, `implementation` instead of `modImplementation`, and `jar` instead of `remapJar`.
- Start from the fabricmc.net template generator. Remove the client source set and set `"environment": "*"` so the mod also loads in singleplayer for testing.

**Architecture:**
- **Rules core:** plain Java with no Minecraft types. It covers the Queue countdown state machine, Run lifecycle, scaling maths, Allowed Items check (given item IDs + tag contents) and completeness check. It is fully unit-testable.
- **Minecraft layer:** events, commands, menus, teleporting, spawning and persistence. It translates game state into calls to the rules core and applies the results.

**Hooks (from the feasibility research):**

| Mechanic | Hook |
|---|---|
| Tick loop (zones, Triggers, timers) | `ServerTickEvents.END_SERVER_TICK`; axis-aligned box checks |
| Lectern menu | `UseBlockCallback` (runs before the lectern's own code) → `ServerPlayer.openMenu` with a `ChestMenu` (or the sgui library); note the 26.x rename `ClickType`→`ContainerInput` |
| Falling | `ServerLivingEntityEvents.ALLOW_DEATH` |
| Locked spectator | `setCamera`; mixins wrapping `wantsToStopRiding` in `ServerPlayer.tick`, cancelling `handleSpectatorAction` (reuse its 26.x click packet for cycling) and `handleTeleportToEntityPacket`; `UseBlockCallback` blocks portals/containers for locked spectators |
| Join/leave | `ServerPlayerEvents.JOIN` / `LEAVE`; reset the camera on rejoin |
| Scaled mobs, Boss | `addPermanentModifier` on max health / attack damage; `setPersistenceRequired`; entity tags; `ServerLivingEntityEvents.AFTER_DEATH` |
| Chunk-load fix-up of old Run mobs | entity load event, checking the Run tag |
| Messages | `sendOverlayMessage`, title packets, `ClientboundSoundPacket` |
| Persistence | `SavedData` via `getDataStorage()` (`SavedDataStorage`), persistent attachments, `FabricLoader.getConfigDir()` |
| Admin particles | particle packets sent only to that admin |

Item pickup does **not** need a mixin, because nothing is checked inside the Dungeon.

**Build order:**
1. **Spike: locked spectator.** A tiny mod that locks a spectator onto another player, tested with two clients. Decide between the lock and the fallback (§4) before continuing.
2. Rules core + unit tests.
3. Dungeon setup storage and admin commands (`create`…`info`, `open`/`close`, `show`).
4. Queue Zone, countdown, item check, lectern menu.
5. Run start/end, Adventure mode, game-mode/Exit restore, timer, titles.
6. Triggers, spawning, scaling, Boss.
7. Falling/spectating, disconnect/reconnect, `stop`, startup cancel, chunk-load mob fix-up.
8. Manual test script pass.

---

## 12. Testing

- **Unit tests (JUnit) on the rules core** cover:
  - countdown start and every reset cause, including Creative/Spectator being ignored and zone full
  - every Run end cause, including stop and startup cancel
  - scaling maths, including rounding and minimum, Boss health, time limits
  - Allowed Items check
  - completeness check
- **Manual test script** (`TESTING.md`, written during the build) covers every behaviour in §2–§9:
  - open/close and completeness
  - lectern menu and messages
  - countdown start, reset, difficulty change and item block
  - full and locked messages
  - Triggers firing once and only for living Participants
  - scaled mobs and Boss
  - Victory, Time's up and Defeated
  - falling into spectator and cycling targets
  - disconnect and reconnect during and after a Run
  - `stop`, restart cancel and `reload`
  - game-mode restore
- **Where:** a local dedicated server in offline mode + two Loom dev clients during development. Before going live, a **copy of the real server's world**, played through the manual script by the server owner and a friend.


---

## 13. Presentation: colour schemes, board signs, zone outline, sounds

Added 2026-11-28 after the first in-game session. Decided with the user in conversation.

### Colour schemes
- `/dungeon <name> theme <scheme>` (op level 2, tab-completed) sets a Dungeon's colour scheme. It's saved in the Dungeon's JSON. Default: `default`.
- Schemes are defined in `config/dungeons.json` (reloaded with `/dungeon reload`), each with three colours: **name**, **label**, **value**. Shipped schemes:
  - `default`: name gold, label grey, value white (the §9 colours).
  - `winter`: name aqua, label dark_aqua, value white.
- The scheme recolours **all player-facing text for that Dungeon**: action bar, titles/subtitles, chat messages to players, the lectern menu title and tooltips, and the floating board text. Admin command confirmations are not themed.
- **Difficulty colours never change**: Easy green, Normal yellow, Hard red, in every scheme. Red/bold last-minute timer also stays.
- Sounds are the same for every scheme.
- **Gradient names (added 2026-11-28):** a scheme's name colour may instead be a gradient of 2+ hex colours, coloured per letter, optionally **bold**. Shipped scheme `christmas`: name bold gradient `#E3262E` → `#F5C542` → `#2E9E44` (red → gold → green), label `#3FA34D` (pine green), value white. `default` and `winter` stay as they are.

### Display name
- `/dungeon <name> displayname <text…>` (op level 2) sets the name players see; it may contain spaces (e.g. `Christmas Mayhem`, max 32 characters). `/dungeon <name> displayname reset` goes back to the Dungeon name. Saved in the Dungeon's JSON; `info` shows it.
- The display name replaces the Dungeon name in **all player-facing text** (action bar, titles, chat to players, lectern menu title and tooltips, floating board sign, written book title). Commands, tab completion, files and admin confirmations keep using the Dungeon name.

### Difficulty Board sign and book
- A floating two-line text (vanilla text display) above the lectern: the Dungeon name in the scheme's name colour, then `Choose Difficulty · Right-click` in label/value colours. Faces players (billboard).
- Created by `board`, moved when the board moves, removed by `delete`, updated when the theme changes. It must not duplicate after restarts or chunk reloads (re-use or clean up tagged displays).
- The lectern holds a **written book** titled after the Dungeon (so the lectern looks right). Right-clicking still opens the difficulty menu, never the book. Players can't take the book out.

### Queue Zone outline for players inside
- Counted players in a Queue Zone (Survival/Adventure, not Participants, §2) see the zone's outline as particles, visible **only to players in that zone**.
- **Green** normally; **red** for everyone in the zone while the countdown is blocked by restricted items (§6).
- Not shown while the Dungeon is closed. Shown (green) while it's locked or full. Admin `show` outlines (§8) are unchanged.

### Sounds
All vanilla sounds, sent only to the players concerned (Krampus' and his minions' aside, §15). Every sound is listed in `config/dungeons.json` (sound id, volume, pitch, or disabled) and reloadable.

| Moment | Sound | Heard by |
|---|---|---|
| Lectern menu opens | page turn | the player |
| Difficulty selected | click + chime, higher pitch for harder | zone |
| Countdown starts | soft chime | zone |
| Last 5 s | rising chime, one step per second (replaces the click) | zone |
| Countdown becomes blocked by items | low "no" note, once per block (not repeated) | zone |
| Teleport into the Run | teleport whoosh + goat horn | Participants |
| A Trigger fires | evoker summoning rumble | Participants near it |
| Boss spawns | wither spawn roar | Participants |
| A Participant falls | heavy hit + bell | all Participants |
| 1 minute left | bell, once | Participants |
| Last 10 s | tick each second | Participants |
| Victory | challenge-complete fanfare | Participants |
| Time's up / Defeated | low descending notes | Participants |
| Run cancelled (`stop`) | single low note | online Participants |
| Rails: cart at a station / returns / is turned | crackle / hiss / click | Participants near the cart |
| Rails: the gate blows up | explosion | Participants near the cart or the Gate |
| Bridge: a snowman begins a barrage / throws / claws / a projectile bounces off | growl / throw / hit / clang | Participants near it |
| Bridge: a jigsaw tile is selected / let go / taken by somebody else / swapped | rotate (higher / lower) / "no" / wood | Participants near the board |
| Bridge: a jigsaw is solved / the final one is unlocked / is still locked | level-up / beacon / rattle | Participants near the board |
| Maze: ornaments hung on the tree / all of them | chime / level-up | Participants near whoever does it |
| A present collected / presents put under the tree | level-up, high / level-up | Participants near it / near whoever does it |

Those for the Rooms **[proposed]** come from where they happen and are heard within 16 blocks × volume (at least 16). What vanilla plays by itself stays: mobs' own voices (the snowmen's too), breaking a rail, the lever.

---

## 14. Not in this version

- Clean-up between Runs beyond what §16 restores (leftover ordinary mobs stay).
- Letting Participants break or place *certain* blocks, except rails on the track bed (§16). When this comes, it probably means Survival + cancelling events with an allow-list instead of Adventure.
- Changing the Allowed Items rule beyond editing the tag.
- Custom mobs other than Krampus, his minions and the bridge snowmen (§16).
- Rewards, scoreboards, saved progress, party systems.
- Anything client-side beyond the Boss' resource pack.

---

## 15. The Boss: Krampus

Added 2026-11-28 from the user's design and Blockbench model. Replaces the zombie Boss.

### Phases
- **Phase 1:** Chain Whip, Hellfire Breath, Krampus Charge. In every phase he claws whoever is close between the special attacks.
- **Phase 2 (≤ 50% health):** opens with a Bell of Terror; Bell of Terror and Naughty Sack become the most likely attacks.
- **Krampusnacht (≤ 25%):** below. One big hit can skip phase 2. Until Krampusnacht has begun, hits can't take him below 15%.
- He can't be hurt while arriving, while using the Naughty Sack, while recharging, during the Krampusnacht roar, or while dying. Fire and projectiles (arrows, tridents, ...) never hurt him.
- The boss bar's colour is the phase: yellow, red, purple. With the resource pack, marks on the bar (`notched_6`, drawn by `tools/krampus/bossbar.py`) show where the next phases begin.
- He goes for the nearest player and chooses again every 3 s; with 4 or more living players every third choice is somebody else. In Krampusnacht he picks anyone.
- Every attacker has their own 0.5 s hit cooldown on him (vanilla: one for all). Each hit flashes, jolts the model and splinters.
- Attacks play ×1.2 / ×1.25 / ×1.4 as fast as animated (phase 1 / 2 / Krampusnacht).

### Attacks
Damage is a multiple of his attack damage (18 solo on Normal, before armour).

| Attack | Range | Effect |
|---|---|---|
| **Claws** (basic attack) | 4.6 blocks in front | ×0.7, steps into the swipe; at most every 0.9 s |
| **Chain Whip** | 7.5 blocks, 240° in front (the chain grows) | ×1.0, knockback, Slowness III 2.5 s |
| **Naughty Sack** | – | Always on his **spawn point**: he first charges (further than 8 blocks, free way) or walks back, and can be hurt on the way; blocked for 10 s, he appears there. Minions by party size (§5), one more in Krampusnacht, × (1 + ¼ of the difficulty's extra count), at most 12. Never while minions live; the 30 s cooldown starts when the last one dies. He is immune meanwhile: blue, shimmering, hits clang. Then **Recharge**: he stands still, still immune, and heals 0.4% of his max health per second per living minion, for at most 8 s, 8% per recharge and 20% per fight. It ends early when no minion is left. **While any minion lives he can't be hurt** (blue, boss bar and action bar `kill his minions!`), stands still on his spawn point and only rings the Bell of Terror (every 11 s). A minion more than 40 blocks away, or that saw nobody for 12 s, returns to him |
| **Hellfire Breath** | spins once around, reach 16 blocks | ×0.6 per half second in the stream, burning. Walls give cover |
| **Bell of Terror** | 18 blocks (22 in Krampusnacht), all around | 1.1 s warning (shorter in later phases): the bell glows and rings, a gold circle shows the reach. Then two shockwaves along the ground, 0.9 s apart: bands 4.8 blocks wide (gold front, red back), 0.9 blocks per tick. Each can be **jumped over**, but takes 6 ticks to pass and a jump only lasts 10, so it has to be timed; just keeping on jumping gets hit by one of them: ×1.0 and ×0.7, stun 1.5 s (can't walk or jump, Weakness); 2 s before the same player can be stunned again |
| **Krampus Charge** | up to 25 blocks | 1.7 s wind-up (1.3 s in Krampusnacht): he flashes orange, snorts, paws the ground, and a wide red lane follows the target; for the last 0.6 s (0.5 s) it turns gold with a bell sound and stops following (time to step aside). While running he bends only slightly, and not at all within 6 blocks. Hitting somebody launches them up and back and makes him brake evenly to a stop over 0.7 s. **True damage** (ignores armour, enchantments, effects, shields and difficulty): 12 (6 hearts) at full speed, falling linearly with his speed, so later victims take less. In Krampusnacht a miss is followed by a second charge. Smashes `dungeons:krampus_smashable` blocks. A wall (anything else higher than a step) ends it with his horns at the wall and stuns him for 3.2 s (he takes ×1.5 damage). Stops at ledges |
| **Krampusnacht** (ultimate) | – | 4.2 s roar: dark sky and fog, snowstorm, players frozen and thrown back; then he returns to his spawn point and summons. His own hits **freeze** like powder snow (up to 12 s; leather armour protects, burning ground thaws) instead of igniting. Then faster, shorter pauses, Chain Whip becomes **Fire Whip** (two sweeps ×0.9 and a burst of fire), charges leave burning ground, strong minions |

Snowstorm: snow particles and wind for Participants only. Where the biome snows they also see real snowfall; elsewhere it would be rain, so it isn't shown.

### Minions
Each with its own Blockbench model. One sack brings different kinds; at most 3 elves, 2 snowmen, 2 soldiers, 1 reindeer and 1 caroler at a time are preferred. Never more than 3 snowmen. Health is the same on every difficulty; damage below is before the difficulty's mob damage multiplier. In Krampusnacht they are **Frenzied**: ×1.2 health, ×1.3 damage, 15% bigger.

| Minion | Health | Damage | Basic attack | Abilities |
|---|---|---|---|---|
| **Evil Elf** | 18 | 8.1 | stab | **Dagger Frenzy:** three slashes (×0.7, ×0.7, ×1), then jumps back. **Present Bomb:** lobs a gift that rattles 1.5 s (red circle) and explodes: ×2.2 in the middle, 3.4 blocks, no block damage |
| **Evil Snowman** | 24 | 10.8 | claw | **Snowball Barrage:** four big snowballs (×0.9, frost, slow), aimed at where the target stood 0.35 s before, not exactly. **Frozen Ground:** 6×6 icy area for 8 s: Slowness III and gradual freezing |
| **Toy Soldier** | 34 | 13.5 | chop | **Bayonet Charge:** up to 13 blocks, ×1.2 and knockback. **Defensive Formation** (below 80% health): 5 s behind its shield: blocks everything from the front, half damage from elsewhere |
| **Cursed Reindeer** | 42 | 17.55 | headbutt | **Antler Gore:** up to 17 blocks, impales, ×1.3 and throws. **Stampede:** 3 ghosts (5 Frenzied) run 22 blocks along marked lanes, ×0.9 |
| **Cursed Caroler** | 22 | 9.45 | lantern | **Cursed Carol:** 7 s; minions within 16 blocks get ×1.35 attack speed and ×1.3 damage, Krampus ×1.15 and ×1.25. **Screeching Note:** 7 blocks around, ×1.4, Nausea 6 s, Slowness 2 s |

### Smashed blocks
Only blocks in the block tag `dungeons:krampus_smashable` (leaves, wooden fences and gates, plants, carpets, snow layers, lanterns, pumpkins…, nothing walls are made of; editable in a data pack) without a block entity. They drop nothing and **come back when the Run ends**, also after a crash (world `SavedData`).

### Death
The killing blow starts his death animation (4 s): hazards and minions go, and the Run can no longer be lost (timer or everyone falling). Then he dies and the Run ends as Victory (in the Snowy Valley after the loot ceremony, section 21), with the time of the killing blow.

### How vanilla clients see him
- Every custom mob has its own server-side (Polymer) entity type, so data packs and selectors tell it from vanilla's mobs: `dungeons:krampus`, `krampus_hitbox`, `evil_elf`, `evil_snowman`, `toy_soldier`, `cursed_reindeer`, `cursed_caroler`, `bridge_snowman`, `gingerbread_arbalist`, `frost_golem`. Only a Run makes them (no `/summon`, never saved).
- Clients get a display entity with one **item display** per bone riding it, and an invisible **piglin** of the mob's size (Krampus' is 2.15×) to hit (`HitStandIn`, as nether-rifts does it). Bones and piglin exist only for players (Polymer), not in the world. Spectators don't get the piglin, because they would see it as a ghost. Krampus has a wider hitbox too (2.2 blocks) that only takes players' hits and passes them on. **Blockbench Import Library** (BIL, as in nether-rifts) loads the Blockbench models, plays their animations and puts their textures in the shared resource pack; `ModelHolder` adds playing speed, blending between animations, the chain's stretching and where a bone is, which the fights need. What is thrown rides a `dungeons:prop`.
- Not saved with the world. His chunk is kept loaded while his Run is active. If his Run ends without his death he vanishes.
- The models are `src/main/resources/model/dungeons/*.bbmodel`, made from the artist's files by `tools/krampus/convert.py` (run again after changing a model; it takes several files, e.g. the minions and their props).

### Resource pack
In METAmods the assets are part of the shared Polymer resource pack, so the mod's own pack below is off by default.

`config/dungeons.json` → `resourcePack` (read at server start):

| Key | Default | Meaning |
|---|---|---|
| `enabled` | `false` | Offer the mod's own pack |
| `address` | `localhost` | Host name or IP players use. With `localhost` the port is only open on the same computer |
| `port` | `25580` | TCP port the mod serves the pack on |
| `url` | empty | Set to host the pack yourself instead (upload `config/dungeons-resource-pack.zip`, rewritten at each start) |
| `required` | `false` | Disconnect players who decline |

If `server.properties` already has a resource pack, ours is offered on top of it when the player joins. In singleplayer with the mod installed no pack is needed.

---

## 16. Rooms

Added 2026-11-29 from the user's design. **[user]** = decided by the user. **[proposed]** = chosen while writing this, change freely. All numbers are defaults in `config/dungeons.json` → `rooms`.

### Overview
- Order: **1 Rails → 2 Bridge → 3 Maze → Boss** (§15). **[user]** The Parkour room was removed **[user, 2026-12-11]**. In the Snowy Valley (§18) there is no Bridge: Rails → Maze → Boss.
- Each of rooms 1-4 is optional per Dungeon. A Dungeon with no rooms works exactly as before. A room with some parts set but not all makes the Dungeon incomplete (§1).
- **An open Dungeon with an incomplete Room** (its Slot was resized, its last Variant removed, it was set up before a part existed) lets nobody in: no countdown, and it shows as closed to players. Each op is told once what is missing; `info` and `list` say it too. Once it is complete it works again without re-opening. Active Runs aren't affected. Only missing Room parts count, too few present spots don't. **[proposed]**
- **Time:** one timer, **35 minutes in total including the Boss** **[user]**, on every difficulty: `settime 35`. Guideline **[proposed]**: 5 minutes per room, 15 for the Boss.
- **Party size:** ideal 3; fewer and more must work, scaled. **[user]** Party size = Participants at Run start.
- **Reviving:** undecided, the user will design it. Until then falling is permanent (§4). No room may depend on one particular Participant.
- Cleared rooms' gates stay open for the rest of the Run.

### Shared rules [proposed]
- **Gate:** a box of blocks, removed when its room is cleared.
- **Run journal:** every block a Run changes outside variant slots and the maze (gates, the tree, smashed blocks) is recorded and restored when the Run ends, also after a crash. Extends the Krampus-only restore.
- **Run items** (rails, ornaments) are tagged with the Run. When the holder falls or disconnects, theirs appear at the room's checkpoint, never despawn, and any Participant can take them. They are removed from everyone at the end of the Run (from offline players on their next login).
- **Run entities** (cart, puzzle displays, presents, ...) are never saved, and go when the Run ends.
- **Checkpoint:** where leaving a room's course sends a Participant back to. Costs 4 health but never kills, and is not falling in the sense of §4.
- **Variants:** an admin builds a variant anywhere, marks its box and saves it as a template with its markers (stored relative to the box). All variants of a room have the size of its **slot**. Slots, mazes and trees of different Dungeons can't overlap either; where they do all the same (set up before this rule), nothing is prepared over a Room of an active Run, and ops are told. No rotation. Armour stands, item frames, paintings, displays and the like are saved with it; mobs, items and vehicles aren't. **[proposed]**
- **Choice and preparation:** when the Queue Zone countdown begins, each room with variants picks one at random **[user: random pick while queueing]** (not the previous one if there are others). It is pasted into the slot and the maze is generated during the countdown, spread over ticks. A pick stays prepared if the queue empties, until a Run uses it. The Run doesn't start before preparation is done (`Preparing the dungeon…`).
- **Reachable spots:** standing places found by walking from the room's entrance (step up 1, drop at most 3, no gap jumps), from which one can also walk back. Used for chests and presents. Spots have a minimum spacing and never lie on the track bed.

### Room 1: Rails
- Players find rails in chests and lay them so the cart gets from station to station and to the castle gate, which it **blows up** **[user]** (effect only, no damage).
- Rails can be placed **on anything** in the Rails area, and players **break them** again by hitting them with a rail in hand (vanilla `can_place_on` / `can_break`, works in Adventure); the rail comes back as a Run rail. Sneak + right-click picks one up too. Neither works on the stops' rails or the one under the cart. **[user, 2026-12-11]** (replaces the track bed tag)
- The rails at the cart start, stations and gate end look like **powered rails with power on** **[user, 2026-12-11]**; the mod keeps them powered without redstone.
- **Cart:** moved by the mod along connected rails at 3 blocks/s; can't be ridden, pushed or broken. One fuel per block travelled. At the end of the rails it waits and uses nothing. Fuel is shown above it.
- **Stations load automatically** on arrival. **[user]** Fuel per leg = shortest way over the track bed × 1.25 (Easy), 1.2 (Normal), 1.15 (Hard), rounded up.
- Out of fuel between stations: after 5 s it returns to its last station with full fuel. Rails stay. **[proposed]**
- **Chests** hidden in the village (§18), preferably inside its houses, on spots one can walk to and back from. **[user, 2026-12-11]** Total rails = shortest way × 1.3, shared out over the chests, so a Run can always be finished.
- **Details [proposed]:** the cart goes along connected rails by itself, also over bends and slopes, and can be taken past its track (rails behind it can be picked up and used again). Right-clicking it turns it around (not with rails in hand): the way out of a dead end. Rails lie at the cart start, the stations and the gate end from the beginning and can't be taken. Each station loads for its own next leg, in whatever order they are reached; none has to be visited to reach the gate. If the rail under the cart is lost, it returns like one without fuel.
- Ways are in four directions, a step of at most 1; as with vanilla rails a piece that climbs is straight and climbs to one side only. Chests never close a way, also not several together, and are at least 6 blocks apart.
- The track can't be lost: explosions spare rails, track bed and chests, track bed taken away comes back within a second, snow on it goes, and a rail that comes off lies at the checkpoint. Rails can only be laid in the Slot.
- Mobs: ordinary Triggers and spawn points, saved with the variant (optional). **[proposed]** They are Markers of the Variant; only those of the picked one are there in a Run, beside the Dungeon's own, and they fire, scale and behave as in §5 and §7. Their names are the Variant's own; a spawn point's Trigger is one of its Variant, or `start`.
- No Variants any more: the Rails area is built anew before each Run with a new village (§18). **[user, 2026-12-11]**

### Room 2: Bridge and jigsaws
- **Phase 1:** 3 **Evil Snowmen** on the far side throw from far away, and their hits knock players back so they may fall off the bridge. **[user]** Their own version, independent of Krampus; reach 45 blocks. Flat, fast throws with limited spread. The knockback is fixed, so armour can't reduce it; a raised shield blocks it. Immune to projectiles until a living Participant is in the far-side box. Always 3; health and throwing pace scale with the party. **[proposed]**
- The snowmen **[proposed]**: 40 health and 6 damage (claw 9) before the difficulty's multipliers (§5; the world difficulty counts as for other mobs), health × the table's factor. Barrages of four at 2.2 blocks per tick, leading the target's walk, going astray sideways by 0.02 per block and at most 0.5 (standard deviation); at any Participant they see, not always the nearest. One barrage every 200 / 150 / 120 / 92 / 75 / 63 ticks for 1-6 players (120 / factor, at least 60). A hit throws back about 4 blocks, always the same; no frost. Whoever is within 2.6 blocks is clawed. Nothing moves them. They appear when somebody comes within 64 blocks of one, and vanish when the Run ends or an admin clears the Room. All these numbers are config `rooms.bridge` (below). Once somebody has been in the far-side box the immunity stays off.
- Falling off the bridge: checkpoint rule. The **bounds** are a box around the bridge; whoever was in it and gets below its bottom, also after being knocked out of its side, is sent back, unless they stood on something outside it first (walked off an end). Its bottom must lie below the ground at both ends. Nothing but an attacker hurts somebody who has just fallen off. Also in phase 2 and after the Room is cleared. **[proposed]**
- **Phase 2**, when all 3 are dead: **three 4×4 jigsaws** at 3 random ones of about 15 (at least 3) locations set by the admin, whatever the party size. **[user]**
- Solving them **unlocks the 5×5 jigsaw** at its fixed location. Nothing is carried. **[user, "maybe"; replaces the three collected pieces]**
- Solving the 5×5 opens the castle gate. **[user]**
- **Swapping:** click a tile, then a tile **directly beside it (left, right, up, down; not diagonal)**. **[user]** Every arrangement can be solved. Any Participant may play; a tile selected by one can't be used by another and is released after 5 s or when they walk 8 blocks away.
- **Clicks [proposed]:** left or right, with anything in the hand. Left reaches 6 blocks; right 4.5, or 3 where there is no wall behind the tiles. Clicking a tile that isn't beside the selected one selects that instead; clicking the selected one lets it go. A held button counts once. Each Participant has their own outline colour. Falling and leaving release too.
- **Boards [proposed]:** tiles are one block, flat on the wall behind them. They appear when phase 2 starts and stay, solved, until the Run ends; an admin's `clear` removes them. The locked 5×5 hangs there dark. Solved boards can't be changed.
- **Result [user, 2026-12-28]:** a solved board shows how well it was solved, over its middle until the Run ends: a bar, its points out of 75 and the moves made and allowed, worked out as for the rank. The castle's puzzles do the same.
- **Shuffle:** Easy / Normal / Hard start at distance 12 / 16 / 20 (4×4) and 20 / 26 / 32 (5×5), where distance = the sum of all tiles' distances from home / 2, rounded up (config `rooms.jigsawShuffle`). Never starts solved. **[proposed]**
- Pictures are square PNGs, cut into tiles by a tool (`tools/jigsaw/Cut.java`) for the resource pack; chosen at random without repeats in a Run (at least three for the 4×4s and one for the 5×5). Placeholder pictures until the user has some. **[user]** Without the pack the tiles look wrong, so `resourcePack.required` should be on.

### Room 3: Maze
- **Put together anew every Run from pieces the user built [user, 2026-12-04]** (their schematic `ss2.litematic`; `tools/maze/convert.py` cuts it into templates that come with the mod, `src/main/resources/dungeons/maze/`). This replaces the maze generated block by block (tickets 24, 27).
- **Grid [user]:** 16 × 16 cells of 9 × 9 blocks, 10 apart; between them the grid's seams, doorways with candy-cane frames, also round the outside. 161 × 13 × 161 blocks. Its west half (dark oak) is the **gingerbread** section, its east half the **snow** section.
- **Pieces [user]:** per section a hall (snow has two versions, picked at random), T section, corner, dead end, cross and room (3 × 3 cells); turned as needed. Exactly **one connection** (2 cells, gingerbread end west, snow end east) joins the sections; they meet nowhere else.
- **Globe [user]:** the starter room, outside the grid, joined at its widest part (its door) to a **hall** of the grid at the starter edge. **Only one way** into the maze. Its other door is the way in: in the Snowy Valley an open doorway to the castle's hall **[user, 2026-12-11]**. It is built anew before each Run, with the tree before.
- **Exit [user]:** one of the two exits per maze, at the exit edge, its door facing out. That door (3 × 4 spruce logs) is the Room's Gate: the way to the Boss arena. **The exit matches the section its edge cell is in [user, 2026-12-04].**
- **Trees [user]:** the tree in the globe is the one before; the tree outside the globe in the schematic is the one after all ornaments are hung. They are the same tree; the after tree adds the ornaments, so its blocks other than air are placed over the before tree. They come back with the journal.
- **Details [proposed]:** every cell is reached. A random spanning tree over each section's cells, then config `loops` (0.08) of the other walls between cells open. Up to 2 rooms per section **[user, 2026-12-04]** where their doorways lead into plain cells of the section; none if they keep cutting cells off. The globe and the exit can't lead straight into each other, nor cut off a corner cell between them. The grid is placed unturned (gingerbread west); the admin sets its corner.
- **Ornaments** (Run items) are picked up by walking over them, one per cell at the place nearest its middle that can be walked to from the piece's doorways: one in the farthest dead end the party's row allows, the rest in dead ends, then anywhere, at least 20 blocks apart; closer if there is no room. Never in the globe's hall or the exit. Collected and turned in **[user]** by right-clicking the tree (its blocks, its decoration). What a holder drops by falling or leaving lies at the checkpoint, which must be in the globe.
- **Mobs spawn in the maze.** **[user]** **The maze places them itself, Krampus' minions (§15) by default [user, 2026-11-30]**: weights elf 4, snowman 3, soldier 3, caroler 2, reindeer 1. The admin may set a weighted list of minions and vanilla types instead, and a base count (default 16, scaled as in §5: 32 for 3 players on Normal). One per cell at most, where the type fits (3 × 3 × 3 free round the place for wide ones), spaced apart, at least 16 blocks' walk from the globe's hall, not in the exit. A mob appears when a living Participant comes within 24 blocks, but not within 8 blocks or in anybody's sight. Otherwise ordinary Run mobs (§7), except that they vanish when the Run ends, since the maze is rebuilt. None appear once the Room is cleared. **[proposed]** Minions in the maze have the health of §15 and the difficulty's mob damage, see 32 blocks, remember whom they saw for 8 s, aren't tied to Krampus, give no XP or loot, and come back where they appeared if their chunk unloads.
- When all ornaments are turned in, the tree **swaps** and the **exit's door** opens. **[user]** An admin's `clear` swaps the tree too.
- Nobody's sight = no line of sight from any player's eyes (wherever they look) to any part of the mob. Mobs are saved with the world like other Run mobs, so one that followed somebody away isn't lost, and go when they load after the Run.
- **Never where somebody has been [user, 2026-12-28]:** once a living Participant has been in a room (or any other piece) of the maze, no mob appears in it for the rest of the Run. Mobs that hadn't appeared there by then never do, and don't count for the rank.
- Explosions leave the grid, the globe and the door alone during a Run.

### Presents
- Spawn at random accessible spots and are turned in at the christmas tree. **[user]** Rooms 1-4: reachable spots in 1 and 4, spots marked by the admin in 2 and 3. A fixed number per room, so every Run offers the same. **[proposed]**
- Collected by touching. A shared party counter, not items; *carried* until any Participant right-clicks the tree, then *turned in*. The end of the Run records both. **[proposed]** **Rewards are not implemented yet. [user]**
- **Without a Maze there is no tree, so the Run has no presents** (none lie anywhere, nothing in the action bar, nothing recorded, no spots needed). Otherwise every Room the Run has gets its number. **[proposed]**
- **Spots [proposed]:** in Rails and Maze at least 8 blocks apart (config `rooms.presentSpacing`), closer if there is no room; in the Maze in the tunnels, not where an ornament lies. On the Bridge as many as needed are chosen at random from the marked ones. With a Maze, `open` needs as many marked spots as there are presents in the Bridge Room. Should there be too few all the same (config raised later), there are fewer and ops are told.
- **Collecting [proposed]:** a living Participant's body touching it, also in a Room that is cleared or not reached yet. Nothing happens to carried ones when whoever collected them falls or leaves. The fallen, non-Participants and spectators collect nothing.
- **Turning in [proposed]:** the same right click turns in the user's own ornaments and all of the party's presents, also once the Maze is cleared.
- **Look [proposed]:** a wrapped parcel of vanilla blocks (no resource pack needed), shown while a Participant is within 64 blocks; a Run entity.
- **Record [proposed]:** at every kind of end, after a stop or crash at the next start (Cancelled, with the count as it was). In the log, and the last one in `info`.

### Scaling by party size [proposed]
Bigger parties use the last row. Mobs scale as in §5.

| Players | chests (room 1) | snowman health | ornaments | farthest ornament (of the maze's longest way) | presents per room |
|---|---|---|---|---|---|
| 1 | 4 | ×0.6 | 4 | 50% | 4 |
| 2 | 6 | ×0.8 | 6 | 75% | 4 |
| 3 | 8 | ×1.0 | 9 | 100% | 4 |
| 4 | 10 | ×1.3 | 11 | 100% | 4 |
| 5 | 12 | ×1.6 | 13 | 100% | 4 |
| 6 | 14 | ×1.9 | 15 | 100% | 4 |

### Setup commands
`/dungeon <name> room <rails|bridge|maze> …`: each ticket lists its own. For every Room **[proposed]**: `gate pos1|pos2` (at most 32768 blocks), `checkpoint`, `remove` (the Dungeon no longer has the Room), and `clear` (clears it in the active Run: testing, or a stuck party). Variants: `room <room> slot pos1|pos2`, `room <room> variant <variant> pos1|pos2|save|remove` (at most 1000000 blocks). A Room with a Slot needs at least one saved Variant of its size. `show` draws everything.

Rails **[proposed]**: `room rails area pos1|pos2|selection` (rebuilt before each Run, at most 1000000 blocks), `room rails ground` (take the area's ground from the world again before the next Run), and markers set where they are: `room rails` `cartstart` (facing the way it should go), `station <number>` and `station <number> remove` (any number of them), `gateend` (the admin stands where the rail will lie, on the track bed) and `entrance`; `trigger <trigger> pos1|pos2`, `trigger remove <trigger>`, `mobspawn <trigger> <type> <count>` and `mobspawn remove <number|nearest>` as in §8. All but stations and mobs are required. `save` is refused if a rail can't lie at one of them, if a leg has no way over the track bed, if a Trigger that is used has no box, or if there are fewer places for chests than the biggest party needs. Config `rooms.rails`: `fuel` per difficulty, `rails` (1.3), `cartSpeed` (3), `returnSeconds` (5), `chestSpacing` (6).

Maze **[proposed]**: `room maze corner` (the admin stands on the grid's north-west corner, on the floor), `starter` (the globe joins the edge cell nearest to the admin), `exit` (the exit is in the edge cell nearest to the admin; makes its door the Gate, unless a Gate set by hand already covers it). `mob add <type> [weight]` (1-1000; refused if it fits nowhere; minions are `dungeons:evil_elf`, ...; the first one replaces the default list), `mob remove <type>`, `mobcount <0-200>`. Corner, starter and exit are required, the checkpoint must be in the globe and the Gate must cover the door. Grid and globe can't overlap a Slot or what another Dungeon builds. Config `rooms.maze`: `loops` (0.08), `ornamentSpacing` (20), `mobSpacing` (10), `mobStarterWalk` (16), `mobRange` (24), `mobHidden` (8).

Bridge **[proposed]**: `room bridge snowman <1-3>`, `farside pos1|pos2`, `bounds pos1|pos2`; all are required, with the Gate and the checkpoint (on the near side). `jigsaw add` and `jigsaw remove <number>` (at least 3 locations), `final` (the 5×5), also required: the admin stands with their back to the wall, at the bottom middle of the board, and looks where it should face. Boards can't overlap. `present add`, `present remove <number>` (not in a board). Config `rooms.bridge`: `health` (40), `damage` (6), `clawDamage` (× 1.5), `clawReach` (3), `clawFrom` (2.6), `knockback` (0.7), `knockbackUp` (0.3), `hitboxScale` (1.2), `reach` (45), `aimHeight` (1), `throwSpeed` (2.2), `gravity` (0.012), `spread` (0.02), `mostSpread` (0.5), `barrageTicks` (120), `shortestBarrageTicks` (60), `wakeDistance` (64).


---

## 17. Selector tool

Added 2026-11-30 from the user's request. **[user]**: an apple; left-click and right-click on blocks set pos1 and pos2; the size is shown like `13 × 14 × 2`, and the box with particles. The rest is **[proposed]**.

- `/dungeon selector` (op level 2) gives the tool: an apple that can't be eaten. **Left-click a block = pos1, right-click = pos2**, also a block up to 64 away that is looked at. **Sneak + right-click = pos2 where the admin is**, also in mid-air. Clicks with it do nothing else. For everybody else it does nothing.
- Each new position is confirmed in chat with the size, `pos2 set at 12 77 1 · 13 × 14 × 2 (364 blocks)`. While the tool is held, the action bar shows the size, and only that admin sees the box and its two corners (pink).
- `/dungeon selector pos1|pos2` (where the admin is), `expand up|down|north|south|east|west <blocks>` (negative: smaller), `clear`. The selection isn't saved and goes at logout.
- **Every setup command with `pos1|pos2` also takes `selection`**, which sets both at once: `queue`, `trigger <trigger>`, `room <room> gate|slot`, `variant <variant>` and its `trigger <trigger>`, `course`, `finish`, `checkpoint <number>`, `room bridge farside|bounds`.
- Setting a Variant's box says at once if its size differs from the Slot's.

---

## 18. The Snowy Valley dimension

Added 2026-12-11 from the user's design and map. **[user]** unless marked.

- The Dungeon is played in its **own dimension**, `dungeons:snowy_valley` (data pack in the mod, vanilla overworld type, snowy superflat where nothing was built). The user's **Snowy Valley map** comes with the mod and is unpacked into the world once, at the first start; after that the world's copy is used. Players are teleported there at Run start and back to the Exit Point at the end.
- `/dungeon <name> valley` sets up everything there: Start Point, Rails room, Maze room, arena, Boss Trigger and Boss point. Queue Zone, board and Exit Point stay where the admin put them. A Bridge Room is taken away (it has no place on the way). Refused if it would overlap another Dungeon's build. **[proposed]**
- **The way through:** the blank snow field before the ice wall holds the **village**; the cart starts there (−3 77 −12, facing north; one station at the foot of the slope **[proposed]**) and goes up the slope to the wall's **gate of plain ice**, which it blows up (Rails Gate: a Gate with plain ice in it loses only its plain ice, not the frame). Then the path over the frozen lake to the **castle**, its **hall**, and at the hall's end the **globe**, whose far door is an **open doorway** into the hall. Through the **maze** (unchanged pieces) to its exit, which opens into the **arena's entrance porch**.
- **Village** (reworked 2026-12-11 **[user]**: less boring, with paths): built anew before every Run in the Rails area (−46 74 −74 to 36 100 −4), from the user's pieces in `maze+village+arena_final.litematic` (labelled by signs; `tools/village/convert.py`). A winding main street from the cart start to the station at the foot of the slope, with a square and the well in it; two side streets, one to each side, each ending at a **fuel station** of its own, so the cart's way zigzags (stations change every Run). Every house faces a street with a path to its door; 4–7 other pieces near the houses; lamp posts along the streets. Streets are paved with full blocks (coarse dirt, gravel, packed mud, cobblestone, snow), so rails can lie on them. Pieces stay apart and away from the stops; a village that leaves the cart no way through its stations to the gate is planned again. The area's ground is saved from the world the first time and every build starts from it. **[proposed details]**
- **Harder Rails [user, 2026-12-11]:** each stop loads only fuel for the shortest way to the next stop × 1.15 / 1.1 / 1.05 (Easy / Normal / Hard; config `rooms.rails.fuel`), so the cart has to pass the stations in order. The rails lie in the village's own trapped chests and barrels and in hidden chests, far apart (at least 10 blocks, config `chestSpacing`); not every chest or barrel has rails.
- **Cart back to the start [user, 2026-12-11]:** when the cart runs out of fuel (it still goes back to its last station after 5 s), comes off the rails or stands at the end of them away from a station, the living Participants get a clickable chat line `[Send the cart back to the start]` (at most every 20 s). It runs `/dungeoncart reset` (any player; only for a living Participant of a Run whose cart is still on its way): the cart stands at its start with the start's fuel; laid rails stay.
- **Maze edges [user, 2026-12-11]:** the globe and the exit are in different sections, one gingerbread, one snow (a rule for every maze; `info` lists it as missing otherwise). In the valley the globe joins cell 7 of the south edge (gingerbread), the exit is cell 8 of the north edge (snow).
- **Arena [user, 2026-12-11]:** cut from the map, where the user built it with its floor design (`tools/arena/convert.py <map region folder>`), plus one row of planks under the porch's arch so it meets the maze's doorway. Built anew before each Run with the maze (`room maze arena on|off`), turned so its porch meets the exit. The porch's corridor stays closed towards the ring (barriers).
- **Cut scene [user, 2026-12-11]:** once every living, online Participant is in the porch and its corridor, all of them watch through one camera (as spectators, not counted as fallen): from above the porch down to the ring and round its middle while Krampus appears there (the `arena` Trigger fires; lightning, smoke, sound; title `Krampus` / `has come for you`), 10 s. Then they stand side by side in the ring, looking at him, in Adventure mode. Whoever comes to the porch later, or comes back after leaving during the scene, is put in the ring at once. While watching they fire no Triggers. **[proposed details]**
- The maze and the arena stand north of the castle mountain, outside the map, about 25 blocks above the snowy plain. **[proposed]**
- **The dimension's weather and time [user, 2026-12-11]:** always midnight (its own dimension type `dungeons:snowy_valley` with a clock of its own, `dungeons:snowy_valley`, carrying copies of the overworld's day and moon timelines, stopped at 18000 at every server start); the sky is always clear there (user, 2026-12-12: no snow falling; players there are told it is clear whatever the overworld's weather, again every 2 s); no mob spawns by itself (only the mod's); water doesn't freeze and snow doesn't settle (no precipitation ticks there).
- **The user's map edits [user, 2026-12-11]:** the ice wall (plain ice only in the gate) and their doorway at the end of the castle's hall are in the bundled map (`tools/valley/patch_map.py` copies edits block by block from a world into it). The globe keeps whatever stands on its hall side, but for its doorway.
- **Bigger village, harder Rails [user, 2026-12-11, third round]:** the Rails area now reaches south to the lake (−46 66 −74 to 36 100 34); the cart starts at its south end (−3 73 30). Every Run: a main street with 2–4 bends, five side streets with a fuel station at each end (in other places every Run), up to two lanes, ten houses (each of the user's at least once, at most three of one), eight other pieces, fourteen lamp posts; pieces may stand on ground one block uneven (foundations of snow under them). Fuel per leg is the shortest way × 1.08 / 1.04 / 1.0. About six rails lie in each chest or barrel, so the rails are spread over many of them (at least 8 apart, closer if need be). When the area is moved or resized, the old area's saved ground is put back before the new one is taken. **[proposed numbers]**
- **Music [user, 2026-12-11]:** note block carols (public-domain tunes, the mod's own arrangements, `/dungeons/music/*.txt`), each Participant hearing the one for where they are, in a loop, as Jukebox/Note Blocks sounds: the village ("Jingle Bells"), the path and the castle ("God Rest Ye Merry Gentlemen", E minor march), the maze ("We Three Kings", with an echo and a ticking clock) and Krampus (from the cut scene on, and in the arena: "Carol of the Bells").

## 19. Changes of 2026-12-12 [user]
- **Difficulties** are now **Easy / Normal / Hard** (were Normal / Medium / Hard; same numbers, in the same order). Old config keys `normal`/`medium` are read as `easy`/`normal`.
- **Ornaments** given up by falling (or leaving) inside the maze lie in the **middle of the maze room or piece** the player was in, not at the checkpoint. Elsewhere they go to the checkpoint as before.
- **Rail Pickaxe:** at Run start every Participant gets an unbreakable wooden pickaxe that breaks only rails (rails themselves no longer break rails, and sneak + right-click no longer picks a rail up: only the pickaxe). Falling keeps it. When Room 1 is cleared, every Run rail and pickaxe goes: from inventories, from the ground and from the village's chests and barrels. The track that was laid stays until the Run ends.
- **Going in together:** the first time the party goes through the blown ice gate onto the bridge, and from the castle hall into the globe with the Christmas tree, every living, online Participant has to stand at the entrance. Until then an invisible barrier wall with red particles closes the doorway [user, 2026-12-21]; anyone who still gets past is put back. Those waiting see `Waiting for other players (1/3)` in the action bar. When everyone is there, chat says `Everybody is here - on to the bridge!` and that entrance stays open for the rest of the Run. Coordinates are in `ValleyLayout` (`ICE_GATE_ENTRANCE`, `GLOBE_ENTRANCE`).
- **Presents in the Snowy Valley:** 10 in all: 4 in the village, 3 in the castle basin past the bridge (anywhere you can walk to from just past the ice gate, inside `ValleyLayout.CASTLE_AREA`) and 3 in the maze. The 4/3/3 split is a proposal. Other Dungeons still use the per-party `presents` per Room from the config.
- **Ornaments are bigger** lying on the ground: about 3× the Blockbench size (model `display.ground` scale 1.0, set by `tools/ornaments/convert.py`).
- **Basements:** empty space inside a village piece that has the piece's own blocks below and above it (the `small_wood` houses' basement) stays empty. The map's snow ground is no longer put there.

## 20. Rank at the end of a Run [user, 2026-12-12]
When a Run ends (Victory, Time's up or Defeated; not Cancelled) every online Participant gets one chat line: `Winter · Rank S+ · 312 points [Details]`. Clicking `[Details]` runs `/dungeonrank` (any player; shows their latest rank, kept until restart). That command shows the breakdown between two divider lines: a 10-piece bar (green ≥ 80%, yellow ≥ 50%, red below) with the points for each category, Rails and Jigsaws indented under Puzzles, then Subtotal × Difficulty, Presents and Total. Hovering any line explains how its points came about and lists each player: kills (plus "other causes"), deaths, rails mined, jigsaw swaps, presents found. Rules in `core/score/RunScore`, counting in `core/score/RunTally` and `mc/run/RunScores`.

| Rank | D | C | B | A | S | S+ |
|---|---|---|---|---|---|---|
| Score | 0–99 | 100–159 | 160–229 | 230–269.4 | 269.5–299 | ≥ 300 |

- **Time, 0–75:** 75 with half the time limit or more left, less in proportion below (25% left = 37.5). Only a Victory has time left; otherwise 0.
- **Mobs, 0–50:** 50 × killed / Run mobs. The Run's mobs are the maze's whole plan (counted at Run start, also those nobody came near, less those that can't appear any more because somebody has been there), the castle's 2 arbalists and Frost Golem (from Run start), and spawn points' mobs once they spawn. The Boss and what he summons don't count. Any death of a counted mob counts as killed. [proposed]
- **Deaths, 0–100:** 100 × 0.8^(deaths ÷ Participants), so one death each leaves 80 for any party size. Solo: 100, 80, 64... **[user, 2026-12-26]**
- **Puzzles, 0–75:** the average of rails and jigsaws (each 0–75), or the one the Dungeon has (75 if neither).
  - Rails: 75 − 3 per rail broken with the Rail Pickaxe, at least 0; 0 if Room 1 wasn't done. [proposed: 0 when not done]
  - Jigsaws: the average of the Run's puzzles. A puzzle's fewest swaps are worked out exactly from how it lay at the start (`core/jigsaw/JigsawSolver`, off the server thread). Allowed = fewest + 15%, rounded up. Each move over that takes off (extra / allowed) of the puzzle's share, so twice the allowed moves is 0. An unsolved puzzle is 0, and jigsaws that never appeared are 0. All players' swaps count together. [proposed: the share formula]
- **Total:** (time + mobs + deaths + puzzles) × Easy 0.8 / Normal 1.0 / Hard 1.2, then **+3 per present turned in** at the tree (carried ones don't count) [proposed], then **−5 every time the cart is sent back to its start** (`/dungeoncart reset`, the chat button) [user]. Never below 0. Rounded to one decimal; the rank is read from that.
- **Cursed Caroler** sounds: ambient note-block chime, hurt note-block bit, death bell (were zombie-villager sounds) [user, 2026-12-12].
- **Arbalists** (§18 castle guards) hit harder: base damage 10 (was 8): bolt 10, charged shot 16, bash 8, then × the Difficulty's mob damage. [user asked for a buff; the amount is proposed]

## 21. Loot ceremony after the Boss [user, 2026-12-13]
In the Snowy Valley the party isn't sent out when Krampus dies. Rules in `core/loot/LootTurns`, the rest in `mc/loot/LootCeremony`, places in `ValleyLayout` (`LOOT_CHESTS`, `LOOT_CHOOSER`, `LOOT_CAMERA`).

- **Start:** the Victory title and sound come at his death; the Run's time stands and the Run can't be lost any more. 6 s later five chests appear in the arena (8, 10, 12, 14 and 16 88 -502, fronts south). They are only there for the ceremony. Fallen Participants come back to life and get a turn too.
- **Turns [user]:** one Participant at a time chooses 2 of the 5 chests. All others watch from above (12 91 -497) as spectators, through a camera they can't leave; it sways a little [proposed]. Order: random [proposed]. Every turn has five new chests.
- **Rank first [user]:** the party's rank is worked out at Krampus' death and shown before the first turn: the chat line of section 20, and `Your rank: A · 245 points` in the action bar. It isn't shown again at the end.
- **Choosing:** the action bar (no title [user]) says `Choose 2 chests: right-click the ones you want to keep · 0:54`, then `Choose 1 more: …`; the others see `Alex is choosing their rewards`. A spark circles the first one; a choice can't be taken back [proposed]. Nothing opens before both are chosen. Whoever chooses stands in front of them in Adventure mode, takes no damage and can't go further than 5 blocks. After 1 min [user] the missing ones are chosen at random [proposed].
- **Opening [user]:** a 3 s build-up (the lid jumps ever faster, rising notes, circling sparks); both chosen chests open together and the items float out with their names over them, glowing gold. They go straight into the player's inventory, and chat tells everybody. **2 s later the other three open** and show what it could have been. After 4 s they close and it is the next one's turn.
- **Copper chest opening [user, 2026-12-16; look proposed]:** while building up a chosen copper chest crackles with ever more electric sparks; when it opens a harmless lightning bolt strikes it (no fire, no damage) with a shower of sparks, wax and scrape particles and the copper chest's own sound. Unchosen copper chests open with the copper sound and a few sparks.
- **Mythic reward [user, 2026-12-16; look proposed]:** when a chosen chest holds a custom item, everybody gets the title `✦ MYTHIC ✦` / `Alex found Evil Elf Scythe`; the item glows purple, is bigger and floats higher; totem, portal and reverse-portal particles burst out with the challenge-complete, beacon and totem sounds, and for 4 s a column of light rises over the chest inside a slowly widening ring.
- **Custom items [user]:** the highest tier, above the top skins: the four items of section 23, only for rank S (7% per chest) and S+ (15% per chest), all four equally likely (`core/loot/MythicLoot`). Every chest rolls for this first, also without METAcraft Skins.
- **Skins by rank [user]:** each other chest rolls for a winter skin of METAcraft Skins, given as its Skin Token (what floats out of the chest is the skin itself, with its name); the better the party's rank, the likelier and the rarer (`core/loot/SkinLoot`). No limit per day. Without that mod, or if it lacks the skins, a chest holds normal loot.

| Rank | Skin | of those: common / rare / top |
|---|---|---|
| D | 10% | 90 / 10 / 0 |
| C | 25% | 80 / 18 / 2 |
| B | 45% | 70 / 25 / 5 |
| A | 65% | 67 / 25 / 8 |
| S | 80% | 27 / 53 / 20 |
| S+ | 95% | 9 / 58 / 33 |

- **Copper chests [user, 2026-12-16; was the lucky chest of 2026-12-13]:** the boosted chests are copper chests, so everybody sees them. How many a turn has comes from the presents the party turned in (`core/loot/CopperChests`, rolled anew each turn): chance = 1.2 × (max(0, min(10, presents) − 1.5) / 8.5)^1.8, rounded to 4 decimals. Its whole part is certain, the rest is the chance of one more; never more than 3. So 0–1 presents give none, 5 give 24%, 9 give 96%, 10 give 1 certain and 20% of a second. Which chests are copper is random. When the curve gives the party any chance, Santa says so at the start. Their better odds within the rank: custom items S 9%, S+ 19%. Skins:

| Rank | Skin | of those: common / rare / top |
|---|---|---|
| D | 13% | 87 / 13 / 0 |
| C | 30% | 75 / 22 / 3 |
| B | 52% | 65 / 29 / 6 |
| A | 72% | 61 / 29 / 10 |
| S | 86% | 21 / 54 / 25 |
| S+ | 98% | 6 / 53 / 41 |

- **Normal loot [user]:** `dungeons:loot_ceremony` (`src/main/resources/data/dungeons/loot_table/loot_ceremony.json`; a data pack can replace it), rolled once per chest without a skin. A chest holds the first item the roll gives. The weights are placeholders [proposed].
- **Full inventory:** what doesn't fit lies at the Exit Point afterwards; only its owner can pick it up and it doesn't despawn.
- **Leaving:** whoever leaves before their chests are open gets another turn if they are back before the others are through. Who isn't back by the end gets nothing.
- **End:** after the last turn the Run ends as a Victory: everybody goes to the Exit Point. `/dungeon <name> stop` still cancels it.
- Sounds in the config: `lootTurn`, `lootBuildUp`, `lootOpened`, `lootOthers`. The music is off meanwhile.

## 22. Changes of 2026-12-13 [user]
- **Santa's plea in the queue** starts with 10 s of the countdown left, not when somebody comes into the zone (still at most every 5 minutes per player).
- **Roof over the maze:** one layer of black concrete over the whole grid, 4 blocks above its highest blocks (y 108), built with the maze before each Run. Only in the Snowy Valley.
- **Credits** in chat after a Victory in the Snowy Valley, at the exit: `Thank you for playing!` / `Design by ImAlno` / `Map builders Marqsande & TheFlyingDog42`.
- **Spectating a living player:** the fallen player's action bar also shows that player's health: `Spectating Sam · ❤ 14/20 · respawn in 0:25 · 5:10 left` (absorption as `+4`).

## 23. Custom items [user, 2026-12-13]
Polymer items (`mc/item/DungeonItems`), from `/give` or the METAcraft creative tab; no recipe. They are the highest tier of the loot ceremony (section 21). Models by the user, in `assets/dungeons/*/item/tools`. Rules in `core/item/ToolAbility` and `core/item/SnowballLauncher`.

| Item | Like | Right-click | Lasts | Cooldown after it |
|---|---|---|---|---|
| `dungeons:elf_scythe` | netherite sword | invisibility and Strength II, no particles | 10 s | 2 min |
| `dungeons:santas_elf_pickaxe` | netherite pickaxe with Efficiency V, Unbreaking III | instantly mines all that Efficiency V + Haste II would, and deepslate (block tag `dungeons:santas_elf_pickaxe_instant`; not its ores) | 1 min | 5 min |
| `dungeons:santas_elf_axe` | netherite axe | mining one log fells the tree | 1 min | 5 min |

- **Powers belong to the player:** a second tool has the same cooldown; logging out or dying doesn't shorten it. The time left is in the action bar while the tool is held (not during a Run, where the timer is).
- **A tree** is up to 256 touching logs of one kind with naturally grown leaves (or wart blocks) beside them [proposed]. Every log counts as mined by the player: protection, drops and durability.
- **Names and tooltips** [user]: bold; scythe dark green "Evil Elf Scythe", pickaxe and axe red "Santa's Elf's …", launcher light gray. Tooltips look like metacraft-skins' tokens: powers in blue, a blank line, the controls in gray.
- **Snowball launcher** (`dungeons:snowball_launcher`) [numbers proposed]: 16 snowballs, shown as the bar on the item. Sneak + right-click switches between **single shot** (fast and precise, every 0.6 s) and **rapid fire** (4 in a row, less precise). Empty, it reloads in 8 s; unused for 3 s, it refills 1 per second. A click up to 0.2 s too early still counts. Clients draw the shoot animation at 20 frames per second at most, so its frames move the whole gun only a little.
- **Damage [user, 2026-12-14]:** 1.5 hearts per snowball before armour, every one of a burst too.
- **Freezing:** whoever its snowballs hit is fully frozen for 2.5 s, more per further hit, then thaws. Leather armour protects; players only where they may hurt each other.
- The scythe, axe and launcher are Allowed Items; the pickaxe isn't.

## 24. Changes of 2026-12-22 [user]

- **Krampus waits for everybody:** the `arena` Trigger only reaches the ring (22 blocks round the middle, was 30, which reached the porch corridor). While the party gathers, no player fires the Boss's Trigger; only the cut scene does.
- **Porch walls:** the arena porch's outer row has side walls, so nobody can step off beside the opened maze door.
- **Statistics board:** `/dungeon <name> statsboard [remove]` puts floating text at the admin's feet, facing them. A left or right click on it switches, for everybody, between the all-time statistics (Victories, lost Runs, Victories per rank) and the Top 10 Victories (Difficulty, score and rank, time, the party's heads), ranked by harder Difficulty, then higher score, then less time. All players together; cancelled Runs don't count. Saved in `data/dungeons/stats.dat`.

## 25. Spectating a Run, tab list [user, 2026-12-22]

- **Toggle [user]:** slot 22 of the Difficulty Board's menu turns spectating on or off for the next Run. On by default, and on again after every Run. It doesn't restart the countdown.
- **Spectating:** while a Run is active, right-clicking the Difficulty Board puts any player into a living Participant's view, as for the fallen (§4). Left click: next Participant. Sneak: back to where they stood, in their old game mode. The same happens when the Run ends, and on the next login after logging out or a server stop. The camera is always locked, whatever `spectatorMode` says. During a cut scene or the loot ceremony they see what their target sees.
- Spectators are never Participants: no Triggers, score, loot or cooldown. They do get the music, the sounds and the boss bar.
- **Tab list [user]:** Participants show as `Sam ❄ 5:10` (time left, red in the last minute; only the snowflake once the Run is won), fallen ones too. Spectators don't.
