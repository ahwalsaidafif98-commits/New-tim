set -u
V=$(curl -fsSL https://piston-meta.mojang.com/mc/game/version_manifest_v2.json | jq -r '.versions[]|select(.id=="26.2").url')
curl -fsSL "$(curl -fsSL "$V" | jq -r .downloads.client.url)" -o mc.jar
unzip -Z1 mc.jar > names.txt
show(){ echo "##### $1"; unzip -p mc.jar "$1" | jq -c . ; }
ls_(){ echo "##### ls $1"; grep -E "$1" names.txt | head -${2:-20}; }
show data/minecraft/worldgen/biome/end_highlands.json
show data/minecraft/trim_pattern/coast.json
ls_ 'recipe/coast_armor_trim' 5
for f in $(grep -E 'recipe/coast_armor_trim' names.txt); do show $f; done
show assets/minecraft/atlases/armor_trims.json
ls_ 'textures/trims/.*coast' 10
ls_ 'trims/color_palettes' 30
show assets/minecraft/items/iron_sword.json
ls_ 'worldgen/(configured_feature|placed_feature|feature)/.*(chorus|ore_iron_small|amethyst|flower_default|end_gateway_return)' 30
for f in $(grep -E 'worldgen/[a-z_]*feature[a-z_]*/(chorus_plant|ore_iron_small|flower_default)\.json' names.txt); do show $f; done
show data/minecraft/loot_table/blocks/iron_ore.json
ls_ 'tags/worldgen/biome/(is_end|has_structure/end_city)' 5
for c in net.minecraft.world.item.ToolMaterial net.minecraft.world.item.SmithingTemplateItem net.minecraft.world.level.block.DropExperienceBlock; do echo "##### $c"; javap -cp mc.jar $c; done
echo "##### Item.Properties"; javap -cp mc.jar 'net.minecraft.world.item.Item$Properties' | grep -E 'sword|axe|setId|useBlock|Prefix'
echo "##### Item.hurt"; javap -cp mc.jar net.minecraft.world.item.Item | grep -E 'hurtEnemy'
echo "##### AxeItem"; javap -cp mc.jar net.minecraft.world.item.AxeItem | grep 'public net'
echo "##### effects/tabs"; javap -cp mc.jar net.minecraft.world.effect.MobEffects | grep LEVITATION; javap -cp mc.jar net.minecraft.world.item.CreativeModeTabs | grep -E 'COMBAT|INGREDIENTS|NATURAL'
curl -fsSL https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.160.0+26.2/fabric-api-0.160.0+26.2.jar -o fa.jar
mkdir fa && cd fa && unzip -q ../fa.jar && cd META-INF/jars
for j in fabric-biome-api*.jar fabric-creative*.jar; do unzip -Z1 $j | grep -E '/api/.*(TheEndBiomes|CreativeModeTabEvents)[^$]*\.class' | while read c; do n=${c%.class}; echo "##### $n"; javap -cp $j:../../../mc.jar ${n//\//.}; done; done
