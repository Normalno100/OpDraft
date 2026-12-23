package ru.opdraft.api.seed;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Загружает сид пилотной подстанции при старте приложения.
 *
 * <p>Управляется свойствами {@code opdraft.seed.enabled} (по умолчанию true)
 * и {@code opdraft.seed.location} (по умолчанию
 * {@code classpath:seeds/pilot-substation.yaml}).
 */
@Component
@ConditionalOnProperty(prefix = "opdraft.seed", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public class PilotSubstationSeedRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PilotSubstationSeedRunner.class);
    private static final String SEED_ACTOR = "seed-loader";

    private final SubstationSeedLoader loader;
    private final ResourceLoader resourceLoader;
    private final String location;

    public PilotSubstationSeedRunner(SubstationSeedLoader loader,
                                     ResourceLoader resourceLoader,
                                     @Value("${opdraft.seed.location:classpath:seeds/pilot-substation.yaml}")
                                     String location) {
        this.loader = loader;
        this.resourceLoader = resourceLoader;
        this.location = location;
    }

    @Override
    public void run(ApplicationArguments args) {
        Resource resource = resourceLoader.getResource(location);
        if (!resource.exists()) {
            throw new IllegalStateException("Файл сида пилотной ПС не найден: " + location);
        }
        SeedLoadResult result = loader.load(resource, SEED_ACTOR);
        log.info("Сид пилотной ПС загружен из {}: подстанция id={}, создано={}, обновлено={}",
                location, result.substationId(), result.totalCreated(), result.totalUpdated());
    }
}
