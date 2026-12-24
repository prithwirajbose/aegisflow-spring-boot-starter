package io.github.aegisflow.audit;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.aegisflow.annotation.privacy.AuditIgnore;
import io.github.aegisflow.annotation.privacy.Mask;
import io.github.aegisflow.masking.AegisMasker;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AuditDiffEngineTest {
    private final AuditDiffEngine engine = new AuditDiffEngine(new AegisMasker(), '*');

    @Test
    void comparesRecordsAndMasksSensitiveValues() {
        Account before = new Account("A-1", "4111111111111111", "active", "old internal");
        Account after = new Account("A-1", "5555555555554444", "closed", "new internal");

        List<FieldChange> changes = engine.compare(before, after);

        assertThat(changes).containsExactly(
                new FieldChange("card", "************1111", "************4444"),
                new FieldChange("status", "active", "closed"));
    }

    @Test
    void comparesMapsListsAndTracksPaths() {
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("tags", List.of("a", "b"));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("tags", List.of("a", "c", "d"));

        assertThat(engine.compare(before, after))
                .containsExactly(
                        new FieldChange("tags[1]", "b", "c"),
                        new FieldChange("tags[2]", null, "d"));
    }

    @Test
    void handlesCyclicObjectGraphsWithoutRecursingForever() {
        Link before = new Link("before");
        before.next = before;
        Link after = new Link("after");
        after.next = after;

        assertThat(engine.compare(before, after))
                .containsExactly(new FieldChange("name", "before", "after"));
    }

    @Test
    void comparesArraysAndNestedPojoFields() {
        Container before = new Container(new int[] {1, 2}, new Child("old"));
        Container after = new Container(new int[] {1, 3}, new Child("new"));

        assertThat(engine.compare(before, after))
                .containsExactly(
                        new FieldChange("numbers[1]", 2, 3),
                        new FieldChange("child.value", "old", "new"));
    }

    record Account(String id, @Mask(strategy = Mask.Strategy.CARD) String card, String status,
            @AuditIgnore String internalNote) {
    }

    static final class Link {
        final String name;
        Link next;
        Link(String name) { this.name = name; }
    }

    record Container(int[] numbers, Child child) {
    }

    record Child(String value) {
    }
}
