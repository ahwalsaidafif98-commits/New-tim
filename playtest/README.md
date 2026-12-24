# Playtest datapacks

Three datapacks for playtesters; they are **not** inside the mod jar. Pack format: Minecraft 26.3 (data pack format 121).

- `datapacks/trims_galore_workshop`: `/function playtest:workshop` builds a workshop in front of you (stand where its
  doorway should be; it extends south): Mortar, Dust Tuner, Trimming Station, smithing table, grindstone, crafting
  table, and labeled chests (all trim templates, trim materials + coal, style additives / glow ink / gems / shards /
  blank templates / journal, trimmable armor, ready dusts). Re-running rebuilds it in place (chests reset).
  `/function playtest:unlock` sets your knowledge to 18 (every recipe, style, glow and special dust).
- `datapacks/trims_galore_journal`: gives each player one Trimming Journal the first time they are in the world
  (hidden advancement `playtest:first_join`, no toast, rewards `playtest:give_journal`). Works in any world.

- `datapacks/trims_galore_shader_lab`: `/function playtest:shaderlab` builds a 31x21 lab south of you on a smooth-basalt
  floor (open sky, no roof, no lights) for checking trims under Iris shader packs, and freezes the day and weather
  cycles (`advance_time` / `advance_weather` false; set them true to undo). A control wall of stone buttons sets
  midnight (18000), sunrise (23000), noon (6000), sunset (12000), clear, rain, thunder (they run command blocks calling
  `playtest:lab_*`; command blocks must be enabled). Two rows of eight netherite armor stands wear a coast trim in gold:
  plain, echoing, gateway, magmatic, pulsing, slime, twinkling, voided; the first row has glow off, the second glow on.
  Re-running rebuilds in place.

## Add to a world
1. `./gradlew playtestPacks` makes `fabric/build/playtest/<pack>.zip` (or zip a folder from `datapacks/` yourself: `pack.mcmeta` at the zip root).
2. Put the zips in `<world>/datapacks/`, then `/reload` (or restart). Commands need op (cheats on).
3. In the world: `/function playtest:workshop`, `/function playtest:unlock`, `/function playtest:shaderlab`.

Tested by `PlaytestPacksGameTests` (loads the packs' functions and the advancement with the game's own parsers).
