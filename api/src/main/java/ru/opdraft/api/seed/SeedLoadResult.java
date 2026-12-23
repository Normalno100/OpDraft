package ru.opdraft.api.seed;

/** Итог загрузки сида: идентификатор подстанции и счётчики созданных/обновлённых записей. */
public record SeedLoadResult(
        Long substationId,
        int substationsCreated,
        int substationsUpdated,
        int baysCreated,
        int baysUpdated,
        int devicesCreated,
        int devicesUpdated,
        int aliasesCreated,
        int aliasesUpdated,
        int groundingsCreated,
        int groundingsUpdated) {

    public int totalCreated() {
        return substationsCreated + baysCreated + devicesCreated + aliasesCreated + groundingsCreated;
    }

    public int totalUpdated() {
        return substationsUpdated + baysUpdated + devicesUpdated + aliasesUpdated + groundingsUpdated;
    }
}
