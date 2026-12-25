package ru.opdraft.core.verifier;

/**
 * Режим применения правила:
 * {@link #FORBID} — операция запрещена, если условие истинно;
 * {@link #REQUIRE} — операция требует выполнения предусловия.
 */
public enum BlockingRuleMode {
    FORBID,
    REQUIRE
}
