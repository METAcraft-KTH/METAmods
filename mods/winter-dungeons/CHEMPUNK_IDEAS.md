# Chempunk dungeon: ideas

Brainstorm, nothing is decided. All names and numbers are suggestions. Capitalised terms (Run, Participant, Gate...) mean what [GLOSSARY.md](GLOSSARY.md) says.

## 1. The pitch

**The Verdigris Works**: an abandoned chemical factory that never stopped running. Its workers breathed the green fumes for too long, and its machines started building themselves.

That is all the story there is. No cut-scene plot, no characters to follow. Players come back because every Run is laid out differently, they want a better rank, and they want the drops.

| | Winter | Verdigris Works |
|---|---|---|
| Layout | Fixed order: Rails → Bridge → Maze → Krampus | Random grid of rooms, new every Run |
| Goal | See the story through | Clear fast, find secrets, get S+ |
| Run length | Long (35-60 min) | Short (about 15-20 min), made to be repeated |
| Party | Stays together | Splits up to save time |
| Progress | One dungeon, three Difficulties | Several floors, each with its own boss |

**The visual hook: copper.** Uncleared rooms are oxidised and green, with their bulbs off. When a room is cleared, its copper turns clean and orange and the lights come on. Everyone can see at a glance where the party has been, and it uses only vanilla blocks.

Palette: copper in all stages, copper bulbs, grates, chains, tuff and deepslate bricks, iron bars, lime and green glass, sea pickles and ochre froglights for glowing vats, campfire smoke for steam.

## 2. How a Run works

1. **Entrance.** Everybody arrives with their own gear, the doors open and the clock starts.
2. **Explore.** Rooms are joined by doors. Clear mobs, solve puzzles, look for secrets.
3. **Find fuses.** The main way is blocked by **pressure doors**. Each needs a **fuse**, dropped by a marked **Foreman** somewhere in the part that is already open.
4. **The Smelter.** The last pressure door leads to a wave room that has to be survived. It opens the lift.
5. **The lift.** Once everybody is in it, it goes down to the boss.
6. **Rank and loot.** Score, then chests.

### Room types

| Room | Per floor | What it is |
|---|---|---|
| Entrance | 1 | Safe, where the party arrives |
| Work hall | 6-12 | Mobs and secrets. The bulk of the map |
| Puzzle | 2-4 | One puzzle each, off the main way |
| Trap | 1 | An obstacle run with a chest at the end |
| Workshop | 1 | Safe. Pick one of three upgrades for the whole party (section 6) |
| Mini-boss | 0-1 | One tough mob, better secrets |
| Smelter | 1 | Waves, always last |

**Layout idea:** a grid of 5 × 5 cells, 32 blocks apart, which is the same footprint as today's maze (16 × 16 cells, 10 apart). Rooms can be 1×1, 1×2, 2×2 or L-shaped. Start with 1×1 and 1×2 only, as the other shapes make generation and building harder.

**Map:** a filled map in the off-hand or last hotbar slot that fills in as rooms are found: grey = seen, orange = cleared, green tick = all secrets found. Vanilla clients can show this.

## 3. The signature mechanic: fumes

One mechanic that belongs to this dungeon and shows up in rooms, traps and bosses.

- Each player has a **Fumes** meter, 0-100, shown in the action bar.
- Green gas, chemical mobs and failed puzzles raise it. Clean air (vents, cleared rooms) lowers it.
- **It is a risk, not just a punishment:**

| Fumes | Effect |
|---|---|
| 0-39 | Nothing |
| 40-79 | **Buzzing:** +15% damage and speed, but healing is halved |
| 80-99 | **Overdose:** +30% damage, losing health slowly, green screen edge |
| 100 | You collapse: a big hit, and the meter drops to 50 |

Good players will ride the 40-79 range on purpose, which gives skilled groups something to master. If it proves too much, the simple version is "gas hurts, vents heal".

## 4. Puzzles

Each floor picks a few at random, never the same one twice in a Run. Rules for all:

- One player can solve any of them; more players make it faster.
- The start position is generated, and always solvable, so a wiki can't give the answer.
- **Failing** floods the room with gas, spawns mobs and costs score. The room can then be reset once.

| # | Puzzle | How it works | How it fails | Size |
|---|---|---|---|---|
| 1 | **Pipeworks** | A wall of pipe tiles. Click to turn them until steam flows from the boiler to the outlet | Time: steam starts flowing after 60 s and leaks wherever the pipe is open | S |
| 2 | **Stuck valves** | 5 valves, 5 gauges. Turning a valve moves its own gauge and its neighbours'. Get every needle in the green | Too many turns | S |
| 3 | **The mixing vats** | Three vats of 8, 5 and 3 buckets. Pour between them until one holds exactly the amount on the order slip | Too many pours | S |
| 4 | **Lying gauges** | Three broken robots each make a claim about which chest is safe. Only one tells the truth | Opening the wrong chest | S |
| 5 | **Steam organ** | Pipes play and light up in a sequence; repeat it. It gets longer over 5 rounds | A wrong note | S |
| 6 | **Tesla relay** | Turn copper rods so a lightning arc jumps from the coil to the receiver, hitting every bulb on the way | Hitting a gas tank | M |
| 7 | **Sorting line** | Coloured canisters come down a belt. Flip switches so each lands in its own vat | 3 in the wrong vat | M |
| 8 | **Crate crane** | Push crates onto pressure plates, Sokoban style. A lever resets it | Can't fail, it only costs time | M |
| 9 | **Gear train** | Gears of different sizes are hidden in the room. Hang them on pegs so the motor turns the door | Can't fail, it only costs time | M |
| 10 | **Reactor shutdown** | Four levers in four corners, to be pulled within a time window while mobs come. The window is long enough for one player to run it alone | Window missed | M |

**Best three to start with: Pipeworks, Stuck valves and Mixing vats.** They fit the theme, are quick to understand, and are cheap: Pipeworks can use the jigsaw's clickable tiles, and all three allow a "fewest moves" score like the jigsaws have.

### Trap rooms

- **Piston hall:** crushers slam in a rhythm, with alcoves to wait in.
- **Vent crawl:** steam jets go off in a pattern you have to read first.
- **Acid floor:** platforms sink into the vat shortly after being stepped on.
- **Conveyor run:** belts pull you towards the grinder while you run against them.

## 5. Mobs

Three families, so players learn what to hit first. All should have a clear warning before their big attack.

### Workers (weak, many)
| Mob | What it does |
|---|---|
| **Fume Addict** | Fast melee. Dies in a small gas puff, so killing five in one spot is a mistake |
| **Rivet Gunner** | Ranged. Three quick rivets, then a loud reload during which it is helpless |
| **Canister Runner** | Runs at you with a leaking tank. Shoot it early and it explodes among its friends |
| **Gas Fitter** | Heals and strengthens others through a hose. Kill it, or break the line of sight |

### Machines (slow, armoured)
| Mob | What it does |
|---|---|
| **Clockwork Hound** | Hunts in pairs and pounces. Winds down after 15 s and must rewind: the time to hit it |
| **Boiler Brute** | Takes little damage from the front, and has a weak valve on its back. Vents steam when low |
| **Tesla Turret** | Fixed in place. Its arc jumps between players standing close together |
| **Scrap Swarm** | Tiny crawling gears that put themselves together into a Brute if left alone too long |

### Experiments (dangerous, few)
| Mob | What it does |
|---|---|
| **Vat Slime** | Splits by colour. Two different colours that touch make an explosion |
| **The Failed One** | Can't be seen well in gas and is only fully visible in clean air. Vent the room first |

### Special
- **Foreman:** a bigger, named version of any worker with a glowing fuse on his back. Always drops the fuse.
- **Mini-bosses:** the **Exo-Welder** (flame cone, shield of hot metal) and the **Quality Inspector** (marks one player as "defective", and all mobs go for them until they reach a vent).

**First set: Fume Addict, Rivet Gunner, Gas Fitter, Clockwork Hound, Boiler Brute.** That covers melee, ranged, support, fast and tank with five models.

## 6. Secrets, traps and upgrades

**Secrets** are what separate an A from an S+. Each work hall has 1-5, and the map shows how many are left:

- Chests behind breakable, rusty grates
- Levers that open a hidden pipe
- A loose gear to bring to a machine in another corner
- Bats in vents, replaced here by small **clockwork birds** to shoot down
- A canister to carry to a cracked wall, on a short fuse

**Mimic:** one chest per Run is a **Press**, a chest that bites. Finding and killing it gives bonus score.

**Blueprints** (from secrets and the Workshop) strengthen the whole party until the Run ends, and stack:

| Blueprint | Per level |
|---|---|
| Reinforced Plating | +5% health |
| Sharpened Cogs | +5% damage |
| Overpressure | +4% attack speed |
| Clean Filters | -10% fumes gained |
| Oiled Joints | +3% speed |

## 7. Gear

**Decided:** the same as in the Winter dungeon. Players bring their own gear, the Allowed Items rule applies, and there are no classes.

What that means for the design:

- **Tune for good gear.** Floor 1 should be fair in enchanted diamond, the deeper floors expect netherite. Mobs get their difficulty from what they do (weak spots, gas, warnings to react to) more than from health alone.
- **Everybody can do everything.** No puzzle, mob or boss may need a certain role or item. Ranged weak spots must also be reachable in melee.
- **Players make their own roles** through what they bring: bow, shield, mace, potions. The mobs should give each of those a moment to shine.
- **Drops matter more.** The items in section 9 are used in the next Run, so they are the progress.

## 8. Floors and bosses

Floors replace Easy / Normal / Hard here: deeper is harder, with a bigger map, new puzzles and a new boss. Beating a floor unlocks the next. Each boss teaches one idea.

| Floor | Theme | Boss | The idea |
|---|---|---|---|
| 1 | Boiler rooms | **Old Bertha** | Manage a meter |
| 2 | Laboratories | **Doctor Vitriol** | Match colours |
| 3 | Assembly line | **The Regulators** | Split damage |
| 4 | Power station | **The Conductor** | Use the arena |
| 5 | The core | **The Grand Machinist** | All of it together |

**1. Old Bertha**, a walking boiler. Her boss bar has a second bar: **pressure**. It rises constantly, and the higher it is, the faster she attacks. Hitting the glowing valves on her sides vents it and stuns her. If it fills up, she explodes: survivable only behind a pillar, and each pillar holds once.

**2. Doctor Vitriol**, a chemist on a gantry. He drinks a red, blue or green flask, turns that colour and takes damage only from the matching counter-agent, scooped from vats around the arena. Below 50% he drinks two at once, and the party has to mix.

**3. The Regulators**, two linked automatons, one hot and one cold. If one dies, the other rebuilds it after 10 s, so both have to fall together. When they stand close together they are stronger, so players have to pull them apart. Works alone, because one player can wear both down in turn.

**4. The Conductor**, who plays the power station like an orchestra. The floor lights up in time with the music just before lightning strikes it. Lure him next to a copper rod when he charges up, and his own lightning breaks his shield. He would use the note block music the mod already plays.

**5. The Grand Machinist**, in three stages:
1. **The terminals:** short versions of the puzzles light up around the room. Some players solve, the others keep the mobs away.
2. **The suit:** he climbs into a giant machine. Break its arms, then its core. Each lost arm removes an attack.
3. **The man:** out of the suit, fast, on an overdose of fumes, while the room fills with gas and the clean area shrinks.

**The Smelter** before each boss needs a face as well: **the Overseer**, a mechanical eye on a rail that drops mobs in waves from claws and comments on how the party is doing.

## 9. Score and loot

Keep the ranks from Winter (D to S+, S+ from 300), so players already know them. Suggested categories:

| Category | Points | From |
|---|---|---|
| Exploration | 0-100 | Rooms cleared (60) and secrets found (40) |
| Skill | 0-100 | 100, less for deaths and failed puzzles |
| Speed | 0-100 | Full marks under the floor's target time |
| Bonus | 0-15 | The Press, all secrets, no failed puzzle |

S+ then needs nearly everything done quickly, and the bonus leaves room for one mistake.

**Loot:** chests get better with rank (Tin, Copper, Brass, Verdigris), and copper chests are already a known sign of better loot. The Winter ceremony takes a minute per player, so shorten it here or let all players choose at the same time: nobody wants to sit through it on their tenth Run of the evening.

**Rewards:**

| Item | Idea |
|---|---|
| **Rivet Gun** | Crossbow that fires bursts and has to vent when overheated |
| **Grapple Hook** | Pulls you to a block |
| **Tesla Gauntlet** | Hits arc to two more mobs |
| **Pressure Hammer** | Mace-like, charges as you walk, bursts on hit |
| **Gas Mask** | Helmet, protects from poison and wither effects |
| **Clockwork Hound** | Pet or cosmetic |
| **Verdigris skins** | Armour and tool skins, by rarity as with the winter skins |
| **Scrap** | Common drop, to trade in for something you choose, so bad luck still counts for something |

## 10. What can be reused

| Need | In winter-dungeons today |
|---|---|
| Queue, board, Run, falling, spectating, tab timer, stats | Works for any Dungeon |
| Random layout | The maze generator joins pieces on a grid; it would need larger cells and room types |
| Clickable tile walls | Jigsaws |
| "Fewest moves" score | `JigsawSolver` as the example for Pipeworks, valves and vats |
| Restoring blocks (copper turning clean) | Run journal |
| Everybody has to be there (the lift) | The barrier walls at the entrances |
| Mobs and bosses with their own models | The Blockbench mobs and Krampus |
| Rank, chests | `RunScore`, loot ceremony |

**New work:** room types and doors with fuses, secrets, the live map, fumes and floor unlocks. The biggest job may not be code but **building**: every work hall has to be built by hand, and a random dungeon feels repetitive with fewer than about 15 of them.

## 11. Suggested first version

Floor 1 only, to find out whether the loop is fun before building the rest:

- 4 × 4 grid, 8 work halls, 1×1 rooms only
- 3 puzzles (Pipeworks, Stuck valves, Mixing vats) and 1 trap room (Piston hall)
- 5 mobs plus the Foreman, and the Smelter
- Old Bertha
- Secrets, score and rank, with the simple loot chests
- **Leave out at first:** the live map, blueprints, the other floors, and the risky half of fumes

After that, in this order: the map, floor 2, blueprints, floors 3-5.

## 12. Questions to decide

1. **Floors or Difficulties?** Suggestion: floors, with an "Overclocked" version of each later as the hard mode.
2. **How often can it be played?** Winter has a cooldown, and only one Run per Dungeon at a time. A dungeon meant for repeating needs several Runs side by side, which is a big change, so decide it early.
3. **Failed puzzles:** one retry (suggested), or lost for good as in SkyBlock?
4. **Where does it live?** The mod is called winter-dungeons. Either the new dungeon goes in as is, or the shared parts move to a module of their own first.
5. **Name:** The Verdigris Works, The Undercroft, Fume City, Cogfall?
