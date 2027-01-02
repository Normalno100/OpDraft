package ru.opdraft.core.normalizer;

import ru.opdraft.core.model.Device;
import ru.opdraft.core.model.Grounding;
import ru.opdraft.core.model.NetworkModel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Детерминированный нормализатор наименований сущностей модели сети.
 *
 * <p>Порядок поиска по ТЗ §5: точное совпадение → нормализованное совпадение
 * (trim, нижний регистр, ё→е, схлопывание пробелов) → fuzzy (Левенштейн и
 * триграммы). Неоднозначный результат возвращается как
 * {@link ResolutionStatus#AMBIGUOUS} и не угадывается. Класс не обращается к
 * БД, сети, времени или LLM: все справочники приходят в {@link NetworkModel}.
 */
public final class NameNormalizer {

    /** Минимальная схожесть fuzzy-совпадения (0..1). */
    public static final double FUZZY_THRESHOLD = 0.70;

    private static final double TIE_EPSILON = 0.02;
    private static final Pattern DIGITS = Pattern.compile("\\d+");

    private NameNormalizer() {
    }

    /** Нормализует наименование: trim, нижний регистр, ё→е, схлопывание пробелов. */
    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        return value.trim()
                .toLowerCase(Locale.ROOT)
                .replace('ё', 'е')
                .replaceAll("\\s+", " ");
    }

    /** Разрешает аппарат по наименованию, идентификатору или синониму. */
    public static EntityResolution<Device> resolveDevice(String raw, NetworkModel network) {
        if (network == null) {
            throw new IllegalArgumentException("network не может быть null");
        }
        String rawTrim = raw == null ? "" : raw.trim();
        if (rawTrim.isEmpty()) {
            return EntityResolution.notFound();
        }
        List<Device> devices = network.devices().stream()
                .sorted(Comparator.comparing(Device::id))
                .toList();

        List<Device> exact = new ArrayList<>();
        for (Device device : devices) {
            if (exactDeviceMatch(rawTrim, device)) {
                exact.add(device);
            }
        }
        if (exact.size() == 1) {
            return EntityResolution.resolved(exact.get(0), "exact");
        }
        if (exact.size() > 1) {
            return EntityResolution.ambiguous(deviceLabels(exact), "exact");
        }

        String normalized = normalize(rawTrim);
        List<Device> normalizedMatches = new ArrayList<>();
        for (Device device : devices) {
            if (normalizedKeys(device).contains(normalized)) {
                normalizedMatches.add(device);
            }
        }
        if (normalizedMatches.size() == 1) {
            return EntityResolution.resolved(normalizedMatches.get(0), "normalized");
        }
        if (normalizedMatches.size() > 1) {
            return EntityResolution.ambiguous(deviceLabels(normalizedMatches), "normalized");
        }

        return fuzzyDevice(normalized, devices);
    }

    /** Разрешает заземление целевого аппарата по идентификатору или наименованию. */
    public static EntityResolution<Grounding> resolveGrounding(String raw,
                                                               String targetDeviceId,
                                                               NetworkModel network) {
        if (network == null) {
            throw new IllegalArgumentException("network не может быть null");
        }
        String rawTrim = raw == null ? "" : raw.trim();
        if (rawTrim.isEmpty()) {
            return EntityResolution.notFound();
        }
        List<Grounding> groundings = network.groundingsOfDevice(targetDeviceId).stream()
                .sorted(Comparator.comparing(Grounding::id))
                .toList();

        List<Grounding> exact = new ArrayList<>();
        for (Grounding grounding : groundings) {
            if (rawTrim.equals(grounding.id()) || rawTrim.equals(grounding.name())) {
                exact.add(grounding);
            }
        }
        if (exact.size() == 1) {
            return EntityResolution.resolved(exact.get(0), "exact");
        }
        if (exact.size() > 1) {
            return EntityResolution.ambiguous(groundingLabels(exact), "exact");
        }

        String normalized = normalize(rawTrim);
        List<Grounding> normalizedMatches = new ArrayList<>();
        for (Grounding grounding : groundings) {
            if (normalizedKeys(grounding).contains(normalized)) {
                normalizedMatches.add(grounding);
            }
        }
        if (normalizedMatches.size() == 1) {
            return EntityResolution.resolved(normalizedMatches.get(0), "normalized");
        }
        if (normalizedMatches.size() > 1) {
            return EntityResolution.ambiguous(groundingLabels(normalizedMatches), "normalized");
        }

        return fuzzyGrounding(normalized, groundings);
    }

    private static EntityResolution<Device> fuzzyDevice(String normalizedInput, List<Device> devices) {
        List<Scored<Device>> scored = new ArrayList<>();
        for (Device device : devices) {
            double best = 0;
            for (String key : normalizedKeys(device)) {
                if (!digitsCompatible(normalizedInput, key)) {
                    continue;
                }
                best = Math.max(best, similarity(normalizedInput, key));
            }
            if (best >= FUZZY_THRESHOLD) {
                scored.add(new Scored<>(device, best));
            }
        }
        return finishFuzzy(scored, NameNormalizer::deviceLabels);
    }

    private static EntityResolution<Grounding> fuzzyGrounding(String normalizedInput,
                                                              List<Grounding> groundings) {
        List<Scored<Grounding>> scored = new ArrayList<>();
        for (Grounding grounding : groundings) {
            double best = 0;
            for (String key : normalizedKeys(grounding)) {
                if (!digitsCompatible(normalizedInput, key)) {
                    continue;
                }
                best = Math.max(best, similarity(normalizedInput, key));
            }
            if (best >= FUZZY_THRESHOLD) {
                scored.add(new Scored<>(grounding, best));
            }
        }
        return finishFuzzy(scored, NameNormalizer::groundingLabels);
    }

    private static <T> EntityResolution<T> finishFuzzy(List<Scored<T>> scored,
                                                       java.util.function.Function<List<T>, List<String>> labels) {
        if (scored.isEmpty()) {
            return EntityResolution.notFound();
        }
        double bestScore = scored.stream().mapToDouble(s -> s.score()).max().orElse(0);
        List<T> best = scored.stream()
                .filter(s -> s.score() >= bestScore - TIE_EPSILON)
                .map(s -> s.value())
                .toList();
        if (best.size() == 1) {
            return EntityResolution.resolved(best.get(0), "fuzzy");
        }
        return EntityResolution.ambiguous(labels.apply(best), "fuzzy");
    }

    private static boolean exactDeviceMatch(String rawTrim, Device device) {
        return rawTrim.equals(device.id())
                || rawTrim.equals(device.name())
                || device.aliases().contains(rawTrim);
    }

    private static Set<String> normalizedKeys(Device device) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(normalize(device.id()));
        keys.add(normalize(device.name()));
        for (String alias : device.aliases()) {
            keys.add(normalize(alias));
        }
        return keys;
    }

    private static Set<String> normalizedKeys(Grounding grounding) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(normalize(grounding.id()));
        keys.add(normalize(grounding.name()));
        return keys;
    }

    private static List<String> deviceLabels(List<Device> devices) {
        return devices.stream()
                .sorted(Comparator.comparing(Device::id))
                .map(d -> d.id() + " (" + d.name() + ")")
                .toList();
    }

    private static List<String> groundingLabels(List<Grounding> groundings) {
        return groundings.stream()
                .sorted(Comparator.comparing(Grounding::id))
                .map(g -> g.id() + " (" + g.name() + ")")
                .toList();
    }

    private static boolean digitsCompatible(String left, String right) {
        List<String> leftDigits = digits(left);
        List<String> rightDigits = digits(right);
        if (leftDigits.isEmpty() && rightDigits.isEmpty()) {
            return true;
        }
        return leftDigits.equals(rightDigits);
    }

    private static List<String> digits(String value) {
        List<String> result = new ArrayList<>();
        Matcher matcher = DIGITS.matcher(value);
        while (matcher.find()) {
            result.add(matcher.group());
        }
        return result;
    }

    static double similarity(String left, String right) {
        if (left.equals(right)) {
            return 1.0;
        }
        int maxLength = Math.max(left.length(), right.length());
        if (maxLength == 0) {
            return 1.0;
        }
        double levenshtein = 1.0 - (double) levenshtein(left, right) / maxLength;
        double trigram = trigramDice(left, right);
        return Math.max(levenshtein, trigram);
    }

    private static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int j = 0; j <= right.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= left.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= right.length(); j++) {
                int cost = left.charAt(i - 1) == right.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(
                        Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }

    private static double trigramDice(String left, String right) {
        if (left.length() < 3 || right.length() < 3) {
            return 0.0;
        }
        List<String> leftTrigrams = trigrams(left);
        List<String> rightTrigrams = trigrams(right);
        int intersection = 0;
        List<String> remaining = new ArrayList<>(rightTrigrams);
        for (String trigram : leftTrigrams) {
            if (remaining.remove(trigram)) {
                intersection++;
            }
        }
        return (2.0 * intersection) / (leftTrigrams.size() + rightTrigrams.size());
    }

    private static List<String> trigrams(String value) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i + 3 <= value.length(); i++) {
            result.add(value.substring(i, i + 3));
        }
        return result;
    }

    private record Scored<T>(T value, double score) {
    }
}
