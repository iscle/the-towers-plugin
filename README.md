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
| `the-towers-<version>-mc1.13+.jar` | 1.13.2 to 26.x |

Tested in game on 1.7.10, 1.12.2, 1.13.2, 1.16.5, 1.20.4, 1.21.4 and 26.1.2. On
26.4.1 only starting up and resetting the map were tested.

## Installation

1. Put the jar for your server version in `plugins/`.
2. Unzip the original map and put its `The Towers` folder in the server
   directory, next to your main world. It can't be the main world itself.
3. Start the server. The plugin loads the world and saves a clean copy of it to
   restore from.

Players are sent to the lobby when they log in. If your server has other worlds,
set `lobby.join-on-login: false` and let players use `/towers join` instead.
Their inventory is put away when they enter the game and given back when they
leave.

If the map has already been played on, replace it with a clean copy before the
first start. If you do it later, run `/towers template capture` afterwards.

## How to play

Each team scores by jumping into the scorebox above the other team's spawn. The
first team to 10 points wins. Everything works from the map's own pressure
plates, so players never need a command.

The plugin also enforces the rules from the map's book. Players can't:

- change the other team's spawn, or the quartz around their own scorebox
- break the chests on the other team's side
- build near the observer deck
- wear the other team's armour

Everywhere else except the lobby, building is free.

After a win, everyone gets creative mode and TNT for 20 seconds, and then the
map resets.

## Commands

The main command is `/towers`, or `/tt` for short.

| Command | Description |
| --- | --- |
| `join [red\|blue]` | Join a team, or the smaller one if you don't pick |
| `leave` | Go back to the lobby, or leave the game if you are already there |
| `observe` | Go to the observer deck |
| `ready` | Toggle whether you are ready |
| `status` | Show the match state and scores |
| `stats [player]` | Show a player's statistics |
| `top` | Show the points leaderboard |

Each of these needs its own permission, such as `towers.start`:

| Command | Description |
| --- | --- |
| `start` | Start a match now |
| `stop` | Abort the match and reset the map |
| `reset` | Reset the map now |
| `setteam <player> <red\|blue\|none>` | Move a player to a team |
| `template [capture]` | Show or replace the clean copy of the map |
| `baseline` | Save the current chest contents as the ones to restore |
| `purge-legacy [confirm]` | Remove the map's old command blocks and redstone |
| `reload` | Reload the language and the messages |

## Permissions

These work with LuckPerms or any other permissions plugin.

| Permission | Allows | Default |
| --- | --- | --- |
| `towers.play` | Joining a team | everyone |
| `towers.observe` | Going to the observer deck | everyone |
| `towers.moderator` | `start`, `stop`, `reset`, `setteam` and `towers.visit` | nobody |
| `towers.admin` | Everything | operators |
| `towers.<command>` | One admin command, such as `towers.start` | nobody |
| `towers.visit` | Walking around the arena without joining the game | nobody |
| `towers.build` | Editing the map between matches, plus `towers.visit` | nobody |

For example, with LuckPerms: `/lp group helpers permission set towers.moderator`.

## Configuration

`config.yml` holds the match rules, reset options and map coordinates. Restart
the server after changing it.

Set `language: es` to play in Spanish. The text is in `messages.yml` for English
and `messages_es.yml` for Spanish. To apply a change to the language or the text,
run `/towers reload`. For any other language, translate a copy of `messages.yml`
and name it `messages_<language>.yml`.

### Map reset

`reset.strategy` chooses how the map is restored:

- `WORLD_SWAP` unloads the world, copies the original region files back and
  loads it again. This is an exact restore, but it needs a second world to move
  players to in the meantime.
- `ROLLBACK` undoes the recorded block changes without unloading the world. It
  can miss changes that Bukkit has no event for. On older versions, the map's
  few custom fireworks also come back as plain ones if someone took them.
- `AUTO`, the default, uses `WORLD_SWAP` when it can and `ROLLBACK` otherwise.

If the server crashes during a match, the map is restored on the next start.
With `ROLLBACK`, the last second before the crash may be missed.

## Building

```bash
./gradlew build      # jars end up in build/libs
./gradlew checkAll   # tests, plus a check that the Bukkit API calls exist
```

`checkAll` needs Python 3.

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
