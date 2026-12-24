# Trims Galore

Armor trims in any color, with animated styles and patterns you draw yourself. A Fabric mod for Minecraft: Java Edition.

## Features

- **Blend colors.** Grind up to eight trim materials in the Mortar and Pestle to make Trimming Dust in colors no single
  material has. Use it at a smithing table like any trim material.
- **Seven animated styles.** Add one more ingredient to the grind:

  | Style | Ingredient | Look |
  |---|---|---|
  | Oozing | Slimeball | Slow, dripping gradient |
  | Pulsing | Blaze powder | Brightens and dims |
  | Twinkling | Glowstone dust | Sparkles |
  | Magmatic | Magma cream | Flowing lava |
  | Echoing | Echo shard | Breathes like sculk and reacts to sound |
  | Gateway | Nether star | A nether portal |
  | Voided | Dragon's breath | The starry void of the end portal |

- **Glow.** Glow ink sacs make any trim shine at full brightness.
- **Stylish Gems.** Try grinding one with a style's ingredient. You might be surprised.
- **Dust Tuner.** Set all eight shades of a palette yourself and adjust how each style moves.
- **Trimming Station.** Draw your own trim pattern for each armor piece, with a live 3D preview.
- **Take trims off.** A grindstone strips a trim and gives back Trim Shards, used for gems, templates and the station. A lone trim template ground the same way breaks into one trim shard, two if it carried a custom design.
- **Coal and charcoal** work as trim materials.

## Getting started

Craft a **Trimming Journal** from a book and any armor trim template. It explains every recipe and saves your favorite
dusts and designs. Finding more kinds of trim template unlocks more: glow at 4, styles at 6, the Trimming Station at 9
and the Dust Tuner at 10.

## Install

- Minecraft 26.3, Java 25, [Fabric Loader](https://fabricmc.net/use/) 0.20.1 or newer, and Fabric API.
- Multiplayer needs the mod on **both the server and every client**.
- Optional: LambDynamicLights 4.13.0 or newer, so glowing trims light up the world around you.
- Shader packs work through Iris (tested with Complementary Reimagined).

## Options

| Where | Option | Default | What it does |
|---|---|---|---|
| Game rule | `trimsgalore:easier_recipes` | off | Cheaper dust in the mortar and the tuner |
| `config/trimsgalore.json` | `requireKnowledge` | `true` | `false` unlocks everything from the start |
| `config/trimsgalore.json` | `useObsidianInsteadOfCryingObsidian` | `false` | Cheaper blank templates and copies |
| `config/trimsgalore-client.json` | `reduceTrimEffects` | `false` | Stops trim animations; also `/trimsgalore_client effects on\|off` |

Restart the game after editing `trimsgalore.json`.

## Building

With JDK 25: `./gradlew build`. The jar lands in `fabric/build/libs/`.

## License

[MIT](LICENSE). Not an official Minecraft product; not approved by or associated with Mojang or Microsoft.
