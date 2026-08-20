# The Towers

A Bukkit/Spigot plugin that runs the classic 2013 Minecraft PvP map
**The Towers** (by [Quijx](https://www.youtube.com/results?search_query=quijx+the+towers))
as a proper minigame, and puts the map back exactly the way it was after every
match.

The original map is a marvel of its era: about **120 command blocks** wired to
always-on redstone clocks, driving `@a[...]` selector queries every single tick
to detect scoring, joins, respawns and the countdown. That works on a
single-player world in 1.5. On a modern multiplayer server it burns CPU whether
anyone is playing or not, and it leaves the map wrecked after the first game.

This plugin replaces all of it.

---

## What it does

| The original map | This plugin |
| --- | --- |
| ~120 command blocks on redstone clocks, ticking forever | Event-driven; a single 1-second housekeeping task |
| `@a[x,y,z,r=2]` scorebox scan every tick, per player | Scorebox check only when a player crosses a block boundary |
| Two vanilla item spawners ticking constantly | Scheduled spawners with a nearby-player check and an entity cap |
| Rules printed in a book, enforced by the honour system | Rules enforced by the server |
| No way to undo a match | Byte-exact map restore between matches |
| Scores in vanilla scoreboard objectives | Per-player sidebar, boss bar, persistent stats in SQLite |

Gameplay is otherwise **faithful to the original**: same lobby, same pressure
plates, same towers, same scoreboxes, same 10-point target, same anti-spawn-camp
effects, same post-win creative-and-TNT celebration.

### Enforced rules

The map's rule book asked players to follow five rules. All five are now
enforced:

- No building inside either tower (covers both "no building in the opponents'
  spawn" and "no building in the quartz scorebox on your side").
- Supply chests cannot be broken.
- No building near the observer deck.
- You cannot wear the other team's armour — team leather armour is tagged with
  a persistent-data key, so it is identity, not dye colour, that is checked.
- Observers cannot be hit, cannot pick items up, and cannot be reached.

---

## Restoring the map

This is the part that actually matters for running the map on a real server,
and the plugin ships two strategies.

### `WORLD_SWAP` (default)

On first enable the plugin copies the pristine world folder to
`plugins/TheTowers/template/<world>/`. To reset, it:

1. parks every player in a fallback world,
2. unloads the arena world **without saving**,
3. copies the pristine `region/`, `entities/` and `poi/` `.mca` files back over
   the live ones (off the main thread — the world is unloaded, so nothing can be
   reading them),
4. loads the world again and teleports everyone back.

The restored map is **byte-for-byte the map the author shipped**. Nothing is
replayed, so there is no category of block change that can survive the reset —
no missed event, no exotic block mutation, no plugin that bypassed the Bukkit
event system.

Only the region files a match actually touched are copied. For this map that is
four files, about 4 MB, so a reset is a file copy plus one world load. The set of
dirty regions is derived from the change journal *plus* the configured arena,
lobby and observer regions, so a player who bridges somewhere unexpected still
gets that region restored.

Requirements: the arena must **not** be the server's main world (Bukkit cannot
unload that one), and a second world must exist to park players in. Both are
checked up front, and the plugin falls back to `ROLLBACK` with a clear log line
rather than failing halfway through.

The template is captured atomically — built in a staging directory, marked
complete, then swapped in — so an interrupted capture can never leave the
plugin with a half-copied "pristine" map. The world is saved and auto-save is
paused for the duration, so the files being copied match the world the server
has in memory.

If a reset fails for any reason, the plugin goes **idle** rather than reopening
the lobby: nobody plays on a half-restored map, and the console says what to do.

### `ROLLBACK`

Every block a match touches is journalled (first write wins, so placing and
breaking the same block a thousand times costs one entry), then replayed in
reverse at match end, batched across ticks. Zero downtime, cost proportional to
what players changed rather than to the size of the map.

The honest caveat: Bukkit has no catch-all "a block changed" event, so this is
only as complete as the set of events the plugin hooks — which is every path I
know of (place, break, multi-place, buckets, explosions, pistons, ignite, burn,
fade, form, spread, fluid flow, entity block changes), but "every path I know
of" is not the same as "every path". Container contents are restored separately
from a captured baseline.

**If an exact restore matters, use `WORLD_SWAP`.** `ROLLBACK` is there for
servers that cannot afford a world reload, and as the crash-recovery fallback.

### Crash safety

The journal is mirrored into SQLite in batches. If the server dies mid-match,
the next startup notices the unfinished match and cleans up — with a full world
swap when a template exists, or by replaying the journal when it does not.

---

## Requirements

- Spigot or Paper **1.21+** (built against the 1.21.4 API)
- **Java 21**
- The map folder placed next to your main world — it must not *be* the main
  world, because `WORLD_SWAP` needs to unload it

The map itself is from Minecraft 1.5. A modern server converts it on the fly;
no manual conversion step is needed. Verified on Paper 1.21.4.

---

## Installation

1. Drop `the-towers-<version>.jar` into `plugins/`.
2. Put the map folder in the server directory, next to your main world. The
   folder name must match `world:` in the config (default `The Towers`).
3. Start the server. The plugin loads the world itself — no Multiverse
   required — then captures a pristine template and a container baseline.
4. Optional but recommended: `/towers purge-legacy confirm` strips the original
   command blocks, their redstone clocks and the map's two vanilla item
   spawners out of the hidden control rooms, so nothing double-drives the game.
   The pressure plates and buttons players actually touch are left alone — the
   plugin reads them.

> If the map was already played on before you installed the plugin, restore a
> clean copy of the world folder first, then run `/towers template capture`.
> The template is the definition of "pristine"; it is only as clean as the map
> was when it was captured.

### Verified behaviour

On Paper 1.21.4 with the original 2013 map folder, from a cold start:

```
[TheTowers] World 'The Towers' is not loaded; loading it from disk
[TheTowers] Captured container baseline: 37 container(s) from 48 chunks and 40 block entities
[TheTowers] Captured pristine world template at plugins/TheTowers/template/The Towers
...
[TheTowers] World swap restored 5 region file(s) in 135ms
```

A block placed in the arena mid-match is gone again after the reset, and the
whole restore — evacuate, unload, copy, reload — takes well under a second on
this map.

---

## Commands

`/towers` (alias `/tt`)

| Command | Permission | Description |
| --- | --- | --- |
| `join [red\|blue]` | `towers.play` | Join a team; auto-balances when omitted |
| `leave` | `towers.play` | Back to the lobby |
| `observe` | `towers.play` | Move to the observer deck |
| `ready` | `towers.play` | Toggle your ready flag |
| `status` | `towers.play` | Match state, scores, active reset strategy |
| `stats [player]` | `towers.play` | Lifetime statistics |
| `top` | `towers.play` | Points leaderboard |
| `start` | `towers.admin` | Force-start a match |
| `stop` | `towers.admin` | Abort the match and reset |
| `reset` | `towers.admin` | Roll the map back now |
| `template [capture]` | `towers.admin` | Inspect or re-capture the pristine template |
| `baseline` | `towers.admin` | Re-capture pristine chest contents |
| `purge-legacy [confirm]` | `towers.admin` | Strip the original command-block machinery |
| `setteam <player> <team>` | `towers.admin` | Move a player to a team |
| `reload` | `towers.admin` | Reload `messages.yml` |

Players never need the commands — every action is also on the map's original
pressure plates.

---

## Configuration

`config.yml` is fully commented and holds every coordinate, all of which were
extracted from the original map's command blocks, signs and block data, so the
defaults reproduce the original 1:1.

Things worth changing:

```yaml
match:
  target-points: 10        # the rule book's "score 10 points"
  countdown-seconds: 10
  time-limit-seconds: 0    # 0 = no limit

reset:
  strategy: AUTO           # WORLD_SWAP | ROLLBACK | AUTO
  fallback-world: ""       # empty = first loaded world that is not the arena
```

`messages.yml` is [MiniMessage](https://docs.advntr.dev/minimessage/format.html)
formatted and reloadable at runtime.

---

## Map reference

Extracted from the world files, in case you want to edit the map or the config.

| | Blue | Red |
| --- | --- | --- |
| Tower spawn | `-84.5, 192, 1152.5` | `84.5, 192, 1152.5` |
| Scorebox (enemy scores here) | `x -85..-83, y 200..203, z 1151..1153` | `x 83..85, y 200..203, z 1151..1153` |
| Ready room | `-19.5, 64, 992.5` | `19.5, 64, 992.5` |
| Respawn room | `-40.5, 64, 1024.5` | `40.5, 64, 1024.5` |
| Join plate | `-8, 65, 1024` | `8, 65, 1024` |
| Leave plate | `-16, 65, 992` | `16, 65, 992` |
| Ready plate | `-21, 64, 986` | `21, 64, 998` |

- Lobby spawn `0, 64, 1024`; observer deck `0, 197, 1085`, exit plate
  `0, 197, 1083`.
- Arena occupies `x -87..87, y 183..209, z 1135..1169`, held up by nether-brick
  fence pillars running all the way down to `y = 0`.
- Middle towers at `x = 0`: beacon at `z = 1152`, iron spawner at `z = 1138`,
  XP-bottle spawner at `z = 1166`.

---

## Building

```bash
./gradlew build
# -> build/libs/the-towers-<version>.jar
```

The Gradle toolchain pulls Java 21 automatically. Dependencies are shaded and
relocated; SQLite natives are trimmed to the platforms a server actually runs
on.

---

## Architecture

```
dev.iscle.thetowers
├── TheTowersPlugin        entry point; wires the graph, nothing else
├── di/TowersGraph         Metro dependency graph, validated at compile time
├── config/                typed, immutable snapshot of config.yml
├── model/                 Cuboid, GameTeam, GameState, TowersPlayer, ...
├── game/                  match state machine, teams, scoring, respawns
├── arena/                 region lookups, item spawners
│   └── reset/             the restore engine (both strategies)
├── ui/                    MiniMessage, sidebar, boss bar
├── listener/              every Bukkit hook, one file per concern
├── command/               /towers
├── storage/               SQLite, repositories
└── util/                  scheduling, position packing, item helpers
```

Dependency injection is [Metro](https://github.com/ZacSweers/metro), a
compile-time DI compiler plugin: the whole object graph is built and validated
by the Kotlin compiler, so a missing or ambiguous binding is a build failure
rather than a server crash on startup. There is no reflection and no runtime
container.

Notes on the performance-sensitive parts:

- Block positions are packed into a single `Long` (26/12/26 bits) so the journal
  uses a primitive-keyed map instead of allocating a `Location` per block.
- The movement listener bails out after three integer comparisons for players
  who did not cross a block boundary.
- Sidebars are only rewritten when a visible value actually changed.
- All disk and database work happens off the main thread; the one place that
  must be synchronous (opening the database at startup) is explicit about it.

---

## Credits

The map is **The Towers by Quijx** (2013), with thanks — per its in-game book —
to nocxx, Felix757575, louisxp3, SethBling and everyone who playtested it. This
plugin only re-implements its logic; the map itself is the original author's
work.

## Licence

MIT.
