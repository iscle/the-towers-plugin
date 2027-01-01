# The Towers

A Bukkit/Spigot plugin that runs the 2013 Minecraft PvP map **The Towers** by
Quijx as a minigame. It replaces the map's command blocks, enforces the rules
and restores the map after every match.

## Get the original map

- [Author's download](http://www.mediafire.com/download.php?ueljjm774oni5yz) (MediaFire)
- [Copy in this repository](<original-map/The Towers (beta 1.0).zip>), kept in
  case the original link goes away

The copy is the unmodified file from that link: 1,037,986 bytes, SHA-256
`6063057218f94c86696cfef917af1122921a16687f0d4767bbf86f266323004a`. It belongs
to Quijx and is not covered by this repository's licence.

## Supported versions

| Jar | Minecraft |
| --- | --- |
| `the-towers-<version>-mc1.7.10-1.12.2.jar` | 1.7.10 to 1.12.2 |
| `the-towers-<version>-mc1.13+.jar` | 1.21.3 to 1.21.11 |

Known problems:

- The second jar does not work on 1.13 to 1.21.1 yet, despite its name.
- It also refuses to start on Minecraft 26.x.
- On 1.7.10 matches work, but player statistics are not saved.
- Joining the server clears a player's inventory and sends them to the lobby, so
  don't add the plugin to a server with other game modes.

## Installation

1. Put the jar for your server version in `plugins/`.
2. Unzip the original map and put its `The Towers` folder in the server
   directory, next to your main world. It can't be the main world itself.
3. Start the server. The plugin loads the world and saves a clean copy of it to
   restore from.

If the map has already been played on, replace it with a clean copy before the
first start. If you do it later, run `/towers template capture` afterwards.

## How to play

Each team scores by jumping into the scorebox above the other team's spawn. The
first team to 10 points wins. Everything works from the map's own pressure
plates, so players never need a command.

The plugin also enforces the rules from the map's book:

- No building inside the towers or near the observer deck.
- Supply chests can't be broken.
- You can't wear the other team's armour.

Building outside the arena and placing water or lava are blocked too.

After a win, both teams get creative mode and TNT for 20 seconds, and then the
map resets.

## Commands

The main command is `/towers`, or `/tt` for short.

| Command | Description |
| --- | --- |
| `join [red\|blue]` | Join a team, or the smaller one if you don't pick |
| `leave` | Go back to the lobby |
| `observe` | Go to the observer deck |
| `ready` | Toggle whether you are ready |
| `status` | Show the match state and scores |
| `stats [player]` | Show a player's statistics |
| `top` | Show the points leaderboard |

These need the `towers.admin` permission:

| Command | Description |
| --- | --- |
| `start` | Start a match now |
| `stop` | Abort the match and reset the map |
| `reset` | Reset the map now |
| `setteam <player> <red\|blue\|none>` | Move a player to a team |
| `template [capture]` | Show or replace the clean copy of the map |
| `baseline` | Save the current chest contents as the ones to restore |
| `purge-legacy [confirm]` | Remove the map's old command blocks and redstone |
| `reload` | Reload `messages.yml` |

## Configuration

`config.yml` holds the match rules, reset options and map coordinates. Restart
the server after changing it. `messages.yml` holds all the text and can be
reloaded with `/towers reload`.

### Map reset

`reset.strategy` chooses how the map is restored:

- `WORLD_SWAP` unloads the world, copies the original region files back and
  loads it again. This is an exact restore, but it needs a second world to move
  players to in the meantime.
- `ROLLBACK` undoes the recorded block changes without unloading the world. It
  can miss changes that Bukkit has no event for.
- `AUTO`, the default, uses `WORLD_SWAP` when it can and `ROLLBACK` otherwise.

`WORLD_SWAP` also brings back anything `/towers purge-legacy confirm` removed.
To keep it removed, run `/towers template capture` right after the purge.

If the server crashes during a match, the map is restored on the next start.
With `ROLLBACK`, the last changes before the crash may be missed.

## Building

```bash
./gradlew build      # jars end up in build/libs
./gradlew checkAll   # tests, plus a check that the Bukkit API calls exist
```

`checkAll` needs Python 3 and a JDK on the `PATH`.

| Module | Contents |
| --- | --- |
| `core` | The game itself, compiled against the 1.7.10 API |
| `platform-api` | Interfaces for everything that differs between versions |
| `platform-mc1_7`, `platform-mc1_13` | Their implementations |
| `plugin-mc1_7`, `plugin-mc1_13` | The two jars |

There are two jars because Minecraft 1.13 replaced numeric block ids, and no
single Bukkit API covers both sides of that change.

## Credits

The Towers was made by Quijx, with thanks in its book to nocxx, Felix757575,
louisxp3, SethBling and everyone who playtested it.

The plugin is released under the [MIT licence](LICENSE). The map in
`original-map/` is not.
