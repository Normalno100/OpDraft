package ru.opdraft.api.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.opdraft.api.dto.ConfigDto;

/** Флаги доступности ИИ-контура и SCADA-интеграции для GET /config. */
@Service
public class ConfigService {

    private final boolean aiAvailable;
    private final boolean scadaAvailable;

    public ConfigService(
            @Value("${opdraft.ai.available:false}") boolean aiAvailable,
            @Value("${opdraft.scada.available:false}") boolean scadaAvailable) {
        this.aiAvailable = aiAvailable;
        this.scadaAvailable = scadaAvailable;
    }

    public ConfigDto get() {
        return new ConfigDto(aiAvailable, scadaAvailable, !aiAvailable);
    }
}
