package madoku.craft.java.ecosystem;

import madoku.craft.java.core.chunk.ChunkAPIManager;
import madoku.craft.java.core.data.WorldChunkDataAPIManager;
import madoku.craft.java.core.data.WorldChunkDataKey;
import madoku.craft.java.core.time.TimeAPIManager;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Internal shared runtime used by the ecosystem subsystem contracts. */
final class EcosystemAPIManager {
	private static final String DATA_SYSTEM_ID = "ecosystem";
	private static final String FIELD_GROUND_BLOCKS = "ground-blocks";
	private static final String FIELD_LEVEL_ID = "level-id";
	private static final String FIELD_BLOCK_POS = "block-pos";
	private static final String FIELD_MODE = "mode";
	private static final String FIELD_REQUIRED_GROWTH_TICKS = "required-growth-ticks";
	private static final String FIELD_PROGRESS_GROWTH_TICKS = "progress-growth-ticks";
	private static final String FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME = "last-processed-absolute-day-time";
	private static final String FIELD_STARTED_ABSOLUTE_DAY_TIME = "started-absolute-day-time";
	private static final String FIELD_TREE_CANDIDATES = "tree-candidates";
	private static final String FIELD_CACTUS_CANDIDATES = "cactus-candidates";
	private static final String FIELD_GRASS_CANDIDATES = "grass-candidates";
	private static final String FIELD_DESERT_FOLIAGE_GROWTH_CANDIDATES = "desert-foliage-growth-candidates";
	private static final String FIELD_FOLIAGE_CANDIDATES = "foliage-candidates";
	private static final String FIELD_TREE_DECAY_CANDIDATES = "tree-decay-candidates";
	private static final String FIELD_CHUNK_X = "chunk-x";
	private static final String FIELD_CHUNK_Z = "chunk-z";
	private static final String FIELD_TREE_GROUND_POS = "tree-ground-pos";
	private static final String FIELD_CACTUS_GROUND_POS = "cactus-ground-pos";
	private static final String FIELD_GRASS_GROUND_POS = "grass-ground-pos";
	private static final String FIELD_FOLIAGE_GROUND_POS = "foliage-ground-pos";
	private static final String FIELD_TREE_DECAY_SOURCE_POS = "tree-decay-source-pos";
	private static final String FIELD_TREE_DECAY_TARGET_POS = "tree-decay-target-pos";
	private static final String FIELD_TREE_TYPE = "tree-type";
	private static final String FIELD_FOLIAGE_TYPE = "foliage-type";
	private static final String FIELD_INITIAL_SEASON_ID = "initial-season-id";
	private static final String FIELD_EROSION_RULE_ID = "erosion-rule-id";
	static final String BLOCK_ID_LEAF_LITTER = "minecraft:leaf_litter";
	private static final String FOLIAGE_TYPE_WILDFLOWERS = NaturalGrowthConfigManager.FIELD_WILDFLOWERS;
	static final int TREE_DECAY_MAX_DROP_DISTANCE = 16;
	static final Set<Block> DESERT_FOLIAGE_GROWTH_GROUND_BLOCKS = Set.of(
		Blocks.DIRT,
		Blocks.COARSE_DIRT,
		Blocks.RED_SAND,
		Blocks.SAND,
		Blocks.GRASS_BLOCK
	);
	static final Set<Block> CACTUS_GROWTH_GROUND_BLOCKS = Set.of(
		Blocks.SAND,
		Blocks.RED_SAND
	);

	private static final String MODE_WET = "wet";
	private static final String MODE_SURFACE_DIRT = "surface_dirt";
	static final Set<Block> TRACKABLE_WET_GROUND_BLOCKS = Set.of(
		Blocks.GRASS_BLOCK,
		Blocks.DIRT,
		Blocks.ROOTED_DIRT,
		Blocks.DIRT_PATH,
		Blocks.PODZOL,
		Blocks.MYCELIUM,
		Blocks.COARSE_DIRT
	);
	static final Set<Block> TRACKABLE_TREE_GROUND_BLOCKS = Set.of(
		Blocks.GRASS_BLOCK,
		Blocks.DIRT,
		Blocks.PODZOL,
		Blocks.MUD
	);
	static final Set<Block> LEAF_LITTER_SUPPORT_BLOCKS = Set.of(
		Blocks.GRASS_BLOCK,
		Blocks.DIRT,
		Blocks.PODZOL,
		Blocks.MYCELIUM,
		Blocks.COARSE_DIRT,
		Blocks.ROOTED_DIRT
	);
	/** Blocks whose states may host an ecosystem candidate. */
	static final Set<Block> ECOSYSTEM_GROWTH_BLOCKS = Set.of(
		Blocks.GRASS_BLOCK,
		Blocks.DIRT,
		Blocks.COARSE_DIRT,
		Blocks.PODZOL,
		Blocks.MYCELIUM,
		Blocks.ROOTED_DIRT,
		Blocks.DIRT_PATH,
		Blocks.MUD,
		Blocks.SAND,
		Blocks.RED_SAND
	);
	private static final String TREE_TYPE_OAK = "oak";
	private static final String TREE_TYPE_SPRUCE = "spruce";
	private static final String TREE_TYPE_BIRCH = "birch";
	private static final String TREE_TYPE_JUNGLE = "jungle";
	private static final String TREE_TYPE_MANGROVE = "mangrove";
	private static final String TREE_TYPE_ACACIA = "acacia";
	private static final String TREE_TYPE_DARK_OAK = "dark_oak";
	private static final String TREE_TYPE_PALE_OAK = "pale_oak";
	private static final String TREE_TYPE_CHERRY = "cherry";
	private static final String TREE_TYPE_POPLAR = "poplar";
	private static volatile long lastAutosaveBucket = Long.MIN_VALUE;
	static volatile boolean dirty = false;
	private static volatile boolean loadingPersistedData = false;
	private static volatile boolean ecosystemEnabled = true;
	static volatile NaturalGrowthConfigManager.Settings naturalGrowthSettings = NaturalGrowthConfigManager.defaults();
	static volatile NaturalErosionConfigManager.Settings naturalErosionSettings = NaturalErosionConfigManager.defaults();
	static volatile NaturalDecayConfigManager.Settings naturalDecaySettings = NaturalDecayConfigManager.defaults();
	static volatile List<NaturalErosionConfigManager.NamedErosionRule> cachedErosionRules = List.of();
	private static final Set<ChunkRefKey> PERSISTED_CHUNK_KEYS = new LinkedHashSet<>();
	private static final Set<ChunkRefKey> RETAINED_UNLOADED_CHUNK_KEYS = new LinkedHashSet<>();
	private static final Set<ChunkRefKey> LOADED_PERSISTED_CHUNK_KEYS = new LinkedHashSet<>();
	private static final Set<ChunkRefKey> DIRTY_CHUNK_KEYS = new LinkedHashSet<>();
	private static final long SURFACE_SCAN_INTERVAL_TICKS = 20L;
	private static final Map<ChunkRefKey, SurfaceScanState> SURFACE_SCAN_STATES = new LinkedHashMap<>();
	static final Map<String, DirtState> dirtBlocksByKey = new LinkedHashMap<>();
	private static final Map<String, Map<Long, DirtState>> dirtStatesByLevelAndPosition = new LinkedHashMap<>();
	static final Map<ChunkRefKey, Set<String>> dirtKeysByChunk = new LinkedHashMap<>();
	static final Map<ColumnRefKey, Set<String>> dirtKeysByColumn = new LinkedHashMap<>();
	private static final Map<CandidatePositionKey, Integer> CANDIDATE_POSITION_MASKS = new LinkedHashMap<>();
	private static final Map<ChunkRefKey, Set<CandidatePositionKey>> CANDIDATE_POSITION_KEYS_BY_CHUNK = new LinkedHashMap<>();
	// A position has one owner only. Surface discovery order is the priority:
	// dirt/erosion, tree, cactus, grass, desert foliage, foliage, then decay.
	static final int CANDIDATE_DIRT = 1;
	static final int CANDIDATE_TREE = 1 << 1;
	static final int CANDIDATE_CACTUS = 1 << 2;
	static final int CANDIDATE_GRASS = 1 << 3;
	static final int CANDIDATE_FOLIAGE = 1 << 4;
	static final int CANDIDATE_DECAY = 1 << 5;
	static final int CANDIDATE_WET = 1 << 6;
	static final int CANDIDATE_DESERT_FOLIAGE = 1 << 7;

	private static final ChunkAPIManager.ChunkLifecycleListener CHUNK_LISTENER = new ChunkAPIManager.ChunkLifecycleListener() {
		@Override
		public void onChunkLoaded(ServerLevel level, int chunkX, int chunkZ) {
			loadPersistedChunkData(level, chunkX, chunkZ);
		}

		@Override
		public void onChunkUnloaded(ServerLevel level, int chunkX, int chunkZ) {
			persistAndEvictChunkState(level, chunkX, chunkZ);
		}
	};
	private static String cachedProbeLevelId = "";
	private static long cachedProbeGameTime = Long.MIN_VALUE;
	private static int cachedProbeX;
	private static int cachedProbeZ;
	private static BlockPos cachedGroundPosition;
	private static String cachedAbsoluteTimeLevelId = "";
	private static long cachedAbsoluteTimeGameTime = Long.MIN_VALUE;
	private static long cachedAbsoluteDayTime = Long.MIN_VALUE;

	EcosystemAPIManager() {
	}

	public static void initialize() {
		EcosystemConfigManager.initialize();
		ChunkAPIManager.registerChunkLifecycleListener(CHUNK_LISTENER);
	}

	static void refreshSettings() {
		loadConfig();
	}

	public static void reset() {
		EcosystemConfigManager.reset();
		dirtBlocksByKey.clear();
		dirtStatesByLevelAndPosition.clear();
		dirtKeysByChunk.clear();
		dirtKeysByColumn.clear();
		CANDIDATE_POSITION_MASKS.clear();
		CANDIDATE_POSITION_KEYS_BY_CHUNK.clear();
		EcosystemNaturalGrowthManager.clearTrackedCandidateState();
		EcosystemNaturalDecayManager.clearTrackedCandidateState();
		PERSISTED_CHUNK_KEYS.clear();
		RETAINED_UNLOADED_CHUNK_KEYS.clear();
		LOADED_PERSISTED_CHUNK_KEYS.clear();
		DIRTY_CHUNK_KEYS.clear();
		lastAutosaveBucket = Long.MIN_VALUE;
		dirty = false;
		loadingPersistedData = false;
		cachedGroundPosition = null;
		cachedProbeLevelId = "";
		cachedProbeGameTime = Long.MIN_VALUE;
		cachedAbsoluteTimeLevelId = "";
		cachedAbsoluteTimeGameTime = Long.MIN_VALUE;
		cachedAbsoluteDayTime = Long.MIN_VALUE;
		SURFACE_SCAN_STATES.clear();
	}

	public static void onServerTick(MinecraftServer server) {
	}

	public static boolean isEnabled() {
		return ecosystemEnabled;
	}

	private static NaturalGrowthConfigManager.Settings currentGrowthSettings() {
		return naturalGrowthSettings == null ? NaturalGrowthConfigManager.defaults() : naturalGrowthSettings;
	}

	private static NaturalErosionConfigManager.Settings currentErosionSettings() {
		return naturalErosionSettings == null ? NaturalErosionConfigManager.defaults() : naturalErosionSettings;
	}

	private static NaturalDecayConfigManager.Settings currentDecaySettings() {
		return naturalDecaySettings == null ? NaturalDecayConfigManager.defaults() : naturalDecaySettings;
	}

	static boolean isNaturalGrowthEnabled() {
		return isEnabled() && currentGrowthSettings().isEnabled();
	}

	static boolean isNaturalErosionEnabled() {
		return isEnabled() && currentErosionSettings().isEnabled();
	}

	static boolean isNaturalDecayEnabled() {
		return isEnabled() && currentDecaySettings().isEnabled();
	}

	static boolean isBlockGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.blockGrowth() != null && settings.blockGrowth().isEnabled();
	}

	static boolean isFoliageGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.foliageGrowth() != null && settings.foliageGrowth().isEnabled();
	}

	static boolean isDesertFoliageGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.desertFoliageGrowth() != null && settings.desertFoliageGrowth().isEnabled();
	}

	static boolean isVegetationGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.vegetationGrowth() != null && settings.vegetationGrowth().isEnabled();
	}

	static boolean isCactusGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.cactusGrowth() != null && settings.cactusGrowth().isEnabled();
	}

	private static boolean isTreeGrowthEnabled() {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isNaturalGrowthEnabled() && settings.treeGrowth() != null && settings.treeGrowth().isEnabled();
	}

	static boolean isTreeGrowthEnabled(String treeType) {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isTreeGrowthEnabled() && settings.treeGrowth() != null && settings.treeGrowth().isEnabled(treeType);
	}

	static boolean isVegetationGrowthEnabled(String foliageType) {
		NaturalGrowthConfigManager.Settings settings = currentGrowthSettings();
		return isVegetationGrowthEnabled() && settings.vegetationGrowth() != null && settings.vegetationGrowth().isEnabled(foliageType);
	}

	private static void loadConfig() {
		naturalGrowthSettings = NaturalGrowthAPIManager.getSettings();
		naturalErosionSettings = NaturalErosionAPIManager.getSettings();
		naturalDecaySettings = NaturalDecayAPIManager.getSettings();
		ecosystemEnabled = EcosystemConfigManager.getSettings().enabled();
		refreshErosionRuleCache();
	}

	private static void refreshErosionRuleCache() {
		List<NaturalErosionConfigManager.NamedErosionRule> rules = NaturalErosionConfigManager.erosionRulesInPriority(naturalErosionSettings);
		if (rules == null || rules.isEmpty()) {
			cachedErosionRules = List.of();
			return;
		}
		List<NaturalErosionConfigManager.NamedErosionRule> normalized = new ArrayList<>(rules.size());
		for (NaturalErosionConfigManager.NamedErosionRule rule : rules) {
			if (rule == null || rule.rule() == null) {
				continue;
			}
			normalized.add(rule);
		}
		cachedErosionRules = normalized.isEmpty() ? List.of() : List.copyOf(normalized);
	}

	public static void onServerStarted(MinecraftServer server) {
		if (server == null) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			level.getChunkSource().chunkMap.forEachReadyToSendChunk((LevelChunk chunk) -> {
				if (chunk != null) {
					loadPersistedChunkData(level, chunk.getPos().x(), chunk.getPos().z());
				}
			});
		}
	}

	public static void loadPersistedData(MinecraftServer server) {
		if (server == null) {
			return;
		}
		PERSISTED_CHUNK_KEYS.clear();
		DIRTY_CHUNK_KEYS.clear();
		loadingPersistedData = true;
		try {
			if (!isEnabled()) {
				dirtBlocksByKey.clear();
				dirtStatesByLevelAndPosition.clear();
				dirtKeysByChunk.clear();
				dirtKeysByColumn.clear();
				CANDIDATE_POSITION_MASKS.clear();
				CANDIDATE_POSITION_KEYS_BY_CHUNK.clear();
				EcosystemNaturalGrowthManager.clearTrackedCandidateState();
				EcosystemNaturalDecayManager.clearTrackedCandidateState();
				EcosystemNaturalGrowthManager.reset();
				EcosystemNaturalErosionManager.reset();
				EcosystemNaturalDecayManager.reset();
				dirty = false;
				return;
			}

			dirtBlocksByKey.clear();
			dirtStatesByLevelAndPosition.clear();
			dirtKeysByChunk.clear();
			dirtKeysByColumn.clear();
			CANDIDATE_POSITION_MASKS.clear();
			CANDIDATE_POSITION_KEYS_BY_CHUNK.clear();
			EcosystemNaturalGrowthManager.clearTrackedCandidateState();
			EcosystemNaturalDecayManager.clearTrackedCandidateState();
			EcosystemNaturalGrowthManager.reset();
			EcosystemNaturalErosionManager.reset();
			EcosystemNaturalDecayManager.reset();

			long autoSaveIntervalTicks = WorldChunkDataAPIManager.getAutoSaveIntervalTicks();
			lastAutosaveBucket = Math.floorDiv(TimeAPIManager.getGameplayTicks(), autoSaveIntervalTicks);
			dirty = false;
			DIRTY_CHUNK_KEYS.clear();
		} finally {
			loadingPersistedData = false;
		}
	}

	public static void autosavePersistedData(MinecraftServer server) {
		if (server == null || !isEnabled() || (!isNaturalGrowthEnabled() && !isNaturalErosionEnabled() && !isNaturalDecayEnabled())) {
			return;
		}

		long autoSaveIntervalTicks = WorldChunkDataAPIManager.getAutoSaveIntervalTicks();
		long bucket = Math.floorDiv(TimeAPIManager.getGameplayTicks(), autoSaveIntervalTicks);
		if (bucket == lastAutosaveBucket) {
			return;
		}

		lastAutosaveBucket = bucket;
		materializeCandidateProgressForSave(server);
		if (dirty) {
			savePersistedData(server);
		}
	}

	public static void savePersistedData(MinecraftServer server) {
		savePersistedData(server, true);
	}

	static void savePersistedData(MinecraftServer server, boolean materializeAllCandidateProgress) {
		if (server == null || !isEnabled() || (!isNaturalGrowthEnabled() && !isNaturalErosionEnabled() && !isNaturalDecayEnabled())) {
			return;
		}
		if (materializeAllCandidateProgress) {
			materializeCandidateProgressForSave(server);
		} else {
			materializeDirtyCandidateProgressForSave(server);
		}

		Set<ChunkRefKey> currentChunkKeys = collectCurrentChunkKeys();
		currentChunkKeys.addAll(RETAINED_UNLOADED_CHUNK_KEYS);
		Set<ChunkRefKey> dirtyChunkKeys = collectDirtyChunkKeys();
		Set<ChunkRefKey> staleChunkKeys = new LinkedHashSet<>(PERSISTED_CHUNK_KEYS);
		staleChunkKeys.removeAll(currentChunkKeys);
		for (ChunkRefKey chunkKey : dirtyChunkKeys) {
			if (!currentChunkKeys.contains(chunkKey)) {
				continue;
			}
			CompoundTag chunkData = createChunkPersistedData(chunkKey);
			if (chunkData == null) {
				continue;
			}
			WorldChunkDataAPIManager.setChunkSystemData(
				new WorldChunkDataKey(chunkKey.levelId(), chunkKey.chunkX(), chunkKey.chunkZ()),
				DATA_SYSTEM_ID,
				chunkData
			);
		}
		for (ChunkRefKey chunkKey : staleChunkKeys) {
			WorldChunkDataAPIManager.removeChunkSystemData(
				new WorldChunkDataKey(chunkKey.levelId(), chunkKey.chunkX(), chunkKey.chunkZ()),
				DATA_SYSTEM_ID
			);
		}
		PERSISTED_CHUNK_KEYS.clear();
		PERSISTED_CHUNK_KEYS.addAll(currentChunkKeys);
		DIRTY_CHUNK_KEYS.clear();
		dirty = false;
	}

	private static void loadPersistedChunkData(ServerLevel level, int chunkX, int chunkZ) {
		if (level == null || !isEnabled()) return;
		ChunkRefKey chunkKey = new ChunkRefKey(levelId(level), chunkX, chunkZ);
		RETAINED_UNLOADED_CHUNK_KEYS.remove(chunkKey);
		if (chunkKey.levelId().isBlank() || !LOADED_PERSISTED_CHUNK_KEYS.add(chunkKey)) return;
		CompoundTag source = WorldChunkDataAPIManager.getChunkSystemData(level, chunkX, chunkZ, DATA_SYSTEM_ID);
		boolean hasData = source != null && !source.isEmpty();
		if (hasData) {
			source.putString(FIELD_LEVEL_ID, chunkKey.levelId());
			source.putInt(FIELD_CHUNK_X, chunkX);
			source.putInt(FIELD_CHUNK_Z, chunkZ);
			boolean previousLoadingState = loadingPersistedData;
			loadingPersistedData = true;
			try {
				applyPersistedData(source);
			} finally {
				loadingPersistedData = previousLoadingState;
			}
		}
	}

	static boolean trackDirtCandidateForMode(ServerLevel world, BlockPos dirtPos, BlockState state, String mode) {
		return trackDirtCandidateForMode(world, dirtPos, state, mode, null);
	}

	static boolean trackDirtCandidateForMode(ServerLevel world, BlockPos dirtPos, BlockState state, String mode, BlockState discoveredAboveState) {
		return trackDirtCandidateForMode(world, dirtPos, state, mode, discoveredAboveState, null);
	}

	static boolean trackDirtCandidateForMode(
		ServerLevel world,
		BlockPos dirtPos,
		BlockState state,
		String mode,
		BlockState discoveredAboveState,
		Boolean discoveredSubmerged
	) {
		if (world == null || dirtPos == null || state == null || mode == null || mode.isBlank()) {
			return false;
		}
		if (!isModeEnabled(mode)) {
			return false;
		}
		if (!isCandidateForMode(world, dirtPos, state, mode, discoveredAboveState, discoveredSubmerged)) {
			return false;
		}

		String key = dirtKey(world, dirtPos);
		DirtState existing = dirtBlocksByKey.get(key);
		if (existing != null && mode.equals(existing.mode)) {
			return false;
		}

		String erosionRuleId = "";
		double requiredGrowthTicks;
		if (MODE_SURFACE_DIRT.equals(mode)) {
			requiredGrowthTicks = EcosystemNaturalGrowthManager.resolveSurfaceDirtRequiredGrowthTicks(world);
		} else {
			NaturalErosionConfigManager.NamedErosionRule erosionRule = resolveErosionRule(world, dirtPos, state, "");
			if (erosionRule == null || erosionRule.rule() == null) {
				return false;
			}
			erosionRuleId = erosionRule.ruleId();
			requiredGrowthTicks = EcosystemNaturalGrowthManager.randomDaysToTicks(erosionRule.rule().erosionTime());
		}
		double startingProgress = existing != null && mode.equals(existing.mode) ? existing.progressGrowthTicks : 0.0d;

		if (!putDirtState(key, new DirtState(
			levelId(world),
			dirtPos.asLong(),
			mode,
			erosionRuleId,
			requiredGrowthTicks,
			Math.max(0.0d, Math.min(requiredGrowthTicks, startingProgress)),
			resolveAbsoluteDayTime(world)
		))) {
			return false;
		}
		dirty = true;
		return true;
	}

	static boolean trackWetCandidate(
		ServerLevel world,
		BlockPos dirtPos,
		BlockState state,
		NaturalErosionConfigManager.NamedErosionRule erosionRule
	) {
		if (world == null || dirtPos == null || state == null || erosionRule == null || erosionRule.rule() == null
			|| !EcosystemNaturalErosionManager.isEnabled()) {
			return false;
		}
		String key = dirtKey(world, dirtPos);
		DirtState existing = dirtBlocksByKey.get(key);
		if (existing != null && MODE_WET.equals(existing.mode)) {
			return false;
		}
		double requiredGrowthTicks = EcosystemNaturalGrowthManager.randomDaysToTicks(erosionRule.rule().erosionTime());
		if (requiredGrowthTicks <= 0.0d) {
			return false;
		}
		if (!putDirtState(key, new DirtState(
			levelId(world),
			dirtPos.asLong(),
			MODE_WET,
			erosionRule.ruleId(),
			requiredGrowthTicks,
			existing != null && MODE_WET.equals(existing.mode) ? existing.progressGrowthTicks : 0.0d,
			resolveAbsoluteDayTime(world)
		))) {
			return false;
		}
		dirty = true;
		return true;
	}

	static boolean isTrackableGroundBlock(BlockState state) {
		return EcosystemNaturalErosionManager.isTrackableGroundBlock(state);
	}

	static boolean isCandidateForMode(ServerLevel world, BlockPos blockPos, BlockState state, String mode) {
		return isCandidateForMode(world, blockPos, state, mode, null);
	}

	static boolean isCandidateForMode(ServerLevel world, BlockPos blockPos, BlockState state, String mode, BlockState discoveredAboveState) {
		return isCandidateForMode(world, blockPos, state, mode, discoveredAboveState, null);
	}

	static boolean isCandidateForMode(
		ServerLevel world,
		BlockPos blockPos,
		BlockState state,
		String mode,
		BlockState discoveredAboveState,
		Boolean discoveredSubmerged
	) {
		if (!isModeEnabled(mode)) {
			return false;
		}
		if (MODE_WET.equals(mode)) {
			return (EcosystemNaturalErosionManager.isWaterErosionEnabled()
				|| EcosystemNaturalErosionManager.isLavaErosionEnabled())
				&& EcosystemNaturalErosionManager.isWetTrackedCandidate(world, blockPos, state);
		}
		if (MODE_SURFACE_DIRT.equals(mode)) {
			return isBlockGrowthEnabled()
				&& EcosystemNaturalGrowthManager.isSurfaceDirtCandidate(world, blockPos, state, discoveredAboveState, discoveredSubmerged);
		}
		return false;
	}

	static boolean isModeEnabled(String mode) {
		if (MODE_WET.equals(mode)) {
			return EcosystemNaturalErosionManager.isWaterErosionEnabled()
				|| EcosystemNaturalErosionManager.isLavaErosionEnabled();
		}
		if (MODE_SURFACE_DIRT.equals(mode)) {
			return isBlockGrowthEnabled();
		}
		return false;
	}

	private static double defaultErosionGrowthTicks() {
		for (NaturalErosionConfigManager.NamedErosionRule rule : cachedErosionRules) {
			if (!rule.rule().enabled()) {
				continue;
			}
			double ticks = EcosystemNaturalGrowthManager.randomDaysToTicks(rule.rule().erosionTime());
			if (ticks > 0.0d) {
				return ticks;
			}
		}
		return 7.0d * TimeAPIManager.MINECRAFT_TICKS_PER_CYCLE;
	}

	static boolean tryGrowTreeAtGround(ServerLevel world, BlockPos groundPos, String treeType) {
		return EcosystemNaturalGrowthManager.tryGrowTreeAtGround(world, groundPos, treeType);
	}

	static boolean isLavaMagmaSourceBlockId(String blockId) {
		return EcosystemNaturalErosionManager.isLavaMagmaSourceBlockId(blockId);
	}

	private static boolean putDirtState(String key, DirtState value) {
		if (key == null || value == null) {
			return false;
		}
		if (loadingPersistedData) {
			return putDirtStateDuringLoad(key, value);
		}
		DirtState previous = dirtBlocksByKey.get(key);
		int previousBit = previous == null ? 0 : dirtCandidateBit(previous.mode);
		int nextBit = dirtCandidateBit(value.mode);
		int currentMask = CANDIDATE_POSITION_MASKS.getOrDefault(
			new CandidatePositionKey(value.levelId, value.dirtPos),
			0
		);
		if (currentMask != 0 && currentMask != nextBit && currentMask != previousBit) {
			return false;
		}

		ChunkRefKey previousChunkKey = null;
		if (previous != null) {
			dirtBlocksByKey.remove(key);
			removeDirtPositionIndex(previous);
			previousChunkKey = chunkRefForPos(previous.levelId, previous.dirtPos);
			removeCandidatePositionBit(previous.levelId, previous.dirtPos, previousBit);
			removeChunkIndex(dirtKeysByChunk, previousChunkKey, key);
			removeColumnIndex(previous, key);
			markChunkDirty(previousChunkKey);
		}
		if (!addCandidatePositionBit(value.levelId, value.dirtPos, nextBit)) {
			if (previous != null) {
				// The preflight above should make this unreachable, but preserve the
				// existing candidate if another registration raced this update.
				dirtBlocksByKey.put(key, previous);
				putDirtPositionIndex(previous);
				ChunkRefKey restoreChunkKey = chunkRefForPos(previous.levelId, previous.dirtPos);
				addChunkIndex(dirtKeysByChunk, restoreChunkKey, key);
				addColumnIndex(previous, key);
				addCandidatePositionBit(previous.levelId, previous.dirtPos, previousBit);
			}
			return false;
		}
		dirtBlocksByKey.put(key, value);
		ChunkRefKey nextChunkKey = null;
		if (value != null) {
			putDirtPositionIndex(value);
			nextChunkKey = chunkRefForPos(value.levelId, value.dirtPos);
			addChunkIndex(dirtKeysByChunk, nextChunkKey, key);
			addColumnIndex(value, key);
			markChunkDirty(nextChunkKey);
		}
		if (value != null) {
			if (!loadingPersistedData) {
				EcosystemNaturalGrowthManager.registerCandidateSchedule(
					nextChunkKey,
					value.progressGrowthTicks,
					value.lastProcessedAbsoluteDayTime,
					value.requiredGrowthTicks
				);
			}
		}
		return true;
	}

	private static boolean putDirtStateDuringLoad(String key, DirtState value) {
		if (dirtBlocksByKey.containsKey(key)) {
			return false;
		}
		int candidateBit = dirtCandidateBit(value.mode);
		if (!addCandidatePositionBit(value.levelId, value.dirtPos, candidateBit)) {
			return false;
		}
		dirtBlocksByKey.put(key, value);
		putDirtPositionIndex(value);
		ChunkRefKey chunkKey = chunkRefForPos(value.levelId, value.dirtPos);
		addChunkIndex(dirtKeysByChunk, chunkKey, key);
		addColumnIndex(value, key);
		return true;
	}

	private static int dirtCandidateBit(String mode) {
		return MODE_WET.equals(mode) ? CANDIDATE_WET : CANDIDATE_DIRT;
	}

	static DirtState removeDirtStateByKey(String key) {
		DirtState removed = dirtBlocksByKey.remove(key);
		if (removed != null) {
			removeDirtPositionIndex(removed);
			ChunkRefKey chunkKey = chunkRefForPos(removed.levelId, removed.dirtPos);
			removeCandidatePositionBit(removed.levelId, removed.dirtPos, dirtCandidateBit(removed.mode));
			removeChunkIndex(dirtKeysByChunk, chunkKey, key);
			removeColumnIndex(removed, key);
			markChunkDirty(chunkKey);
			EcosystemNaturalGrowthManager.refreshCandidateSchedule(chunkKey);
		}
		return removed;
	}

	static DirtState dirtStateAt(String levelId, long packedPosition) {
		if (levelId == null || levelId.isBlank() || packedPosition == Long.MIN_VALUE) {
			return null;
		}
		Map<Long, DirtState> states = dirtStatesByLevelAndPosition.get(levelId);
		return states == null ? null : states.get(packedPosition);
	}

	private static void putDirtPositionIndex(DirtState dirt) {
		if (dirt == null || dirt.levelId.isBlank() || dirt.dirtPos == Long.MIN_VALUE) {
			return;
		}
		dirtStatesByLevelAndPosition
			.computeIfAbsent(dirt.levelId, ignored -> new LinkedHashMap<>())
			.put(dirt.dirtPos, dirt);
	}

	private static void removeDirtPositionIndex(DirtState dirt) {
		if (dirt == null || dirt.levelId.isBlank() || dirt.dirtPos == Long.MIN_VALUE) {
			return;
		}
		Map<Long, DirtState> states = dirtStatesByLevelAndPosition.get(dirt.levelId);
		if (states == null) {
			return;
		}
		states.remove(dirt.dirtPos);
		if (states.isEmpty()) {
			dirtStatesByLevelAndPosition.remove(dirt.levelId);
		}
	}

	private static void addColumnIndex(DirtState dirt, String entryKey) {
		if (dirt == null) {
			return;
		}
		dirtKeysByColumn.computeIfAbsent(
			new ColumnRefKey(dirt.levelId, BlockPos.getX(dirt.dirtPos), BlockPos.getZ(dirt.dirtPos)),
			ignored -> new LinkedHashSet<>()
		).add(entryKey);
	}

	private static void removeColumnIndex(DirtState dirt, String entryKey) {
		if (dirt == null) {
			return;
		}
		ColumnRefKey columnKey = new ColumnRefKey(dirt.levelId, BlockPos.getX(dirt.dirtPos), BlockPos.getZ(dirt.dirtPos));
		Set<String> keys = dirtKeysByColumn.get(columnKey);
		if (keys == null) {
			return;
		}
		keys.remove(entryKey);
		if (keys.isEmpty()) {
			dirtKeysByColumn.remove(columnKey);
		}
	}

	private static void addChunkIndex(Map<ChunkRefKey, Set<String>> indexMap, ChunkRefKey chunkKey, String entryKey) {
		if (indexMap == null || chunkKey == null || entryKey == null || entryKey.isBlank()) {
			return;
		}
		indexMap.computeIfAbsent(chunkKey, ignored -> new LinkedHashSet<>()).add(entryKey);
	}

	private static void removeChunkIndex(Map<ChunkRefKey, Set<String>> indexMap, ChunkRefKey chunkKey, String entryKey) {
		if (indexMap == null || chunkKey == null || entryKey == null || entryKey.isBlank()) {
			return;
		}
		Set<String> keys = indexMap.get(chunkKey);
		if (keys == null) {
			return;
		}
		keys.remove(entryKey);
		if (!keys.isEmpty()) {
			return;
		}
		indexMap.remove(chunkKey);
	}

	static int candidateMaskAt(ServerLevel world, BlockPos position) {
		if (world == null || position == null) {
			return 0;
		}
		return CANDIDATE_POSITION_MASKS.getOrDefault(
			new CandidatePositionKey(levelId(world), position.asLong()),
			0
		);
	}

	static void invalidateCandidatesAt(EcosystemBlockChangeEvent event) {
		if (event == null || event.level() == null || event.position() == null) {
			return;
		}
		ServerLevel world = event.level();
		BlockPos position = event.position();
		int candidateMask = candidateMaskAt(world, position);
		if (candidateMask == 0) {
			return;
		}

		String worldId = levelId(world);
		long packedPosition = position.asLong();
		if ((candidateMask & (CANDIDATE_DIRT | CANDIDATE_WET)) != 0) {
			DirtState dirt = dirtStateAt(worldId, packedPosition);
			if (dirt != null) {
				removeDirtStateByKey(dirt.key());
			}
		}

		ChunkRefKey chunkKey = chunkRefForPos(worldId, packedPosition);
		int growthCandidateMask = CANDIDATE_TREE
			| CANDIDATE_CACTUS
			| CANDIDATE_GRASS
			| CANDIDATE_FOLIAGE
			| CANDIDATE_DESERT_FOLIAGE;
		if ((candidateMask & growthCandidateMask) != 0) {
			EcosystemNaturalGrowthManager.removeCandidatesAt(chunkKey, packedPosition);
		}
		if ((candidateMask & CANDIDATE_DECAY) != 0) {
			EcosystemNaturalDecayManager.removeCandidateAt(chunkKey, packedPosition);
		}
	}

	private static boolean addCandidatePositionMask(String levelId, long position, int bit) {
		if (levelId == null || levelId.isBlank() || position == Long.MIN_VALUE) {
			return false;
		}
		CandidatePositionKey key = new CandidatePositionKey(levelId, position);
		int currentMask = CANDIDATE_POSITION_MASKS.getOrDefault(key, 0);
		if (currentMask != 0 && currentMask != bit) {
			return false;
		}
		if (currentMask == bit) {
			return true;
		}
		CANDIDATE_POSITION_MASKS.put(key, bit);
		CANDIDATE_POSITION_KEYS_BY_CHUNK
			.computeIfAbsent(chunkRefForPos(levelId, position), ignored -> new LinkedHashSet<>())
			.add(key);
		return true;
	}

	static boolean addCandidatePositionBit(String levelId, long position, int bit) {
		return addCandidatePositionMask(levelId, position, bit);
	}

	static boolean canClaimCandidatePosition(String levelId, long position, int bit) {
		if (levelId == null || levelId.isBlank() || position == Long.MIN_VALUE) {
			return false;
		}
		int currentMask = CANDIDATE_POSITION_MASKS.getOrDefault(
			new CandidatePositionKey(levelId, position),
			0
		);
		if (currentMask != 0 && currentMask != bit) {
			return false;
		}
		return true;
	}

	static void removeCandidatePositionBit(String levelId, long position, int bit) {
		if (levelId == null || levelId.isBlank() || position == Long.MIN_VALUE) {
			return;
		}
		CandidatePositionKey key = new CandidatePositionKey(levelId, position);
		int currentMask = CANDIDATE_POSITION_MASKS.getOrDefault(key, 0);
		int nextMask = currentMask & ~bit;
		if (nextMask == currentMask) return;
		if (nextMask == 0) {
			CANDIDATE_POSITION_MASKS.remove(key);
			ChunkRefKey chunkKey = chunkRefForPos(levelId, position);
			Set<CandidatePositionKey> keys = CANDIDATE_POSITION_KEYS_BY_CHUNK.get(chunkKey);
			if (keys != null) {
				keys.remove(key);
				if (keys.isEmpty()) CANDIDATE_POSITION_KEYS_BY_CHUNK.remove(chunkKey);
			}
		} else {
			CANDIDATE_POSITION_MASKS.put(key, nextMask);
		}
	}

	static long deriveCandidateStartTime(long lastProcessedAbsoluteDayTime, double progressTicks) {
		if (lastProcessedAbsoluteDayTime <= 0L || !Double.isFinite(progressTicks) || progressTicks <= 0.0d) {
			return Math.max(0L, lastProcessedAbsoluteDayTime);
		}
		return Math.max(0L, lastProcessedAbsoluteDayTime - (long) progressTicks);
	}

	private static void persistAndEvictChunkState(ServerLevel level, int chunkX, int chunkZ) {
		if (level == null || !isEnabled()) {
			return;
		}
		ChunkRefKey chunkKey = new ChunkRefKey(levelId(level), chunkX, chunkZ);
		if (chunkKey.levelId().isBlank()) {
			return;
		}

		EcosystemNaturalDecayManager.materializeCandidateProgressForSave(level, chunkKey);
		CompoundTag chunkData = createChunkPersistedData(chunkKey);
		WorldChunkDataKey dataKey = new WorldChunkDataKey(
			chunkKey.levelId(),
			chunkKey.chunkX(),
			chunkKey.chunkZ()
		);
		if (chunkData != null) {
		WorldChunkDataAPIManager.setChunkSystemData(dataKey, DATA_SYSTEM_ID, chunkData);
			PERSISTED_CHUNK_KEYS.add(chunkKey);
			RETAINED_UNLOADED_CHUNK_KEYS.add(chunkKey);
		} else {
		WorldChunkDataAPIManager.removeChunkSystemData(dataKey, DATA_SYSTEM_ID);
			PERSISTED_CHUNK_KEYS.remove(chunkKey);
			RETAINED_UNLOADED_CHUNK_KEYS.remove(chunkKey);
		}
		WorldChunkDataAPIManager.savePersistedData(level.getServer());

		evictRuntimeChunkState(chunkKey);
	}

	private static void evictRuntimeChunkState(ChunkRefKey chunkKey) {
		if (chunkKey == null) {
			return;
		}
		SURFACE_SCAN_STATES.remove(chunkKey);

		Set<String> dirtKeys = dirtKeysByChunk.remove(chunkKey);
		if (dirtKeys != null) {
			for (String dirtKey : dirtKeys) {
				DirtState dirt = dirtBlocksByKey.remove(dirtKey);
				if (dirt == null) {
					continue;
				}
				removeDirtPositionIndex(dirt);
				removeCandidatePositionBit(
					dirt.levelId,
					dirt.dirtPos,
					MODE_WET.equals(dirt.mode) ? CANDIDATE_WET : CANDIDATE_DIRT
				);
				removeColumnIndex(dirt, dirtKey);
			}
		}
		dirtKeysByColumn.entrySet().removeIf(entry -> entry.getValue() == null || entry.getValue().isEmpty());

		EcosystemNaturalGrowthManager.evictTrackedCandidateState(chunkKey);
		EcosystemNaturalDecayManager.evictTrackedCandidateState(chunkKey);

		Set<CandidatePositionKey> positionKeys = CANDIDATE_POSITION_KEYS_BY_CHUNK.remove(chunkKey);
		if (positionKeys != null) {
			for (CandidatePositionKey positionKey : positionKeys) {
				CANDIDATE_POSITION_MASKS.remove(positionKey);
			}
		}
		LOADED_PERSISTED_CHUNK_KEYS.remove(chunkKey);
		DIRTY_CHUNK_KEYS.remove(chunkKey);
		dirty = !DIRTY_CHUNK_KEYS.isEmpty();
	}

	static CandidateProgress advanceCandidateProgress(
		double trackedProgress,
		long lastProcessedAbsoluteDayTime,
		long currentAbsoluteDayTime,
		double requiredTicks
	) {
		double safeRequired = Math.max(1.0d, requiredTicks);
		double safeProgress = Double.isFinite(trackedProgress)
			? Math.max(0.0d, Math.min(safeRequired, trackedProgress))
			: 0.0d;
		long safeLast = Math.max(0L, lastProcessedAbsoluteDayTime);
		long safeCurrent = Math.max(0L, currentAbsoluteDayTime);

		// A rollback is a new clock baseline, not negative growth. Preserve the
		// accumulated progress and let subsequent forward time advance it again.
		if (safeCurrent < safeLast) {
			return new CandidateProgress(
				safeProgress,
				safeCurrent,
				deriveCandidateStartTime(safeCurrent, safeProgress)
			);
		}

		double nextProgress = Math.min(safeRequired, safeProgress + (safeCurrent - safeLast));
		return new CandidateProgress(
			nextProgress,
			safeCurrent,
			deriveCandidateStartTime(safeCurrent, nextProgress)
		);
	}

	static boolean isCandidateDue(
		double trackedProgress,
		long lastProcessedAbsoluteDayTime,
		long currentAbsoluteDayTime,
		double requiredTicks
	) {
		double safeRequired = Math.max(1.0d, requiredTicks);
		double safeProgress = Double.isFinite(trackedProgress)
			? Math.max(0.0d, Math.min(safeRequired, trackedProgress))
			: 0.0d;
		long safeLast = Math.max(0L, lastProcessedAbsoluteDayTime);
		long safeCurrent = Math.max(0L, currentAbsoluteDayTime);
		if (safeCurrent < safeLast) {
			return true;
		}
		double dueTime = safeLast + Math.max(0.0d, safeRequired - safeProgress);
		return safeCurrent >= dueTime;
	}

	static double resolveCandidateProgress(long startedAbsoluteDayTime, long currentAbsoluteDayTime, double requiredTicks) {
		long safeStart = Math.max(0L, startedAbsoluteDayTime);
		long safeCurrent = Math.max(safeStart, currentAbsoluteDayTime);
		return Math.min(Math.max(1.0d, requiredTicks), Math.max(0L, safeCurrent - safeStart));
	}

	record CandidateProgress(double progressGrowthTicks, long lastProcessedAbsoluteDayTime, long startedAbsoluteDayTime) {
	}

	static void markChunkDirty(ChunkRefKey chunkKey) {
		if (chunkKey == null || loadingPersistedData) {
			return;
		}
		DIRTY_CHUNK_KEYS.add(chunkKey);
		dirty = true;
	}

	static boolean isLoadingPersistedData() {
		return loadingPersistedData;
	}

	static void markChunkDirty(ServerLevel level, int chunkX, int chunkZ) {
		if (level != null) markChunkDirty(new ChunkRefKey(levelId(level), chunkX, chunkZ));
	}

	private static Set<ChunkRefKey> collectDirtyChunkKeys() {
		return new LinkedHashSet<>(DIRTY_CHUNK_KEYS);
	}

	static boolean chunkHasDirtMode(ChunkRefKey chunkKey, String mode) {
		if (chunkKey == null || mode == null || mode.isBlank()) {
			return false;
		}
		Set<String> keys = dirtKeysByChunk.get(chunkKey);
		if (keys == null || keys.isEmpty()) {
			return false;
		}
		for (String key : keys) {
			DirtState dirt = dirtBlocksByKey.get(key);
			if (dirt != null && mode.equals(dirt.mode)) {
				return true;
			}
		}
		return false;
	}

	static String dirtKey(ServerLevel world, BlockPos dirtPos) {
		return levelId(world) + "|" + (dirtPos == null ? -1L : dirtPos.asLong());
	}

	static String levelId(ServerLevel world) {
		String dimensionId = WorldChunkDataAPIManager.dimensionId(world);
		return dimensionId.isBlank() ? "" : dimensionId;
	}

	static ChunkRefKey chunkRefForPos(String levelId, long packedBlockPos) {
		return new ChunkRefKey(levelId, BlockPos.getX(packedBlockPos) >> 4, BlockPos.getZ(packedBlockPos) >> 4);
	}

	private static long resolveAbsoluteDayTime(ServerLevel world) {
		if (world == null) {
			return TimeAPIManager.getCurrentAbsoluteDayTime();
		}
		return TimeAPIManager.getCurrentAbsoluteDayTime(world);
	}

	static long resolveCachedAbsoluteDayTime(ServerLevel world) {
		if (world == null) {
			return TimeAPIManager.getCurrentAbsoluteDayTime();
		}
		return resolveCachedAbsoluteDayTime(world, levelId(world), world.getGameTime());
	}

	static long resolveCachedAbsoluteDayTime(ServerLevel world, String currentLevelId, long currentGameTime) {
		if (world == null) {
			return TimeAPIManager.getCurrentAbsoluteDayTime();
		}
		String safeLevelId = currentLevelId == null ? levelId(world) : currentLevelId;
		if (currentGameTime == cachedAbsoluteTimeGameTime && safeLevelId.equals(cachedAbsoluteTimeLevelId)) {
			return cachedAbsoluteDayTime;
		}
		cachedAbsoluteTimeLevelId = safeLevelId;
		cachedAbsoluteTimeGameTime = currentGameTime;
		cachedAbsoluteDayTime = TimeAPIManager.getCurrentAbsoluteDayTime(world);
		return cachedAbsoluteDayTime;
	}

	static BlockPos resolveCachedGroundPosition(ServerLevel world, LevelChunk chunk, BlockPos position) {
		if (world == null || chunk == null || position == null) {
			return null;
		}
		String currentLevelId = levelId(world);
		long currentGameTime = world.getGameTime();
		int currentX = position.getX();
		int currentZ = position.getZ();
		if (cachedGroundPosition != null
			&& currentGameTime == cachedProbeGameTime
			&& currentX == cachedProbeX
			&& currentZ == cachedProbeZ
			&& currentLevelId.equals(cachedProbeLevelId)) {
			return cachedGroundPosition;
		}
		int topY = Math.min(
			world.getMaxY() - 1,
			chunk.getHeight(
				net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				currentX & 15,
				currentZ & 15
			)
		);
		BlockPos groundPosition = topY < world.getMinY() ? null : new BlockPos(currentX, topY, currentZ);
		cachedProbeLevelId = currentLevelId;
		cachedProbeGameTime = currentGameTime;
		cachedProbeX = currentX;
		cachedProbeZ = currentZ;
		cachedGroundPosition = groundPosition;
		return groundPosition;
	}

	static BlockPos nextSurfaceGroundPosition(
		ServerLevel world,
		LevelChunk chunk,
		ChunkRefKey chunkKey,
		long currentGameTime,
		boolean candidateWork
	) {
		if (world == null || chunk == null || chunkKey == null) {
			return null;
		}

		SurfaceScanState state = SURFACE_SCAN_STATES.computeIfAbsent(chunkKey, EcosystemAPIManager::createSurfaceScanState);
		if (state.nextScanTick == Long.MIN_VALUE) {
			int initialDelay = Math.floorMod((int) (state.mixedSeed >>> 16), (int) SURFACE_SCAN_INTERVAL_TICKS);
			if (initialDelay > 0) {
				state.nextScanTick = currentGameTime + initialDelay;
				return null;
			}
			state.nextScanTick = currentGameTime;
		}
		if (currentGameTime < state.nextScanTick) {
			return null;
		}
		if (candidateWork && state.candidateDeferrals < 1) {
			state.candidateDeferrals++;
			state.nextScanTick = currentGameTime + 1L;
			return null;
		}

		int localIndex = (state.scanStart + state.cursor * state.scanStep) & 255;
		int localX = localIndex & 15;
		int localZ = (localIndex >>> 4) & 15;
		state.cursor = (state.cursor + 1) & 255;
		state.nextScanTick = currentGameTime + SURFACE_SCAN_INTERVAL_TICKS;
		state.candidateDeferrals = 0;
		BlockPos probe = new BlockPos(chunk.getPos().getMinBlockX() + localX, world.getMinY(), chunk.getPos().getMinBlockZ() + localZ);
		BlockPos groundPosition = resolveCachedGroundPosition(world, chunk, probe);
		return groundPosition;
	}

	private static SurfaceScanState createSurfaceScanState(ChunkRefKey chunkKey) {
		long scanSeed = 0x9E3779B97F4A7C15L
			^ ((long) chunkKey.chunkX() * 0xBF58476D1CE4E5B9L)
			^ ((long) chunkKey.chunkZ() * 0x94D049BB133111EBL)
			^ (long) chunkKey.levelId().hashCode();
		long mixedSeed = mixSurfaceScanSeed(scanSeed);
		return new SurfaceScanState(mixedSeed, (int) mixedSeed & 255, (((int) (mixedSeed >>> 8)) & 255) | 1);
	}

	private static final class SurfaceScanState {
		private final long mixedSeed;
		private final int scanStart;
		private final int scanStep;
		private int cursor;
		private long nextScanTick = Long.MIN_VALUE;
		private int candidateDeferrals;

		private SurfaceScanState(long mixedSeed, int scanStart, int scanStep) {
			this.mixedSeed = mixedSeed;
			this.scanStart = scanStart;
			this.scanStep = scanStep;
		}
	}

	private static long mixSurfaceScanSeed(long value) {
		value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
		value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
		return value ^ (value >>> 31);
	}

	static void invalidateCachedGroundPosition() {
		cachedGroundPosition = null;
	}

	static long normalizePreviousAbsoluteTick(long previousAbsoluteTick, long currentAbsoluteTick) {
		long safePrevious = Math.max(0L, previousAbsoluteTick);
		long safeCurrent = Math.max(0L, currentAbsoluteTick);
		if (safePrevious > safeCurrent) {
			return safeCurrent;
		}
		return safePrevious;
	}

	static boolean tryGrowGrassAtGround(ServerLevel world, BlockPos groundPos) {
		return EcosystemNaturalGrowthManager.tryGrowGrassAtGround(world, groundPos);
	}

	static boolean tryGrowFoliageAtGround(ServerLevel world, BlockPos groundPos, String foliageType) {
		return EcosystemNaturalGrowthManager.tryGrowFoliageAtGround(world, groundPos, foliageType);
	}

	static boolean tryGrowDesertFoliageAtGround(ServerLevel world, BlockPos groundPos) {
		return EcosystemNaturalGrowthManager.tryGrowDesertFoliageAtGround(world, groundPos);
	}

	static boolean tryGrowCactusAtGround(ServerLevel world, BlockPos groundPos) {
		return EcosystemNaturalGrowthManager.tryGrowCactusAtGround(world, groundPos);
	}

	static boolean tryApplyTreeDecayAtTarget(ServerLevel world, BlockPos targetPos) {
		return EcosystemNaturalDecayManager.tryApplyTreeDecayAtTarget(world, targetPos);
	}

	static boolean isNaturallyGeneratedLeaf(BlockState state) {
		return EcosystemNaturalDecayManager.isNaturallyGeneratedLeaf(state);
	}

	static int getFoliageAmount(BlockState state) {
		return EcosystemNaturalGrowthManager.getFoliageAmount(state);
	}

	static int getFoliageMaxAmount(BlockState state) {
		return EcosystemNaturalGrowthManager.getFoliageMaxAmount(state);
	}

	static IntegerProperty findFoliageAmountProperty(BlockState state) {
		return EcosystemNaturalGrowthManager.findFoliageAmountProperty(state);
	}

	static BlockState setFoliageAmount(BlockState state, int targetAmount) {
		return EcosystemNaturalGrowthManager.setFoliageAmount(state, targetAmount);
	}

	static int getLeafLitterAmount(BlockState state) {
		return EcosystemNaturalDecayManager.getLeafLitterAmount(state);
	}

	static int getLeafLitterMaxAmount(BlockState state) {
		return EcosystemNaturalDecayManager.getLeafLitterMaxAmount(state);
	}

	static IntegerProperty findLeafLitterAmountProperty(BlockState state) {
		return EcosystemNaturalDecayManager.findLeafLitterAmountProperty(state);
	}

	static BlockState setLeafLitterAmount(BlockState state, int targetAmount) {
		return EcosystemNaturalDecayManager.setLeafLitterAmount(state, targetAmount);
	}

	static Block resolveWetGroundReplacementBlock(ServerLevel world, BlockPos pos, BlockState state, String preferredRuleId) {
		return EcosystemNaturalErosionManager.resolveWetGroundReplacementBlock(world, pos, state, preferredRuleId);
	}

	static NaturalErosionConfigManager.NamedErosionRule resolveErosionRule(
		ServerLevel world,
		BlockPos pos,
		BlockState state,
		String preferredRuleId
	) {
		return EcosystemNaturalErosionManager.resolveErosionRule(world, pos, state, preferredRuleId);
	}

	static Block resolveSurfaceDirtGrowthBlock(ServerLevel world, BlockPos pos) {
		return EcosystemNaturalGrowthManager.resolveSurfaceDirtGrowthBlock(world, pos);
	}

	private static ChunkRefKey applyPersistedData(CompoundTag source) {
		if (source == null || source.isEmpty()) {
			return null;
		}

		String levelId = getString(source, FIELD_LEVEL_ID, "").trim();
		if (levelId.isEmpty()) {
			return null;
		}
		int chunkX = (int) getLong(source, FIELD_CHUNK_X, Integer.MIN_VALUE);
		int chunkZ = (int) getLong(source, FIELD_CHUNK_Z, Integer.MIN_VALUE);
		if (chunkX == Integer.MIN_VALUE || chunkZ == Integer.MIN_VALUE) {
			return null;
		}

		ChunkRefKey chunkKey = new ChunkRefKey(levelId, chunkX, chunkZ);

		if (source.get(FIELD_GROUND_BLOCKS) instanceof ListTag dirtBlocks) {
			for (Tag element : dirtBlocks) {
				DirtState dirt = element instanceof CompoundTag compound ? DirtState.fromNbt(compound) : null;
				if (dirt == null) {
					continue;
				}
				putDirtState(dirt.key(), dirt);
			}
		}
		EcosystemNaturalGrowthManager.applyPersistedData(chunkKey, source);
		EcosystemNaturalDecayManager.applyPersistedData(chunkKey, source);
		EcosystemNaturalGrowthManager.refreshCandidateSchedule(chunkKey);
		EcosystemNaturalDecayManager.refreshCandidateSchedule(chunkKey);

		PERSISTED_CHUNK_KEYS.add(chunkKey);
		return chunkKey;
	}

	private static CompoundTag createChunkPersistedData(ChunkRefKey chunkKey) {
		if (chunkKey == null) {
			return null;
		}

		ListTag dirtBlocks = new ListTag();
		Set<String> dirtKeys = dirtKeysByChunk.get(chunkKey);
		if (dirtKeys != null) {
			for (String key : dirtKeys) {
				DirtState dirt = dirtBlocksByKey.get(key);
				if (dirt != null) {
					dirtBlocks.add(dirt.toNbt());
				}
			}
		}

		CompoundTag growthData = EcosystemNaturalGrowthManager.createChunkPersistedData(chunkKey);
		CompoundTag decayData = EcosystemNaturalDecayManager.createChunkPersistedData(chunkKey);
		boolean hasData = (dirtKeys != null && !dirtKeys.isEmpty()) || growthData != null || decayData != null;
		if (!hasData) {
			return null;
		}

		CompoundTag builder = new CompoundTag();
		builder.putString(FIELD_LEVEL_ID, chunkKey.levelId());
		builder.putInt(FIELD_CHUNK_X, chunkKey.chunkX());
		builder.putInt(FIELD_CHUNK_Z, chunkKey.chunkZ());
		builder.put(FIELD_GROUND_BLOCKS, dirtBlocks);
		if (growthData != null) {
			builder.put(FIELD_TREE_CANDIDATES, growthData.get(FIELD_TREE_CANDIDATES));
			builder.put(FIELD_CACTUS_CANDIDATES, growthData.get(FIELD_CACTUS_CANDIDATES));
			builder.put(FIELD_GRASS_CANDIDATES, growthData.get(FIELD_GRASS_CANDIDATES));
			builder.put(FIELD_DESERT_FOLIAGE_GROWTH_CANDIDATES, growthData.get(FIELD_DESERT_FOLIAGE_GROWTH_CANDIDATES));
			builder.put(FIELD_FOLIAGE_CANDIDATES, growthData.get(FIELD_FOLIAGE_CANDIDATES));
		}
		if (decayData != null) {
			builder.put(FIELD_TREE_DECAY_CANDIDATES, decayData.get(FIELD_TREE_DECAY_CANDIDATES));
		}
		return builder;
	}

	private static void materializeCandidateProgressForSave(MinecraftServer server) {
		if (server == null) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			EcosystemNaturalGrowthManager.materializeCandidateProgressForSave(level);
			EcosystemNaturalDecayManager.materializeCandidateProgressForSave(level);
		}
	}

	private static void materializeDirtyCandidateProgressForSave(MinecraftServer server) {
		Set<ChunkRefKey> dirtyChunkKeys = collectDirtyChunkKeys();
		if (server == null || dirtyChunkKeys.isEmpty()) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			String currentLevelId = levelId(level);
			Set<ChunkRefKey> levelDirtyChunkKeys = new LinkedHashSet<>();
			for (ChunkRefKey chunkKey : dirtyChunkKeys) {
				if (chunkKey != null && currentLevelId.equals(chunkKey.levelId())) {
					levelDirtyChunkKeys.add(chunkKey);
				}
			}
			EcosystemNaturalGrowthManager.materializeCandidateProgressForSave(level, levelDirtyChunkKeys);
			for (ChunkRefKey chunkKey : levelDirtyChunkKeys) {
				EcosystemNaturalDecayManager.materializeCandidateProgressForSave(level, chunkKey);
			}
		}
	}

	static CompoundTag buildChunkPersistedData(Consumer<CompoundTag> writer) {
		if (writer == null) {
			return null;
		}
		CompoundTag builder = new CompoundTag();
		writer.accept(builder);
		return builder;
	}

	private static Set<ChunkRefKey> collectCurrentChunkKeys() {
		Set<ChunkRefKey> keys = new LinkedHashSet<>();
		keys.addAll(dirtKeysByChunk.keySet());
		keys.addAll(EcosystemNaturalGrowthManager.collectTrackedChunkKeys());
		keys.addAll(EcosystemNaturalDecayManager.collectTrackedChunkKeys());
		return keys;
	}

	private static long getLong(CompoundTag object, String key, long fallback) {
		if (object == null || key == null || key.isBlank()) return fallback;
		try { return object.getLong(key).orElse(fallback); }
		catch (RuntimeException ignored) { return fallback; }
	}

	private static double getDouble(CompoundTag object, String key, double fallback) {
		if (object == null || key == null || key.isBlank()) return fallback;
		try { return object.getDouble(key).orElse(fallback); }
		catch (RuntimeException ignored) { return fallback; }
	}

	private static String getString(CompoundTag object, String key, String fallback) {
		if (object == null || key == null || key.isBlank()) return fallback;
		try { return object.getString(key).orElse(fallback); }
		catch (RuntimeException ignored) { return fallback; }
	}

	record ChunkRefKey(String levelId, int chunkX, int chunkZ) {
	}

	record SurfaceDiscoverySample(BlockPos groundPos, BlockState groundState, BlockState aboveState) {
	}

	record ColumnRefKey(String levelId, int blockX, int blockZ) {
	}

	record CandidatePositionKey(String levelId, long position) {
	}

	record TreeCandidateOption(long groundPos, String treeType, double requiredGrowthTicks) {
	}

	static final class CactusCandidateState {
		final String levelId;
		final int chunkX;
		final int chunkZ;
		final long groundPos;
		final String initialSeasonId;
		final double requiredGrowthTicks;
		double progressGrowthTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		CactusCandidateState(
			String levelId,
			int chunkX,
			int chunkZ,
			long groundPos,
			String initialSeasonId,
			double requiredGrowthTicks,
			double progressGrowthTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.groundPos = groundPos;
			this.initialSeasonId = EcosystemConfigManager.normalize(initialSeasonId);
			this.requiredGrowthTicks = Math.max(1.0d, requiredGrowthTicks);
			this.progressGrowthTicks = Math.max(0.0d, Math.min(this.requiredGrowthTicks, progressGrowthTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressGrowthTicks);
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putInt(FIELD_CHUNK_X, chunkX);
			data.putInt(FIELD_CHUNK_Z, chunkZ);
			data.putLong(FIELD_CACTUS_GROUND_POS, groundPos);
			data.putString(FIELD_INITIAL_SEASON_ID, initialSeasonId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredGrowthTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressGrowthTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		static CactusCandidateState fromNbt(CompoundTag source, ChunkRefKey chunkKey) {
			if (source == null || chunkKey == null) {
				return null;
			}
			long groundPos = getLong(source, FIELD_CACTUS_GROUND_POS, Long.MIN_VALUE);
			if (groundPos == Long.MIN_VALUE) {
				return null;
			}
			String initialSeasonId = EcosystemConfigManager.normalize(getString(source, FIELD_INITIAL_SEASON_ID, "spring"));
			double requiredGrowthTicks = getDouble(
				source,
				FIELD_REQUIRED_GROWTH_TICKS,
				Math.max(1.0d, EcosystemNaturalGrowthManager.resolveCactusRequiredGrowthTicks(null, initialSeasonId))
			);
			double progressGrowthTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
			long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
			CactusCandidateState result = new CactusCandidateState(
				chunkKey.levelId(),
				chunkKey.chunkX(),
				chunkKey.chunkZ(),
				groundPos,
				initialSeasonId,
				requiredGrowthTicks,
				progressGrowthTicks,
				lastProcessedAbsoluteDayTime
			);
			long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
			if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
			return result;
		}
	}

	static final class GrassCandidateState {
		final String levelId;
		final int chunkX;
		final int chunkZ;
		final long groundPos;
		final String initialSeasonId;
		final double requiredGrowthTicks;
		double progressGrowthTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		GrassCandidateState(
			String levelId,
			int chunkX,
			int chunkZ,
			long groundPos,
			String initialSeasonId,
			double requiredGrowthTicks,
			double progressGrowthTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.groundPos = groundPos;
			this.initialSeasonId = EcosystemConfigManager.normalize(initialSeasonId);
			this.requiredGrowthTicks = Math.max(1.0d, requiredGrowthTicks);
			this.progressGrowthTicks = Math.max(0.0d, Math.min(this.requiredGrowthTicks, progressGrowthTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressGrowthTicks);
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putInt(FIELD_CHUNK_X, chunkX);
			data.putInt(FIELD_CHUNK_Z, chunkZ);
			data.putLong(FIELD_GRASS_GROUND_POS, groundPos);
			data.putString(FIELD_INITIAL_SEASON_ID, initialSeasonId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredGrowthTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressGrowthTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		static GrassCandidateState fromNbt(CompoundTag source, ChunkRefKey chunkKey) {
			if (source == null || chunkKey == null) {
				return null;
			}
			long groundPos = getLong(source, FIELD_GRASS_GROUND_POS, Long.MIN_VALUE);
			if (groundPos == Long.MIN_VALUE) {
				return null;
			}
			String initialSeasonId = EcosystemConfigManager.normalize(getString(source, FIELD_INITIAL_SEASON_ID, "spring"));
			double requiredGrowthTicks = getDouble(
				source,
				FIELD_REQUIRED_GROWTH_TICKS,
				Math.max(1.0d, EcosystemNaturalGrowthManager.resolveGrassRequiredGrowthTicks(null, initialSeasonId))
			);
			double progressGrowthTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
			long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
			GrassCandidateState result = new GrassCandidateState(
				chunkKey.levelId(),
				chunkKey.chunkX(),
				chunkKey.chunkZ(),
				groundPos,
				initialSeasonId,
				requiredGrowthTicks,
				progressGrowthTicks,
				lastProcessedAbsoluteDayTime
			);
			long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
			if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
			return result;
		}
	}

	static final class FoliageCandidateState {
		final String levelId;
		final int chunkX;
		final int chunkZ;
		final long groundPos;
		final String foliageType;
		final String initialSeasonId;
		final double requiredGrowthTicks;
		double progressGrowthTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		FoliageCandidateState(
			String levelId,
			int chunkX,
			int chunkZ,
			long groundPos,
			String foliageType,
			String initialSeasonId,
			double requiredGrowthTicks,
			double progressGrowthTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.groundPos = groundPos;
			String normalizedFoliageType = NaturalGrowthConfigManager.normalizeFoliageType(foliageType);
			this.foliageType = normalizedFoliageType.isBlank() ? FOLIAGE_TYPE_WILDFLOWERS : normalizedFoliageType;
			this.initialSeasonId = EcosystemConfigManager.normalize(initialSeasonId);
			this.requiredGrowthTicks = Math.max(1.0d, requiredGrowthTicks);
			this.progressGrowthTicks = Math.max(0.0d, Math.min(this.requiredGrowthTicks, progressGrowthTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressGrowthTicks);
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putInt(FIELD_CHUNK_X, chunkX);
			data.putInt(FIELD_CHUNK_Z, chunkZ);
			data.putLong(FIELD_FOLIAGE_GROUND_POS, groundPos);
			data.putString(FIELD_FOLIAGE_TYPE, foliageType);
			data.putString(FIELD_INITIAL_SEASON_ID, initialSeasonId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredGrowthTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressGrowthTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		static FoliageCandidateState fromNbt(CompoundTag source, ChunkRefKey chunkKey) {
			if (source == null || chunkKey == null) {
				return null;
			}
				long groundPos = getLong(source, FIELD_FOLIAGE_GROUND_POS, Long.MIN_VALUE);
				if (groundPos == Long.MIN_VALUE) {
					return null;
				}
				String foliageType = NaturalGrowthConfigManager.normalizeFoliageType(getString(source, FIELD_FOLIAGE_TYPE, FOLIAGE_TYPE_WILDFLOWERS));
				String initialSeasonId = EcosystemConfigManager.normalize(getString(source, FIELD_INITIAL_SEASON_ID, "spring"));
				double requiredGrowthTicks = getDouble(
					source,
					FIELD_REQUIRED_GROWTH_TICKS,
					Math.max(1.0d, EcosystemNaturalGrowthManager.resolveFoliageRequiredGrowthTicks(null, foliageType, initialSeasonId))
				);
				double progressGrowthTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
				long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
				FoliageCandidateState result = new FoliageCandidateState(
					chunkKey.levelId(),
					chunkKey.chunkX(),
					chunkKey.chunkZ(),
					groundPos,
					foliageType,
					initialSeasonId,
					requiredGrowthTicks,
					progressGrowthTicks,
					lastProcessedAbsoluteDayTime
				);
				long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
				if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
				return result;
		}
	}

	static final class TreeDecayCandidateState {
		final String levelId;
		final int chunkX;
		final int chunkZ;
		final long leafPos;
		final long targetPos;
		final String initialSeasonId;
		final double requiredDecayTicks;
		double progressDecayTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		TreeDecayCandidateState(
			String levelId,
			int chunkX,
			int chunkZ,
			long leafPos,
			long targetPos,
			String initialSeasonId,
			double requiredDecayTicks,
			double progressDecayTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.leafPos = leafPos;
			this.targetPos = targetPos;
			this.initialSeasonId = EcosystemConfigManager.normalize(initialSeasonId);
			this.requiredDecayTicks = Math.max(1.0d, requiredDecayTicks);
			this.progressDecayTicks = Math.max(0.0d, Math.min(this.requiredDecayTicks, progressDecayTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressDecayTicks);
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putInt(FIELD_CHUNK_X, chunkX);
			data.putInt(FIELD_CHUNK_Z, chunkZ);
			data.putLong(FIELD_TREE_DECAY_SOURCE_POS, leafPos);
			data.putLong(FIELD_TREE_DECAY_TARGET_POS, targetPos);
			data.putString(FIELD_INITIAL_SEASON_ID, initialSeasonId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredDecayTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressDecayTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		static TreeDecayCandidateState fromNbt(CompoundTag source, ChunkRefKey chunkKey) {
			if (source == null || chunkKey == null) {
				return null;
			}
			long targetPos = getLong(source, FIELD_TREE_DECAY_TARGET_POS, Long.MIN_VALUE);
			if (targetPos == Long.MIN_VALUE) {
				return null;
			}
			long leafPos = getLong(source, FIELD_TREE_DECAY_SOURCE_POS, targetPos);
			String initialSeasonId = EcosystemConfigManager.normalize(getString(source, FIELD_INITIAL_SEASON_ID, "spring"));
			double requiredDecayTicks = getDouble(
				source,
				FIELD_REQUIRED_GROWTH_TICKS,
				Math.max(1.0d, EcosystemNaturalDecayManager.resolveTreeDecayRequiredTicks(null, initialSeasonId))
			);
			double progressDecayTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
			long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
			TreeDecayCandidateState result = new TreeDecayCandidateState(
				chunkKey.levelId(),
				chunkKey.chunkX(),
				chunkKey.chunkZ(),
				leafPos,
				targetPos,
				initialSeasonId,
				requiredDecayTicks,
				progressDecayTicks,
				lastProcessedAbsoluteDayTime
			);
			long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
			if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
			return result;
		}
	}

	static final class TreeCandidateState {
		final String levelId;
		final int chunkX;
		final int chunkZ;
		final long groundPos;
		final String treeType;
		final String initialSeasonId;
		final double requiredGrowthTicks;
		double progressGrowthTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		TreeCandidateState(
			String levelId,
			int chunkX,
			int chunkZ,
			long groundPos,
			String treeType,
			String initialSeasonId,
			double requiredGrowthTicks,
			double progressGrowthTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.chunkX = chunkX;
			this.chunkZ = chunkZ;
			this.groundPos = groundPos;
			if (TREE_TYPE_SPRUCE.equals(treeType)) {
				this.treeType = TREE_TYPE_SPRUCE;
			} else if (TREE_TYPE_BIRCH.equals(treeType)) {
				this.treeType = TREE_TYPE_BIRCH;
			} else if (TREE_TYPE_JUNGLE.equals(treeType)) {
				this.treeType = TREE_TYPE_JUNGLE;
			} else if (TREE_TYPE_MANGROVE.equals(treeType)) {
				this.treeType = TREE_TYPE_MANGROVE;
			} else if (TREE_TYPE_ACACIA.equals(treeType)) {
				this.treeType = TREE_TYPE_ACACIA;
			} else if (TREE_TYPE_DARK_OAK.equals(treeType)) {
				this.treeType = TREE_TYPE_DARK_OAK;
			} else if (TREE_TYPE_PALE_OAK.equals(treeType)) {
				this.treeType = TREE_TYPE_PALE_OAK;
			} else if (TREE_TYPE_CHERRY.equals(treeType)) {
				this.treeType = TREE_TYPE_CHERRY;
			} else if (TREE_TYPE_POPLAR.equals(treeType)) {
				this.treeType = TREE_TYPE_POPLAR;
			} else {
				this.treeType = TREE_TYPE_OAK;
			}
			this.initialSeasonId = EcosystemConfigManager.normalize(initialSeasonId);
			this.requiredGrowthTicks = Math.max(1.0d, requiredGrowthTicks);
			this.progressGrowthTicks = Math.max(0.0d, Math.min(this.requiredGrowthTicks, progressGrowthTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressGrowthTicks);
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putInt(FIELD_CHUNK_X, chunkX);
			data.putInt(FIELD_CHUNK_Z, chunkZ);
			data.putLong(FIELD_TREE_GROUND_POS, groundPos);
			data.putString(FIELD_TREE_TYPE, treeType);
			data.putString(FIELD_INITIAL_SEASON_ID, initialSeasonId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredGrowthTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressGrowthTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		static TreeCandidateState fromNbt(CompoundTag source, ChunkRefKey chunkKey) {
			if (source == null || chunkKey == null) {
				return null;
			}
			long groundPos = getLong(source, FIELD_TREE_GROUND_POS, Long.MIN_VALUE);
			if (groundPos == Long.MIN_VALUE) {
				return null;
			}
			String treeType = getString(source, FIELD_TREE_TYPE, TREE_TYPE_OAK);
			String initialSeasonId = EcosystemConfigManager.normalize(getString(source, FIELD_INITIAL_SEASON_ID, "spring"));
			double requiredGrowthTicks = getDouble(
				source,
				FIELD_REQUIRED_GROWTH_TICKS,
				Math.max(1.0d, EcosystemNaturalGrowthManager.resolveTreeRequiredGrowthTicks(treeType, initialSeasonId))
			);
			double progressGrowthTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
			long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
			TreeCandidateState result = new TreeCandidateState(
				chunkKey.levelId(),
				chunkKey.chunkX(),
				chunkKey.chunkZ(),
				groundPos,
				treeType,
				initialSeasonId,
				requiredGrowthTicks,
				progressGrowthTicks,
				lastProcessedAbsoluteDayTime
			);
			long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
			if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
			return result;
		}
	}

	static final class DirtState {
		final String levelId;
		final long dirtPos;
		final String mode;
		final String erosionRuleId;
		double requiredGrowthTicks;
		double progressGrowthTicks;
		long lastProcessedAbsoluteDayTime;
		long startedAbsoluteDayTime;

		DirtState(
			String levelId,
			long dirtPos,
			String mode,
			String erosionRuleId,
			double requiredGrowthTicks,
			double progressGrowthTicks,
			long lastProcessedAbsoluteDayTime
		) {
			this.levelId = levelId == null ? "" : levelId;
			this.dirtPos = dirtPos;
			this.mode = MODE_SURFACE_DIRT.equals(mode) ? MODE_SURFACE_DIRT : MODE_WET;
			this.erosionRuleId = erosionRuleId == null ? "" : erosionRuleId.trim();
			this.requiredGrowthTicks = Math.max(1.0d, requiredGrowthTicks);
			this.progressGrowthTicks = Math.max(0.0d, Math.min(this.requiredGrowthTicks, progressGrowthTicks));
			this.lastProcessedAbsoluteDayTime = Math.max(0L, lastProcessedAbsoluteDayTime);
			this.startedAbsoluteDayTime = deriveCandidateStartTime(this.lastProcessedAbsoluteDayTime, this.progressGrowthTicks);
		}

		String key() {
			return levelId + "|" + dirtPos;
		}

		CompoundTag toNbt() {
			CompoundTag data = new CompoundTag();
			data.putString(FIELD_LEVEL_ID, levelId);
			data.putLong(FIELD_BLOCK_POS, dirtPos);
			data.putString(FIELD_MODE, mode);
			data.putString(FIELD_EROSION_RULE_ID, erosionRuleId);
			data.putDouble(FIELD_REQUIRED_GROWTH_TICKS, requiredGrowthTicks);
			data.putDouble(FIELD_PROGRESS_GROWTH_TICKS, progressGrowthTicks);
			data.putLong(FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, lastProcessedAbsoluteDayTime);
			data.putLong(FIELD_STARTED_ABSOLUTE_DAY_TIME, startedAbsoluteDayTime);
			return data;
		}

		private static DirtState fromNbt(CompoundTag source) {
			if (source == null) {
				return null;
			}
			String levelId = getString(source, FIELD_LEVEL_ID, "").trim();
			if (levelId.isEmpty()) {
				return null;
			}
			long dirtPos = getLong(source, FIELD_BLOCK_POS, Long.MIN_VALUE);
			if (dirtPos == Long.MIN_VALUE) {
				return null;
			}
			String mode = getString(source, FIELD_MODE, MODE_WET);
			String erosionRuleId = getString(source, FIELD_EROSION_RULE_ID, "");
			double requiredGrowthTicks = getDouble(
				source,
				FIELD_REQUIRED_GROWTH_TICKS,
				MODE_SURFACE_DIRT.equals(mode) ? 3.0d * TimeAPIManager.MINECRAFT_TICKS_PER_CYCLE : defaultErosionGrowthTicks()
			);
			double progressGrowthTicks = getDouble(source, FIELD_PROGRESS_GROWTH_TICKS, 0.0d);
			long lastProcessedAbsoluteDayTime = getLong(source, FIELD_LAST_PROCESSED_ABSOLUTE_DAY_TIME, 0L);
			DirtState result = new DirtState(
				levelId,
				dirtPos,
				mode,
				erosionRuleId,
				requiredGrowthTicks,
				progressGrowthTicks,
				lastProcessedAbsoluteDayTime
			);
			long started = getLong(source, FIELD_STARTED_ABSOLUTE_DAY_TIME, Long.MIN_VALUE);
			if (started != Long.MIN_VALUE) result.startedAbsoluteDayTime = Math.max(0L, started);
			return result;
		}
	}
}
