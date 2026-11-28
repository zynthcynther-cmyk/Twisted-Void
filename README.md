# TwistedVoid (Paper 26.3)

**Status:** the terrain maths has been run and tested. The full plugin has NOT yet been
compiled against Paper 26.3 or run on a server. If the build or server shows an error,
copy the whole message back to Claude.

## Build the jar (needs internet)
On your computer: install JDK 25 and Gradle 9.1 or newer, open a terminal in this folder, run
`gradle build`. The jar appears in `build/libs/`.

No installs: create a GitHub repository, upload everything in this folder (including the
hidden `.github` folder), open the **Actions** tab, open the finished "Build plugin" run and
download **TwistedVoid-jar**. Unzip it to get the jar.

## Install
Put the jar in your server's `plugins` folder and restart the server (don't use /reload).

## Commands (operators by default)
- `/tv enter` and `/tv leave`
- `/nunchucks <wooden|stone|copper|iron|golden|diamond|netherite|all> [player]`

## Crafting
String across the top row, then two of the material down each side:

    S S S
    M . M
    M . M

Netherite: smithing table with upgrade template + diamond nunchucks + netherite ingot.

| Type | Melee | Thrown | Durability |
|---|---|---|---|
| Wooden | 4 | 5 | 59 |
| Stone | 5 | 6 | 131 |
| Copper | 5 | 6.5 | 190 |
| Iron | 6 | 7 | 250 |
| Golden | 4 | 6 | 32 |
| Diamond | 7 | 9 | 1561 |
| Netherite | 8 | 11 | 2031 |

Damage is in half-hearts, before armour. Thrown nunchucks return to you when they hit
something, or after 2 seconds. Their textures come from the resource pack below.

## Resource pack
Put `TwistedVoid-Nunchucks-ResourcePack.zip` (don't unzip it) in your Minecraft `resourcepacks`
folder, then enable it under Options > Resource Packs. Every player needs it, otherwise the
nunchucks show as a purple and black missing texture. Nunchucks made with the older version of
the plugin keep the stick look, so make new ones.

Settings are in `plugins/TwistedVoid/config.yml`. Changing reach or attack speed only affects
newly made nunchucks.
