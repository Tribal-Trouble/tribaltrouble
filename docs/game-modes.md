# Game Modes

A game mode changes how a multiplayer game is won and lost, what each player starts
with, and what extra rules run during the game. Standard is the original game. Every
other mode plugs into the same few pieces, so adding one should not mean editing the
lobby, the network classes, or the game over flow.

## Adding a mode

1. Add a constant to `GameMode` (`common/.../matchmaking/GameMode.java`).
2. Add an options class implementing `GameModeOptions`, list it in that interface's
   `permits` and `@JsonSubTypes`, and give it a Jackson builder like `StandardOptions`.
   A mode with nothing to configure still gets one, with no fields.
3. Add a rules class implementing `GameModeRules` under `tt/.../gamemode/<mode>/`.
4. Register it in `GameModeRegistry`.
5. Add the mode's name to `ModeAndPresetsPanel.properties` and its elimination message
   to `GameOverTrigger.properties`. English base files only; translators fill in the rest.

Keep `isEnabled()` false until the mode is ready to be seen.

## What the rules decide

| Method | Runs where | Purpose |
|---|---|---|
| `isEnabled`, `getTitleKey`, `defaultOptions`, `getOptions`, `allowsRated` | Lobby | Whether and how the create dialog offers the mode |
| `startingUnits` | Simulation | Each player's starting army, given Standard's |
| `onWorldStart` | Simulation | One-time setup; registers the mode's systems on the world's game-time animation manager |
| `isPlayerAlive` | Simulation | Whether a player is still in the game |
| `getWinConditions` | Simulation | Checked in order; the first to name a winning team ends the game |
| `getEliminationMessageKey` | Screen | Chat line when a player is out |
| `getAITactics` | Simulation | How computer players adapt to the mode, per difficulty; `AITactics.STANDARD` plays the original AI |
| `onViewerStart` | Screen | HUD and other presentation; never touches game state |

Rules classes are stateless. State that lasts the whole game, like a wave counter or a
heal timer, lives in an `Animated` system that `onWorldStart` registers.

Win conditions are small reusable classes. `LastTeamStanding` is the one Standard uses.
A mode can combine several, for example a score target plus last team standing.

## How the mode reaches every client

The host's chosen `GameModeOptions` travel as a JSON string on `Game` (to the game list
and joiners) and on `WorldParameters` (into the world, spectators, and event logs).
`GameModeOptionsJson` reads and writes them. A missing field reads as Standard, and a
mode the client does not have reads as unknown and cannot be joined. The field is a
`String` on purpose: a field typed with a new mode's class or enum constant would make
older clients fail to read the whole game list.

## Hard rules

- Everything marked Simulation above follows the determinism rules in `AGENTS.md`: no
  wall-clock time, no unseeded randomness, no hash-ordered iteration, no client-local
  settings. It runs identically on every client, in replays, and for spectators.
- A new mode, or a change to a mode's simulation behavior, needs a `SIM_VERSION` bump
  (maintainer's call). Otherwise an older client could join and play it as Standard.
- `Game` gains fields only with the same `serialVersionUID`, and the matchmaking server
  must be deployed with the new `Game` before clients use them.
- Art for a mode (cards, icons) and its strings in other languages are made by people.
