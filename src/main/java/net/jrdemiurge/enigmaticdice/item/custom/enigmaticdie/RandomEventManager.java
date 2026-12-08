package net.jrdemiurge.enigmaticdice.item.custom.enigmaticdie;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.jrdemiurge.enigmaticdice.EnigmaticDice;
import net.jrdemiurge.enigmaticdice.config.EnigmaticDiceConfig;
import net.jrdemiurge.enigmaticdice.config.UniqueEventConfig;
import net.jrdemiurge.enigmaticdice.config.ItemEventConfig;
import net.jrdemiurge.enigmaticdice.config.ResourceEventConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class RandomEventManager {
    private static final String RESOURCE_PREFIX = "resource:";

    private final List<RandomEvent> events = new ArrayList<>();
    private final List<String> eventNames = new ArrayList<>();
    private final List<ResourceEventConfig> resourceEvents = new ArrayList<>();
    private final List<String> resourceEventNames = new ArrayList<>();
    private int totalResourceWeight = 0;
    private double resourceChance = 0.4;

    public RandomEventManager() {
        if (EnigmaticDiceConfig.configData != null) {
            if (EnigmaticDiceConfig.configData.uniqueEvents != null) {
                loadUniqueEvents();
            }
            if (EnigmaticDiceConfig.configData.itemEvents != null) {
                loadItemEvents();
            }
            if (EnigmaticDiceConfig.configData.resourceEvents != null) {
                loadResourceEvents();
            }
            resourceChance = EnigmaticDiceConfig.configData.resourceChance;

            if (EnigmaticDiceConfig.configData.negativeEvents != null) {
                for (int i = 0; i < events.size(); i++) {
                    String name = eventNames.get(i);
                    if (EnigmaticDiceConfig.configData.negativeEvents.contains(name)) {
                        events.get(i).setNegativeEvent(true);
                    }
                }
            }
            if (EnigmaticDiceConfig.configData.neutralEvents != null) {
                for (int i = 0; i < events.size(); i++) {
                    String name = eventNames.get(i);
                    if (EnigmaticDiceConfig.configData.neutralEvents.contains(name)) {
                        events.get(i).setNeutralEvent(true);
                    }
                }
            }
        }
    }

    private void loadItemEvents() {
        for (Map.Entry<String, ItemEventConfig> entry : EnigmaticDiceConfig.configData.itemEvents.entrySet()) {
            String eventName = entry.getKey();
            ItemEventConfig config = entry.getValue();

            if (!config.enabled){
                EnigmaticDice.LOGGER.info("Config {} is disabled.", eventName);
                continue;
            }

            if (!ModList.get().isLoaded(config.requiredMod)) {
                EnigmaticDice.LOGGER.debug("Skipping event {}: required mod {} is missing.", eventName, config.requiredMod);
                continue;
            }

            if (!isKnownItem(config.item)) {
                EnigmaticDice.LOGGER.warn("Skipping event {}: unknown item {}", eventName, config.item);
                continue;
            }

            events.add(new GiveItemEvent(config.item, config.rarity, config.amount, config.nbt, config.chatMessage));
            eventNames.add(eventName);
        }
    }

    // Configs written by older versions can still name items that no longer exist.
    private static boolean isKnownItem(String id) {
        ResourceLocation location = id == null ? null : ResourceLocation.tryParse(id);
        return location != null && BuiltInRegistries.ITEM.containsKey(location);
    }

    private void loadResourceEvents() {
        for (Map.Entry<String, ResourceEventConfig> entry : EnigmaticDiceConfig.configData.resourceEvents.entrySet()) {
            String eventName = entry.getKey();
            ResourceEventConfig config = entry.getValue();

            if (!config.enabled) {
                EnigmaticDice.LOGGER.info("Resource event {} is disabled.", eventName);
                continue;
            }

            if (!ModList.get().isLoaded(config.requiredMod)) {
                EnigmaticDice.LOGGER.debug("Skipping resource event {}: required mod {} is missing.", eventName, config.requiredMod);
                continue;
            }

            if (!isKnownItem(config.item)) {
                EnigmaticDice.LOGGER.warn("Skipping event {}: unknown item {}", eventName, config.item);
                continue;
            }

            resourceEvents.add(config);
            resourceEventNames.add(eventName);
            totalResourceWeight += config.weight;
        }
        EnigmaticDice.LOGGER.info("Loaded {} resource events with total weight {}. Resource chance: {}%",
                resourceEvents.size(), totalResourceWeight, resourceChance * 100);
    }

    private void loadUniqueEvents() {
        for (Map.Entry<String, UniqueEventConfig> entry : EnigmaticDiceConfig.configData.uniqueEvents.entrySet()) {
            String eventName = entry.getKey();
            UniqueEventConfig config = entry.getValue();

            if (!config.enabled) {
                EnigmaticDice.LOGGER.info("Config {} is disabled.", eventName);
                continue;
            }

            if (!ModList.get().isLoaded(config.requiredMod)) {
                EnigmaticDice.LOGGER.debug("Skipping event {}: required mod {} is missing.", eventName, config.requiredMod);
                continue;
            }

            switch (eventName) {
                case "minecraft_explosion" -> {
                    events.add(new ExplosionEvent(4f, false, false,config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_lightning_strike" -> {
                    events.add(new LightningStrikeEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_permanent_buff" -> {
                    events.add(new BuffEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_ancient_debris_cage" -> {
                    events.add(new AncientDebrisCageEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_teleport_to_biome" -> {
                    events.add(new TeleportToBiomeEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_teleport_to_structure" -> {
                    events.add(new TeleportToStructureEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_teleport_to_world_edge" -> {
                    events.add(new TeleportToWorldEdgeEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_summon_horse" -> {
                    events.add(new SummonTamedHorse(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_mass_creeper_summon_1" -> {
                    events.add(new MassCreeperSummonEvent(config.rarity, 1));
                    eventNames.add(eventName);
                }
                case "minecraft_mass_creeper_summon_2" -> {
                    events.add(new MassCreeperSummonEvent(config.rarity, 2));
                    eventNames.add(eventName);
                }
                case "minecraft_mass_creeper_summon_3" -> {
                    events.add(new MassCreeperSummonEvent(config.rarity, 3));
                    eventNames.add(eventName);
                }
                case "minecraft_mass_creeper_summon_4" -> {
                    events.add(new MassCreeperSummonEvent(config.rarity, 4));
                    eventNames.add(eventName);
                }
                case "minecraft_give_vanilla_random_potion" -> {
                    events.add(new GiveRandomPotionEvent(config.rarity, true));
                    eventNames.add(eventName);
                }
                case "minecraft_give_modded_random_potion" -> {
                    events.add(new GiveRandomPotionEvent(config.rarity, false));
                    eventNames.add(eventName);
                }
                case "minecraft_curse_binding" -> {
                    events.add(new CurseBindingEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_skyfall_training" -> {
                    events.add(new SkyfallTraining(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_day_of_invisibility" -> {
                    events.add(new DayOfInvisibility(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_day_of_tag" -> {
                    events.add(new DayOfTag(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_day_of_strength" -> {
                    events.add(new DayOfStrength(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_day_on_the_moon" -> {
                    events.add(new DayOnTheMoon(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_teleport_monsters_to_player" -> {
                    events.add(new TeleportMonstersToPlayer(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_accelerate_day_cycle" -> {
                    events.add(new AccelerateDayCycleEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_mini_size_shrink" -> {
                    events.add(new MiniSizeShrinkEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_ant_size_shrink" -> {
                    events.add(new AntSizeShrinkEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "minecraft_summon_spider_fleas" -> {
                    events.add(new SummonSpiderFleasEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "enigmaticlegacy_eternal_binding" -> {
                    events.add(new EternalBindingEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexsmobs_summon_warped_toads" -> {
                    events.add(new SummonWarpedToadsEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexsmobs_summon_centipede" -> {
                    events.add(new SummonCentipedeEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexscaves_nuclear_bomb" -> {
                    events.add(new NuclearBombEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexscaves_summon_raycat" -> {
                    events.add(new SummonRaycatEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexscaves_summon_subterranodon" -> {
                    events.add(new SummonSubterranodonEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexscaves_summon_vallumraptor" -> {
                    events.add(new SummonVallumraptorEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "alexscaves_summon_candicorn" -> {
                    events.add(new SummonCandicornEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "artifacts_summon_mimic" -> {
                    events.add(new SummonMimic(config.rarity));
                    eventNames.add(eventName);
                }
                case "artifacts_wonderland_field" -> {
                    events.add(new WonderlandField(config.rarity));
                    eventNames.add(eventName);
                }
                case "artifacts_summon_dummy_chest" -> {
                    events.add(new SummonDummyChest(config.rarity));
                    eventNames.add(eventName);
                }
                case "netherexp_summon_carcass" -> {
                    events.add(new SummonCarcassEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "terramity_black_hole_bomb" -> {
                    events.add(new BlackHoleBombEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "terramity_macro_black_hole_bomb" -> {
                    events.add(new MacroBlackHoleBombEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "terramity_antimatter_bomb" -> {
                    events.add(new AntimatterBombEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "quark_give_ancient_tome" -> {
                    events.add(new GiveAncientTomeEvent(config.rarity));
                    eventNames.add(eventName);
                }
                case "born_in_chaos_brood_awakens" -> {
                    events.add(new BroodAwakensEvent(config.rarity));
                    eventNames.add(eventName);
                }
                default -> EnigmaticDice.LOGGER.warn("Unknown fixed event in config: {}", eventName);
            }
        }
    }

    public void triggerRandomEvent(Level pLevel, Player pPlayer) {
        if (rollsResource(pLevel)) {
            triggerResourceEvent(pLevel, pPlayer);
            return;
        }

        RandomEvent event;
        boolean eventTriggered;

        do {
            event = events.get(pLevel.getRandom().nextInt(events.size()));
            eventTriggered = event.execute(pLevel, pPlayer);
        } while (!eventTriggered);
    }

    private boolean hasResources() {
        return !resourceEvents.isEmpty() && totalResourceWeight > 0;
    }

    private boolean rollsResource(Level pLevel) {
        return hasResources() && pLevel.getRandom().nextFloat() < resourceChance;
    }

    private int pickResourceIndex(Level pLevel) {
        int roll = pLevel.getRandom().nextInt(totalResourceWeight);
        int cumulative = 0;

        for (int i = 0; i < resourceEvents.size(); i++) {
            cumulative += resourceEvents.get(i).weight;
            if (roll < cumulative) return i;
        }
        return resourceEvents.size() - 1;
    }

    private void triggerResourceEvent(Level pLevel, Player pPlayer) {
        ResourceEventConfig selected = resourceEvents.get(pickResourceIndex(pLevel));

        ResourceLocation resourceLocation = ResourceLocation.parse(selected.item);
        Item item = BuiltInRegistries.ITEM.get(resourceLocation);

        ItemStack itemStack = new ItemStack(item, Math.max(selected.amount, 1));

        if (selected.nbt != null && !selected.nbt.isEmpty()) {
            try {
                CompoundTag nbt = TagParser.parseTag(selected.nbt);
                itemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt));
            } catch (CommandSyntaxException e) {
                EnigmaticDice.LOGGER.error("Error parsing resource event NBT: ", e);
            }
        }

        ItemEntity itemEntity = new ItemEntity(
                pLevel,
                pPlayer.getX(),
                pPlayer.getY() + 1,
                pPlayer.getZ(),
                itemStack
        );
        pLevel.addFreshEntity(itemEntity);

        if (selected.chatMessage != null && !selected.chatMessage.isEmpty()) {
            pPlayer.displayClientMessage(Component.translatable(selected.chatMessage), false);
        }
    }

    public void simulationRandomEvent(Level pLevel, Player pPlayer, int simulationsCount) {
        saveResultsToFile(pLevel, pPlayer, simulateRolls(pLevel, pPlayer, simulationsCount), simulationsCount);
    }

    private Map<String, Integer> simulateRolls(Level pLevel, Player pPlayer, int simulationsCount) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String name : getOutcomeNames()) counts.put(name, 0);

        for (int i = 0; i < simulationsCount; i++) {
            counts.merge(simulateRoll(pLevel, pPlayer), 1, Integer::sum);
        }
        return counts;
    }

    // Same rolls as triggerRandomEvent, without running the outcome.
    private String simulateRoll(Level pLevel, Player pPlayer) {
        if (rollsResource(pLevel)) {
            return RESOURCE_PREFIX + resourceEventNames.get(pickResourceIndex(pLevel));
        }

        int index;
        do {
            index = pLevel.getRandom().nextInt(events.size());
        } while (!events.get(index).simulationExecute(pLevel, pPlayer));
        return eventNames.get(index);
    }

    private List<String> getOutcomeNames() {
        List<String> names = new ArrayList<>(eventNames);
        if (hasResources()) {
            for (String name : resourceEventNames) names.add(RESOURCE_PREFIX + name);
        }
        return names;
    }

    private void saveResultsToFile(Level pLevel, Player pPlayer, Map<String, Integer> eventWinCounts, int totalSimulations) {
        MinecraftServer server = pLevel.getServer();
        if (server == null) return;

        File worldFolder = server.getWorldPath(LevelResource.ROOT).toFile();
        File resultFile = new File(worldFolder, "enigmatic_dice_simulation_results.txt");

        Set<String> negativeSet = null;
        Set<String> neutralSet  = null;
        if (EnigmaticDiceConfig.configData != null) {
            if (EnigmaticDiceConfig.configData.negativeEvents != null) {
                negativeSet = new HashSet<>(EnigmaticDiceConfig.configData.negativeEvents);
            }
            if (EnigmaticDiceConfig.configData.neutralEvents != null) {
                neutralSet = new HashSet<>(EnigmaticDiceConfig.configData.neutralEvents);
            }
        }
        if (negativeSet != null && neutralSet != null) {
            negativeSet.removeAll(neutralSet);
        }

        try (FileWriter writer = new FileWriter(resultFile)) {
            writer.write("Total simulations: " + totalSimulations + "\n");
            writer.write("Player Luck: " + String.format("%.2f", pPlayer.getLuck()) + "\n");
            writer.write("\n");

            int resourceCount = 0;
            int negativeCount = 0;
            int neutralCount  = 0;
            int positiveCount = 0;

            Set<String> neg = (negativeSet != null) ? negativeSet : Collections.emptySet();
            Set<String> neu = (neutralSet  != null) ? neutralSet  : Collections.emptySet();

            for (Map.Entry<String, Integer> e : eventWinCounts.entrySet()) {
                String name = e.getKey();
                int count = (e.getValue() != null) ? e.getValue() : 0;

                if (name.startsWith(RESOURCE_PREFIX)) {
                    resourceCount += count;
                } else if (neg.contains(name)) {
                    negativeCount += count;
                } else if (neu.contains(name)) {
                    neutralCount += count;
                } else {
                    positiveCount += count;
                }
            }

            double denom = totalSimulations > 0 ? totalSimulations : 1.0;
            double resourcePercent = (resourceCount / denom) * 100.0;
            double negativeChance = (negativeCount / denom) * 100.0;
            double neutralChance  = (neutralCount  / denom) * 100.0;
            double positiveChance = (positiveCount / denom) * 100.0;

            writer.write("Resources total: " + resourceCount + " occurrences (" +
                    String.format("%.2f", resourcePercent) + "%)\n");
            writer.write("Negative events total: " + negativeCount + " occurrences (" +
                    String.format("%.2f", negativeChance) + "%)\n");
            writer.write("Neutral events total: "  + neutralCount  + " occurrences (" +
                    String.format("%.2f", neutralChance)  + "%)\n");
            writer.write("Positive events total: " + positiveCount + " occurrences (" +
                    String.format("%.2f", positiveChance) + "%)\n\n");

            for (Map.Entry<String, Integer> entry : eventWinCounts.entrySet()) {
                String eName = entry.getKey();
                int count = entry.getValue();
                double percentage = (count / (double) totalSimulations) * 100;
                writer.write(eName + ": " + count + " occurrences (" + String.format("%.2f", percentage) + "%)\n");
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public Map<Integer, Map<String, Double>> buildLuckRangeResults(Level pLevel, int simulationsCount) {
        FakePlayer fakePlayer = createCleanFakePlayer((ServerLevel) pLevel);

        Map<Integer, Map<String, Double>> luckPercentages = new LinkedHashMap<>();

        if (events.isEmpty()) return luckPercentages;

        List<Integer> luckLevels = buildCustomLuckLevels();
        for (int luck : luckLevels) {
            AttributeInstance luckAttr = fakePlayer.getAttribute(Attributes.LUCK);
            if (luckAttr != null) {
                luckAttr.setBaseValue(luck);
            }

            Map<String, Double> percentages = new LinkedHashMap<>();
            simulateRolls(pLevel, fakePlayer, simulationsCount).forEach((name, count) ->
                    percentages.put(name, (count / (double) simulationsCount) * 100.0));

            luckPercentages.put(luck, percentages);
        }

        return luckPercentages;
    }

    private static FakePlayer createCleanFakePlayer(ServerLevel serverLevel) {
        UUID uuid = UUID.nameUUIDFromBytes("enigmaticdice-sim".getBytes(StandardCharsets.UTF_8));
        FakePlayer fp = FakePlayerFactory.get(serverLevel, new GameProfile(uuid, "[EnigmaticDiceSim]"));

        BlockPos spawn = serverLevel.getSharedSpawnPos();
        fp.teleportTo(serverLevel, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, Set.of(), 0.0F, 0.0F);

        fp.removeAllEffects();
        fp.getInventory().clearContent();

        AttributeInstance luckAttr = fp.getAttribute(Attributes.LUCK);
        if (luckAttr != null) luckAttr.setBaseValue(0.0);

        return fp;
    }

    public void saveLuckRangeResultsToFile(Level pLevel,
                                           Map<Integer, Map<String, Double>> luckPercentages,
                                           int simulationsCount) {
        MinecraftServer server = pLevel.getServer();
        if (server == null) return;

        File worldFolder = server.getWorldPath(LevelResource.ROOT).toFile();
        File resultFile = new File(worldFolder, "enigmatic_dice_luck_range_results.txt");

        final int nameColWidth = 40;
        final int luckColWidth = 8;

        List<Integer> luckLevels = buildCustomLuckLevels();

        Set<String> negativeSet = null;
        if (EnigmaticDiceConfig.configData != null && EnigmaticDiceConfig.configData.negativeEvents != null) {
            negativeSet = new HashSet<>(EnigmaticDiceConfig.configData.negativeEvents);
        }
        Set<String> neutralSet = null;
        if (EnigmaticDiceConfig.configData != null && EnigmaticDiceConfig.configData.neutralEvents != null) {
            neutralSet = new HashSet<>(EnigmaticDiceConfig.configData.neutralEvents);
        }

        if (negativeSet != null && neutralSet != null) {
            negativeSet.removeAll(neutralSet);
        }

        try (FileWriter writer = new FileWriter(resultFile)) {
            writer.write("Simulations per luck level: " + simulationsCount + "\n\n");

            writer.write(String.format("%-" + nameColWidth + "s", "Event Name                  Luck level"));
            for (int luck : luckLevels) {
                writer.write(String.format("%" + luckColWidth + "d", luck));
            }
            writer.write("\n");

            if (luckPercentages.isEmpty()) {
                writer.write("No data (no events or simulation not run).\n");
                return;
            }

            for (String eventName : getOutcomeNames()) {
                writer.write(String.format("%-" + nameColWidth + "." + (nameColWidth - 1) + "s", eventName));
                for (int luck : luckLevels) {
                    Map<String, Double> map = luckPercentages.get(luck);
                    double pct = 0.0;
                    if (map != null && map.containsKey(eventName)) pct = map.get(eventName);
                    writer.write(String.format("%" + luckColWidth + ".2f", pct));
                }
                writer.write("\n");
            }

            writer.write("\n");

            writer.write(String.format("%-" + nameColWidth + "s", "Resources Total"));
            for (int luck : luckLevels) {
                double resourceSum = 0.0;
                for (Map.Entry<String, Double> e : luckPercentages.get(luck).entrySet()) {
                    if (e.getKey().startsWith(RESOURCE_PREFIX)) resourceSum += e.getValue();
                }
                writer.write(String.format("%" + luckColWidth + ".2f", resourceSum));
            }
            writer.write("\n");

            writer.write(String.format("%-" + nameColWidth + "s", "Positive Events Total"));
            for (int luck : luckLevels) {
                Map<String, Double> map = luckPercentages.get(luck);
                double positiveSum = 0.0;
                if (map != null) {
                    for (Map.Entry<String, Double> e : map.entrySet()) {
                        String name = e.getKey();
                        if (!name.startsWith(RESOURCE_PREFIX) &&
                                (negativeSet == null || !negativeSet.contains(name)) &&
                                (neutralSet == null || !neutralSet.contains(name))) {
                            Double v = e.getValue();
                            if (v != null) positiveSum += v;
                        }
                    }
                }
                writer.write(String.format("%" + luckColWidth + ".2f", positiveSum));
            }
            writer.write("\n");

            writer.write(String.format("%-" + nameColWidth + "s", "Neutral Events Total"));
            for (int luck : luckLevels) {
                writer.write(String.format("%" + luckColWidth + ".2f",
                        sumForSet(luckPercentages.get(luck), neutralSet)));
            }
            writer.write("\n");

            writer.write(String.format("%-" + nameColWidth + "s", "Negative Events Total"));
            for (int luck : luckLevels) {
                writer.write(String.format("%" + luckColWidth + ".2f",
                        sumForSet(luckPercentages.get(luck), negativeSet)));
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static double sumForSet(Map<String, Double> map, Set<String> set) {
        if (map == null || set == null || set.isEmpty()) return 0.0;
        double sum = 0.0;
        for (String name : set) {
            Double v = map.get(name);
            if (v != null) sum += v;
        }
        return sum;
    }

    private List<Integer> buildCustomLuckLevels() {
        List<Integer> levels = new ArrayList<>();

        for (int i = -1000; i <= -100; i += 100) {
            levels.add(i);
        }

        for (int i = -100; i <= -20; i += 5) {
            if (!levels.contains(i)) levels.add(i);
        }

        for (int i = -20; i <= 0; i++) {
            if (!levels.contains(i)) levels.add(i);
        }

        for (int i = 1; i <= 20; i++) {
            levels.add(i);
        }

        for (int i = 25; i <= 100; i += 5) {
            levels.add(i);
        }

        for (int i = 200; i <= 1000; i += 100) {
            levels.add(i);
        }

        return levels;
    }

    public RandomEvent getEventByName(String name) {
        int index = eventNames.indexOf(name);
        if (index != -1) {
            return events.get(index);
        }
        return null;
    }

    public List<String> getEventNames() {
        return new ArrayList<>(eventNames);
    }
}
