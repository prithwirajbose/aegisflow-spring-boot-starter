package io.github.aegisflow.audit;

import io.github.aegisflow.annotation.privacy.AuditIgnore;
import io.github.aegisflow.annotation.privacy.Mask;
import io.github.aegisflow.masking.AegisMasker;
import io.github.aegisflow.masking.MaskConfig;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Compares object graphs and returns changed paths with sensitive values masked. */
public final class AuditDiffEngine {
    private final AegisMasker masker;
    private final char defaultChar;

    /**
     * Creates an audit comparison engine.
     *
     * @param masker masker used for annotated sensitive values
     * @param defaultChar fallback mask character for annotations that retain the default
     */
    public AuditDiffEngine(AegisMasker masker, char defaultChar) {
        this.masker = Objects.requireNonNull(masker, "masker");
        this.defaultChar = defaultChar;
    }

    /**
     * Compares two values recursively, omitting members annotated with {@code @AuditIgnore}.
     *
     * @param before prior object state, or {@code null}
     * @param after updated object state, or {@code null}
     * @return immutable changes whose paths identify changed fields, map keys, or array/list indices
     */
    public List<FieldChange> compare(Object before, Object after) {
        List<FieldChange> changes = new ArrayList<>();
        compareValue("", before, after, null, changes, new IdentityHashMap<>());
        return List.copyOf(changes);
    }

    private void compareValue(
            String path, Object before, Object after, Mask mask, List<FieldChange> changes,
            IdentityHashMap<Object, Object> visited) {
        if (before == after) {
            return;
        }
        if (before == null || after == null || scalar(before) || scalar(after)
                || before.getClass() != after.getClass() && !aggregate(before) && !aggregate(after)) {
            if (!Objects.deepEquals(before, after)) {
                changes.add(change(path, before, after, mask));
            }
            return;
        }
        if (visited.get(before) == after && visited.containsKey(before)) {
            return;
        }
        visited.put(before, after);
        try {
            if (before instanceof Map<?, ?> left && after instanceof Map<?, ?> right) {
                compareMaps(path, left, right, changes, visited);
            } else if (before instanceof List<?> left && after instanceof List<?> right) {
                compareLists(path, left, right, changes, visited);
            } else if (before.getClass().isArray() && after.getClass().isArray()) {
                compareArrays(path, before, after, changes, visited);
            } else if (aggregate(before) || aggregate(after)) {
                changes.add(change(path, before, after, mask));
            } else {
                compareMembers(path, before, after, changes, visited);
            }
        } finally {
            visited.remove(before);
        }
    }

    private void compareMaps(String path, Map<?, ?> before, Map<?, ?> after,
            List<FieldChange> changes, IdentityHashMap<Object, Object> visited) {
        var keys = new java.util.LinkedHashSet<Object>();
        keys.addAll(before.keySet());
        keys.addAll(after.keySet());
        for (Object key : keys) {
            compareValue(join(path, String.valueOf(key)), before.get(key), after.get(key),
                    null, changes, visited);
        }
    }

    private void compareLists(String path, List<?> before, List<?> after,
            List<FieldChange> changes, IdentityHashMap<Object, Object> visited) {
        int size = Math.max(before.size(), after.size());
        for (int i = 0; i < size; i++) {
            compareValue(join(path, "[" + i + "]"),
                    i < before.size() ? before.get(i) : null,
                    i < after.size() ? after.get(i) : null,
                    null, changes, visited);
        }
    }

    private void compareArrays(String path, Object before, Object after,
            List<FieldChange> changes, IdentityHashMap<Object, Object> visited) {
        int size = Math.max(Array.getLength(before), Array.getLength(after));
        for (int i = 0; i < size; i++) {
            compareValue(join(path, "[" + i + "]"),
                    i < Array.getLength(before) ? Array.get(before, i) : null,
                    i < Array.getLength(after) ? Array.get(after, i) : null,
                    null, changes, visited);
        }
    }

    private void compareMembers(String path, Object before, Object after,
            List<FieldChange> changes, IdentityHashMap<Object, Object> visited) {
        if (before.getClass().isRecord()) {
            for (RecordComponent component : before.getClass().getRecordComponents()) {
                if (component.isAnnotationPresent(AuditIgnore.class)) {
                    continue;
                }
                try {
                    compareValue(join(path, component.getName()),
                            component.getAccessor().invoke(before), component.getAccessor().invoke(after),
                            component.getAnnotation(Mask.class), changes, visited);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Cannot read record component " + component.getName(), e);
                }
            }
            return;
        }
        for (Class<?> type = before.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.isSynthetic() || java.lang.reflect.Modifier.isStatic(field.getModifiers())
                        || field.isAnnotationPresent(AuditIgnore.class)) {
                    continue;
                }
                try {
                    if (!field.canAccess(before)) {
                        field.setAccessible(true);
                    }
                    compareValue(join(path, field.getName()), field.get(before), field.get(after),
                            field.getAnnotation(Mask.class), changes, visited);
                } catch (ReflectiveOperationException | SecurityException e) {
                    throw new IllegalStateException("Cannot read field " + field.getName(), e);
                }
            }
        }
    }

    private FieldChange change(String path, Object before, Object after, Mask mask) {
        Object oldValue = before;
        Object newValue = after;
        if (mask != null) {
            MaskConfig config = MaskConfig.from(mask, defaultChar);
            oldValue = before instanceof String text ? masker.maskValue(text, config) : masker.formatObject(before);
            newValue = after instanceof String text ? masker.maskValue(text, config) : masker.formatObject(after);
        }
        return new FieldChange(path, oldValue, newValue);
    }

    private static boolean scalar(Object value) {
        Class<?> type = value.getClass();
        return type.isPrimitive() || type.isEnum() || value instanceof Number
                || value instanceof CharSequence || value instanceof Boolean || value instanceof Character
                || type.getName().startsWith("java.time.");
    }

    private static boolean aggregate(Object value) {
        return value instanceof Map<?, ?> || value instanceof List<?> || value.getClass().isArray();
    }

    private static String join(String parent, String child) {
        if (child.startsWith("[")) {
            return parent + child;
        }
        return parent.isEmpty() ? child : parent + "." + child;
    }
}
