package ru.opdraft.core.model;

/** Стандартный класс напряжения, кВ. */
public enum VoltageClass {
    KV_0_4(0.4),
    KV_6(6.0),
    KV_10(10.0),
    KV_20(20.0),
    KV_35(35.0),
    KV_110(110.0),
    KV_220(220.0),
    KV_330(330.0),
    KV_500(500.0),
    KV_750(750.0);

    private static final double EPSILON = 1e-6;

    private final double nominalKv;

    VoltageClass(double nominalKv) {
        this.nominalKv = nominalKv;
    }

    public double nominalKv() {
        return nominalKv;
    }

    /** Нормативное значение класса напряжения по числовому значению в кВ. */
    public static VoltageClass fromKv(double kv) {
        if (!Double.isFinite(kv) || kv <= 0) {
            throw new IllegalArgumentException("Некорректное значение напряжения: " + kv + " кВ");
        }
        for (VoltageClass value : values()) {
            if (Math.abs(value.nominalKv - kv) <= EPSILON) {
                return value;
            }
        }
        throw new IllegalArgumentException("Неизвестный класс напряжения: " + kv + " кВ");
    }
}
