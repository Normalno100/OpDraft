package ru.opdraft.api.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.opdraft.aiclient.AiInferenceClient;
import ru.opdraft.api.dto.ConfigDto;

/** Флаги доступности ИИ-контура и SCADA-интеграции для GET /config. */
@Service
public class ConfigService {

    private final AiInferenceClient aiInferenceClient;
    private final boolean scadaAvailable;

    public ConfigService(
            AiInferenceClient aiInferenceClient,
            @Value("${opdraft.scada.available:false}") boolean scadaAvailable) {
        this.aiInferenceClient = aiInferenceClient;
        this.scadaAvailable = scadaAvailable;
    }

    public ConfigDto get() {
        boolean aiAvailable = aiInferenceClient.isAvailable();
        return new ConfigDto(aiAvailable, scadaAvailable, !aiAvailable);
    }
}
