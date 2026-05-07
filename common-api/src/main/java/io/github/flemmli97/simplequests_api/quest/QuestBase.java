package io.github.flemmli97.simplequests_api.quest;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.flemmli97.simplequests_api.datapack.QuestsManager;
import io.github.flemmli97.simplequests_api.player.PlayerQuestData;
import io.github.flemmli97.simplequests_api.player.QuestProgress;
import io.github.flemmli97.simplequests_api.quest.entry.ResolvedQuestTask;
import io.github.flemmli97.simplequests_api.registry.QuestBaseRegistry;
import io.github.flemmli97.simplequests_api.util.JsonCodecs;
import io.github.flemmli97.simplequests_api.util.QuestUtils;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.criterion.EntityPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Base class for quests. If you define a new quest type register under {@link QuestBaseRegistry#registerSerializer}
 */
public abstract class QuestBase implements Comparable<QuestBase> {

    public static final String TYPE_ID = "type";
    public static final String ID_FIELD = "id";

    public final Identifier id;
    public final QuestCategory category;
    public final List<Identifier> neededParentQuests;

    public final int repeatDelay, repeatDaily, maxRepeat;

    protected final String name;
    protected final List<String> description;

    public final boolean redoParent, needsUnlock, isDailyQuest;

    public final int sortingId;

    private final String iconId;

    String repeatDelayString;

    protected final EntityPredicate unlockCondition;

    public final Visibility visibility;

    public QuestBase(Identifier id, QuestCategory category, String name, List<String> description, List<Identifier> parents, boolean redoParent, boolean needsUnlock,
                     String iconId, int repeatDelay, int repeatDaily, int maxRepeat, int sortingId,
                     boolean isDailyQuest, EntityPredicate unlockCondition, Visibility visibility) {
        this.id = id;
        this.category = category == null ? QuestCategory.DEFAULT_CATEGORY : category;
        this.name = name;
        this.description = description;
        this.neededParentQuests = parents;
        this.redoParent = redoParent;
        this.needsUnlock = needsUnlock;
        this.repeatDelay = repeatDelay;
        this.repeatDaily = repeatDaily;
        this.maxRepeat = maxRepeat;
        this.sortingId = sortingId;
        this.iconId = iconId == null ? "" : iconId;
        this.isDailyQuest = isDailyQuest;
        this.unlockCondition = unlockCondition;
        this.visibility = visibility;
    }

    public static void runCommand(ServerPlayer player, String command) {
        if (!command.isEmpty())
            player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(net.minecraft.server.permissions.PermissionSet.ALL_PERMISSIONS), command);
    }

    public static <T extends QuestBase, R, B extends BuilderBase<T, B>> MapCodec<T> buildCodec(RecordCodecBuilder<T, R> codec, QuestBaseRegistry.CodecContext codecType, QuestBuildFactory<R, B> fact) {
        return RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Codec.INT.optionalFieldOf("sorting_id").forGetter(q -> q.sortingId != 0 || codecType.full() ? Optional.of(q.sortingId) : Optional.empty()),
                        Codec.BOOL.optionalFieldOf("daily_quest").forGetter(q -> q.isDailyQuest || codecType.full() ? Optional.of(q.isDailyQuest) : Optional.empty()),
                        Codec.STRING.optionalFieldOf("visibility")
                                .xmap(opt -> opt.map(Visibility::valueOf).orElse(Visibility.DEFAULT), vis -> vis != Visibility.DEFAULT || codecType.full() ? Optional.of(vis.toString()) : Optional.empty()).forGetter(q -> q.visibility),
                        codec,

                        Codec.STRING.optionalFieldOf("icon").forGetter(q -> {
                            String id = q.getIconId().isEmpty() ? "minecraft:paper" : q.getIconId();
                            if (!codecType.full() && id.equals("minecraft:paper")) return Optional.empty();
                            return Optional.of(id);
                        }),
                        Codec.either(Codec.INT, Codec.STRING).optionalFieldOf("repeat_delay")
                                .forGetter(q -> {
                                    if (q.repeatDelayString != null)
                                        return Optional.of(Either.right(q.repeatDelayString));
                                    return q.repeatDelay != 0 || codecType.full() ? Optional.of(Either.left(q.repeatDelay)) : Optional.empty();
                                }),
                        Codec.INT.optionalFieldOf("repeat_daily").forGetter(q -> q.repeatDaily != 0 || codecType.full() ? Optional.of(q.repeatDaily) : Optional.empty()),
                        Codec.INT.optionalFieldOf("max_repeat").forGetter(q -> q.maxRepeat != 0 || codecType.full() ? Optional.of(q.maxRepeat) : Optional.empty()),

                        JsonCodecs.listOrInline(Identifier.CODEC).optionalFieldOf("parent_id").forGetter(q -> !q.neededParentQuests.isEmpty() || codecType.full() ? Optional.of(q.neededParentQuests) : Optional.empty()),
                        Codec.BOOL.optionalFieldOf("redo_parent").forGetter(q -> q.redoParent || codecType.full() ? Optional.of(q.redoParent) : Optional.empty()),
                        Codec.BOOL.optionalFieldOf("need_unlock").forGetter(q -> q.needsUnlock || codecType.full() ? Optional.of(q.needsUnlock) : Optional.empty()),
                        EntityPredicate.CODEC.optionalFieldOf("unlock_condition").forGetter(q -> Optional.ofNullable(q.unlockCondition)),

                        Identifier.CODEC.optionalFieldOf(ID_FIELD).forGetter(q -> codecType.withId() ? Optional.of(q.id) : Optional.empty()),
                        Identifier.CODEC.optionalFieldOf("category").forGetter(q -> q.category != QuestCategory.DEFAULT_CATEGORY ? Optional.of(q.category.id) : Optional.empty()),
                        Codec.STRING.fieldOf("name").forGetter(q -> q.name),
                        JsonCodecs.listOrInline(Codec.STRING).optionalFieldOf("description").forGetter(q -> !q.description.isEmpty() || codecType.full() ? Optional.of(q.description) : Optional.empty())
                ).apply(instance, (sort, isDaily, visibility, r, icon, repeatDelay, daily, maxRepeat, parent, redo_parent, unlock, unlockCondition, id, cat, task, desc) -> {
                    B builder = fact.create(id.orElseThrow(), task, r);
                    builder.withCategory(cat.map(c -> QuestsManager.instance().getQuestCategory(c)).orElse(QuestCategory.DEFAULT_CATEGORY));
                    desc.orElse(List.of())
                            .forEach(builder::addDescription);
                    parent.orElse(List.of())
                            .forEach(builder::addParent);
                    if (redo_parent.orElse(false))
                        builder.setRedoParent();
                    if (unlock.orElse(false))
                        builder.needsUnlocking();
                    builder.withIconId(icon.orElse(""));
                    repeatDelay.ifPresent(d -> {
                        d.ifLeft(builder::setRepeatDelay);
                        d.ifRight(builder::setRepeatDelay);
                    });
                    daily.ifPresent(builder::setMaxDaily);
                    sort.ifPresent(builder::withSortingNum);
                    if (isDaily.orElse(false))
                        builder.setDailyQuest();
                    unlockCondition.ifPresent(builder::withUnlockCondition);
                    builder.setVisibility(visibility);
                    return builder.build();
                })
        );
    }

    public abstract Identifier getTypeId();

    public boolean isUnlocked(ServerPlayer player) {
        return this.unlockCondition == null || this.unlockCondition.matches(player, player);
    }

    public Visibility getVisibility() {
        if (QuestsManager.instance().isSubQuest(this.id))
            return Visibility.NEVER;
        if (this.visibility == Visibility.DEFAULT && !this.category.isVisible)
            return Visibility.NEVER;
        return this.visibility;
    }

    public final MutableComponent getName(ServerPlayer player) {
        return this.getName(player, -1);
    }

    /**
     * The quest task to do. Delegates to subquests if possible
     *
     * @param idx If -1 should return itself
     */
    public MutableComponent getName(ServerPlayer player, int idx) {
        QuestBase resolved = this.resolveToQuest(player, idx);
        if (resolved == null)
            return Component.translatable(this.name);
        return resolved.getName(player);
    }

    public final List<MutableComponent> getDescription(ServerPlayer player) {
        return this.getDescription(player, -1);
    }

    /**
     * The quest description. Delegates to subquests if possible
     *
     * @param idx If -1 should return itself
     */
    public List<MutableComponent> getDescription(ServerPlayer player, int idx) {
        QuestBase resolved = this.resolveToQuest(player, idx);
        if (resolved == null)
            return this.description.stream().map(Component::translatable).collect(Collectors.toList());
        return resolved.getDescription(player);
    }

    public List<MutableComponent> getTasks(ServerPlayer player, Style taskStyle) {
        return List.of();
    }

    public String getIconId() {
        return this.iconId;
    }

    public ItemStack getIcon() {
        if (this.iconId.isEmpty()) {
            return new ItemStack(Items.PAPER);
        }
        try {
            return JsonCodecs.ITEM_STACK_CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                    new com.google.gson.JsonPrimitive(this.iconId)).getOrThrow();
        } catch (Exception e) {
            return new ItemStack(Items.PAPER);
        }
    }

    public List<Identifier> getSubQuests() {
        return List.of();
    }

    /**
     * For datageneration
     */
    protected void setDelayString(String repeatDelayString) {
        this.repeatDelayString = repeatDelayString;
    }

    /**
     * The trigger required to complete this quest
     */
    public String submissionTrigger(ServerPlayer player, int idx) {
        return "";
    }

    @Nullable
    public abstract QuestBase resolveToQuest(ServerPlayer player, int idx);

    public abstract ResourceKey<LootTable> getLoot();

    public void onComplete(ServerPlayer player) {
        ResourceKey<LootTable> lootID = this.getLoot();
        if (lootID != null) {
            LootTable lootTable = player.level().getServer().reloadableRegistries().getLootTable(lootID);
            CriteriaTriggers.GENERATE_LOOT.trigger(player, lootID);
            LootParams params = new LootParams.Builder(player.level())
                    .withParameter(LootContextParams.ORIGIN, player.position())
                    .withParameter(LootContextParams.DAMAGE_SOURCE, player.damageSources().magic())
                    .withParameter(LootContextParams.THIS_ENTITY, player)
                    .withLuck(player.getLuck())
                    .create(LootContextParamSets.ENTITY);
            List<ItemStack> loot = lootTable.getRandomItems(params);
            loot.forEach(stack -> {
                boolean bl = player.getInventory().add(stack);
                if (!bl || !stack.isEmpty()) {
                    ItemEntity itemEntity = player.drop(stack, false);
                    if (itemEntity != null) {
                        itemEntity.setNoPickUpDelay();
                        itemEntity.setThrower(player);
                    }
                }
            });
        }
    }

    public void onReset(ServerPlayer player) {
    }

    public abstract Map<String, ResolvedQuestTask> resolveTasks(PlayerQuestData data, QuestProgress progress, int questIndex);

    public boolean isDynamic() {
        return false;
    }

    @Override
    public String toString() {
        return String.format("[Quest:%s]", this.id);
    }

    @Override
    public int compareTo(@NotNull QuestBase quest) {
        if (this.sortingId == quest.sortingId) {
            if (this.neededParentQuests.isEmpty() && !quest.neededParentQuests.isEmpty())
                return -1;
            if (!this.neededParentQuests.isEmpty() && quest.neededParentQuests.isEmpty())
                return 1;
            return this.id.compareTo(quest.id);
        }
        return Integer.compare(this.sortingId, quest.sortingId);
    }

    public static abstract class BuilderBase<Q extends QuestBase, T extends BuilderBase<Q, T>> {

        protected final Identifier id;
        protected QuestCategory category = QuestCategory.DEFAULT_CATEGORY;
        protected final List<Identifier> neededParentQuests = new ArrayList<>();

        protected int repeatDelay, repeatDaily, maxRepeat;
        protected String repeatDelayString;

        protected final String name;
        protected final List<String> description = new ArrayList<>();

        protected boolean redoParent, needsUnlock, isDailyQuest;

        protected int sortingId;

        protected EntityPredicate unlockCondition = null;

        protected String iconId = "";

        protected Visibility visibility = Visibility.DEFAULT;

        protected BuilderBase(Identifier id, String name) {
            this.id = id;
            this.name = name;
        }

        public T addDescription(String desc) {
            this.description.add(desc);
            return this.asThis();
        }

        public T withCategory(QuestCategory category) {
            this.category = category;
            return this.asThis();
        }

        public T addParent(Identifier parent) {
            this.neededParentQuests.add(parent);
            return this.asThis();
        }

        public T setRedoParent() {
            this.redoParent = true;
            return this.asThis();
        }

        public T needsUnlocking() {
            this.needsUnlock = true;
            return this.asThis();
        }

        public T withIcon(ItemStack stack) {
            if (!stack.isEmpty()) {
                JsonCodecs.ITEM_STACK_CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, stack)
                    .result()
                    .filter(e -> e.isJsonPrimitive())
                    .map(e -> e.getAsString())
                    .ifPresent(id -> this.iconId = id);
            }
            return this.asThis();
        }

        public T withIconId(String itemId) {
            this.iconId = itemId == null ? "" : itemId;
            return this.asThis();
        }

        public T setRepeatDelay(int delay) {
            this.repeatDelay = delay;
            return this.asThis();
        }

        public T setRepeatDelay(String delay) {
            this.repeatDelayString = delay;
            this.repeatDelay = QuestUtils.tryParseTime(this.repeatDelayString, this.repeatDelayString);
            return this.asThis();
        }

        public T setMaxDaily(int max) {
            this.repeatDaily = max;
            return this.asThis();
        }

        public T setMaxRepeat(int max) {
            this.maxRepeat = max;
            return this.asThis();
        }

        public T withSortingNum(int num) {
            this.sortingId = num;
            return this.asThis();
        }

        public T setDailyQuest() {
            this.isDailyQuest = true;
            return this.asThis();
        }

        public T withUnlockCondition(EntityPredicate unlockCondition) {
            this.unlockCondition = unlockCondition;
            return this.asThis();
        }

        public T setVisibility(Visibility visibility) {
            this.visibility = visibility;
            return this.asThis();
        }

        protected abstract T asThis();

        public abstract Q build();
    }

    public interface QuestBuildFactory<R, B> {

        B create(Identifier id, String task, R data);
    }

    public enum Visibility {
        DEFAULT,
        ALWAYS,
        NEVER
    }
}
