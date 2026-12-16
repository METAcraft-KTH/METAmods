# Glossary

**Dungeon** — A hand-built area of the world, made by admins, identified by a name (e.g. "Winter"), together with its settings (Start Point, Exit Point, Queue Zone, Difficulty Board). The mod does not build Dungeons, except that it pastes admin-built Variants and generates the maze; it runs the system around them. A Dungeon is **open** (players can start Runs) or **closed** (being set up; nothing happens); only a **complete** Dungeon — every required part set — can be opened. If a Room of an open one becomes incomplete, no Runs start until it is complete again.

**Difficulty** — The level chosen for a Run. It makes the Run harder (stronger and more numerous mobs, less time).

**Difficulty Board** — A lectern belonging to one Dungeon; using it opens a menu where players in the Queue Zone choose the Difficulty of the next Run.

**Queue Zone** — An admin-placed area belonging to one Dungeon where players stand to join the next Run. While it has anyone in it and everyone in it carries only Allowed Items, a 30-second countdown runs; when it finishes, everyone inside is teleported to the Start Point. Players in Creative or Spectator mode are not considered to be in the Queue Zone.

**Allowed Items** — The armour, weapons and food players may carry into a Dungeon. Anything else is a **restricted item**. Only what players bring in is checked; what they find inside is theirs.

**Start Point** — Where players arrive in the Dungeon when a Run begins.

**Run** — One group's attempt at a Dungeon, from the moment they are teleported in until it ends. While a Run is active the Dungeon is **locked**: no one else can enter. A Run ends when its timer reaches zero, when the Boss is killed, or when every Participant is dead. A Run interrupted by the server stopping is **Cancelled**.

**Participant** — A player who was teleported in when a Run began. A Participant stays a Participant even after **falling** (taking a killing blow, which does not cause a real death: they keep their items and spectate a living Participant) or disconnecting, until the Run ends.

**Trigger** — An admin-marked area inside a Dungeon. The first time a living Participant enters it during a Run, it fires once and its Spawn Points produce their mobs. The special Trigger `start` fires when the Run begins.

**Spawn Point** — A place in a Dungeon, belonging to one Trigger, where a given type and number of mobs appear when that Trigger fires. The Boss has its own Spawn Point.

**Boss** — Krampus, the mob whose death ends a Run as a victory. He fights in three **phases**; the last is **Krampusnacht**.

**Exit Point** — Where every Participant is sent when a Run ends, whatever the reason.

**Minion** — A mob Krampus summons from his Naughty Sack. Minions vanish with him.

**Room** — One of the ordered stages of a Run before the Boss: Rails, Bridge, Parkour, Maze. A Room is **cleared** when its objective is done; then its **Gate** opens and stays open.

**Variant** — One of several admin-built versions of a Room, saved as a template. One is picked at random per Run and pasted into the Room's **Slot**: the box of the Dungeon that Variants of that Room fill exactly.

**Marker** — A place an admin marked in a Variant, saved with it (checkpoints, stations, finish, Triggers and spawn points, ...).

**Checkpoint** — Where a Participant who leaves a Room's course is sent back to. Not the same as falling.

**Course** — The box of a parkour Variant a Participant can't leave without being sent back.

**Bounds** — The box around the bridge; a Participant who leaves it downwards has fallen off the bridge.

**Far side** — The box behind the bridge; once a living Participant has been in it, projectiles hurt the Evil Snowmen.

**Finisher** — A Participant who has reached the parkour's finish.

**Finish mobs** — The mobs that appear when the first Participant finishes, and whatever they split into; all have to be killed before a Finisher can open the Gate.

**Run item** — An item that belongs to a Run (rail, ornament) and never leaves it.

**Run journal** — The record of blocks a Run changed, used to put them back.

**Track bed** — The blocks rails may be laid on.

**Station** — A place on the track bed where the cart's fuel is refilled.

**Stop** — The cart start, a Station or the gate end. A **leg** is the way from one stop to the next.

**Spot** — A place one can walk to from a Room's entrance and back, with nothing in it and off the track bed.

**Present** — A collectable in Rooms 1-4, shared by the party, **carried** until **turned in** at the christmas tree. A **present spot** is a place an admin marked for one in Rooms 2 and 3.

**Jigsaw** — A scrambled picture on a wall in the Bridge Room, solved by swapping tiles that lie directly beside each other. Three 4×4 ones hang at random locations; solving them unlocks the **final jigsaw**, a 5×5 at a fixed place, which opens the Gate.

**Starter room** — The hand-built part of the Maze Room, with the christmas tree and three **exits** into the generated maze.

**Ornament** — A Run item lying in the maze; all of them turned in at the christmas tree open the **door** in the maze, which is the Room's Gate.

**Selection** — The box an admin has selected with the **selector tool** (an apple): left-click sets pos1, right-click pos2. Setup commands take it with `selection`.
