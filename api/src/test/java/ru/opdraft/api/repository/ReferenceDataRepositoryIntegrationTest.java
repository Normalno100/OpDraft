package ru.opdraft.api.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import ru.opdraft.api.entity.AliasSource;
import ru.opdraft.api.entity.Bay;
import ru.opdraft.api.entity.Device;
import ru.opdraft.api.entity.DeviceAlias;
import ru.opdraft.api.entity.Grounding;
import ru.opdraft.api.entity.GroundingType;
import ru.opdraft.api.entity.Substation;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Проверка JPA-сущностей и репозиториев на реальной PostgreSQL:
 * сохранение связей справочников и soft-delete через deleted_at.
 */
@SpringBootTest
@Testcontainers
@Transactional
class ReferenceDataRepositoryIntegrationTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private SubstationRepository substationRepository;
    @Autowired
    private BayRepository bayRepository;
    @Autowired
    private DeviceRepository deviceRepository;
    @Autowired
    private DeviceAliasRepository deviceAliasRepository;
    @Autowired
    private GroundingRepository groundingRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    @Test
    void entitiesPersistAndResolveRelations() {
        Substation substation = new Substation("ПС-110 Северная", new BigDecimal("110.0"), "Пилотная ПС");
        substation.setCreatedBy("engineer");
        substation = substationRepository.saveAndFlush(substation);

        Bay bay = bayRepository.saveAndFlush(new Bay(substation, "ОРУ-110", new BigDecimal("110.0")));
        Device device = new Device(bay, "Л-110-1", "BREAKER");
        device.setState("OPEN");
        device.setControlPlaces("[\"LOCAL\",\"REMOTE\"]");
        device = deviceRepository.saveAndFlush(device);

        DeviceAlias alias = deviceAliasRepository.saveAndFlush(
                new DeviceAlias(device, "Л-110-1 (север)", "л-110-1 север", AliasSource.AUTO));
        Grounding grounding = groundingRepository.saveAndFlush(
                new Grounding(device, "ЗН-110-1", GroundingType.PORTABLE));

        assertThat(substationRepository.findById(substation.getId())).isPresent();
        assertThat(bayRepository.findBySubstationId(substation.getId()))
                .extracting(Bay::getId).containsExactly(bay.getId());
        assertThat(deviceRepository.findByBayId(bay.getId()))
                .extracting(Device::getId).containsExactly(device.getId());
        assertThat(deviceAliasRepository.findByDeviceId(device.getId()))
                .extracting(DeviceAlias::getId).containsExactly(alias.getId());
        assertThat(groundingRepository.findByDeviceId(device.getId()))
                .extracting(Grounding::getId).containsExactly(grounding.getId());

        assertThat(substation.getCreatedBy()).isEqualTo("engineer");
        assertThat(substation.getUpdatedAt()).isNotNull();
        assertThat(bay.getCreatedBy()).isEqualTo("system");
        assertThat(device.getControlPlaces()).isEqualTo("[\"LOCAL\",\"REMOTE\"]");

        Map<String, Object> raw = jdbc.queryForMap(
                "SELECT created_by, deleted_at FROM substations WHERE id = ?", substation.getId());
        assertThat(raw.get("created_by")).isEqualTo("engineer");
        assertThat(raw.get("deleted_at")).isNull();
    }

    @Test
    void deleteIsSoftAndHiddenFromActiveQueries() {
        Substation substation = substationRepository.saveAndFlush(new Substation("ПС-35 Южная"));
        Long id = substation.getId();

        substationRepository.delete(substation);
        entityManager.flush();
        entityManager.clear();

        assertThat(substationRepository.findById(id)).isEmpty();

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT deleted_at, updated_at FROM substations WHERE id = ?", id);
        assertThat(row.get("deleted_at")).isNotNull();
        assertThat(row.get("updated_at")).isNotNull();
    }
}
