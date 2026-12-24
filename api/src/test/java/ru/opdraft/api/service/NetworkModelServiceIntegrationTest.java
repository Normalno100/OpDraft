package ru.opdraft.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.dto.DeviceRequest;
import ru.opdraft.api.exception.ResourceNotFoundException;
import ru.opdraft.api.repository.BayRepository;
import ru.opdraft.api.repository.DeviceRepository;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.seed.SeedLoadResult;
import ru.opdraft.api.seed.SubstationSeedLoader;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.NetworkModel;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Интеграционный тест сборки {@link NetworkModel} из справочной БД,
 * кэширования и инвалидации кэша при изменении справочников.
 */
@SpringBootTest(properties = "opdraft.seed.enabled=false")
@Testcontainers
class NetworkModelServiceIntegrationTest {

    private static final String SEED_LOCATION = "classpath:seeds/pilot-substation.yaml";
    private static final String FIXTURE_LOCATION = "fixtures/pilot-substation-network-model.json";
    private static final String SUBSTATION_NAME = "ПС-10 «Пилотная»";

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
    private NetworkModelService service;
    @Autowired
    private DeviceRepository deviceRepository;
    @Autowired
    private BayRepository bayRepository;
    @Autowired
    private SubstationRepository substationRepository;
    @Autowired
    private DeviceService deviceService;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void modelAssembledFromPilotSeedMatchesReferenceFixture() throws IOException {
        SeedLoadResult loaded = loader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");
        assertThat(loaded.devicesCreated()).isEqualTo(7);

        NetworkModel actual = service.get(SUBSTATION_NAME);
        NetworkModel expected = objectMapper.readValue(
                new ClassPathResource(FIXTURE_LOCATION).getInputStream(), NetworkModel.class);

        assertThat(actual).isEqualTo(expected);
        assertThat(actual.bays()).hasSize(3);
        assertThat(actual.devices()).hasSize(7);
        assertThat(actual.groundings()).hasSize(4).allMatch(grounding -> !grounding.applied());
        assertThat(actual.conductors()).isEmpty();
        assertThat(actual.energizedSourceIds()).isEmpty();
    }

    @Test
    void cachedModelIsInvalidatedWhenReferenceDeviceChanges() {
        loader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");

        NetworkModel first = service.get(SUBSTATION_NAME);
        NetworkModel cached = service.get(SUBSTATION_NAME);
        assertThat(cached).isSameAs(first);

        Long substationId = substationRepository.findFirstByName(SUBSTATION_NAME).orElseThrow().getId();
        Long bayId = bayRepository.findFirstBySubstationIdAndName(substationId, "Секция 1 шин 10 кВ")
                .orElseThrow().getId();
        var input1 = deviceRepository.findFirstByBayIdAndName(bayId, "Ввод 1").orElseThrow();
        deviceService.update(input1.getId(), new DeviceRequest(
                input1.getBay().getId(), "Ввод 1", "BREAKER", "OPEN", List.of("LOCAL", "REMOTE")));

        NetworkModel updated = service.get(SUBSTATION_NAME);
        assertThat(updated).isNotSameAs(first);
        assertThat(updated.deviceById("dev:Ввод 1").orElseThrow().state()).isEqualTo(DeviceState.OPEN);
        assertThat(first.deviceById("dev:Ввод 1").orElseThrow().state()).isEqualTo(DeviceState.CLOSED);
    }

    @Test
    void unknownSubstationIsRejected() {
        assertThatThrownBy(() -> service.get("ПС-несуществующая"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
