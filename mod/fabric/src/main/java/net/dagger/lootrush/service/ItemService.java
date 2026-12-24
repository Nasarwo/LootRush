package net.dagger.lootrush.service;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

public class ItemService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final Set<Item> bannedItems = new HashSet<>();
    private final List<Pattern> bannedPatterns = new ArrayList<>();
    private final List<String> bannedItemsRaw = new ArrayList<>();
    private List<Item> itemPool;
    private final Random random = new Random();

    public ItemService(List<String> bannedItems) {
        for (String item : bannedItems) {
            addBannedItemInternal(item);
        }
        rebuildPool();
    }

    public synchronized boolean addBannedItem(String item) {
        if (!addBannedItemInternal(item)) {
            return false;
        }
        rebuildPool();
        return true;
    }

    public synchronized boolean removeBannedItem(String item) {
        if (item == null || item.isBlank()) {
            return false;
        }

        String normalized = normalizeEntry(item);
        if (!bannedItemsRaw.remove(normalized)) {
            return false;
        }

        if (normalized.startsWith("REGEX:")) {
            String regex = normalized.substring(6);
            bannedPatterns.removeIf(pattern -> pattern.pattern().equals(regex));
        } else {
            findItem(normalized).ifPresent(bannedItems::remove);
        }
        rebuildPool();
        return true;
    }

    public synchronized List<String> getBannedItems() {
        return new ArrayList<>(bannedItemsRaw);
    }

    public static String normalizeEntry(String raw) {
        String trimmed = raw.trim();
        if (trimmed.regionMatches(true, 0, "REGEX:", 0, 6)) {
            return "REGEX:" + trimmed.substring(6);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private boolean addBannedItemInternal(String item) {
        if (item == null || item.isBlank()) {
            return false;
        }

        String normalized = normalizeEntry(item);
        if (bannedItemsRaw.contains(normalized)) {
            return false;
        }

        if (normalized.startsWith("REGEX:")) {
            try {
                bannedPatterns.add(Pattern.compile(normalized.substring(6)));
            } catch (Exception exception) {
                LOGGER.warn("Invalid regex pattern in banned-items: {}", normalized);
                return false;
            }
        } else {
            Optional<Item> resolvedItem = findItem(normalized);
            if (resolvedItem.isEmpty()) {
                LOGGER.warn("Invalid item name in banned-items: {}", normalized);
                return false;
            }
            bannedItems.add(resolvedItem.get());
        }

        bannedItemsRaw.add(normalized);
        return true;
    }

    private Optional<Item> findItem(String idText) {
        try {
            Identifier id = Identifier.parse(idText);
            return BuiltInRegistries.ITEM.get(id).map(Holder.Reference::value)
                    .filter(item -> item != Items.AIR);
        } catch (Exception exception) {
            return Optional.empty();
        }
    }

    private synchronized void rebuildPool() {
        this.itemPool = StreamSupport.stream(BuiltInRegistries.ITEM.spliterator(), false)
                .filter(this::isSurvivalObtainable)
                .collect(Collectors.toUnmodifiableList());

        LOGGER.info("Item pool size: " + itemPool.size());
    }

    public Item pickRandomItem() {
        if (itemPool.isEmpty()) {
            return Items.DIRT;
        }
        return itemPool.get(random.nextInt(itemPool.size()));
    }

    /** Picks up to {@code count} distinct items from the pool, in random order. */
    public List<Item> pickRandomItems(int count) {
        List<Item> pool = itemPool;
        if (pool.isEmpty()) {
            return List.of(Items.DIRT);
        }
        List<Item> shuffled = new ArrayList<>(pool);
        Collections.shuffle(shuffled, random);
        return List.copyOf(shuffled.subList(0, Math.min(count, shuffled.size())));
    }

    /** Same, but never picks {@code excluded}. May return fewer items or none. */
    public List<Item> pickRandomItems(int count, Collection<Item> excluded) {
        List<Item> candidates = new ArrayList<>(itemPool);
        candidates.removeAll(new HashSet<>(excluded));
        Collections.shuffle(candidates, random);
        return List.copyOf(candidates.subList(0, Math.min(count, candidates.size())));
    }

    public boolean isItemInPool(Item item) {
        return itemPool.contains(item);
    }

    public int getPoolSize() {
        return itemPool.size();
    }

    private boolean isSurvivalObtainable(Item item) {
        if (item == Items.AIR) {
            return false;
        }

        if (bannedItems.contains(item)) {
            return false;
        }

        String name = BuiltInRegistries.ITEM.getKey(item).toString();
        for (Pattern pattern : bannedPatterns) {
            if (pattern.matcher(name).matches()) {
                return false;
            }
        }

        return true;
    }
}
