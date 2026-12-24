package io.github.aegisflow.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class AegisFlowPropertiesTest {
    @Test
    void suppliesDocumentedDefaults() {
        AegisFlowProperties properties = new AegisFlowProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getStore().getType()).isEqualTo(AegisFlowProperties.StoreType.MEMORY);
        assertThat(properties.getStore().getKeyPrefix()).isEqualTo("aegis:");
        assertThat(properties.getStore().getMemory().getMaxEntries()).isEqualTo(100_000);
        assertThat(properties.getStore().getJdbc().getTableName()).isEqualTo("aegis_store");
        assertThat(properties.getStore().getJdbc().getCleanupInterval()).isEqualTo(Duration.ofMinutes(5));
        assertThat(properties.getMasking().getDefaultChar()).isEqualTo('*');
        assertThat(properties.getWeb().isTrustForwardedHeaders()).isFalse();
    }

    @Test
    void rejectsUnsafeJdbcTableNamesAndInvalidIntervals() {
        AegisFlowProperties.Store.Jdbc jdbc = new AegisFlowProperties.Store.Jdbc();

        assertThatIllegalArgumentException()
                .isThrownBy(() -> jdbc.setTableName("aegis_store; DROP TABLE users"));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> jdbc.setCleanupInterval(Duration.ZERO));
    }
}
