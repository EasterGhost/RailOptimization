<div align="center">

<img src="common/src/main/resources/assets/icon.png" width="128" height="128" alt="RailOptimization Icon"/>

# RailOptimization

[![Mod loaders](https://img.shields.io/badge/Loaders-Fabric%20%7C%20Forge%20%7C%20NeoForge-blue?style=round)](https://github.com/EasterGhost/RailOptimization)
[![Hits Of Code](https://hitsofcode.com/github/EasterGhost/RailOptimization?branch=main)](https://github.com/EasterGhost/RailOptimization)
[![Modrinth Downloads](https://img.shields.io/modrinth/dt/railoptimization?style=round&logo=modrinth)](https://modrinth.com/mod/railoptimization)

Faster redstone updates for powered rails and activator rails.

[Download on Modrinth](https://modrinth.com/mod/railoptimization/versions) · [Choose a build](#compatibility) · [Commands](#commands) · [Report an issue](https://github.com/EasterGhost/RailOptimization/issues)

</div>

## About

RailOptimization speeds up rail lines that switch on and off together, including long climbs, descents, and mixed slopes. It uses vanilla's power range by default: one directly powered rail can light up eight more rails in each direction, for a total of 17.

When a line loses power, RailOptimization looks for other power sources and collects the rails to switch off in the same pass. It writes changed states in batches within each chunk section and removes duplicate neighbor notifications while preserving the update order that pistons and observers rely on.

## Performance

In local Fabric benchmarks, **RailOptimization 2.5** switched a mixed-slope line on and off up to **21× faster on Minecraft 26.1.2** and **17× faster on Minecraft 26.4**.

| Minecraft | Loader | Straight line | Mixed slopes | Unchanged power |
| --- | --- | ---: | ---: | ---: |
| 26.4 | Fabric | 12.8× | 17.0× | 37.2× |
| 26.4 | NeoForge | 11.8× | 15.2× | 37.1× |
| 26.1.2 | Fabric | 15.7× | 21.0× | 49.4× |
| 26.1.2 | NeoForge | 28.4× | 38.3× | 38.2× |

Each figure is a peak speedup over the same Minecraft version and loader without RailOptimization. The first two tests toggle 17 rails with one lever. The last measures a neighbor update eight rails from the source while the rail stays powered.

## Compatibility

Choose your Minecraft version and loader below. Each cell gives the filename suffix after `railoptimization-2.5+`. For example, **Minecraft 1.21.10 on Fabric** uses `railoptimization-2.5+mc1.21.9-fabric.jar`.

| Minecraft | Fabric | NeoForge | Forge |
| --- | --- | --- | --- |
| 26.4 | `mc26.4-fabric.jar` | `mc26.4-neoforge.jar` | — |
| 26.1–26.3 | `mc26.1.2-fabric.jar` | `mc26.1.2-neoforge.jar` | — |
| 1.21.11 | `mc1.21.11-fabric.jar` | `mc1.21.11-neoforge.jar` | — |
| 1.21.9–1.21.10 | `mc1.21.9-fabric.jar` | `mc1.21.9-neoforge.jar` | — |
| 1.21.5–1.21.8 | `mc1.21.5-fabric.jar` | `mc1.21.5-neoforge.jar` | — |
| 1.21.2–1.21.4 | `mc1.21.2-fabric.jar` | `mc1.21.2-neoforge.jar` | — |
| 1.21–1.21.1 | `mc1.20.1-fabric.jar` | `mc1.21-neoforge.jar` | — |
| 1.20.6 | `mc1.20.1-fabric.jar` | `mc1.20.5-neoforge.jar` | `mc1.20.6-forge.jar` |
| 1.20.5 | `mc1.20.1-fabric.jar` | `mc1.20.5-neoforge.jar` | — |
| 1.20.2–1.20.4 | `mc1.20.1-fabric.jar` | `mc1.20.2-neoforge.jar` | `mc1.20.1-forge.jar` |
| 1.20.1 | `mc1.20.1-fabric.jar` | `mc1.20.1-forge.jar` | `mc1.20.1-forge.jar` |
| 1.20 | `mc1.20.1-fabric.jar` | — | `mc1.20.1-forge.jar` |

Install the matching JAR in the `mods` folder. Fabric requires [Fabric API](https://modrinth.com/mod/fabric-api). **NeoForge 1.20.1 uses the Forge JAR.** Lithium is optional on all supported builds. Files ending in `-sources.jar` are for source code only.

## Commands

| Command | Permission | Description |
| --- | --- | --- |
| `/railoptimization` | everyone | Shows the current settings |
| `/railoptimization on` | admin | Enables the optimized update path |
| `/railoptimization off` | admin | Disables the optimization and uses vanilla behavior |
| `/railoptimization powerLimit <value>` | admin | Sets the propagation distance in each direction, clamped to 1–64 (default: 8) |
| `/railoptimization experiment skipNC [on\|off]` | admin | Skips neighbor change (NC) callbacks that have no effect |
| `/railoptimization experiment skipPP [on\|off]` | admin | Skips shape update (PP) callbacks that have no effect |
| `/railoptimization reload` | admin | Reloads the configuration file |

Both experimental settings are available starting in **3.0-snapshot.1** and default to `on`. Omit `on` or `off` to check their status. You can turn either one off to troubleshoot a circuit while keeping the other optimizations enabled.

Settings are saved automatically in `railoptimization.json` in the loader's configuration directory. Use `/railoptimization reload` after editing the file manually.

To compare a circuit with vanilla, use the default power limit of 8. Run `/railoptimization off`, trigger the circuit again, then run `/railoptimization on` to restore the optimization. If the results differ, [open an issue](https://github.com/EasterGhost/RailOptimization/issues) with your Minecraft version, loader, mod version, and a minimal reproduction.

## Build

This branch targets **Minecraft 26.4** with **Java 25**. For Minecraft 26.1 through 26.3, use the [26.1-3 branch](https://github.com/EasterGhost/RailOptimization/tree/26.1-3). Older targets have their own version branches.

```bash
./gradlew :fabric:build
./gradlew :neoforge:build
```

Run `./gradlew build` to build both loaders. Fabric artifacts are written to `fabric/build/libs`; NeoForge artifacts are written to `neoforge/build/libs`.

Run the loader-specific GameTests with:

```bash
./gradlew :fabric:runGameTest
./gradlew :neoforge:runGameTestServer
```

## Acknowledgements

RailOptimization began as a fork of [FxMorin's RailOptimization](https://github.com/FxMorin/RailOptimization). Thanks to FxMorin and the original contributors for their work. The current implementation has since been extensively rewritten.

Special thanks to JellySquid, 2No2Name, and the other [Lithium contributors](https://github.com/CaffeineMC/lithium). RailOptimization's rail-specific batch-write design was developed by studying and drawing on Lithium's source code and its existing palette and chunk-storage optimizations. When Lithium is installed, RailOptimization uses its optimized palette and bit-storage implementations and integrates with its block-change tracking. Lithium remains optional.
