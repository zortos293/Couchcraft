<p align="center">
  <img src="docs/assets/readme/couchcraft-mark.png" alt="Couchcraft logo: four player-coloured panes in a dark frame" width="96" height="96" />
</p>

<h1 align="center">Couchcraft</h1>

<p align="center"><strong>Real split-screen co-op for Minecraft Java. One game, one window, up to four players.</strong></p>

<p align="center">
  <a href="https://github.com/Alomare/Couchcraft/releases/latest">
    <img src="https://img.shields.io/badge/Download-Mod_jar-FFC400?style=for-the-badge&logo=github&logoColor=white&labelColor=111111" alt="Download the mod" />
  </a>
  <img src="https://img.shields.io/badge/Minecraft-26.4.1-16A05A?style=for-the-badge&labelColor=111111" alt="Minecraft 26.4.1" />
  <a href="https://fabricmc.net/use/"><img src="https://img.shields.io/badge/Fabric_Loader-0.20.1+-DBD0B4?style=for-the-badge&labelColor=111111" alt="Fabric Loader 0.20.1 or newer" /></a>
  <a href="https://x.com/Zortosdev"><img src="https://img.shields.io/badge/Follow-@Zortosdev-FFFFFF?style=for-the-badge&logo=x&logoColor=white&labelColor=111111" alt="Follow @Zortosdev on X" /></a>
</p>

<p align="center">
  <a href="https://github.com/Alomare/Couchcraft/releases"><img src="https://img.shields.io/github/downloads/Alomare/Couchcraft/total?style=for-the-badge&label=Downloads&color=FFC400&labelColor=111111" alt="Total downloads" /></a>
  <a href="https://github.com/Alomare/Couchcraft/stargazers"><img src="https://img.shields.io/github/stars/Alomare/Couchcraft?style=for-the-badge&label=Stars&color=2F5BFF&labelColor=111111" alt="GitHub stars" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-E5372B?style=for-the-badge&labelColor=111111" alt="MIT license" /></a>
</p>

<p align="center">
  <a href="#get-couchcraft">Download</a> ·
  <a href="#play">Play</a> ·
  <a href="#inside-the-mod">Features</a> ·
  <a href="#works-with">Works with</a> ·
  <a href="#controller-settings">Controllers</a> ·
  <a href="#how-it-works">How it works</a> ·
  <a href="#build-from-source">Build</a>
</p>

<p align="center">
  <img src="docs/assets/readme/four-players.jpg" alt="Four Minecraft players in one window, split into quarters, each with their own view, hotbar and colour-coded border." width="100%" />
</p>

<p align="center"><em>Four players, one Minecraft window. A real in-game capture, not a mockup.</em></p>

I got tired of co-op mods that start a second copy of the game, tile two windows, and fall over the moment
something goes wrong. So I built split screen into the game itself. Couchcraft runs every player inside **one
Minecraft client**: one process, one window, one world. Plug in a controller, press START, and the screen splits,
like the console editions used to.

> [!TIP]
> This is a fork of [zortos293/Couchcraft](https://github.com/zortos293/Couchcraft) that ports it to Minecraft 26.4.1
> and makes it work on the Vulkan renderer, with Sodium and with Iris shaders. It also adds a choice of which screen
> each player gets.

> [!NOTE]
> There is no second launcher, no second client and no second window. Each extra player is a real player on your
> world's built-in server, with their own camera, HUD, menus, inventory and progress, all inside the same game.

> [!IMPORTANT]
> Couchcraft is a client mod for **Minecraft Java 26.4.1** on **Fabric Loader**. You don't need Fabric API. Extra
> players can join any singleplayer world, including one you've opened to LAN. They can't join online servers,
> because every player there needs their own Minecraft account.

> [!WARNING]
> This is an alpha. It has been tested with up to four players on Vulkan and OpenGL, with and without Sodium and Iris.
> Every extra player renders the world again, so lower your render distance if the frame rate drops.

## Get Couchcraft

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft 26.4.1.
2. Download `couchcraft-<version>.jar` from [Releases](https://github.com/Alomare/Couchcraft/releases/latest).
3. Put it in your `.minecraft/mods` folder and start the game with the Fabric profile.

Any controller that SDL3 recognises works: Xbox, DualSense / DualShock, Switch Pro, 8BitDo and most others.
Minecraft already ships SDL3, so there's nothing extra to install.

## Play

1. Open a singleplayer world.
2. Plug in a controller and press **START**. The screen splits and asks *Who's playing?*
3. Pick your profile and press **A**. The profile you used last time on that controller is already selected, so
   it's usually just START, A. Player 2 spawns next to you with everything they had last time.
4. Do the same for players 3 and 4. Two players stack top and bottom (switchable to side by side); three get a
   wide top view and two below; four get a quad. Anyone can take another player's spot: pick a **Screen** for them
   in the Couch Co-op settings and the two swap.
5. To leave, hold **BACK + START**. Everyone else keeps playing.

| Action | Controller |
| --- | --- |
| Move / look | Left stick (analog) / right stick |
| Jump · Drop · Pick block · Inventory | A · B · X · Y |
| Attack / Use | RT / LT |
| Hotbar | LB / RB |
| Sprint · Sneak (toggle) | L3 · R3 |
| Pause · Player list | START · BACK |
| Perspective · Swap hands | D-pad ↑ · D-pad ↓ |
| **In menus** | Stick moves a cursor, A click, X shift-click, Y right-click, B back, D-pad nudges one slot |
| **Leave the game** | Hold BACK + START |

**Player 1** can play on keyboard and mouse, a controller, or both at once. Press **BACK** on any free
controller to make it P1's, at any time, also to switch P1 from one controller to another. Keyboard and mouse
never switch off for P1. Only P1 can use them.

| Shortcut | Does |
| --- | --- |
| <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>C</kbd> | Open the controller settings (also from the title screen) |
| <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>J</kbd> | Add a player without a controller; they can pick one up with START later |
| <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>K</kbd> | Remove the last player |
| <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>L</kbd> | Switch the two-player layout: stacked ↔ side by side |

## Inside the mod

These are captures from the game running the mod.

### Everyone gets their own menus

![Player 2 browsing the creative inventory with a controller cursor in the bottom half of the screen, while Player 1 keeps playing in the top half.](docs/assets/readme/guest-inventory.jpg)

Each player has their own inventory, chests, pause menu and death screen, drawn in their part of the screen.
Controller players get a cursor in their own colour.

### Different worlds, same couch

![Two players side by side: one in an Overworld forest by a river, the other in the Nether next to lava.](docs/assets/readme/nether-split.jpg)

Players don't have to stay together. One of you can be in the Nether while the others build in the Overworld.

### Profiles: your save comes back with you

Every player is a real player on your world, so their inventory, armour, XP, advancements, statistics and spawn
point are saved with the world, the same way as in multiplayer. Guests keep that save in a **profile**:

- When you join, pick your profile. Couchcraft remembers which controller each profile last played on and
  suggests it (★), so next time it's just START, A.
- Make a new profile from the picker, or rename one. On a controller, type with the on-screen keyboard; on a
  keyboard, just type.
- **Renaming keeps your save.** A profile has a fixed ID that never changes, and that ID is what your worlds save you
  under. Rename *Player2* to *Steve* and Steve still has Player2's diamonds.
- Each profile has its own save in every world you play, so the same profile can be in three different worlds.

Profiles live in `config/couchcraft-profiles.json`. The host plays as their own Minecraft account, as always.

### House rules

- **Pause is a vote.** The world only freezes when everyone is in a pause menu. One player checking the menu
  doesn't stop the others.
- **Every sound once.** Each player's copy of the world hears the same sounds, so Couchcraft drops the duplicates and
  plays each sound from the nearest player's point of view.
- **Leaving is personal.** When a guest picks *Save and Quit*, gets kicked, or holds BACK + START, only that guest
  leaves. When the host quits, everyone's progress is saved.
- **Guests share the cheats.** If the world has cheats on, guests can use commands too.
- **Controllers count as input.** Minecraft drops to 30 FPS, then 10, when it thinks nobody is playing. Controller
  input now counts as playing, so a couch on controllers never gets throttled.

## Works with

- **Vulkan and OpenGL.** Pick either renderer in Minecraft's video settings. Couchcraft does the same thing on both.
- **Sodium.** Each player gets their own Sodium world renderer, so its chunk meshing and culling work per view.
- **Iris and shader packs.** Each player gets their own shader pipeline, so a player in the Nether and one in the
  Overworld both see the pack as intended. Tested with Complementary Reimagined and Unbound, BSL, Bliss, Photon, Solas,
  Sildur's Vibrant, MakeUp UltraFast, Miniature, PSX-Core, superDuperVanilla and Vanilla-Remake.
- **Xaero's Minimap.** Every player gets their own minimap.
- **JourneyMap.** Maps for player 1 and shows its minimap in player 1's view only.
- **Dynamic Crosshair.** Each player's crosshair follows what that player is looking at.
- **Sound Physics Remastered.** Its reverb and occlusion pause while the screen is split, and come back when you
  play alone.

These also went through the same four-player test runs without trouble: Lithium, ImmediatelyFast, Entity Culling,
C2ME, FerriteCore, Jade, JEI, AppleSkin, EMF and ETF, 3D Skin Layers, LambDynamicLights, Dynamic FPS, Sodium Extra
and a few more.

How fast is it? On an RX 9060 XT at 1600×900, four players in a busy scene run at about 140 FPS on plain Vulkan and
about 45 FPS with Complementary Reimagined. Four players cost three to four and a half times one player.

## Controller settings

Open them from the pause menu (**Couch Co-op…**) or with <kbd>Ctrl</kbd> + <kbd>Shift</kbd> + <kbd>C</kbd>.

<p align="center">
  <img src="docs/assets/readme/settings.jpg" alt="The Couch Co-op settings screen open in Player 1's half of the screen, listing each player with their controller and a Vibrate button." width="100%" />
</p>

- **Profiles.** Every saved profile, who's playing on it right now, *Rename* (and delete), and *New profile*.
- **Players.** Every player with their colour and what they play with. Pick a controller for any player; if
  another player holds it, the two swap. P1's *Keyboard only* means no controller. **Screen** chooses which part of
  the window a player gets (Top left, Bottom, ...); whoever had it moves to the old spot. Add or remove players here.
- **Controllers.** Every connected controller, numbered, with its owner. A light next to it turns green while you
  press anything on it. **Vibrate** buzzes the controller and blinks its light bar or player LED, so you can tell
  which one is which.
- **Settings.** Look speed, invert look, stick deadzone, menu cursor speed, rumble on damage, the join hint and the
  two-player layout.

Controllers also light up in their player's colour (light bar or player LED), and rumble when that player takes damage.

<details>
<summary><strong>Config file</strong></summary>

`config/couchcraft.json` is created on first launch. The settings screen edits the same values.

| Key | Default | Meaning |
| --- | --- | --- |
| `twoPlayerLayout` | `STACKED` | `STACKED` (P1 on top) or `SIDE_BY_SIDE` |
| `guestNames` | `Player2..4` | Only used once, to create the first profiles. Manage profiles in the settings screen. |
| `guestsInheritCheats` | `true` | Guests may use commands when the world allows them |
| `lookSpeedYaw` / `lookSpeedPitch` | `280` / `190` | Full-tilt turn speed, degrees per second |
| `invertLookY` | `false` | Invert vertical look |
| `stickDeadzone` | `0.16` | Stick deadzone |
| `cursorSpeed` | `300` | Menu cursor speed, GUI pixels per second |
| `rumble` | `true` | Rumble on damage |
| `showJoinHint` | `true` | "START to join" hint while a controller is free |

</details>

## How it works

Minecraft's client is built around one player: one `player`, one `level`, one `GameRenderer`, one `Gui`.
Couchcraft gives every player a `PlayerContext` that holds their copy of all of those, and swaps it in for the short
moment that player is being ticked, drawn or sent a packet.

- **Network.** Each guest logs into your world's built-in server over its own in-memory connection, the same way
  the host does. The server sees ordinary players, which is why saving, permissions and advancements just work.
- **Ticks.** The game ticks once per player. Music, the sound engine and textures tick once.
- **Rendering.** Minecraft 26.4 renders in update → extract → render phases. Each runs once per player inside a
  *virtual window*: the game is told the window is that player's viewport, so the camera, GUI scale, menus and
  render targets size themselves. The finished frames are copied into one window-sized image with plain GPU copies.
- **Input.** Keyboard and mouse belong to P1, with the mouse remapped into P1's part of the screen. Controllers are
  read through SDL3's gamepad API, which Minecraft already ships, and drive each player's own key bindings, analog
  movement, camera and menu cursor.
- **Sodium and Iris.** Because each player already has their own world renderer, Sodium builds one per player, and
  Iris gets one shader pipeline per player, created and destroyed with that player's view.
- **Shared state.** A few things vanilla keeps once per game are made per player: post effects (entity outlines,
  blur), the terrain sampler, and the options each player's connection reports to the server (render distance).
  Mods that assume one player get small compat patches, which only load when that mod is installed.

## Build from source

You need JDK 25.

```sh
git clone https://github.com/Alomare/Couchcraft.git
cd Couchcraft
./gradlew build
```

The jar ends up in `build/libs/`. To run a development client:

```sh
./gradlew runClient                  # dev client with the mod
./gradlew runClient -PcouchGuests=1  # adds one guest once you're in a world
./gradlew runClient -PcouchDev=Test  # automated test session (see below)
```

`-PcouchDev=<world>` creates or opens that world, plugs in virtual SDL controllers and plays a scripted session:
joining, walking, looking, menus, two-, three- and four-player layouts, death, the Nether, resizing, leaving, the host
quitting, rejoining, P1 on a controller, switching controllers and the settings screen. It writes captures to
`run/couchcraft-dev/`.

Add `-PcouchSuite=gameplay` for a four-player script in a fixed-seed world. It covers an arena of block entities, fluids,
portals and mobs, status effects and screen overlays, spectating mobs, block interactions on a controller, the Nether and
the End (dragon fight and credits), graphics settings changes and a stress pass. `-PcouchSuite=shaders` cycles through every
shader pack in `run/shaderpacks/`. `-PwithSodium` puts Sodium on the dev client, and `-PwithIris` puts Sodium and Iris on
it. The scripts log their checks as `CHECK PASS`/`CHECK FAIL` and frame-time samples as `PERF`.

## Known limits

- Extra players can join singleplayer and LAN-host worlds, not online servers.
- Every extra player renders the world again, so four players cost three to four and a half times the work of one.
  With Iris, each player has a full shader pipeline (render targets, shadow map), so GPU memory grows with players.
- On OpenGL with Iris, a player joining or changing dimension freezes the game for a few seconds while their pipeline
  compiles. Vulkan compiles in the background.
- Couchcraft runs the game's tick and render steps once per player. A mod that keeps "the" player's state on its
  own can misbehave in split screen; the ones listed under [Works with](#works-with) have been handled.
- If a shader pack uses different block lighting settings per dimension, everyone's terrain uses the settings of the
  pipeline that was built last.
- Guests can't type in chat or on signs, because there's only one keyboard.
- In small windows, half-screen views use a smaller GUI scale so the largest menus still fit.

## Contributing

Issues and pull requests are welcome. If something breaks, open an issue with your `latest.log`, your controller
model, how many players were in the game, and your renderer (Vulkan or OpenGL) and other mods.

## License

[MIT](LICENSE). Couchcraft isn't affiliated with Mojang Studios or Microsoft. Minecraft is a trademark of Mojang
Synergies AB.
