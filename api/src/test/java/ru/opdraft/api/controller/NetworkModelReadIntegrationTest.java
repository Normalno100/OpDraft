package ru.opdraft.api.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.util.UriComponentsBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.opdraft.api.dto.NetworkViewDto;
import ru.opdraft.api.repository.SubstationRepository;
import ru.opdraft.api.security.TestJwtConfiguration;
import ru.opdraft.api.security.TestJwtSupport;
import ru.opdraft.api.seed.SeedLoadResult;
import ru.opdraft.api.seed.SubstationSeedLoader;
import ru.opdraft.api.service.NetworkModelService;
import ru.opdraft.core.model.Conductor;
import ru.opdraft.core.model.NetworkModel;
import ru.opdraft.core.model.Operation;
import ru.opdraft.core.model.OperationType;
import ru.opdraft.core.model.TopologyEdge;
import ru.opdraft.core.model.VoltageClass;

import java.net.URI;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Интеграционный тест {@code GET /network/{substationId}} на реальном HTTP-стеке,
 * PostgreSQL в Testcontainers и подписанных тестовых JWT (realm-роли Keycloak).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "opdraft.seed.enabled=false")
@Testcontainers
@Import(TestJwtConfiguration.class)
class NetworkModelReadIntegrationTest {

    private static final String SEED_LOCATION = "classpath:seeds/pilot-substation.yaml";
    private static final String SUBSTATION_NAME = "ПС-10 «Пилотная»";
    private static final String OPERATOR = "OPERATOR";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private SubstationSeedLoader loader;
    @Autowired
    private ResourceLoader resourceLoader;
    @Autowired
    private SubstationRepository substationRepository;
    @Autowired
    private NetworkModelService modelService;
    @Autowired
    private CacheManager cacheManager;

    @Test
    void readModelByDbIdForOperatorReturnsNodesDevicesAndNoActiveGroundings() {
        loadPilotSeed();

        ResponseEntity<NetworkViewDto> response = get("/network/" + pilotDbId(), OPERATOR, NetworkViewDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertContentType(response.getHeaders().getContentType(), MediaType.APPLICATION_JSON);
        NetworkViewDto body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.substationId()).isEqualTo("ps:" + SUBSTATION_NAME);
        assertThat(body.substationName()).isEqualTo(SUBSTATION_NAME);
        // 3 присоединения и 7 аппаратов; проводников в справочнике пока нет.
        assertThat(body.nodes()).hasSize(10);
        assertThat(body.nodes()).filteredOn(node -> node.kind().name().equals("BAY")).hasSize(3);
        assertThat(body.nodes()).filteredOn(node -> node.kind().name().equals("DEVICE")).hasSize(7);
        assertThat(body.nodes()).allSatisfy(node -> assertThat(node.energized()).isNull());
        assertThat(body.devices()).hasSize(7);
        assertThat(body.devices()).filteredOn(device -> device.id().equals("dev:Ввод 1")).singleElement()
                .satisfies(device -> {
                    assertThat(device.state()).isEqualTo("CLOSED");
                    assertThat(device.type()).isEqualTo("BREAKER");
                    assertThat(device.controlPlaces()).containsExactly("LOCAL", "REMOTE");
                });
        assertThat(body.devices()).filteredOn(device -> device.id().equals("dev:СВ-10")).singleElement()
                .satisfies(device -> assertThat(device.state()).isEqualTo("OPEN"));
        // Заземления из справочника не наложены, поэтому в ответ не попадают.
        assertThat(body.activeGroundings()).isEmpty();
        assertThat(body.topologyEdges()).isEmpty();
        assertThat(body.energizedSourceIds()).isEmpty();
    }

    @Test
    void readModelExposesActiveGroundingsConductingEdgesAndEnergizedConductors() {
        loadPilotSeed();
        NetworkModel base = modelService.get(SUBSTATION_NAME);
        Conductor bus1 = new Conductor(
                "c-bus1", "Шина секции 1", "dev:Ввод 1", "bay:Секция 1 шин 10 кВ", VoltageClass.KV_10);
        Conductor bus2 = new Conductor(
                "c-bus2", "Шина секции 2", "dev:Ввод 2", "bay:Секция 2 шин 10 кВ", VoltageClass.KV_10);
        NetworkModel grounded = base.apply(new Operation(
                "op-1", OperationType.GROUND, "dev:Ввод 1", "gr:Ввод 1:ЗН-1:BUILT_IN", null));
        NetworkModel withTopology = new NetworkModel(
                base.substationId(), base.substationName(), base.bays(), base.devices(),
                Set.of(bus1, bus2), grounded.groundings(), Set.of("c-bus1"),
                Set.of(new TopologyEdge("dev:СВ-10", "c-bus1", "c-bus2")));
        putCachedModel(withTopology);

        NetworkViewDto open = get("/network/" + pilotDbId(), "DISPATCHER", NetworkViewDto.class).getBody();
        assertThat(open).isNotNull();
        assertThat(open.activeGroundings()).hasSize(1);
        assertThat(open.activeGroundings().getFirst().id()).isEqualTo("gr:Ввод 1:ЗН-1:BUILT_IN");
        assertThat(open.topologyEdges()).singleElement().satisfies(edge -> {
            assertThat(edge.deviceId()).isEqualTo("dev:СВ-10");
            assertThat(edge.conducting()).isFalse();
        });
        assertThat(open.nodes()).filteredOn(node -> node.kind().name().equals("CONDUCTOR"))
                .hasSize(2)
                .anySatisfy(node -> {
                    assertThat(node.id()).isEqualTo("c-bus1");
                    assertThat(node.energized()).isTrue();
                    assertThat(node.fromNodeId()).isEqualTo("dev:Ввод 1");
                    assertThat(node.toNodeId()).isEqualTo("bay:Секция 1 шин 10 кВ");
                })
                .anySatisfy(node -> {
                    assertThat(node.id()).isEqualTo("c-bus2");
                    assertThat(node.energized()).isFalse();
                });
        assertThat(open.energizedSourceIds()).containsExactly("c-bus1");

        NetworkModel closedModel = withTopology.apply(new Operation("op-2", OperationType.CONNECT, "dev:СВ-10"));
        putCachedModel(closedModel);
        NetworkViewDto closed = get("/network/" + pilotDbId(), "ENGINEER", NetworkViewDto.class).getBody();
        assertThat(closed).isNotNull();
        assertThat(closed.topologyEdges().getFirst().conducting()).isTrue();
        assertThat(closed.nodes()).filteredOn(node -> node.id().equals("c-bus2")).singleElement()
                .satisfies(node -> assertThat(node.energized()).isTrue());
    }

    @Test
    void accessIsGrantedToAllRolesFromOperatorAndAbove() {
        loadPilotSeed();

        for (String role : new String[]{"OPERATOR", "DISPATCHER", "ENGINEER", "ADMIN"}) {
            ResponseEntity<NetworkViewDto> response = get("/network/" + pilotDbId(), role, NetworkViewDto.class);
            assertThat(response.getStatusCode()).as("роль %s", role).isEqualTo(HttpStatus.OK);
        }
    }

    @Test
    void modelIdAndSubstationNameAreAlsoAccepted() {
        loadPilotSeed();
        String modelId = "ps:" + SUBSTATION_NAME;
        URI modelUri = UriComponentsBuilder.fromPath("/network/{id}").buildAndExpand(modelId).encode().toUri();

        assertThat(get(modelUri, OPERATOR, NetworkViewDto.class).getStatusCode()).isEqualTo(HttpStatus.OK);
        URI nameUri = UriComponentsBuilder.fromPath("/network/{id}").buildAndExpand(SUBSTATION_NAME).encode().toUri();
        assertThat(get(nameUri, OPERATOR, NetworkViewDto.class).getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void unauthorizedForbiddenAndNotFoundAreRfc7807Problems() {
        loadPilotSeed();

        ResponseEntity<String> unauthorized = rest.exchange(
                "/network/" + pilotDbId(), HttpMethod.GET, new HttpEntity<>(null), String.class);
        assertThat(unauthorized.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertContentType(unauthorized.getHeaders().getContentType(), MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(unauthorized.getBody()).contains("\"code\":\"UNAUTHORIZED\"");

        ResponseEntity<String> forbidden = rest.exchange(
                "/network/" + pilotDbId(), HttpMethod.GET,
                new HttpEntity<>(headers("guest", "GUEST")), String.class);
        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertContentType(forbidden.getHeaders().getContentType(), MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(forbidden.getBody()).contains("\"code\":\"ACCESS_DENIED\"");

        ResponseEntity<String> notFound = get("/network/999999", OPERATOR, String.class);
        assertThat(notFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertContentType(notFound.getHeaders().getContentType(), MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(notFound.getBody()).contains("\"code\":\"RESOURCE_NOT_FOUND\"");
    }

    private void loadPilotSeed() {
        SeedLoadResult loaded = loader.load(resourceLoader.getResource(SEED_LOCATION), "test-engineer");
        assertThat(loaded.devicesCreated()).isGreaterThanOrEqualTo(0);
    }

    private Long pilotDbId() {
        return substationRepository.findFirstByName(SUBSTATION_NAME).orElseThrow().getId();
    }

    private void putCachedModel(NetworkModel model) {
        cacheManager.getCache(NetworkModelService.CACHE).put(SUBSTATION_NAME, model);
    }

    private <T> ResponseEntity<T> get(String path, String role, Class<T> type) {
        return get(URI.create(path), role, type);
    }

    private <T> ResponseEntity<T> get(URI uri, String role, Class<T> type) {
        return rest.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers("test-user", role)), type);
    }

    private static void assertContentType(MediaType actual, MediaType expected) {
        assertThat(actual).isNotNull();
        assertThat(actual.isCompatibleWith(expected)).isTrue();
    }

    private static HttpHeaders headers(String user, String... roles) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(TestJwtSupport.token(user, roles));
        return headers;
    }
}
