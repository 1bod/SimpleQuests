package io.github.flemmli97.simplequests_api.quest.entry;

import net.minecraft.resources.Identifier;

/**
 * A custom Identifier class to ensure generics
 */
public record QuestEntryKey<E extends QuestTask<? extends ResolvedQuestTask>>(Identifier id) {

    public QuestEntryKey(String id) {
        this(Identifier.parse(id));
    }

    public QuestEntryKey(String namespace, String path) {
        this(Identifier.fromNamespaceAndPath(namespace, path));
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof QuestEntryKey<?> key)
            return this.id.equals(key.id);
        return false;
    }

    @Override
    public int hashCode() {
        return this.id.hashCode();
    }

    @Override
    public String toString() {
        return this.id.toString();
    }
}
