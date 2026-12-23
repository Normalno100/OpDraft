package ru.opdraft.api.seed;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ru.opdraft.api.entity.AliasSource;
import ru.opdraft.api.entity.GroundingType;

import java.math.BigDecimal;
import java.util.List;

/**
 * Модель файла сида структуры подстанции (JSON/YAML).
 *
 * <p>Формат и правила валидации описаны в {@code docs/model-schema.md}.
 */
public record SubstationSeed(
        @NotNull(message = "обязательное поле schemaVersion")
        Integer schemaVersion,

        @NotNull(message = "секция substation обязательна")
        @Valid
        SubstationSpec substation,

        @NotEmpty(message = "список bays не должен быть пустым")
        @Valid
        List<BaySpec> bays) {

    /** Допустимые типы схем пилотной подстанции. */
    public enum Scheme {
        /** Схема «мостик». */
        BRIDGE,
        /** Схема «две секции шин 6–10 кВ». */
        TWO_SECTIONS
    }

    public record SubstationSpec(
            @NotBlank(message = "наименование подстанции обязательно")
            @Size(max = 255, message = "наименование подстанции не длиннее 255 символов")
            String name,

            @DecimalMin(value = "0.0", message = "voltageKv не может быть отрицательным")
            BigDecimal voltageKv,

            @Size(max = 4000, message = "description не длиннее 4000 символов")
            String description,

            Scheme scheme) {
    }

    public record BaySpec(
            @NotBlank(message = "наименование присоединения/секции обязательно")
            @Size(max = 255, message = "наименование присоединения не длиннее 255 символов")
            String name,

            @DecimalMin(value = "0.0", message = "voltageKv не может быть отрицательным")
            BigDecimal voltageKv,

            @Valid
            List<DeviceSpec> devices) {
    }

    public record DeviceSpec(
            @NotBlank(message = "наименование аппарата обязательно")
            @Size(max = 255, message = "наименование аппарата не длиннее 255 символов")
            String name,

            @NotBlank(message = "тип аппарата обязателен")
            @Size(max = 64, message = "тип аппарата не длиннее 64 символов")
            String type,

            @Size(max = 64, message = "state не длиннее 64 символов")
            String state,

            List<@NotBlank(message = "controlPlaces не должен содержать пустых значений")
                  @Size(max = 64, message = "элемент controlPlaces не длиннее 64 символов")
                  String> controlPlaces,

            @Valid
            List<AliasSpec> aliases,

            @Valid
            List<GroundingSpec> groundings) {
    }

    public record AliasSpec(
            @NotBlank(message = "синоним (alias) обязателен")
            @Size(max = 255, message = "alias не длиннее 255 символов")
            String alias,

            AliasSource source) {
    }

    public record GroundingSpec(
            @NotBlank(message = "наименование заземления обязательно")
            @Size(max = 255, message = "наименование заземления не длиннее 255 символов")
            String name,

            @NotNull(message = "тип заземления обязателен (BUILT_IN или PORTABLE)")
            GroundingType type) {
    }
}
