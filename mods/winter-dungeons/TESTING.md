# Manual test script (in game)

This script plays through every behaviour in [SPEC.md](SPEC.md) §2–§9, grouped by the §12 list. Words like
Dungeon, Run, Participant and Trigger mean what [GLOSSARY.md](GLOSSARY.md) says.

- **Pass 1:** local offline dedicated server + two dev clients (Setup below, then sections A–L and N–U).
- **Pass 2:** a copy of the real server's world, played by the server owner and a friend (section M).

Tick ☐ → ☑ as you go. For a failure, write what you saw next to the check, then file a new ticket in
`.scratch/dungeon-mod/issues/` (next free number, e.g. `12-<short-name>.md`).

Players in this script: **Alex** (op, admin) and **Sam** (second player). Checks marked **(3P)** need a
third player. If you only have two, write "not tested". Commands can also be typed in the **server console**
without the leading `/`. The console counts as a third admin who is never in the zone.

Message texts in `code` are exact (SPEC §9). `A:` = action bar, `T:` = title / subtitle, `C:` = chat.

---

## Setup

### 1. Start the server

```
.\gradlew.bat mods:winter-dungeons:runServer
```

- This is a real dedicated server in `run/`: offline mode, port **25565**, world `run/world`, difficulty Easy.
- Wait for `Done (...)! For help, type "help"`. Also look for `(dungeons) Loaded N Dungeon(s)` in the log.
- The console is forwarded, so you can type commands into that window. `stop` shuts the server down cleanly.
- The server stops ticking after 60 s with nobody online (`pause-when-empty-seconds` in
  `run/server.properties`). This only matters if everyone logs out during a timed check. If it gets in the
  way, set it to `-1` and set it back afterwards.
- Op the admin in the console: `op Alex`. Op Sam as well unless a check says otherwise (`deop Sam` / `op Sam`).

### 2. Start two dev clients

Open two more terminals in the project folder:

```
.\gradlew.bat mods:winter-dungeons:runClient --args="--username Alex"
.\gradlew.bat mods:winter-dungeons:runClient --args="--username Sam"
```

Then in each client: Multiplayer → Direct Connection → `localhost`.

- The dev clients share the `run/` folder with the server. That is harmless (options and logs).
- The dev clients load the mod too, because it is `"environment": "*"`. Real players use vanilla clients.
  If Gradle won't start a second instance (lock timeout), use vanilla 26.3 clients from the normal launcher
  instead. Nothing needs to be installed on the client.
- **Spectator lock:** the deep test (sneak, portals, flicker, reconnect…) is in
  [spike/TEST-PROCEDURE.md](spike/TEST-PROCEDURE.md). Section H below only checks it inside a real Run.
- `spectatorMode` lives in `run/config/dungeons.json`: `"spectatorMode": "lock"` (the default when the key is
  missing, and the file doesn't contain it yet) or `"fallback"`. Add or change the key, then run
  `/dungeon reload`. No rebuild is needed.

### 3. Build the test Dungeon "Winter"

Build in Creative (any blocks will do). Rough layout:

```
 LOBBY                                       DUNGEON (walled, roofed, lit)
 +-----------+
 | Queue Zone|  L = lectern (inside the zone, at its edge)     S -> [ hall box ] -> door -> [ throne box ]
 |  5x5   L  |  X = Exit Point, ~10 blocks OUTSIDE the zone     Start   spawn pts           Boss point
 +-----------+       X                     a wooden door from the dungeon back to the lobby
```

- Keep the Exit Point **outside** the Queue Zone, otherwise players re-queue as soon as they come out.
- Wall the Dungeon in so mobs can't wander off. Put a wooden **door** between it and the lobby (Adventure
  players can open doors), so a Participant can walk back to the lectern for check H5.
- Kit for both players (all Allowed Items): iron armour, diamond sword, bow + arrows, bread, a shield.

Commands, in order. Stand in the right spot for each. Every command confirms in chat with
`[Dungeons] Winter: …`:

| # | Where you stand | Command | Expected confirmation (coordinates will differ) |
|---|---|---|---|
| 1 | anywhere | `/dungeon create Winter` | `[Dungeons] Winter: created (closed)` |
| 2 | Queue Zone floor, one corner | `/dungeon Winter queue pos1` | `… Queue Zone pos1 set at x y z` |
| 3 | opposite corner, 2 blocks up | `/dungeon Winter queue pos2` | `… Queue Zone pos2 set at …` |
| 4 | inside the zone, at its edge (step off afterwards) | `/dungeon Winter board` | `… Difficulty Board placed at …`. A lectern appears, facing you |
| 5 | Dungeon entrance, **facing into the corridor** | `/dungeon Winter setstart` | `… Start Point set at …` |
| 6 | lobby, ~10 blocks from the zone, facing it | `/dungeon Winter setexit` | `… Exit Point set at …` |
| 7 | hall, one floor corner | `/dungeon Winter trigger hall pos1` | `… Trigger hall pos1 set at …` |
| 8 | hall, opposite corner, 3 blocks up | `/dungeon Winter trigger hall pos2` | `… Trigger hall pos2 set at …` |
| 9 | a few blocks past the hall box | `/dungeon Winter mobspawn hall minecraft:zombie 2` | `… Spawn point #1 (Zombie × 2, Trigger hall) set at …` |
| 10 | another spot past the hall box | `/dungeon Winter mobspawn hall minecraft:skeleton 1` | `… Spawn point #2 (Skeleton × 1, Trigger hall) …` |
| 11 | throne room, one floor corner | `/dungeon Winter trigger throne pos1` | `… Trigger throne pos1 set at …` |
| 12 | throne room, opposite corner, 3 up | `/dungeon Winter trigger throne pos2` | `… Trigger throne pos2 set at …` |
| 13 | back of the throne room | `/dungeon Winter bossspawn throne` | `… Boss point (Trigger throne) set at …` |
| 14 | anywhere | `/dungeon Winter settime 1` | `… Base time set to 1 min` (quick time-outs) |
| 15 | anywhere | `/dungeon Winter open` | `… opened` |

Then check `/dungeon Winter info`: Status `open`, Missing `none`, all points with coordinates, Triggers `hall`
(#1 Zombie × 2, #2 Skeleton × 1) and `throne`.

**Time limits with `settime 1`:** Easy `1:00`, Normal `0:51`, Hard `0:42`. With `settime 15` (the default):
`15:00` on every difficulty. A `settime` change only applies from the next Run. Use
`settime 3` for checks where you need to fight (Victory).

**Hygiene between Runs:** leftover Run mobs stay in the world on purpose. Before checks that count mobs,
clear them with `/kill @e[tag=dungeons.run_mob]`. Useful commands:
- Count: `/execute if entity @e[type=minecraft:zombie,tag=dungeons.run_mob]` prints `Test passed, count: N`.
- Health: `/attribute @e[type=minecraft:zombie,tag=dungeons.run_mob,limit=1,sort=nearest] minecraft:max_health get`.
- A quick "fall" for a Participant: `/kill Sam`. The mod catches `/kill` like any killing blow.

---

## A. Open/close, completeness and admin commands

**A1 ☐ Incomplete Dungeon can't be opened**
Steps: `/dungeon create Spring`, then `/dungeon Spring open`.
Expected: red `[Dungeons] Spring is missing: Queue Zone, Start Point, Exit Point, Difficulty Board, Boss point`.
`/dungeon Spring info` shows Status `closed` and the same Missing list.

**A2 ☐ A used Trigger without a box counts as missing**
Steps: in Spring, `/dungeon Spring mobspawn cellar minecraft:zombie 1`.
Expected: the confirmation ends with ` - Trigger cellar still needs pos1 and pos2`. `open` now also lists
`Trigger cellar`. Clean up with `/dungeon Spring delete` → `[Dungeons] Spring: deleted`.

**A3 ☐ Points store position and facing**
Steps: during setup (Setup step 3), note the coordinates in each confirmation. Compare them with F3 and `info`.
Expected: the coordinates match where you stood. In check G2, players arrive at Start facing the corridor and
at Exit facing the zone.

**A4 ☐ Name rules**
Steps: `/dungeon create list`, `/dungeon create Winter`, `/dungeon create bad.name`.
Expected: `'list' is a reserved name`, `Winter already exists` and
`Dungeon names may only use letters, digits, _ and - (max 32)`, all red.

**A5 ☐ Tab completion**
Steps: type `/dungeon ` and press Tab. Then try `/dungeon Winter trigger `, `/dungeon Winter mobspawn hall `,
`/dungeon Winter mobspawn remove ` and `/dungeon Winter bossspawn `.
Expected: Dungeon names (case-insensitive: `winter` works too), Trigger names, vanilla mob types (only mobs,
no items or non-mob entities) and spawn-point numbers are suggested.

**A6 ☐ Non-op can't see or use `/dungeon`**
Steps: `deop Sam`. Sam types `/dungeon` and presses Tab.
Expected: no completion and the command is unknown/refused. Run `op Sam` afterwards.

**A7 ☐ `list`, `close`, `trigger remove`, `mobspawn remove nearest`**
Steps: `/dungeon list`. `/dungeon Winter trigger remove hall`. Stand next to spawn point #2 and run
`/dungeon Winter mobspawn remove nearest`, then add it back the same way as in setup. Run
`/dungeon Winter close`, then `open` again.
Expected: `list` shows `Winter` as open (later: running / closed). `trigger remove hall` is refused because
spawn points use it. `remove nearest` gives `Spawn point #2 (Skeleton × 1) removed from …`. `close` gives
`[Dungeons] Winter: closed`.

**A8 ☐ `close` during a Run lets it finish**
Steps: start a Run (C1). During it, run `/dungeon Winter close` from the console.
Expected: `[Dungeons] Winter: closed (the active Run will finish)`. The Run continues to its end. Afterwards
the zone shows `A: Winter is closed`. Run `open` again.

**A9 ☐ `delete` refused while running, removes the lectern otherwise**
Steps: during a Run, `/dungeon Winter delete`. (Optional, at the very end of the session: delete for real and
rebuild, or try it on a scratch Dungeon with its own `board`.)
Expected: refused, `Winter has an active Run - wait for it to end`. A real delete prints
`[Dungeons] <name>: deleted` and the lectern block is gone.

**A10 ☐ Setup survives a restart**
Steps: `stop` the server, start it again, `/dungeon Winter info`.
Expected: the log shows `(dungeons) Loaded 1 Dungeon(s)` and info is unchanged (still open). The file is
`run/world/dungeons/Winter.json`.

**A11 ☐ Singleplayer loads the mod**
Steps: in a dev client, create a singleplayer world with cheats on. Run `/dungeon create Test` and `/dungeon list`.
Expected: the commands work and there are no errors in the client log.

---

## B. Difficulty Board (lectern) menu and messages

**B1 ☐ `board` again moves the lectern**
Steps: stand one block further along the zone edge and run `/dungeon Winter board`.
Expected: `… Difficulty Board moved to …`. The old lectern is gone and the new one is there.

**B2 ☐ Menu layout from inside the zone**
Steps: Sam stands in the zone (Survival) and right-clicks the lectern.
Expected: a 3-row chest menu titled `Choose Difficulty – Winter` (no book view). Slot 11 Lime Wool **Easy**,
13 Yellow Wool **Normal**, 15 Red Wool **Hard**, slot 26 (bottom right) a **Book**, grey glass panes
everywhere else. Normal has the enchantment glint and `✔ Selected`. Nothing is in italics.

**B3 ☐ Tooltips**
Steps: hover each wool and the book.
Expected: wool shows the name in its colour (green/yellow/red), mob health, damage and count multipliers
(Normal ×1.5 / ×1.25 / ×1.5, Hard ×2 / ×1.5 / ×2) with "+50% per extra player", the time limit for that
difficulty (with `settime 1`: 1:00 / 0:51 / 0:42), and `Click to select (restarts the countdown)` or
`Currently selected`. The book shows the Dungeon name, the current difficulty, players in the zone (count,
max, names) and `Only armour, weapons and food may be brought in.`

**B4 ☐ Nothing can be taken out**
Steps: try left-click, right-click, shift-click, number keys 1–9 over a slot, the offhand key (F), dragging,
double-click, Q and Ctrl+Q on wool, panes and book.
Expected: nothing ends up in your inventory, on the cursor or on the ground. Afterwards, the inventory looks
exactly as before.

**B5 ☐ Changing the difficulty**
Steps: Alex and Sam both stand in the zone, Sam has the menu open. During the countdown, Alex clicks Red Wool.
Expected: both see `A: Alex set difficulty to Hard – countdown restarted` for about 3 s. The countdown goes
back to 15 (`Winter (Hard) – starting in 15s · 2 players`). Sam's open menu updates: Hard now has the glint
and `✔ Selected`. Clicking the already-selected wool doesn't restart anything.

**B6 ☐ Refusals (no book view in any case)**
Steps: (a) right-click the lectern from outside the zone. (b) while a Run is active (C1 with Alex alone),
Sam right-clicks from inside the zone. (c) after `/dungeon Winter close`, right-click from inside the zone.
Expected: (a) `A: Stand in the Queue Zone to choose a difficulty`, (b) `A: Winter in progress – choose difficulty when it ends`,
(c) `A: Winter is closed`. Reopen afterwards.

**B7 ☐ Lectern break protection (non-op)**
Steps: `deop Sam`, Sam in Survival tries to break the lectern. Also try it while Sam holds a book or a book &
quill, and right-click it with the book.
Expected: the block stays. Sam sees `A: Winter's Difficulty Board`. Right-clicking with a book opens the menu
or a refusal, and never puts a book on the lectern. `op Sam` afterwards.

**B8 ☐ Hard Run look, then back to Normal**
Steps: choose Hard and let a Run start. Let it time out.
Expected: `T: Winter` / `Hard · 0:42` with "Hard" in red. The timer reads `Winter · Hard · 0:4x left` with Hard
in red. After the Run, the menu shows Normal selected again. (Once, with `settime 15`: the subtitle reads
`Hard · 15:00`. End it with `/dungeon Winter stop`, then set `settime 1` again.)

---

## C. Countdown: start, reset, difficulty change, item block

**C1 ☐ Countdown and start (1 player)**
Steps: Alex (Survival, Allowed Items only) walks into the zone and waits.
Expected: `A: Winter (Normal) – starting in 15s · 1 player`, counting down. For the last 5 s the text is
`A: Winter – starting in 5` … `1`, with a click sound each second. At 0: Alex is teleported to the Start
Point facing the corridor, is in **Adventure**, and sees `T: Winter` / `Normal · 1:00`.

**C2 ☐ Two players, one leaves**
Steps: Alex and Sam enter. At ~15 s, Sam steps out.
Expected: `… · 2 players`, then `… · 1 player`, and the countdown **keeps going** (no reset). At 0 only Alex
is teleported.

**C3 ☐ Empty zone resets**
Steps: Alex enters, waits until ~15 s, steps out, steps back in.
Expected: the countdown starts again at 30.

**C4 ☐ Creative and Spectator players are ignored**
Steps: `/gamemode creative Sam`. Sam alone stands in the zone. Then try `/gamemode spectator Sam`. Then Alex
(Survival) joins Sam in the zone.
Expected: Sam alone gets no countdown and no message, and is never teleported. With Alex in the zone the
text says `· 1 player` and only Alex goes in. Give Sam a restricted item while in Creative: it blocks nothing.

**C5 ☐ Restricted items block the countdown (carrier vs. others)**
Steps: `/give Sam minecraft:ender_pearl` and `/give Sam minecraft:elytra`. Sam and Alex stand in the zone.
Expected: no countdown. Sam sees `A: Remove restricted items: Ender Pearl, Elytra` (label grey, item names
white, readable names, not IDs). Alex sees `A: Waiting: Sam has restricted items`. When Sam drops both
items, the countdown starts at 30.

**C6 ☐ Restricted item appearing mid-countdown resets**
Steps: (a) countdown running with Alex in the zone, Sam walks in carrying an ender pearl. (b) countdown
running, someone throws an ender pearl on the ground in the zone and Alex picks it up.
Expected: in both cases the countdown stops (blocked messages). Once the item is gone it starts again from
**30**, not from where it was.

**C7 ☐ Every slot is checked**
Steps: each separately, with Sam in the zone: wear an **elytra** in the chest slot. Hold a **totem** in the
offhand. Put an ender pearl in the **2×2 crafting grid** of the inventory screen and keep the screen open.
Hold an ender pearl **on the cursor** with the inventory open.
Expected: every case blocks the countdown and names the item.

**C8 ☐ What counts as allowed**
Steps: carry a golden apple, an enchanted golden apple, a turtle shell helmet, tipped and spectral arrows, a
mace, a crossbow and a shield. Then try chorus fruit, a potion, firework rockets, a milk bucket, a shulker box
and a carved pumpkin.
Expected: the first group doesn't block. Each item in the second group blocks.

---

## D. Full, locked and closed messages

**D1 ☐ Closed**
Steps: `/dungeon Winter close`. Sam stands in the zone.
Expected: `A: Winter is closed` and no countdown. `open` again.

**D2 ☐ Full**
Steps: `/dungeon Winter maxplayers 1` (`… Max players set to 1`). Alex enters first, then Sam.
Expected: the countdown says `· 1 player`. Sam sees `A: Winter is full (1/1)`. At 0 only Alex goes in. Then
run `/dungeon Winter maxplayers none`.

**D3 ☐ Locked**
Steps: Alex starts a Run alone. Sam stands in the zone.
Expected: `A: Winter in progress – 0:4x left` with the time ticking down. No countdown. When the Run ends,
the countdown can start for Sam.

---

## E. Triggers: fire once, only for living Participants

Before these checks: `/kill @e[tag=dungeons.run_mob]`.

**E1 ☐ Nothing exists before a Trigger fires**
Steps: start a Run with Alex and Sam. Before anyone reaches the hall, run
`/execute if entity @e[tag=dungeons.run_mob]` from the console.
Expected: `Test failed` (no `start` spawn points in this setup).

**E2 ☐ Fires on entry, only once**
Steps: Sam walks into the hall box. Kill the mobs, walk out and back in.
Expected: the mobs appear at their spawn points at the moment Sam enters. Nothing spawns the second time,
and nothing more spawns during this Run.

**E3 ☐ Non-Participants don't fire it**
Steps: Alex runs alone (`settime 3`). Sam (not a Participant, Creative) flies into the throne box first.
Expected: no Boss. When Alex walks in, the Boss spawns.

**E4 ☐ Fallen Participants don't fire it** (needs `spectatorMode` fallback, see H7)
Steps: in fallback mode, Alex falls while Sam waits within 8 blocks of the throne box, outside it. Alex's free
camera flies into the box.
Expected: no Boss until Sam walks in.

**E5 ☐ `start` Trigger**
Steps: `/dungeon Winter mobspawn start minecraft:chicken 1` at a spot near the Start Point. Start a Run.
Remove it afterwards with `mobspawn remove <number>`.
Expected: the chicken appears right as the Run begins.

---

## F. Scaled mobs and Boss

Before each check: `/kill @e[tag=dungeons.run_mob]`. Counts use round(base × count multiplier × (1 + 0.5 ×
(players − 1))).

**F1 ☐ Counts and health (2 players)**
Steps: Alex + Sam, Normal, enter the hall. Count zombies and skeletons. Repeat on Hard.
Expected: Easy gives **3 zombies, 2 skeletons**, zombie max health 20. Hard gives **6 zombies,
3 skeletons**, zombie max health **40** (Normal: 5 zombies, 2 skeletons, 30). Solo on Easy gives 2 zombies,
1 skeleton.

**F2 ☐ Boss**
Steps: enter the throne box. Check `/attribute @e[tag=dungeons.boss,limit=1] minecraft:max_health get` and the
server log line `Run … : Boss spawned with N HP`.
Expected: Krampus drops from the sky and roars, with a yellow boss bar `Krampus`. HP (max health shows at most 1024): solo Normal **1450**,
2 players Normal **2600**, 2 players Hard **5200**. Then section N.

**F3 ☐ Run mob traits**
Steps: during a Run, `/time set day` and let mobs stand in sunlight. Drop an iron sword next to a zombie. Look
at several spawned zombies over a few Runs. Kill some.
Expected: zombies and skeletons don't burn. No babies, no armour or held items, and the dropped sword is not
picked up. Normal AI: they chase and attack. Normal loot (rotten flesh, bones, arrows) and XP orbs.

**F4 ☐ Run mobs don't convert**
Setup: with `settime 3`, add `mobspawn hall minecraft:zombie 1` standing in a 2-deep water pit (glass roof) and
`mobspawn hall minecraft:skeleton 1` in a 1×1 powder-snow pit (glass roof).
Steps: fire the hall and wait ~60 s.
Expected: the zombie never turns into a Drowned and the skeleton never turns into a Stray. The Boss can't
be replaced this way either. Remove the two spawn points afterwards.

**F5 ☐ After the Run, mobs are ordinary again**
Steps: let a Run end with mobs alive. Run
`/data get entity @e[type=minecraft:zombie,tag=dungeons.run_mob,limit=1,sort=nearest] PersistenceRequired`
during and after the Run. In daylight, watch the leftovers.
Expected: `1b` during the Run, `0b` after. The leftovers now burn in daylight and despawn when nobody is near.
Nothing is killed actively.

**F6 ☐ A Run that ends without his death**
Steps: Run 1 (`settime 1`) fires throne and times out, leaving the Boss alive. Start Run 2 and fire throne.
Expected: when Run 1 ends, Krampus and his minions vanish. Run 2 has its own Krampus, and killing him gives Victory.

**F7 ☐ Peaceful warning**
Steps: `/difficulty peaceful`, start a Run.
Expected: every online op sees `C: [Dungeons] Warning: server difficulty is Peaceful – hostile mobs will not spawn.`
Run `/difficulty easy` afterwards.

---

## G. Victory, Time's up and Defeated

**G1 ☐ Victory**
Steps: `settime 3`. Alex + Sam, choose Hard, fight through to the Boss and kill it. Before that, let Sam take
some damage and don't heal.
Expected: everyone gets `T: Victory!` / `Winter cleared on Hard in m:ss` (the real elapsed time, e.g. `1:48`).
Everyone is sent to the Exit Point, facing as set, in their old game mode. Living players come out as they
are (Sam still damaged). The menu is back on Normal and the countdown can start again.

**G2 ☐ Time's up, with the timer**
Steps: `settime 2`, Normal, wait it out inside.
Expected: `A: Winter · Normal · 1:59 left`, white until the last minute, then **red and bold**. At 0:
`T: Time's up` / `Winter on Normal`, sent to Exit, game mode restored, countdown can start again.

**G3 ☐ Defeated, and fallen players are healed**
Steps: before the Run, give Sam `/effect give Sam minecraft:hunger 60 50` and let Sam lose some health.
During the Run: `/kill Sam`, then `/kill Alex` within 30 seconds (otherwise Sam respawns, see H8).
Expected: when the last one falls, both see `T: Defeated` / `Winter on Normal` and are sent to Exit in their
old game mode. Fallen players have full health and full hunger, and no status effects.

---

## H. Falling into spectator and cycling targets

Default `spectatorMode` is `lock`. For escape routes in depth (sneak flicker, portals, chest minecarts,
dimension change), run [spike/TEST-PROCEDURE.md](spike/TEST-PROCEDURE.md). These checks repeat the essentials
inside a real Run (`settime 3`).

**H1 ☐ Falling, not dying**
Steps: give Alex some XP (`/xp add Alex 5 levels`). In the Run, Alex falls to a mob (once) and to `/kill Alex`
(once).
Expected: no death screen and no respawn. No items on the ground. Alex keeps the whole inventory, armour and
XP. Alex becomes a Spectator viewing from Sam's eyes, with `A: Spectating Sam · click to switch · m:ss left`.

**H2 ☐ Death message only for Participants (3P)**
Steps: a third player stands in the lobby (not in the Run) when Alex falls.
Expected: Alex and Sam see the vanilla-style death message. The outsider sees nothing.

**H3 ☐ No escape**
Steps: fallen Alex tries WASD/space/scroll (free-fly), Shift (dismount), 1 / middle-click (teleport menu), and
right-clicking a chest and a portal along Sam's path.
Expected: the view stays on Sam. No menu opens, no teleport happens, no container opens.

**H4 ☐ Cycling and auto-switch (3P)**
Steps: three Participants. Alex falls and left-clicks. Then Alex's current target falls. In a second Run, the
current target disconnects.
Expected: a left-click moves to the next living Participant. When the target falls or disconnects, Alex
switches automatically. With only one living Participant, the click stays on them.

**H5 ☐ Fallen spectator can't use the Difficulty Board**
Steps: Sam walks back through the door to the lectern. Fallen Alex right-clicks the lectern.
Expected: nothing (no menu, no book, no message).

**H6 ☐ Last living falls → Defeated** (covered by G3; tick both)

**H7 ☐ `spectatorMode`: lock vs fallback**
Steps: set `"spectatorMode": "fallback"` in `run/config/dungeons.json`, run `/dungeon reload`
(`[Dungeons] Reloaded config/dungeons.json`). Repeat H1, H3 and E4. Then set `"spectatorMode": "banana"` and
reload.
Expected: in fallback, Alex has a free spectator camera. Flying more than 8 blocks from Sam (or into another
dimension) pulls Alex back onto Sam. The teleport menu, containers, portals and the board are still blocked.
Left-click still cycles. The invalid value is refused with `spectatorMode must be "lock" or "fallback"` and
the old config stays.
**Decide:** lock or fallback. Put the chosen value in `run/config/dungeons.json` (and in the real server's
config later). Record the decision in the `## Resolution` of `.scratch/dungeon-mod/issues/01-spike-locked-spectator.md`.
Decision: ______

---

**H8 ☐ Respawn after 30 seconds**
Steps: in a Run, Alex falls (`/kill Alex`) while Sam is living. Watch Alex's action bar, then let 30 seconds pass.
Expected: Alex's action bar shows `Spectating Sam · ❤ 20/20 · respawn in 0:30 · …` counting down. At 0:00 Alex appears next
to Sam in Adventure mode with full health and hunger, and both see `Alex respawned` in chat. Alex fires Triggers
again. Then `/kill Alex` and, within 30 seconds, `/kill Sam`: nobody respawns and the Run ends as Defeated (G3).

## I. Disconnect and reconnect, during and after a Run

Use `settime 3` and two Participants unless a check says otherwise.

**I1 ☐ Living player reconnects during the Run**
Steps: Sam logs out mid-Run and back in after ~10 s.
Expected: Sam is where they were, still in Adventure, with the timer action bar. Sam continues normally and
the Run did not end.

**I2 ☐ Fallen player reconnects during the Run**
Steps: Alex falls, logs out, logs back in.
Expected: Alex is spectating again with the camera re-attached (lock) or near Sam (fallback), and the action
bar is back.

**I3 ☐ Disconnected players don't count as living**
Steps: (a) Alex logs out, then Sam falls. (b) Solo Run: Alex logs out.
Expected: (a) the Run ends `Defeated` at once. (b) it ends `Defeated` too. When Alex logs back in, Alex is
sent to Exit with the old game mode (and healed if fallen). There is no title, because Alex was offline when
the Run ended.

**I4 ☐ Run ends while a Participant is offline (time-out)**
Steps: Sam logs out. Alex stays until `Time's up`. Sam logs in.
Expected: Sam arrives at the Exit Point in the old game mode, not inside the Dungeon.

**I5 ☐ Reconnect after a newer Run started**
Steps: Sam logs out during Run 1. Run 1 ends. Alex starts Run 2 alone. Sam logs in.
Expected: Sam is sent to Exit (not into Run 2) and is not a Participant of Run 2.

**I6 ☐ Exit coordinates were saved at start**
Steps: Alex runs alone. Sam (op, not in the Run) stands somewhere else in the lobby and runs
`/dungeon Winter setexit`. Let the Run end.
Expected: Participants go to the **old** Exit. The next Run uses the new one. Put the Exit back.

---

## J. `stop`, restart cancel and `reload`

**J1 ☐ Admin stop**
Steps: during a Run with both online, the console runs `dungeon Winter stop`.
Expected: the admin gets `[Dungeons] Winter: Run cancelled`. Participants get
`C: [Dungeons] An admin cancelled your Dungeon Run.`, are sent to Exit and get their game mode back (fallen
ones are healed). `stop` without a Run: `Winter has no active Run`.

**J2 ☐ Admin stop while a Participant is offline**
Steps: Sam logs out. `dungeon Winter stop`. Sam logs in.
Expected: Sam gets `[Dungeons] An admin cancelled your Dungeon Run.`, Exit, game mode restored.

**J3 ☐ Server restart cancels the Run**
Steps: during a Run (Alex fallen, Sam living), type `stop` in the server console. Start the server again. Both
log in.
Expected: the log shows `Run … of Winter ended: CANCELLED (the server stopped during it)`. Each gets
`C: [Dungeons] The server restarted – your Dungeon Run was cancelled.`, arrives at Exit and gets the old game
mode back. Alex is healed. Winter isn't locked and the countdown works.

**J4 ☐ The notice survives a second restart**
Steps: as J3, but restart the server **twice** before Sam logs in.
Expected: Sam still gets the restart message and is sent out.

**J5 ☐ Crash (optional)**
Steps: during a Run, kill the server's Java process (Task Manager). Start it again and log in.
Expected: same as J3.

**J6 ☐ `reload`**
Steps: set `"countdownSeconds": 10` in `run/config/dungeons.json`, `/dungeon reload`. Then break the JSON (delete
a brace) and reload again. Fix it (back to 30) and reload.
Expected: `[Dungeons] Reloaded config/dungeons.json`, and the next countdown starts at 10. The broken file is
refused with the reason, and the old config (10) keeps working.

**J7 ☐ Allowed Items tag is editable (optional)**
Steps: put a data pack in `run/world/datapacks/test/` that adds `minecraft:ender_pearl` to
`dungeons:allowed_items` (`data/dungeons/tags/item/allowed_items.json`, `"replace": false`). Run `/reload`.
Expected: an ender pearl no longer blocks the countdown. Remove the pack and `/reload`.

---

## K. Game-mode restore

**K1 ☐ Survival and Adventure come back**
Steps: Alex in Survival, Sam in Adventure, both join a Run and let it time out.
Expected: both are Adventure inside. Afterwards, Alex is Survival and Sam is Adventure.

**K2 ☐ Admin `/gamemode` during a Run**
Steps: mid-Run, `/gamemode creative Sam`. Let the Run end.
Expected: allowed (no refusal). Sam stays a Participant. At the end Sam gets the **saved** mode (Survival)
back, not Creative.

**K3 ☐ Every ending restores** (tick when it was seen for Victory G1, Time's up G2, Defeated G3, stop J1,
restart J3, and offline I3/I4)

**K4 ☐ Adventure inside**
Steps: inside the Dungeon, try to break and place blocks. Open a door, press a button, open a chest.
Expected: blocks can't be broken or placed. The door, button and chest work. Loot taken out is kept after
the Run.

---

## L. Admin outlines (`show`)

**L1 ☐ Colours and alignment**
Steps: Alex runs `/dungeon Winter show`.
Expected: `… showing outlines (Queue Zone green, Triggers yellow, spawn points red, Boss purple, Start blue, Exit white)`.
The dust outlines line up with the block edges of each box. Small and big boxes look fine, and there is no
lag and no flicker. (If they flicker, note it: `REFRESH_TICKS` needs lowering.)

**L2 ☐ Only the admin sees them**
Steps: Sam stands next to the boxes.
Expected: Sam sees no particles.

**L3 ☐ Trigger name in the action bar**
Steps: Alex walks into the hall box and the throne box (not during a Run).
Expected: the action bar shows the Trigger's name.

**L4 ☐ Turning off**
Steps: (a) `/dungeon Winter show` again → `… outlines hidden`. (b) Show on, log out and in. (c) Show on, go to
the Nether and come back.
Expected: (a) and (b) the outlines stop. (c) No outlines in the Nether. Coming back shows them again if still
toggled on.

---

## M. Second pass: copy of the real server's world

Done by the server owner and a friend, on **vanilla** clients, before going live. Never on the live world.

1. **Copy, don't touch the original.** Stop the real server (or use a recent backup). Copy the whole server
   folder (world, `server.properties`, other mods, `config/`) to a separate test folder.
2. **Install the mod.** Run `.\gradlew.bat build`. Put `build/libs/dungeons-<version>.jar` and Fabric API
   `0.166.2+26.3` into the copy's `mods/`. If the copy uses the real port, change `server-port` so it can't be
   mistaken for the live server.
3. **Set `spectatorMode`** in the copy's `config/dungeons.json` to the H7 decision.
4. **Start it** and check the log: the mod loads, `(dungeons) Loaded 0 Dungeon(s)`, and no errors from other
   mods.
5. **Set up a real Dungeon** in an existing build (same commands as Setup step 3, real time limit). Use
   `/dungeon <name> show` to check the boxes.
6. **Play through these checks** (the core loop): A1, A10, B2, B5, B7, C1, C5, C7, D2, D3, E2, F1, F2, G1,
   G2, G3, H1, H3, H7 (confirm the chosen mode only), I1, I3, J1, J3, K1, K4. Add anything that looked
   shaky in pass 1.
7. **Check what the real world adds:** world difficulty (not Peaceful), game rules (e.g. `keepInventory`,
   `doMobSpawning`), spawn protection near the lobby, other mods' interactions (chat, permissions, claims), and
   the Dungeon's own blocks (doors, buttons, chests) under Adventure mode.
8. **Afterwards:** `<world>/dungeons/<name>.json` can be copied to the live world later, while the server is
   stopped. Delete the test copy, then tick the last box in
   `.scratch/dungeon-mod/issues/11-manual-test-script-playtest.md`.

## N. Krampus (SPEC §15)

Accept the resource pack when joining. Useful: `/effect give @s minecraft:resistance infinite 3 true`,
`/damage @e[tag=dungeons.boss,limit=1] <n> minecraft:player_attack by @s`.

- **N1 ☐ Model:** he is fully textured (no purple/black), moves smoothly, and no piglin is visible, also to a
  fallen Participant. Declining the pack and rejoining shows purple boxes instead, and nothing breaks.
- **N2 ☐ Phase 1:** quick claws up close; Chain Whip (7.5 blocks, knockback + slow), Hellfire Breath (spins, circle of fire that leaves no burning ground, never hurts him) and Charge (bends towards you).
- **N3 ☐ Charge:** red line; a hit costs 6 hearts through any armour, launches you up and back, and he brakes; a second player hit while he brakes loses less. Never more than 25 blocks. Smashes leaves/fences and runs into stone: stunned with stars and takes more damage. After the Run every smashed block is back.
  After the Run every smashed block is back.
- **N4 ☐ Phase 2** at half health: a Bell of Terror at once (glow, ringing, big gold circle, then stun), later Naughty Sacks (he is blue and can't be hurt meanwhile), each followed by a Recharge: stands still and heals until the minions are dead or 8 s are over.
- **N4b ☐ Minions:** elf (frenzy, present bomb), snowman (barrage, frozen ground), soldier (charge, shield blocks the front), reindeer (gore, stampede), caroler (carol, screech). They die with an animation and vanish with Krampus.
- **N4c ☐** Arrows bounce off Krampus; he can't be hurt while healing.
- **N4d ☐** Before summoning he charges or walks back to his spawn point; while minions live he stays there, the action bar says to kill them, and he only rings the Bell now and then.
- **N4e ☐ Bell:** just jumping all the time gets you hit; a jump timed for each wave dodges both.
- **N4f ☐** Several players hitting at once all hurt him; every hit flashes and jolts him. The bar is yellow / red / purple by phase, with marks at 50% and 25%.
- **N4g ☐** Weapons and armour lose no durability inside, and do again outside.
- **N5 ☐ Krampusnacht** at 25%: roar, fog, snowstorm, purple bar, then back to his spawn point for minions; faster; hits freeze; Fire Whip; burning charges, a second charge after a miss.
- **N6 ☐ Death:** falls over for 4 s, can't hurt anyone, then Victory. Weather, fog and jumping are normal again.
- **N7 ☐ Fairness (with 2+ players):** is he too easy or too hard? Health and damage: `boss` in `config/dungeons.json`.
- **N8 ☐ Friend on another computer:** set `resourcePack.address` to the server's address, open the port, restart;
  the friend gets the pack.

## O. Room framework (SPEC §16)

Rooms have no gameplay yet: `room <room> clear` stands in for doing the objective. Use Winter (closed first).

- **O1 ☐ Setup:** build a Gate (iron bars, plus a chest with something in it). `/dungeon Winter room rails gate pos1`,
  then `/dungeon Winter open` → `Winter is missing: Rails Gate, Rails checkpoint`. Set `gate pos2` and `checkpoint`;
  `info` shows `Room 1 Rails: Gate … to …, checkpoint …`; `open` works. Do the same for `maze` at another place.
- **O2 ☐ `show`:** Gates are orange boxes, checkpoints aqua columns.
- **O3 ☐ Action bar:** during a Run `A: Winter · Normal · 8:42 left · Rails: Bring the cart to the castle gate`; readable
  on one line at your GUI scale; a fallen player still sees the spectating text.
- **O4 ☐ Clear:** `/dungeon Winter room rails clear`: the Gate is gone, nothing drops, the action bar says
  `Maze: Find the ornaments`. Again → `Room Rails is already cleared`. Clear maze: only the timer is left.
- **O5 ☐ Restore:** `/dungeon Winter stop`: the Gate is back, with the chest's contents. The same after Victory, Time's up
  and Defeated.
- **O6 ☐ Restart / crash:** clear a Gate, then `stop` the server; start it: Gate back. Clear again, kill the server
  process; start it: Gate back (log: `Run journal: … put back`).
- **O7 ☐ Run items:** during a Run, take the Run ID from the log (`Run <id> of Winter started`) and
  `/give Sam minecraft:rail[custom_data={dungeons_run_item:{run:"<id>",room:"rails"}}] 5`.
  - Sam falls → the rails lie at the rails checkpoint; Alex can pick them up. The same when Sam disconnects.
  - Alex drops them: still there after 5 minutes; lava doesn't destroy them.
  - A player outside the Run who picks them up loses them within a second; they are back at the checkpoint.
  - The Run ends: gone from inventories and the ground. Other rails stay.
- **O8 ☐ Without Rooms:** `room rails remove`, `room maze remove`: everything is as before, nothing about Rooms in `info`.

Leaving a course (checkpoint: 2 hearts, hurt flash, never kills) can first be played with ticket 20 or 21.

## P. Variants (SPEC §16)

Use Winter (closed first) with the Rails Room of O1. A Slot of 60 × 20 × 60 shows whether there is lag; for the rest
a small one is enough.

- **P1 ☐ Setup:** `/dungeon Winter room rails slot pos1` / `pos2` at two corners of an empty area. `open` →
  `Winter is missing: Rails Variant`. Build two clearly different Variants of the same size elsewhere (one with a chest
  with something in it, water, torches, an item frame and an armour stand): `room rails variant ice pos1` / `pos2`,
  then `save`; the same for `caves`. `info` lists the Slot and both as `saved`.
- **P2 ☐ Refused `save`:** with one corner moved → `Variant ice is … × … × …, but the Rails Slot is …`; from far away →
  `Variant ice isn't fully loaded - stand closer to it`. What was saved before stays.
- **P3 ☐ `show`:** Slot pink, the builds dark aqua.
- **P4 ☐ Paste:** Sam enters the Queue Zone while Alex watches from outside the Slot: the Variant appears within a few
  seconds, without drops, popping torches, flowing water or lag (try also while walking around, with sounds on). The
  log says how long it took. At 0 the Run starts. Chest contents, frame and armour stand are there.
- **P5 ☐ Next Run:** `stop`, queue again: the other Variant, nothing of the first is left, also no items and arrows
  you left lying in the Slot.
- **P6 ☐ Kept:** Sam leaves the zone once it is pasted and comes back: no second paste (log), the same Variant.
- **P7 ☐ Somebody inside:** Alex (any game mode) stands in the Slot while Sam queues: ops read
  `Winter: Room Rails can't be prepared while Alex is inside it`; at 0 Sam sees A: `Preparing the dungeon…`. Alex leaves:
  it is pasted and the Run starts.
- **P8 ☐ Restart:** stop the server (or kill it) while it is pasting; start it: the next countdown pastes it again,
  whole.
- **P9 ☐ Changed:** change the build and `save` again: the next Run that picks it has the change. `variant ice remove`:
  always `caves`. `variant caves remove` → `open` is refused again.
- **P10 ☐ Incomplete while open:** Winter open; move `slot pos2` by one block: ops read `Winter is closed to players until it is complete again. Missing: Rails Variant` (once), the
  Queue Zone and the board say `Winter is closed`, `list` and `info` say why. During a Run nothing changes for it. Move the corner back: the countdown runs again.
- **P11 ☐ Two Dungeons:** a Slot or maze of another Dungeon over Winter's Slot is refused (`That overlaps Winter's Rails Slot`).

## Q. Parkour (removed)

The Parkour room was removed on 2026-12-11 (user). Nothing to test.

## R. Bridge, phase 1 (SPEC §16, Room 2)

Use Winter (closed first). A bridge 3-5 wide and about 40 long over a chasm with a floor, a bank at each end. Accept the resource pack.

- **R1 ☐ Setup:** `/dungeon Winter room bridge gate pos1|pos2`, `checkpoint` (near bank) → `open`:
  `Winter is missing: Bridge snowman 1, Bridge snowman 2, Bridge snowman 3, Bridge far side, Bridge bounds, Bridge jigsaw locations (0 of 3), Bridge final jigsaw`. Set
  `room bridge snowman 1|2|3` (far bank), `farside pos1|pos2` (the far bank), `bounds pos1|pos2` (around the bridge, a few blocks
  wider than it, up to what jumps and throws reach; its bottom a little below both banks' ground). `show` draws them dark green; `info` lists them.
- **R2 ☐ Range:** walk up to the bridge: the snowmen appear (64 blocks), and throw from 45 blocks, not from further. They are textured,
  turn to you, and never leave their points, whatever you do.
- **R3 ☐ Throws:** flat, fast, visible and audible in time to react; standing and straight walking gets hit about three times out of four,
  changing direction dodges most. Too hard alone? Too easy with 3?
- **R4 ☐ Knockback:** a hit throws back about 4 blocks, as far in full netherite as without armour; it can throw you off. A raised shield facing
  them takes it all; looking away it doesn't.
- **R5 ☐ Falling off:** back at the checkpoint, 2 hearts, hurt flash, no landing damage; also when knocked over the side. Walking off
  either end isn't falling.
- **R6 ☐ Projectiles:** arrows and tridents bounce off with sparks and a clang, also seen and heard from the other end; a melee hit
  hurts. Once anybody has stood on the far side, arrows hurt, also after they walk back.
- **R7 ☐ (3P) Party:** health 24 / 32 / 40 for 1 / 2 / 3 players on Normal; barrages come more often with more players; not always
  the same player is the target.
- **R8 ☐ Phase 2:** the action bar counts down `(2 left)`; when the last falls (animation), a sound and
  `Bridge: Solve the jigsaws (0/3)`. The Gate stays closed (go on with S); `room bridge clear` opens it. Falling off still sends back.
- **R9 ☐ End:** `stop` while they live: snowmen and snowballs are gone.
- **R10 ☐ Krampus' own snowmen** behave as before (N4b).

Tested by: ______  Date: ______  Result: ______

## S. Bridge, phase 2: jigsaws (SPEC §16, Room 2)

Use Winter with a finished R1 (closed first), and walls for the boards. Accept the resource pack.

- **S1 ☐ Setup:** for each of at least 4 locations, stand with your back to the wall at the bottom middle of the board and
  `/dungeon Winter room bridge jigsaw add`; also one in each of the four directions. On another wall `room bridge final`. `show` draws the boxes
  (dark green) with a row of dots to where they face; `info` lists and numbers them. A second one in the same place is refused
  (`That overlaps jigsaw 1`). `jigsaw remove 1` removes it, later ones move up. `open` with fewer than 3 is refused.
- **S2 ☐ Start:** kill the snowmen. Three 4×4 boards at three of the locations, with three different pictures, and the 5×5, dark. All upright,
  not mirrored, flat on the wall, easy to make out. Two Runs in a row: other places and pictures.
- **S3 ☐ Clicking:** left and right, with empty hands, a sword, a bow, a shield: the tile looked at gets a gold outline, with a
  sound. Then a tile beside it: they glide past each other. Diagonal or further: that one is selected instead. The selected one again: let go. Holding
  the button down does nothing more. Reach feels right, also for the top row of the 5×5.
- **S4 ☐ Letting go:** the outline goes after 5 s, and when you walk 8 blocks away.
- **S5 ☐ (2P)** Both on one board at once: two outline colours; the other's tile can't be used (a "no" sound). One falls or
  disconnects: their outline goes; the other plays on. Somebody standing in between blocks the click, also a wall.
- **S6 ☐ Locked 5×5:** clicking it rattles and says `Solve the other jigsaws first (1/3)`.
- **S7 ☐ Solving:** each 4×4: green sparkles, `Jigsaw solved (1/3)`, action bar counts; it can't be changed any more. After the third
  `The final jigsaw is unlocked` and it turns bright; action bar `Bridge: Solve the final jigsaw`. Solving that opens the Gate.
- **S8 ☐ Difficulty:** Easy / Normal / Hard start at 12 / 16 / 20 and 20 / 26 / 32 swaps or so from solved. About 5 minutes for the Room with 3 players?
- **S9 ☐ End:** `stop`, Defeated, killing the server: boards gone, Gate back. `room bridge clear` in phase 2: boards gone, Gate open.
- **S10 ☐ Own pictures:** put square PNGs into `tools/jigsaw/pictures/4x4` (at least 3) and `5x5` (at least 1), delete the placeholders there, run
  `java tools/jigsaw/Cut.java` in the project folder, build, restart. It warns of tiles that look the same. The new pictures are used.
- **S11 ☐ Without the pack** (decline it): tiles look wrong, as expected; everything else works.

Tested by: ______  Date: ______  Result: ______

## T. Rails (SPEC §16, Room 1) - superseded by section Y

The track bed, Rails Slots and Variants are gone (2026-12-11); use section Y. Steps below about the cart itself (fuel, stations, turning, returning) still apply.


Use Winter (closed first). Two yards of the same size (e.g. 40 × 40), track bed of gravel or coarse dirt (on something solid: gravel falls) with
bends, a hill, a dead-end branch and two stations; a castle Gate at its end. The lowest layer of the Slot is the floor.

- **T1 ☐ Setup:** `/dungeon Winter room rails gate pos1|pos2`, `checkpoint` → `open`: `Winter is missing: Rails Slot, Rails Variant`. Slot and
  `variant yard pos1|pos2`; `save` → `Variant yard still needs: cart start, gate end, entrance`. Standing on the track bed: `variant yard cartstart`,
  `station 1`, `station 2`, `gateend`; at the way in `entrance`. Take one block of bed out: `save` names the leg without a way. `save` and `open` work;
  `show` draws the markers grey, `info` lists them.
- **T2 ☐ Start:** a furnace minecart with `Fuel 23/23 · right-click to turn around` above it, readable from afar; single rails at the start, the
  stations and the gate end. Chests (4/6/8 for 1/2/3 players) in different places each Run, none blocking a way, all openable.
- **T3 ☐ Laying:** rails go only onto the track bed (nothing flickers or is used up when you click beside it, at its side, on stone). Bends and slopes form as in
  Survival. Sneak + right-click with empty hands, a sword, food, rails: picks up, also the one in the corner of your eye; not under the cart.
- **T4 ☐ Driving:** smooth along straights, bends, slopes; 3 blocks/s feels right? Smokes while driving. Waits at the end and goes on as soon as a rail is laid.
- **T5 ☐ Stations:** flames and crackle, fuel full, doesn't stop. Fuel enough if the shortest way was laid; not for a big detour.
- **T6 ☐ Out of fuel:** lay a dead end and turn the cart around in it until it runs dry: `Out of fuel`, 5 s later back at its station, full; rails are still there.
- **T7 ☐ Turning:** right-click with empty hands or a weapon; not with rails in hand. Does everybody understand it from the text?
- **T8 ☐ Cart:** can't be entered, pushed (walk into it, piston, other minecart), hit, shot or fuelled. A creeper beside the track: no rail, bed or chest is lost.
- **T9 ☐ (2P) Holder gone:** Alex falls with rails (another Run: logs out): they lie at the checkpoint; Sam takes them.
- **T10 ☐ Gate:** the cart reaches the end: big explosion to see and hear, Gate gone, nobody hurt and nothing else broken, chat line,
  action bar goes on to the next Room.
- **T11 ☐ End:** `stop`, Defeated, killing the server: Gate back, no cart, no rails left with anyone or in any chest of the yard. Next Run: the other yard.
- **T12 ☐ Difficulty:** Easy / Normal / Hard: fuel 1.25 / 1.2 / 1.15 times the shortest way. About 5 minutes with 3 players?
- **T13 ☐ Mobs:** `/dungeon Winter room rails variant yard trigger hall pos1|pos2`, `mobspawn hall zombie 2`, `mobspawn start spider 1` where the yard is built, then `save`
  (without `pos2` it names `Trigger hall`). `info` lists them; with `show` the action bar says `hall (Variant yard)` inside the box. In a Run with this yard: spiders from the start,
  zombies once when somebody enters, scaled; with the other yard none. `trigger remove hall` is refused while used; `mobspawn remove nearest` works.

Tested by: ______  Date: ______  Result: ______

## U. Maze (SPEC §16, Room 4)

> **Replaced by X (ticket 28):** the maze is now put together from the user's pieces. U1, U2, U4 and the maze parts of W no longer apply; ornaments, mobs and presents are checked again in X.

Use Winter (closed first). An empty area of 101 × 12 × 101 and a hollow starter room in it, e.g. 17 × 21 with its floor level with the maze's floor
(the maze's lowest layer), with three doorways 3 wide; two trees of the same size (one may stand in the starter room already).

- **U1 ☐ Setup:** `/dungeon Winter room maze pos1|pos2` in two opposite corners, floor and ceiling included: a wrong size is named at once. `starter pos1|pos2`
  (its walls included), `exits` (three, the walls open there) or `exit 1|2|3` near the wall, `door` near the outer wall: the nearest place is taken, far away it is refused. `checkpoint`
  beside the tree. `tree pos1|pos2`, `tree before pos1|pos2|save`, `tree after pos1|pos2|save`. `open` names what is missing; `info` lists all; `show` draws it brown.
- **U2 ☐ Palettes:** `palette wall 5%stone_bricks,2%mossy_stone_bricks,spruce_leaves` (tab completes blocks); torches, gravel and, for `light`, stone are refused.
- **U3 ☐ Generating:** stand outside and watch while somebody queues: no lag, no drops, done before the countdown ends; another maze each Run.
  Standing inside: nothing happens, ops are told, the Run waits.
- **U4 ☐ Looks:** main tunnels 3 wide from every exit; 2 and 1 wide ones off them; no gaps to the outside or into the starter room, nothing dark.
  Is it too big, too confusing, too easy?
- **U5 ☐ Ornaments:** 4/6/9 for 1/2/3 players, in dead ends, easy to see? `Ornaments 0/9` in the action bar. Picked up by walking over them; can't be placed or thrown away
  for good.
- **U6 ☐ Turning in:** right-click the tree with empty hands, food, a sword, ornaments: chat line, chime, counter. Without any: a hint. Clicking an item frame or armour stand on the tree too.
- **U7 ☐ (2P) Holder gone:** Alex falls with ornaments (another Run: logs out): they lie at the checkpoint by the tree; Sam turns them in.
- **U8 ☐ Last one:** the tree swaps (decoration too), chat, the door opens, action bar goes on. Does everybody find the door?
- **U9 ☐ Mobs:** `mob add zombie 3`, `mob add spider`, `mobcount 16`. They come from behind corners, never pop up in sight; not right at the starter room. Enough, too many?
  None stuck in walls. Difficulty and party scale them.
- **U10 ☐ After clearing:** no new mobs. A creeper's explosion opens no wall and no door.
- **U11 ☐ End:** `stop`, Victory, killing the server: tree and door back, no mobs and ornaments left anywhere, also none that followed you out.
- **U12 ☐ Time:** about 5 minutes with 3 players? Solo?

Tested by: ______  Date: ______  Result: ______

## V. Presents (SPEC §16)

Winter with a Maze Room (a Dungeon without one has no presents) and at least one other Room.

- **V1 ☐ Setup:** `/dungeon Winter room bridge present add` standing at a spot, `present remove <number>`; `room parkour variant <variant> present add|remove` where it is
  built, then `save`. Refused: twice the same spot, inside a jigsaw; outside the course (by `save`). `open` names `Bridge present spots (2 of 4)` until there are 4; `info` lists, `show` draws them.
- **V2 ☐ Looks:** wrapped parcels with a gold ribbon standing on the ground, not floating or sunk in; seen early enough, too easy or too hard to find?
- **V3 ☐ Number:** 4 per Room, whatever the party; other places the next Run. All can be reached; none on the track bed or in the Maze's starter room.
- **V4 ☐ Collecting:** by walking over one: chime, green sparks, gone. `Presents 1/16 (1 carried)` for everybody. Is the action bar still short enough on a small window?
- **V5 ☐ (2P) Shared:** Sam collects, falls or logs out; the count stays, Alex turns them in. A fallen player and an outsider collect nothing.
- **V6 ☐ Turning in:** right-click the tree with and without ornaments, also after it has swapped: chat lines, counter; without anything one hint.
- **V7 ☐ Jigsaw:** a present near a board doesn't disturb clicking its tiles.
- **V8 ☐ End:** Victory, Time's up, Defeated, `stop`: no present left anywhere; `info` says `Presents of the last Run: 5 of 16 turned in, 3 still carried (Hard, Victory)`.
  Kill the server during a Run: after the restart the same with `Cancelled` and the right numbers.
- **V9 ☐ Without a Maze:** no presents, no counter.

Tested by: ______  Date: ______  Result: ______

## W. Selector tool and ice-castle maze (SPEC §16, §17)

> W3's `room maze selection`, W4 and W5 no longer apply (ticket 28, section X).

- **W1 ☐ Tool:** `/dungeon selector`: an apple named Dungeon Selector. Left-click a block: pos1, nothing breaks (Creative too). Right-click a chest, door, lever and
  the board: pos2, nothing opens. It can't be eaten. Another player without op: it does nothing.
- **W2 ☐ Seeing it:** size in the action bar, pink box and corners, both only for you and only while holding it. Looking at a block 40 away and right-clicking selects it.
  Sneak + right-click while flying: pos2 there. `/dungeon selector expand up 10`, `expand up -3`, `clear`.
- **W3 ☐ Using it:** `queue selection`, `room rails slot selection`, `room rails variant v1 selection` (says so if the size differs), `room maze selection`.
- **W4 ☐ Maze doors:** `room maze exits` opens three doorways in the starter room; `room maze door` near the outer wall. `info`, `show`.
- **W5 ☐ Looks:** blue ice at the bottom, snow at the top, spruce floor, 10 high, sea lanterns in the walls, nowhere dark. Does the mix look good?
- **W6 ☐ Minions:** all five kinds appear, never in sight; fair alone and with three? They chase you, and give up when they lose you. All gone after the Run.

## X. Maze of the user's pieces (SPEC §16, Room 4; ticket 28)

Use Winter (closed first). An empty, flat area of about 230 × 230 blocks: the grid is 161 × 161 and 13 high, the globe (51 × 49 × 49) stands outside one edge,
its floor 5 blocks lower than the grid's.

- **X1 ☐ Setup:** stand where the grid's north-west corner should be, feet on its floor level: `/dungeon Winter room maze corner` (says where the grid goes, 13 high).
  Walk to the edge where the globe should stand: `room maze starter`; to another edge: `room maze exit` (the Gate becomes its 3 × 4 door). `checkpoint` in the globe,
  beside the tree. `info` lists corner, globe and exit; `show` draws grid, globe, tree and door brown. The same edge twice, or edges next to each other, are refused.
- **X2 ☐ Building:** queue: the globe, then the grid are built during the countdown, no lag. Every Run another maze; the exit matches its section.
- **X3 ☐ Looks:** gingerbread west, snow east, joined by the one connection piece. Pieces turned the right way: no doorway into a wall, no holes in floors at
  doorways, rooms' cushions there. The globe's door leads straight into a hall; its other door is free for the way in.
- **X4 ☐ Ornaments and mobs:** ornaments lie where they can be walked to (not on furniture). Minions appear in the halls and rooms, never in sight.
- **X5 ☐ Tree and door:** hang all ornaments: the tree gets its glazed-terracotta ornaments, the exit's spruce-log door opens. After the Run the door is closed
  and the tree bare again.
- **X6 ☐ Presents:** they lie in the maze where they can be reached, not in the door.
- **X7 ☐ Feel:** is the maze too big, too easy, too hard to find the exit? Are 2 rooms per section right?

## Y. The Snowy Valley dimension (SPEC §18; ticket 30)

Setup (once): start the server (the log says `Snowy Valley map unpacked`), then `/dungeon Christmas valley`. Queue Zone, board and Exit Point stay as they are. `/dungeon Christmas info` shows everything in `dungeons:snowy_valley`.

1. Stand in the Queue Zone: the countdown waits for `Preparing the dungeon…` (village, globe, maze and arena are built). At 0 everyone is teleported to the village on the snow field before the ice wall.
2. The village is different every Run: a winding street from the cart to the slope, a square with the well, two side streets each ending at a lit powered rail (a fuel station), houses facing the streets with paths, lamp posts along them.
3. Rails are in some of the village's trapped chests and barrels and in hidden chests, far apart; other chests and barrels are empty.
4. Fuel is tight: the cart only gets to the next station if the rails go there; skipping a station leaves it without fuel.
5. Rails can be laid on any block in the area. Hitting a laid rail with a rail in hand breaks it and gives a Run rail back; sneak + right-click picks it up too. The powered rails and the rail under the cart can't be taken.
6. Let the cart run dry or end at a dead end: chat offers `[Send the cart back to the start]`; clicking it puts the cart at its start with full fuel (also `/dungeoncart reset`). Non-participants get "no cart of yours".
7. The cart reaches the gate end and blows up the gate: only the plain ice goes.
8. Path, castle, hall; the globe's doorway at the hall's end is open. The globe is in the gingerbread half, the exit in the snow half.
9. Out of the maze's exit onto the arena's porch. Nothing happens until everybody living is in the porch; then the cut scene: camera over the arena, Krampus appears with lightning, title. Afterwards everyone stands in the ring in Adventure mode looking at him. Sneaking during the scene doesn't leave it. Someone who logs out during the scene is put in the ring when they come back.
10. At the end everyone is back at the Exit Point; the ice gate is whole again; the next Run gets a new village.
11. `/dungeon Christmas room rails ground` makes the next Run take the area's ground from the world again (only after you changed the snow field yourself).

## Z. Fuller village, route choice, story (ticket 31)

1. Stand in the Queue Zone: Santa's three lines come in chat, a moment apart. Step out and back in at once: not again (only after 5 minutes).
2. Start a Run: after the start title, Santa's village lines (ice wall, rails, hidden in homes, fuel).
3. The village has clearly more houses than before, lining the streets; some stand back with a footpath.
4. There are about 8 powered rails (fuel stations). From the cart start there are at least two stations within the fuel; any of them leads on towards the gate. The cart refuels at whichever station it passes.
5. No rail chest stands out in the open snow: they are in the houses (or the pieces' own chests and barrels).
6. Walk into the globe: the bare-tree / ornaments lines come once.
7. At the arena cut scene: "Wait... what's that? Who is this?!", then with the Krampus title "KRAMPUS!!" and Santa's line.

## AA. Castle guards after the ice wall (2026-12-11)

1. Before the ice gate is blown up, nothing stands on the ice spikes or before the castle.
2. When the cart blows up the gate: two Gingerbread Arbalists appear on the ice spikes (-16 95 -115, 30 99 -126) and the Frost Golem at 2 94 -150. The dark oak fences close the castle entrance (0..4, 94..98, -161).
3. Arbalists never move and hits don't push them. They shoot at you from up to 50 blocks when they can see you: single bolts and a charged shot (sparks at the crossbow first, bigger bolt); no volley of three any more. Walking sideways dodges a bolt; a shield blocks it. Single bolts and the crossbow bash close up only do damage: you don't move at all. Only the charged shot pushes you back. 200 HP each.
4. The Frost Golem takes no knockback, has 160 HP and armour, and doesn't chase you more than about 12 blocks from its spot. Punch, Ground Pound (shockwave that throws you up/away and slows), Snowball Throw from afar. Below half health it roars, acts faster, throws three snowballs and leaves ice after a Ground Pound.
5. When the Golem dies the castle puzzles start (section AB); the fences open only once they are solved. No other blocks change.
6. After the Run ends, the fences are back; the next Run starts with them closed again.

## AB. Castle puzzles after the Frost Golem (2026-12-11)

Boards can appear in front of the 9 polished-cinnabar squares (list in `ValleyLayout.CASTLE_JIGSAWS`): -55 77 -1..2 (village, facing east), 60 77 -11 (village, facing west), 23 87 -68 (lying on the floor by the ice wall, read from the south), -19 79 -74 (south of the ice wall), 27 80 -84, 0 80 -91, -20 80 -117, -2 81 -130, 0 82 -150. The cinnabar squares are in the bundled map now too. A world that unpacked the map before keeps its own copy: in the dev world they are already there.

1. Walking through the blown ice gate (north of z -78): Santa's castle chapter in chat (dark castle, archers, Frost Golem), once per Run.
2. Golem dies: Santa's chapter about the seal and the puzzles, a trigger sound, and 2 boards per Participant (at most 8: 1 player 2, 2 players 4, 3 players 6, 4+ players 8) on random squares, each a different picture from `Desktop/block/jigsaw_puzzles`. The pieces have their jigsaw tabs. The action bar shows `Puzzles 0/2` (alone).
3. Rising white sparkles (and green dots) over each unsolved board every 1.5 s, seen from far away.
4. Pieces are clicked like the Bridge jigsaws (section S): click one, then one beside it to swap. Outline in your colour while selected. Overlapping tabs of wrongly placed pieces don't flicker. When the pieces are in place, the tabs fit the sockets.
5. The floor board at 23 87 -68: pieces lie flat, picture up and the right way round when you stand south of it. Clicking from any side works.
6. Each solved board: green sparkles, level-up sound, chat `Puzzle solved (1/2)`, action bar `Puzzles 1/2` (the total is the Run's number of puzzles).
7. Last one solved: Santa says the seal is broken; the fences open row by row. The action bar goes back to what it showed before.
8. Next Run: other squares and pictures, fences closed again.

## AC. Arbalists, weather, time limit (2026-12-12)

1. Set the Christmas base time to 60 (done in the dev world's file; elsewhere `/dungeon Christmas settime 60`). Difficulty Board with 1 player in the Queue Zone: `60:00` on every difficulty. With 2: `50:00`, 3: `46:40`, 4: `45:00`, 5 or more: `44:00`. The Run's timer starts at what the board showed.
2. In the Snowy Valley no snow or rain falls, whatever the overworld's weather is. Going back to the overworld shows its real weather again.
3. Arbalists: see AA step 3 (no volley; only the charged shot pushes).
4. Maze mobs come in packs (user, 2026-12-12): each of the maze's spread-out places (16 for the Christmas Dungeon, scaled with the party as before) gets 1 to 3 mobs standing together, each a random type of the maze's list. Rooms keep their 3 each. Log: `maze with N ornament(s) and M mob(s) (16 packs of 1-3 + 3 per room wanted)`, where M is about 16 x 2 + rooms x 3.

## AD. Changes of 2026-12-12 (SPEC §19)
- **AD1 ☐ Difficulty names:** the board shows Easy (lime), Normal (yellow) and Hard (red). The old config still loads, and its old `medium` row now drives Normal.
- **AD2 ☐ Ornaments in the maze:** pick up an ornament, walk into a maze room, `/kill` yourself. The ornament lies in the middle of that room. Do the same in a corridor: it lies in the middle of that piece.
- **AD3 ☐ Rail Pickaxe:** at Run start everybody has a `Rail Pickaxe`. It breaks rails (and gives the rail back), nothing else, and never wears out. Holding rails no longer breaks rails. Fall and respawn: you still have the pickaxe.
- **AD4 ☐ Clean-up after the village:** keep some spare rails, also put some in a chest, and drop one. Blow up the ice gate. All Run rails and pickaxes are gone from inventories, the chest and the ground. The laid track stays.
- **AD5 ☐ Going in together (2 players):** after the gate blows, Sam walks up to the gate alone. Red particles show a wall Sam can't walk through, and Sam sees `Waiting for other players (1/2)`. Alex joins Sam on the platform: chat says `Everybody is here - on to the bridge!` and both can go through. Then do the same at the end of the castle hall before the globe ("the Christmas tree room"). The second time through, nothing stops you.
- **AD6 ☐ 10 presents:** on a Snowy Valley Run, the presents count adds up to 10 in all: 4 in the village, 3 in the castle basin past the bridge and 3 in the maze. Watch the log or ops' chat for a `has only x of y presents` warning.
- **AD7 ☐ No sneak pickup:** sneak + right-click on a laid rail does nothing. The Rail Pickaxe still breaks it and gives it back.
- **AD8 ☐ Bigger ornaments:** ornaments lying in the maze are clearly bigger than before (about a block high).
- **AD9 ☐ Basement:** find a `small_wood` house in the village and look in its basement: no snow blocks inside.

## AE. Rank at the end of a Run (SPEC §20)
- **AE1 ☐ Board numbers:** the board's wool lore shows Normal ×1 / ×1 / ×1, Easy ×0.67 / ×0.8 / ×0.67, Hard ×1.33 / ×1.2 / ×1.33. Mobs are exactly as strong as before.
- **AE2 ☐ Short line and details:** win a Run. Chat shows only `Winter · Rank X · N points [Details]`. Click `[Details]`: the breakdown appears with bars, Time, Mobs, Deaths, Puzzles (Rails and Jigsaws under it), Subtotal × difficulty, Presents and Total. The numbers add up. `/dungeonrank` shows it again; before any Run it says you have no rank yet.
- **AE3 ☐ Hovers:** hover each line. Jigsaws shows each puzzle (moves / allowed → %) and each player's swaps. Mobs shows kills per player, Deaths deaths per player, Rails rails mined per player, Presents presents found per player. With 2 players both names appear.
- **AE8 ☐ Caroler sounds:** stand near a Cursed Caroler in the maze for a while: no zombie groans, only chimes; hitting it gives a bit sound, killing it a bell.
- **AE4 ☐ Counting:** mine 2 rails with the pickaxe → Rails 69/75. Fall once → Deaths 80/100 solo, 89.4/100 with 2 players. Kill the 3 castle guards and check the Mobs count went up by 3 (log line `rank ... x of y mobs`).
- **AE5 ☐ Time's up / Defeated:** the breakdown still comes, with Time 0 (`not cleared`). `/dungeon <name> stop`: no breakdown.
- **AE6 ☐ No lag at the puzzles:** when the Frost Golem dies and the puzzles appear, the server doesn't stutter (the solving runs on its own thread).
- **AE7 ☐ Arbalists:** without armour a single bolt does 5 hearts on Easy, 6.25 on Normal, 7.5 on Hard. The charged shot does 8 / 10 / 12 hearts, so on Hard it kills from full health.
- **AE9 ☐ Cart reset costs 5:** in the village, click the "send the cart back" chat button (or `/dungeoncart reset`) twice. Its hover says it costs 5 rank points, and chat says `... sent the cart back to the start (-5 rank points)`. At the end, Details shows `Cart resets -10 (2 × 5)` and the Total is 10 lower. Hovering it shows who sent it back.

## AF. Loot ceremony after Krampus (SPEC §21)
Quick way: start a Run, get into the arena, then `/kill @e[type=dungeons:krampus]` (or beat him).
- **AF1 ☐ Start:** Victory title at his death and the rank in chat and the action bar, nobody is sent out. Then three chests appear. They weren't there during the fight.
- **AF2 ☐ Choosing (2 players):** one stands before the chests (action bar `Choose your reward: right-click the chest you want to keep`, no title), the other looks down from above and can't leave the view (sneak, left-click). The watcher sees whose turn it is and the seconds left.
- **AF3 ☐ Opening:** right-click a chest. The lid rattles faster and faster, then opens; the item floats over it with its name above, glowing. 2 s later the other two open with their items. Names don't overlap. The item is in your inventory.
- **AF4 ☐ Next turn:** chests close, the two players swap places, new items.
- **AF5 ☐ End:** after the last turn everybody is at the exit in their old game mode, with the credits in chat and no second rank line. Next Run: no chests in the arena during the fight.
- **AF6 ☐ Too slow:** don't choose for 30 s: a chest opens by itself.
- **AF7 ☐ Fallen:** one player falls just before Krampus dies: they are alive again and get a turn.
- **AF9 ☐ Custom items:** only with rank S or S+, now and then a chest holds one of the four custom items; it floats over the chest no larger than other items.
- **AF8 ☐ Full inventory:** the item lies at the exit; the other player can't pick it up.

## AG. Changes of 2026-12-13 (SPEC §22)
- **AG1 ☐ Queue:** Santa says nothing when you step in; his three lines come during the last 10 s.
- **AG2 ☐ Roof:** looking up in the maze you see black instead of sky.
- **AG3 ☐ Credits:** after a Victory the thank-you lines are in chat at the exit; not after Defeated or Time's up.
- **AG4 ☐ Spectator info:** fall with a second player alive: the action bar shows their hearts, and follows within half a second when they are hurt.

## AH. Custom items (SPEC §23)
- **AH1 ☐ Looks:** `/give` all four; right model in the hand (first and third person), inventory and on the ground.
- **AH2 ☐ Scythe:** right-click: invisible without particles, Strength II, 10 s; then a 2 min cooldown on the item, still there after logging out and in.
- **AH3 ☐ Pickaxe:** has Efficiency V and Unbreaking III. Right-click: stone and deepslate break at once, without blocks flickering back; after 1 min it is normal again and cools down for 5 min.
- **AH4 ☐ Axe:** right-click, then mine one log: the tree falls. A wall of logs doesn't.
- **AH5 ☐ Launcher:** single shots play the shoot animation; sneak + right-click, then 4 in a row; empty, it reloads for 8 s; the bar shows the snowballs.
- **AH6 ☐ Freezing:** a hit player gets frost on the screen, is slow and takes freezing damage.

## AI. Spectating a Run, tab list (SPEC §25)
- **AI1 ☐ Toggle:** the board's menu has an Ender Eye `Spectating: on` under the wools. Clicking it turns it off for everybody in the zone, with a chat line; the countdown goes on. After a Run it is on again.
- **AI2 ☐ Spectate:** Alex plays; Sam right-clicks the board: Sam sees through Alex's eyes, with Alex's hearts and the time left in the action bar. Sneaking brings Sam back to the board in the old game mode.
- **AI3 ☐ Off:** with spectating off, Sam only gets `Winter in progress – this party plays without spectators`.
- **AI4 ☐ Scenes:** Sam keeps watching through the teleport at the arena, the cut scene and the loot ceremony, and is back at the board when the Run ends.
- **AI5 ☐ Log out:** Sam logs out while spectating and in again: at the board, not in the Dungeon. The same after a server restart.
- **AI6 ☐ Tab list:** everybody sees `Alex ❄ 42:10` counting down; it is gone within a second after the Run. Custom names and team colours stay.

## AJ. Visited rooms, puzzle results
- **AJ1 ☐ Visited rooms:** in the maze, walk into a room, clear it and leave. Come back several times: no new mobs appear in it.
- **AJ2 ☐ Puzzle result:** solve a castle puzzle: `Puzzle solved!`, a bar, `N/75 points` and `N moves / N allowed` appear over the middle of the picture, readable from the front, and stay. The numbers match `[Details]` at the end.
