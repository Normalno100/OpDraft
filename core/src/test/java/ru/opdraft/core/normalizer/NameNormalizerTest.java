package ru.opdraft.core.normalizer;

import org.junit.jupiter.api.Test;
import ru.opdraft.core.model.Bay;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.DeviceType;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.GroundingType;
import ru.opdraft.core.model.NetworkModel;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NameNormalizerTest {

    private static final Bay BAY = new Bay("bay:1", "Секция 1", 10.0);

    @Test
    void normalizesTextDeterministically() {
        assertThat(NameNormalizer.normalize(null)).isEmpty();
        assertThat(NameNormalizer.normalize("   ")).isEmpty();
        assertThat(NameNormalizer.normalize("  ВВОД  1\tЩЁЛК  ")).isEqualTo("ввод 1 щелк");
        assertThat(NameNormalizer.normalize("Q1")).isEqualTo("q1");
    }

    @Test
    void resolvesDeviceByExactIdNameAliasNormalizedAndFuzzy() {
        NetworkModel model = model();

        assertThat(NameNormalizer.resolveDevice("dev:Ввод 1", model))
                .extracting(r -> r.status(), r -> r.value().id(), EntityResolution::matchedBy)
                .containsExactly(ResolutionStatus.RESOLVED, "dev:Ввод 1", "exact");
        assertThat(NameNormalizer.resolveDevice("Ввод 1", model).matchedBy()).isEqualTo("exact");
        assertThat(NameNormalizer.resolveDevice("q1", model).value().id()).isEqualTo("dev:Ввод 1");
        assertThat(NameNormalizer.resolveDevice("  ВВОД 1  ", model).matchedBy()).isEqualTo("normalized");
        assertThat(NameNormalizer.resolveDevice("Q1", model).value().id()).isEqualTo("dev:Ввод 1");
        assertThat(NameNormalizer.resolveDevice("Ввод 1 Т-1", model).matchedBy()).isEqualTo("normalized");
        assertThat(NameNormalizer.resolveDevice("Вод 1", model))
                .extracting(r -> r.status(), r -> r.value().id(), EntityResolution::matchedBy)
                .containsExactly(ResolutionStatus.RESOLVED, "dev:Ввод 1", "fuzzy");
    }

    @Test
    void unknownDeviceIsNotGuessed() {
        NetworkModel model = model();
        EntityResolution<Device> resolution = NameNormalizer.resolveDevice("Ввод 2", model);
        assertThat(resolution.status()).isEqualTo(ResolutionStatus.NOT_FOUND);
        assertThat(resolution.value()).isNull();
        assertThat(resolution.isResolved()).isFalse();
        assertThat(NameNormalizer.resolveDevice("", model).status())
                .isEqualTo(ResolutionStatus.NOT_FOUND);
        assertThat(NameNormalizer.resolveDevice(null, model).status())
                .isEqualTo(ResolutionStatus.NOT_FOUND);
    }

    @Test
    void ambiguousDeviceByExactNameReturnsCandidates() {
        Device first = new Device("dev:A", BAY.id(), "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL));
        Device second = new Device("dev:B", BAY.id(), "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL));
        NetworkModel model = new NetworkModel("ps:test", "ПС-тест", Set.of(BAY), Set.of(first, second));

        EntityResolution<Device> resolution = NameNormalizer.resolveDevice("Ввод 1", model);
        assertThat(resolution.status()).isEqualTo(ResolutionStatus.AMBIGUOUS);
        assertThat(resolution.matchedBy()).isEqualTo("exact");
        assertThat(resolution.candidates())
                .containsExactly("dev:A (Ввод 1)", "dev:B (Ввод 1)");
    }

    @Test
    void ambiguousDeviceByNormalizedAliasReturnsCandidates() {
        Device first = new Device("dev:A", BAY.id(), "Аппарат А", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL), Set.of("q1"));
        Device second = new Device("dev:B", BAY.id(), "Аппарат Б", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL), Set.of("q1"));
        NetworkModel model = new NetworkModel("ps:test", "ПС-тест", Set.of(BAY), Set.of(first, second));

        EntityResolution<Device> resolution = NameNormalizer.resolveDevice("Q1", model);
        assertThat(resolution.status()).isEqualTo(ResolutionStatus.AMBIGUOUS);
        assertThat(resolution.matchedBy()).isEqualTo("normalized");
        assertThat(resolution.candidates()).hasSize(2);
    }

    @Test
    void ambiguousFuzzyMatchReturnsCandidates() {
        Device first = new Device("dev:A", BAY.id(), "Альфа", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL));
        Device second = new Device("dev:B", BAY.id(), "Альфб", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL));
        NetworkModel model = new NetworkModel("ps:test", "ПС-тест", Set.of(BAY), Set.of(first, second));

        EntityResolution<Device> resolution = NameNormalizer.resolveDevice("Альфв", model);
        assertThat(resolution.status()).isEqualTo(ResolutionStatus.AMBIGUOUS);
        assertThat(resolution.matchedBy()).isEqualTo("fuzzy");
        assertThat(resolution.candidates()).containsExactly("dev:A (Альфа)", "dev:B (Альфб)");
    }

    @Test
    void resolvesGroundingByIdNameNormalizedAndFuzzy() {
        NetworkModel model = model();
        assertThat(NameNormalizer.resolveGrounding("gr:Ввод 1:ЗН-1:BUILT_IN", "dev:Ввод 1", model).matchedBy())
                .isEqualTo("exact");
        assertThat(NameNormalizer.resolveGrounding("ЗН-1", "dev:Ввод 1", model).value().id())
                .isEqualTo("gr:Ввод 1:ЗН-1:BUILT_IN");
        assertThat(NameNormalizer.resolveGrounding("зн-1", "dev:Ввод 1", model).matchedBy())
                .isEqualTo("normalized");
        assertThat(NameNormalizer.resolveGrounding("ЗН1", "dev:Ввод 1", model).matchedBy())
                .isEqualTo("fuzzy");
        assertThat(NameNormalizer.resolveGrounding("ЗН-999", "dev:Ввод 1", model).status())
                .isEqualTo(ResolutionStatus.NOT_FOUND);
        assertThat(NameNormalizer.resolveGrounding(null, "dev:Ввод 1", model).status())
                .isEqualTo(ResolutionStatus.NOT_FOUND);
        assertThat(NameNormalizer.resolveGrounding("ЗН-1", "dev:Л-10-1", model).status())
                .isEqualTo(ResolutionStatus.NOT_FOUND);
    }

    @Test
    void ambiguousGroundingWithSameNameReturnsCandidates() {
        Grounding builtIn = new Grounding("gr:1", "dev:Ввод 1", "ЗН-1", GroundingType.BUILT_IN);
        Grounding portable = new Grounding("gr:2", "dev:Ввод 1", "ЗН-1", GroundingType.PORTABLE);
        NetworkModel model = new NetworkModel("ps:test", "ПС-тест", Set.of(BAY),
                Set.of(deviceWithGrounding()), Set.of(), Set.of(builtIn, portable), Set.of());

        EntityResolution<Grounding> resolution =
                NameNormalizer.resolveGrounding("ЗН-1", "dev:Ввод 1", model);
        assertThat(resolution.status()).isEqualTo(ResolutionStatus.AMBIGUOUS);
        assertThat(resolution.matchedBy()).isEqualTo("exact");
        assertThat(resolution.candidates()).containsExactly("gr:1 (ЗН-1)", "gr:2 (ЗН-1)");
    }

    @Test
    void rejectsNullModelAndInvalidResolution() {
        assertThatThrownBy(() -> NameNormalizer.resolveDevice("Ввод 1", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> NameNormalizer.resolveGrounding("ЗН-1", "dev:Ввод 1", null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EntityResolution<>(null, null, List.of(), "none"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new EntityResolution<>(ResolutionStatus.RESOLVED, null, List.of(), "exact"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(EntityResolution.notFound().candidates()).isEmpty();
    }

    private static Device deviceWithGrounding() {
        return new Device("dev:Ввод 1", BAY.id(), "Ввод 1", DeviceType.BREAKER,
                DeviceState.CLOSED, Set.of(ControlPlace.LOCAL, ControlPlace.REMOTE),
                Set.of("q1", "ввод 1 т-1"));
    }

    private static NetworkModel model() {
        Device breaker = deviceWithGrounding();
        Device disconnector = new Device("dev:Л-10-1", BAY.id(), "Л-10-1", DeviceType.DISCONNECTOR,
                DeviceState.OPEN, Set.of(ControlPlace.LOCAL), Set.of("qs-10-1"));
        Grounding grounding = new Grounding("gr:Ввод 1:ЗН-1:BUILT_IN", "dev:Ввод 1", "ЗН-1",
                GroundingType.BUILT_IN);
        return new NetworkModel(
                "ps:ПС-10", "ПС-10 «Пилотная»", Set.of(BAY), Set.of(breaker, disconnector),
                Set.of(), Set.of(grounding), Set.of());
    }
}
