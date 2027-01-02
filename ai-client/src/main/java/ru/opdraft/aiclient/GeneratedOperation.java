package ru.opdraft.aiclient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import ru.opdraft.core.model.ControlPlace;
import ru.opdraft.core.model.DeviceState;
import ru.opdraft.core.model.OperationType;

import java.util.Objects;

/** Операция черновика бланка в контракте SwitchingBlankDraft. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record GeneratedOperation(
        String id,
        OperationType type,
        String targetDeviceId,
        String groundingId,
        ControlPlace controlPlace,
        String groupName,
        DeviceState state,
        String source,
        String note,
        Double confidence) {

    /** Единственное допустимое значение поля {@code source} в контракте. */
    public static final String SOURCE_AI = "AI";

    public GeneratedOperation {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(targetDeviceId, "targetDeviceId");
        Objects.requireNonNull(source, "source");
    }
}
