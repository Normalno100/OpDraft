package ru.opdraft.api.verifier;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.opdraft.api.entity.BlockingRuleEntity;
import ru.opdraft.api.repository.BlockingRuleRepository;
import ru.opdraft.core.verifier.BlockingRule;

import java.util.ArrayList;
import java.util.List;

/**
 * Загрузчик активных правил блокировки из таблицы {@code blocking_rules}
 * в неизменяемые правила ядра для передачи в {@code SwitchingVerifier.verify(...)}.
 */
@Service
@Transactional(readOnly = true)
public class BlockingRuleLoader {

    public static final String CACHE = "blockingRules";

    private final BlockingRuleRepository repository;
    private final BlockingRuleJsonParser parser;

    public BlockingRuleLoader(BlockingRuleRepository repository, BlockingRuleJsonParser parser) {
        this.repository = repository;
        this.parser = parser;
    }

    @Cacheable(cacheNames = CACHE, key = "'active'")
    public List<BlockingRule> loadActiveRules() {
        List<BlockingRuleEntity> entities = repository.findByEnabledTrueOrderByCodeAsc();
        List<BlockingRule> result = new ArrayList<>(entities.size());
        for (BlockingRuleEntity entity : entities) {
            try {
                result.add(parser.parse(
                        entity.getCode(),
                        entity.getDescription(),
                        entity.getPredicateJson(),
                        entity.getSeverity(),
                        entity.getNormativeRef()));
            } catch (RuntimeException e) {
                throw new IllegalStateException(
                        "Некорректное правило блокировки '" + entity.getCode() + "': " + e.getMessage(), e);
            }
        }
        return List.copyOf(result);
    }

    /** Инвалидирует кэш правил после изменения таблицы blocking_rules. */
    @CacheEvict(cacheNames = CACHE, allEntries = true)
    public void invalidate() {
        // аннотация выполняет инвалидацию
    }
}
