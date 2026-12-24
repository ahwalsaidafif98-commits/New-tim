package io.github.mackle449.trimsgalore.neoforge.gametest;

import com.mojang.authlib.GameProfile;
import io.github.mackle449.trimsgalore.EasierRecipes;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.TrimsGaloreSounds;
import io.github.mackle449.trimsgalore.advancement.TrimsGaloreTriggers;
import io.github.mackle449.trimsgalore.config.ConfigSyncPayload;
import io.github.mackle449.trimsgalore.config.TrimsGaloreConfig;
import io.github.mackle449.trimsgalore.grindstone.ShardRulesPayload;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.journal.DeleteJournalDesignPayload;
import io.github.mackle449.trimsgalore.journal.DeleteJournalEntryPayload;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.JournalData;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.journal.RenameJournalDesignPayload;
import io.github.mackle449.trimsgalore.journal.RenameJournalEntryPayload;
import io.github.mackle449.trimsgalore.journal.SaveHeldDustPayload;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeData;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevelsPayload;
import io.github.mackle449.trimsgalore.mortar.MortarBlockEntity;
import io.github.mackle449.trimsgalore.mortar.Mortars;
import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.platform.SaveCarryOver;
import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.pricing.PricingDataPayload;
import io.github.mackle449.trimsgalore.station.TrimmingStations;
import io.github.mackle449.trimsgalore.station.WriteDesignPayload;
import io.github.mackle449.trimsgalore.trim.CoalMaterial;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrimPredicate;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import io.github.mackle449.trimsgalore.tuner.TunerPayloads;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimMaterials;
import net.minecraft.world.item.equipment.trim.TrimPatterns;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * NeoForge smoke tests: each checks one piece of NeoForge glue (registration, events, payloads, attachments, the recipe
 * condition, a mixin + AT). Game logic is covered by JUnit and Fabric's GameTests on the shared code; each case here
 * copies the setup of the Fabric test it names.
 */
@EventBusSubscriber(modid = TrimsGalore.MOD_ID)
public final class NeoForgeSmokeGameTests {
	private static final Map<String, Consumer<GameTestHelper>> TESTS = new LinkedHashMap<>();

	static {
		TESTS.put("registries_populated", NeoForgeSmokeGameTests::registriesPopulated);
		TESTS.put("mortar_craft", NeoForgeSmokeGameTests::mortarCraft);
		TESTS.put("smith_dust_trim", NeoForgeSmokeGameTests::smithDustTrim);
		TESTS.put("payload_round_trip", NeoForgeSmokeGameTests::payloadRoundTrip);
		TESTS.put("attachments_survive_death", NeoForgeSmokeGameTests::attachmentsSurviveDeath);
		TESTS.put("loot_pools_added", NeoForgeSmokeGameTests::lootPoolsAdded);
		TESTS.put("recipe_condition", NeoForgeSmokeGameTests::recipeCondition);
		TESTS.put("coal_default_component", NeoForgeSmokeGameTests::coalDefaultComponent);
		TESTS.put("menu_opens", NeoForgeSmokeGameTests::menuOpens);
		TESTS.put("grindstone_shards", NeoForgeSmokeGameTests::grindstoneShards);
		TESTS.put("join_config_sync", NeoForgeSmokeGameTests::joinConfigSync);
		TESTS.put("carry_over_from_other_loader", NeoForgeSmokeGameTests::carryOverFromOtherLoader);
	}

	private NeoForgeSmokeGameTests() {
	}

	@SubscribeEvent
	public static void registerFunctions(RegisterEvent event) {
		event.register(Registries.TEST_FUNCTION, registry -> TESTS.forEach((name, test) -> registry.register(TrimsGalore.id(name), test)));
	}

	@SubscribeEvent
	public static void registerTests(RegisterGameTestsEvent event) {
		Holder<TestEnvironmentDefinition<?>> environment = event.registerEnvironment(TrimsGalore.id("default"));
		for (String name : TESTS.keySet()) {
			event.registerTest(TrimsGalore.id(name), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, TrimsGalore.id(name)),
				new TestData<>(environment, TrimsGalore.id("empty"), 100, 0, true)));
		}
	}

	// ---- helpers ----

	/**
	 * Vanilla's makeMockServerPlayerInLevel plus NeoForge's mock channel setup: without it NeoForge refuses our join-time
	 * payload (no negotiated channel) and the join throws.
	 */
	private static ServerPlayer mockPlayer(GameTestHelper helper) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "test-mock-player"), false);
		ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.CREATIVE;
			}
		};
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		new EmbeddedChannel(connection);
		NetworkRegistry.configureMockConnection(connection);
		helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
		return player;
	}

	/** Fabric's Knows.player: a survival mock player at a knowledge level. */
	private static ServerPlayer player(GameTestHelper helper, int knowledge) {
		ServerPlayer player = mockPlayer(helper);
		player.setGameMode(GameType.SURVIVAL);
		Knowledge.setLevel(player, knowledge);
		return player;
	}

	private static ItemStack dust(DustComposition composition) {
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		stack.set(TrimsGaloreComponents.DUST.get(), composition);
		return stack;
	}

	private static ItemStack dust(ResourceKey<TrimMaterial> material) {
		return dust(DustComposition.of(material));
	}

	private static boolean exists(Registry<?> registry, Identifier id) {
		return registry != null && registry.containsKey(id);
	}

	// ---- tests ----

	/** Fabric's SaveCarryOverGameTests: a save written in Fabric's layout loads here. */
	public static void carryOverFromOtherLoader(GameTestHelper helper) {
		SaveCarryOver.SaveLayout own = SaveCarryOver.NEOFORGE;
		SaveCarryOver.SaveLayout other = SaveCarryOver.FABRIC;
		KnowledgeData knowledge = new KnowledgeData(Set.of(Identifier.parse("minecraft:coast"), Identifier.parse("minecraft:dune"), Identifier.parse("minecraft:bolt")));
		JournalData journal = new JournalData(List.of(new JournalEntry("A", new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD)),
			Optional.empty(), false, List.of(), Optional.empty())), List.of());

		CompoundTag attachments = new CompoundTag();
		attachments.put(SaveCarryOver.IDS.get(0), JournalData.CODEC.encodeStart(NbtOps.INSTANCE, journal).getOrThrow());
		attachments.put(SaveCarryOver.IDS.get(1), KnowledgeData.CODEC.encodeStart(NbtOps.INSTANCE, knowledge).getOrThrow());
		CompoundTag saved = new CompoundTag();
		saved.put(other.key(), attachments);
		NbtUtils.addCurrentDataVersion(saved);

		MinecraftServer server = helper.getLevel().getServer();
		GameProfile profile = new GameProfile(UUID.randomUUID(), "carry-over-test");
		Path file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(profile.id() + ".dat");
		try {
			Files.createDirectories(file.getParent());
			NbtIo.writeCompressed(saved, file);
			CompoundTag loaded = server.getPlayerList().loadPlayerData(new NameAndId(profile)).orElseThrow();
			CompoundTag ownAttachments = loaded.getCompound(own.key()).orElseThrow();
			helper.assertTrue(ownAttachments.contains(SaveCarryOver.IDS.get(0)) && ownAttachments.contains(SaveCarryOver.IDS.get(1)), "own layout lacks our ids: " + loaded);
			helper.assertTrue(!loaded.contains(other.key()), "other layout still present: " + loaded);

			ServerPlayer player = mockPlayer(helper);
			player.load(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), loaded));
			helper.assertTrue(Knowledge.DATA.get(player).equals(knowledge), "knowledge " + Knowledge.DATA.get(player));
			helper.assertTrue(Journal.DATA.get(player).equals(journal), "journal " + Journal.DATA.get(player));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			try {
				Files.deleteIfExists(file);
			} catch (IOException ignored) {
			}
		}
		helper.succeed();
	}

	/** Everything our code registers exists after NeoForge's registry events, and the easier-recipes rule defaults off. */
	public static void registriesPopulated(GameTestHelper helper) {
		Set<Identifier> registries = new HashSet<>();
		for (Class<?> owner : List.of(TrimsGaloreItems.class, Mortars.class, TrimmingStations.class, DustTuners.class,
				TrimsGaloreComponents.class, TrimsGaloreSounds.class, TrimsGaloreTriggers.class, TrimsGaloreTrimPredicate.class, EasierRecipes.class)) {
			for (Field field : owner.getDeclaredFields()) {
				if (!Modifier.isStatic(field.getModifiers()) || !Registered.class.isAssignableFrom(field.getType())) {
					continue;
				}
				Registered<?> entry;
				try {
					field.setAccessible(true);
					entry = (Registered<?>) field.get(null);
				} catch (ReflectiveOperationException e) {
					throw new IllegalStateException(e);
				}
				Identifier registry = entry.key().registry();
				helper.assertTrue(exists(BuiltInRegistries.REGISTRY.getValue(registry), entry.id()), entry.id() + " missing from " + registry);
				helper.assertTrue(entry.get() != null, entry.id() + " has no value");
				registries.add(registry);
			}
		}
		for (var key : List.of(Registries.ITEM, Registries.BLOCK, Registries.BLOCK_ENTITY_TYPE, Registries.MENU, Registries.DATA_COMPONENT_TYPE)) {
			helper.assertTrue(registries.contains(key.identifier()), "no Registered field in " + key.identifier());
		}
		for (String id : List.of("smithing_dust_trim", "smithing_design_trim", "copy_template")) {
			helper.assertTrue(exists(BuiltInRegistries.RECIPE_SERIALIZER, TrimsGalore.id(id)), "recipe serializer " + id);
		}
		helper.assertTrue(exists(BuiltInRegistries.LOOT_FUNCTION_TYPE, TrimsGalore.id("random_trim")), "loot function random_trim");
		for (String id : List.of("knowledge", "journal")) {
			helper.assertTrue(exists(NeoForgeRegistries.ATTACHMENT_TYPES, TrimsGalore.id(id)), "attachment " + id);
		}
		for (var type : List.of(ConfigSyncPayload.TYPE, ShardRulesPayload.TYPE, KnowledgeLevelsPayload.TYPE, PricingDataPayload.TYPE)) {
			helper.assertTrue(NetworkRegistry.getCodec(type.id(), ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND) != null, "clientbound " + type.id());
		}
		for (var type : List.<CustomPacketPayload.Type<?>>of(SaveHeldDustPayload.TYPE, RenameJournalEntryPayload.TYPE, DeleteJournalEntryPayload.TYPE,
				RenameJournalDesignPayload.TYPE, DeleteJournalDesignPayload.TYPE, WriteDesignPayload.TYPE, TunerPayloads.Craft.TYPE,
				TunerPayloads.Modify.TYPE, TunerPayloads.Layout.TYPE)) {
			helper.assertTrue(NetworkRegistry.getCodec(type.id(), ConnectionProtocol.PLAY, PacketFlow.SERVERBOUND) != null, "serverbound " + type.id());
		}
		helper.assertTrue(!EasierRecipes.RULE.get().defaultValue() && !helper.getLevel().getGameRules().get(EasierRecipes.RULE.get()),
			"easier_recipes is not off by default");
		helper.succeed();
	}

	/** MortarGameTests.grindingTakesTwoStepsPerItemThenPopsTheDustOut. */
	public static void mortarCraft(GameTestHelper helper) {
		BlockPos pos = new BlockPos(1, 2, 1);
		helper.setBlock(pos, Mortars.BLOCK.get());
		MortarBlockEntity mortar = (MortarBlockEntity) helper.getBlockEntity(pos, MortarBlockEntity.class);
		ServerPlayer player = player(helper, 100);
		Consumer<ItemStack> use = held -> {
			player.setItemInHand(InteractionHand.MAIN_HAND, held);
			helper.useBlock(pos, player);
		};
		for (Item item : new Item[] {Items.GOLD_INGOT, Items.GOLD_INGOT, Items.GOLD_INGOT, Items.DIAMOND}) {
			use.accept(new ItemStack(item));
		}
		for (int i = 1; i < 8; i++) {
			use.accept(ItemStack.EMPTY);
			helper.assertTrue(mortar.progress() == i && mortar.count() == 4, "step " + i + ": progress " + mortar.progress());
		}
		use.accept(ItemStack.EMPTY);
		helper.assertTrue(mortar.count() == 0 && mortar.progress() == 0, "bowl not emptied");
		List<ItemStack> out = new ArrayList<>();
		for (ItemEntity entity : helper.getEntities(EntityTypes.ITEM, pos, 3)) {
			out.add(entity.getItem());
		}
		helper.assertTrue(out.size() == 1 && out.getFirst().is(TrimsGaloreItems.TRIMMING_DUST.get()) && out.getFirst().getCount() == 4, "dropped " + out);
		DustComposition dust = out.getFirst().get(TrimsGaloreComponents.DUST.get());
		helper.assertTrue(dust != null && dust.weight(TrimMaterials.GOLD) == 630 && dust.weight(TrimMaterials.DIAMOND) == 210, "weights " + dust);
		helper.succeed();
	}

	/** SmithingGameTests.smithingDustGivesBlendTrim. */
	public static void smithDustTrim(GameTestHelper helper) {
		DustComposition goldDiamond = DustComposition.create(Map.of(TrimMaterials.GOLD, 630, TrimMaterials.DIAMOND, 210)).getOrThrow();
		ServerPlayer player = player(helper, 100);
		SmithingMenu menu = new SmithingMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(SmithingMenu.TEMPLATE_SLOT).set(new ItemStack(Items.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE));
		menu.getSlot(SmithingMenu.BASE_SLOT).set(new ItemStack(Items.DIAMOND_CHESTPLATE));
		menu.getSlot(SmithingMenu.ADDITIONAL_SLOT).set(dust(goldDiamond));
		menu.slotsChanged(menu.getSlot(SmithingMenu.BASE_SLOT).container);
		ItemStack result = menu.getSlot(SmithingMenu.RESULT_SLOT).getItem();
		helper.assertTrue(!result.isEmpty(), "no smithing result for dust");
		TrimsGaloreTrim trim = result.get(TrimsGaloreComponents.TRIM.get());
		helper.assertTrue(trim != null, "result has no trimsgalore:trim");
		helper.assertTrue(trim.palette().equals(new PaletteSource.Blend(goldDiamond)), "palette was " + trim.palette());
		helper.assertTrue(trim.pattern() instanceof PatternSource.Vanilla v && v.pattern().is(TrimPatterns.BOLT), "pattern was " + trim.pattern());
		helper.assertTrue(!result.has(DataComponents.TRIM), "result still has minecraft:trim");
		helper.succeed();
	}

	/** A registry-aware payload (TunerPayloads.Layout, from PayloadFuzzGameTests) encodes and decodes equal. */
	public static void payloadRoundTrip(GameTestHelper helper) {
		RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		TunerPayloads.Layout sent = new TunerPayloads.Layout(3, List.of(Items.GOLD_INGOT, TrimsGaloreItems.TRIMMING_DUST.get()));
		TunerPayloads.Layout.STREAM_CODEC.encode(buf, sent);
		TunerPayloads.Layout received = TunerPayloads.Layout.STREAM_CODEC.decode(buf);
		helper.assertTrue(sent.equals(received) && buf.readableBytes() == 0, "round trip gave " + received);
		helper.succeed();
	}

	/** JournalGameTests.entriesSurviveDeath plus knowledge, through NeoForge's clone path (restoreFrom after a death). */
	public static void attachmentsSurviveDeath(GameTestHelper helper) {
		ServerPlayer old = player(helper, 3);
		for (var material : List.of(TrimMaterials.GOLD, TrimMaterials.EMERALD)) {
			old.setItemInHand(InteractionHand.OFF_HAND, dust(material));
			helper.assertTrue(Journal.saveHeld(old) == Journal.Result.SAVED, "setup: " + material + " not saved");
		}
		ServerPlayer reborn = mockPlayer(helper);
		helper.assertTrue(Journal.data(reborn).size() == 0 && Knowledge.level(reborn) == 0,
			"a fresh player starts empty");
		reborn.restoreFrom(old, false);
		helper.assertTrue(Journal.data(reborn).equals(Journal.data(old)) && Journal.data(reborn).size() == 2,
			"journal after death: " + Journal.data(reborn).size());
		helper.assertTrue(Knowledge.data(reborn).equals(Knowledge.data(old)) && Knowledge.level(reborn) == Knowledge.level(old)
			&& Knowledge.level(old) > 0, "knowledge after death: " + Knowledge.level(reborn) + " vs " + Knowledge.level(old));
		helper.succeed();
	}

	/** TrimmedLootGameTests.modifiedChestTablesGainTheTrimmedPool. */
	public static void lootPoolsAdded(GameTestHelper helper) {
		var level = helper.getLevel();
		LootParams params = new LootParams.Builder(level).create(LootContextParamSets.EMPTY);
		for (String chest : new String[] {"chests/simple_dungeon", "chests/village/village_weaponsmith", "chests/pillager_outpost"}) {
			LootTable table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace(chest)));
			long trimmed = 0;
			for (int i = 0; i < 600; i++) {
				trimmed += table.getRandomItems(params, 1000L + i).stream().filter(s -> s.has(DataComponents.TRIM)).count();
			}
			// 20% per roll of 600 -> about 120
			helper.assertTrue(trimmed > 60 && trimmed < 200, chest + " gave " + trimmed + " trimmed pieces in 600 rolls");
		}
		helper.succeed();
	}

	/** With the default config the crying obsidian blank template recipe loads and the obsidian one does not. */
	public static void recipeCondition(GameTestHelper helper) {
		helper.assertTrue(!TrimsGaloreConfig.useObsidian(), "setup: config is not the default (useObsidian on)");
		var recipes = helper.getLevel().recipeAccess();
		helper.assertTrue(recipes.byKey(ResourceKey.create(Registries.RECIPE, TrimsGalore.id("blank_trim_template"))).isPresent(),
			"blank_trim_template missing");
		helper.assertTrue(recipes.byKey(ResourceKey.create(Registries.RECIPE, TrimsGalore.id("blank_trim_template_obsidian"))).isEmpty(),
			"blank_trim_template_obsidian loaded");
		helper.succeed();
	}

	/** MortarGameTests.coalAndCharcoalAreMaterialsOnTheMortarPath (the default component part). */
	public static void coalDefaultComponent(GameTestHelper helper) {
		for (Item item : new Item[] {Items.COAL, Items.CHARCOAL}) {
			ItemStack stack = new ItemStack(item);
			helper.assertTrue(stack.get(DataComponents.PROVIDES_TRIM_MATERIAL) != null
				&& CoalMaterial.KEY.equals(stack.get(DataComponents.PROVIDES_TRIM_MATERIAL).unwrapKey().orElse(null)), item + " does not provide coal");
		}
		helper.succeed();
	}

	/** StationGameTests.menuOpensThroughService. */
	public static void menuOpens(GameTestHelper helper) {
		ServerPlayer player = mockPlayer(helper);
		BlockPos pos = new BlockPos(1, 1, 1);
		helper.setBlock(pos, TrimmingStations.BLOCK.get());
		BlockPos abs = helper.absolutePos(pos);
		Services.MENUS.open(player, helper.getLevel().getBlockState(abs).getMenuProvider(helper.getLevel(), abs));
		helper.assertTrue(player.containerMenu.getType() == TrimmingStations.MENU.get(), "opened " + player.containerMenu.getType());
		helper.succeed();
	}

	/** GrindstoneGameTests.vanillaTrimmedPieceComesOutPlainWithOneShards (GrindstoneResultSlotMixin + the repairSlots AT). */
	public static void grindstoneShards(GameTestHelper helper) {
		ServerPlayer player = player(helper, 0);
		var access = helper.getLevel().registryAccess();
		ItemStack piece = new ItemStack(Items.IRON_CHESTPLATE);
		piece.set(DataComponents.TRIM, new ArmorTrim(access.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD),
			access.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.SENTRY)));
		GrindstoneMenu menu = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		menu.getSlot(GrindstoneMenu.INPUT_SLOT).set(piece);
		menu.getSlot(GrindstoneMenu.ADDITIONAL_SLOT).set(ItemStack.EMPTY);
		ItemStack result = menu.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(result.is(Items.IRON_CHESTPLATE) && !result.has(DataComponents.TRIM), "result was " + result);
		int before = player.getInventory().countItem(TrimsGaloreItems.TRIM_SHARDS.get());
		helper.assertTrue(before == 0, "shards before taking");
		menu.clicked(GrindstoneMenu.RESULT_SLOT, 0, ContainerInput.PICKUP, player);
		helper.assertTrue(menu.getCarried().is(Items.IRON_CHESTPLATE), "took " + menu.getCarried());
		int shards = player.getInventory().countItem(TrimsGaloreItems.TRIM_SHARDS.get());
		helper.assertTrue(shards == 1, "shards " + shards);

		GrindstoneMenu lone = new GrindstoneMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), BlockPos.ZERO));
		ItemStack template = new ItemStack(Items.COAST_ARMOR_TRIM_SMITHING_TEMPLATE);
		helper.assertTrue(lone.getSlot(GrindstoneMenu.INPUT_SLOT).mayPlace(template), "template refused (input slot mixin)");
		lone.getSlot(GrindstoneMenu.INPUT_SLOT).set(template);
		ItemStack out = lone.getSlot(GrindstoneMenu.RESULT_SLOT).getItem();
		helper.assertTrue(out.is(TrimsGaloreItems.TRIM_SHARDS.get()) && out.getCount() == 1, "lone template result " + out);
		helper.succeed();
	}

	/** Joining sends the config sync payload (onPlayerJoin -> NETWORK.send), captured on the mock player's channel. */
	public static void joinConfigSync(GameTestHelper helper) {
		ServerPlayer player = mockPlayer(helper);
		EmbeddedChannel channel = (EmbeddedChannel) player.connection.getConnection().channel();
		ConfigSyncPayload expected = new ConfigSyncPayload(TrimsGaloreConfig.useObsidian(), TrimsGaloreConfig.requireKnowledge());
		boolean sent = channel.outboundMessages().stream().anyMatch(message ->
			message instanceof ClientboundCustomPayloadPacket(CustomPacketPayload payload) && expected.equals(payload));
		helper.assertTrue(sent, "no " + expected + " among " + channel.outboundMessages().size() + " join packets");
		helper.succeed();
	}
}
