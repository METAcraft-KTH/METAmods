# End Opening

A server-wide event that opens the End for everyone at once at one stronghold. The buffed dragon comes from a separate datapack and isn't part of this mod.

The first version is the maximum version, to be toned down once it has been seen on the server.

## Flow

| Phase | Started by | What happens |
| --- | --- | --- |
| Prepared | `/end-opening prepare [near] [seed]` | Finds the portal room of the stronghold nearest `near` (vanilla or Enderscape), backs up the area and carves the shaft over a few seconds. The End is locked. Running it again re-rolls the shaft; `unprepare` puts the ground back. |
| Gathering | `/end-opening start [minutes]` (default 10) | The boss bar counts down for everyone. Players near the site see the count at the portal on their action bar, night, a violet tint and the nebula with its orbiting eyes, all building with the timer. A locator bar eye points at the portal. |
| Animating | Timer runs out | The eyes dive down the shaft one every 1.5 s and settle into the frame. |
| Lit | Last eye lands | Violet light flares from the portal's edges, with lightning round the rim (visual only), the portal sound and a dragon growl, and "The End is open" on the action bar. The End is unlocked. |
| Done | First dragon death, or `skip` | The nebula collapses into the shaft and the night lifts. The End behaves like vanilla. |

Other commands: `stop` undoes what the event did at the frame and locks the End again (the shaft stays), `skip` moves to the next phase, and `join` puts a player on the shaft's rim once the portal is lit, unless they are in the End (game rule `end_opening:allow_join`).

State is saved per world, so a restart mid-event carries on.

## The shaft

A permanent, noise-shaped chasm from the surface to a round chamber round the frame. A ledge path winds down its walls, and the End bleeds into the rock further down (end stone, obsidian, crying obsidian near the bottom). Fluids and falling blocks round the walls are sealed; over the sea it is walled up to the waterline. Anyone falling far enough in it to be hurt glides down with slow falling instead.

## Rules for the visuals

- Vanilla assets first: the frame-eyes use the vanilla frame-eye texture, and the locator icon the vanilla ender eye.
- Custom art only where nothing exists (the nebula, the light), at the game's own 16 pixels a block.
- Text-display glyphs for flat translucent things, so they are lit evenly; item models for the eyes.
- No core shaders. The only post effect is the tint, in ten strengths, since the server can't set a uniform.
- Night is per player and client-side only; the server's clock, the day counter and mob spawning are untouched.
- Titles cover the view, so messages go on the action bar.

## Open questions

- Whether slow falling in the shaft stays on after the event.
- How it all looks under Iris.
- `prepare` has a lag spike of a few seconds: fine for an admin well before the event, not while players are on.
