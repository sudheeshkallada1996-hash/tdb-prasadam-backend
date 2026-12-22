package com.tdb.audit;

import com.tdb.prasadam.PrasadamApplication;
import com.tdb.prasadam.entity.VersionedEntity;
import com.tdb.prasadam.config.JpaConfig;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;

// Keep the probe entity outside the application's entity scan. Only this disposable
// PostgreSQL instance uses Hibernate schema creation in place of Flyway validation.
@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false",
        "spring.data.jpa.repositories.enabled=false"})
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = {PrasadamApplication.class, AuditPersistenceTest.Fixture.class})
@Import(JpaConfig.class)
class AuditPersistenceTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EntityScan(basePackageClasses = AuditPersistenceTest.class)
    static class Fixture {
        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgres() {
            return new PostgreSQLContainer<>("postgres:17-alpine");
        }
    }

    @Entity
    @Table(name = "audit_probe")
    static class Probe extends VersionedEntity {
        private String label;
    }

    // Spring registers an autowirable EntityManager only when repositories are enabled.
    @PersistenceContext
    EntityManager em;

    @Test
    void insertAndUpdatePreserveCreatorAndTrackTheEditingPrincipal() {
        Probe record = new Probe();
        record.label = "initial";
        em.persist(record);
        em.flush();
        em.clear();

        assertThat(record.getId()).isPositive();
        Probe saved = em.find(Probe.class, record.getId());
        assertThat(saved.getCreatedBy()).isEqualTo("system");
        assertThat(saved.getUpdatedBy()).isEqualTo("system");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isEqualTo(saved.getCreatedAt());
        long initialVersion = saved.getVersion();

        var request = new MockHttpServletRequest();
        request.setUserPrincipal(() -> "staff-42");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            saved.label = "edited";
            em.flush();
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
        em.clear();

        Probe updated = em.find(Probe.class, record.getId());
        assertThat(updated.getCreatedBy()).isEqualTo("system");
        assertThat(updated.getUpdatedBy()).isEqualTo("staff-42");
        assertThat(updated.getCreatedAt()).isEqualTo(saved.getCreatedAt());
        assertThat(updated.getUpdatedAt()).isAfterOrEqualTo(updated.getCreatedAt());
        assertThat(updated.getVersion()).isEqualTo(initialVersion + 1);
    }
}
