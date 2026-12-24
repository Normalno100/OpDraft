package ru.opdraft.api.seed;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.entity.AliasSource;
import ru.opdraft.api.entity.Bay;
import ru.opdraft.api.entity.Device;
import ru.opdraft.api.entity.DeviceAlias;
import ru.opdraft.api.entity.Grounding;
import ru.opdraft.api.entity.GroundingType;
import ru.opdraft.api.entity.Substation;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.DeviceAliasRepository;
import ru.opdraft.api.repository.DeviceRepository;
import ru.opdraft.api.repository.GroundingRepository;
import ru.opdraft.api.repository.SubstationRepository;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест загрузчика сидов: эталонный файл пилотной ПС
 * загружается в справочные таблицы PostgreSQL, повторная загрузка
 * идемпотентна.
 */
@SpringBootTest(properties = "opdraft.seed.enabled=false")
@Testcontainers
class PilotSubstationSeedLoaderIntegrationTest {

    private static final String SEED_LOCATION = "classpath:seeds/pilot-substation.yaml";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private SubstationSeedLoader loader;
    @Autowired
    private ResourceLoader resourceLoader;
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

    @Test
    void referenceSeedLoadsAndRepeatedLoadIsIdempotent() {
        Resource seed = resourceLoader.getResource(SEED_LOCATION);
        assertThat(seed.exists()).isTrue();

        SeedLoadResult first = loader.load(seed, "test-engineer");

        assertThat(first.substationsCreated()).isEqualTo(1);
        assertThat(first.baysCreated()).isEqualTo(3);
        assertThat(first.devicesCreated()).isEqualTo(7);
        assertThat(first.aliasesCreated()).isEqualTo(6);
        assertThat(first.groundingsCreated()).isEqualTo(4);
        assertThat(first.totalUpdated()).isZero();

        long substationsAfterFirst = substationRepository.count();
        long baysAfterFirst = bayRepository.count();
        long devicesAfterFirst = deviceRepository.count();
        long aliasesAfterFirst = deviceAliasRepository.count();
        long groundingsAfterFirst = groundingRepository.count();
        assertThat(List.of(substationsAfterFirst, baysAfterFirst, devicesAfterFirst,
                aliasesAfterFirst, groundingsAfterFirst))
                .containsExactly(1L, 3L, 7L, 6L, 4L);

        Substation substation = substationRepository.findById(first.substationId()).orElseThrow();
        assertThat(substation.getName()).isEqualTo("ПС-10 «Пилотная»");
        assertThat(substation.getVoltageKv()).isEqualByComparingTo(new BigDecimal("10.0"));
        assertThat(substation.getDescription()).contains("две секции");
        assertThat(substation.getCreatedBy()).isEqualTo("test-engineer");

        List<Bay> bays = bayRepository.findBySubstationId(substation.getId());
        assertThat(bays).extracting(Bay::getName).containsExactlyInAnyOrder(
                "Секция 1 шин 10 кВ", "Секция 2 шин 10 кВ", "Секционный выключатель");
        Bay section1 = bays.stream()
                .filter(bay -> bay.getName().equals("Секция 1 шин 10 кВ"))
                .findFirst().orElseThrow();
        Device input1 = deviceRepository.findFirstByBayIdAndName(section1.getId(), "Ввод 1").orElseThrow();
        assertThat(input1.getType()).isEqualTo("BREAKER");
        assertThat(input1.getState()).isEqualTo("CLOSED");
        assertThat(input1.getControlPlaces()).isEqualTo("[\"LOCAL\", \"REMOTE\"]");

        List<DeviceAlias> aliases = deviceAliasRepository.findByDeviceId(input1.getId());
        assertThat(aliases).extracting(DeviceAlias::getAlias)
                .containsExactlyInAnyOrder("Q1", "Ввод 1 Т-1");
        DeviceAlias autoAlias = aliases.stream()
                .filter(alias -> alias.getAlias().equals("Ввод 1 Т-1"))
                .findFirst().orElseThrow();
        assertThat(autoAlias.getSource()).isEqualTo(AliasSource.AUTO);
        assertThat(autoAlias.getNormalizedAlias()).isEqualTo("ввод 1 т-1");
        assertThat(autoAlias.getCreatedBy()).isEqualTo("test-engineer");

        List<Grounding> groundings = groundingRepository.findByDeviceId(input1.getId());
        assertThat(groundings).extracting(Grounding::getName).containsExactly("ЗН-1");
        assertThat(groundings.get(0).getType()).isEqualTo(GroundingType.BUILT_IN);

        // Повторная загрузка того же файла: без дублей и лишних обновлений.
        SeedLoadResult second = loader.load(seed, "test-engineer");

        assertThat(second.substationId()).isEqualTo(first.substationId());
        assertThat(second.totalCreated()).isZero();
        assertThat(second.totalUpdated()).as("second=%s", second).isZero();
        assertThat(substationRepository.count()).isEqualTo(substationsAfterFirst);
        assertThat(bayRepository.count()).isEqualTo(baysAfterFirst);
        assertThat(deviceRepository.count()).isEqualTo(devicesAfterFirst);
        assertThat(deviceAliasRepository.count()).isEqualTo(aliasesAfterFirst);
        assertThat(groundingRepository.count()).isEqualTo(groundingsAfterFirst);

        Long portableCount = jdbc.queryForObject(
                "SELECT count(*) FROM groundings WHERE type = 'PORTABLE' AND deleted_at IS NULL",
                Long.class);
        assertThat(portableCount).isEqualTo(1L);
    }
}
