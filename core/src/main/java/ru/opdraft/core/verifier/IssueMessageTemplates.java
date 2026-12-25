package ru.opdraft.core.verifier;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Шаблоны человекочитаемых сообщений замечаний верификатора.
 *
 * <p>В каждом шаблоне обязательно подставляются номер операции ({@code {operation}}),
 * имя аппарата ({@code {device}}) и нормативная ссылка ({@code {normativeRef}}).
 * Текст сообщения объясняет оператору, что именно исправить в бланке.
 */
final class IssueMessageTemplates {

    static final String UNKNOWN_DEVICE =
            "Операция {operation} ссылается на неизвестный аппарат «{device}» "
                    + "(идентификатор {deviceId}). Что исправить: выберите существующий аппарат "
                    + "модели сети или исправьте идентификатор аппарата в операции. "
                    + "Норматив: {normativeRef}.";

    static final String ENERGIZED_GROUNDING =
            "Операция {operation} на аппарате «{device}»: наложение заземления «{grounding}» "
                    + "под напряжением запрещено. Что исправить: отключите и обесточьте аппарат, "
                    + "убедитесь в отсутствии напряжения и только затем наложите заземление. "
                    + "Норматив: {normativeRef}.";

    static final String LOAD_BREAK =
            "Операция {operation} на аппарате «{device}» ({deviceType}): отключение под нагрузкой "
                    + "запрещено, так как разъединяющий аппарат не предназначен для разрыва тока нагрузки. "
                    + "Что исправить: сначала отключите выключатель и убедитесь, что аппарат обесточен, "
                    + "затем отключите разъединяющий аппарат. Норматив: {normativeRef}.";

    static final String ORPHAN_GROUNDING_UNKNOWN =
            "Операция {operation} на аппарате «{device}»: заземление «{grounding}» отсутствует "
                    + "в модели сети. Что исправить: выберите заземление, закреплённое за аппаратом "
                    + "«{device}», или исправьте идентификатор заземления в операции. "
                    + "Норматив: {normativeRef}.";

    static final String ORPHAN_GROUNDING_FOREIGN =
            "Операция {operation} на аппарате «{device}»: заземление «{grounding}» закреплено "
                    + "за аппаратом «{groundingOwner}» и не может использоваться для аппарата «{device}». "
                    + "Что исправить: выберите заземление, закреплённое за аппаратом «{device}», "
                    + "или исправьте привязку заземления в операции. Норматив: {normativeRef}.";

    static final String ORDER_CONTROL_PLACE =
            "Операция {operation} на аппарате «{device}»: место управления «{controlPlace}» недоступно "
                    + "(допустимые места управления: {allowedControlPlaces}). Что исправить: выберите "
                    + "допустимое место управления для аппарата «{device}» или измените схему управления "
                    + "аппарата. Норматив: {normativeRef}.";

    static final String ORDER_NOT_SWITCHING =
            "Операция {operation} на аппарате «{device}»: аппарат типа «{deviceType}» не имеет "
                    + "коммутационного положения. Что исправить: удалите коммутационную операцию "
                    + "для этого аппарата или выберите коммутационный аппарат. Норматив: {normativeRef}.";

    static final String ORDER_ALREADY_CLOSED =
            "Операция {operation} на аппарате «{device}»: аппарат уже включён. Что исправить: "
                    + "удалите повторную операцию включения или проверьте фактическое положение "
                    + "аппарата «{device}» в модели сети. Норматив: {normativeRef}.";

    static final String ORDER_ALREADY_OPEN =
            "Операция {operation} на аппарате «{device}»: аппарат уже отключён. Что исправить: "
                    + "удалите повторную операцию отключения или проверьте фактическое положение "
                    + "аппарата «{device}» в модели сети. Норматив: {normativeRef}.";

    static final String ORDER_CONNECT_GROUNDED =
            "Операция {operation} на аппарате «{device}»: включение аппарата с наложенным "
                    + "заземлением запрещено. Что исправить: сначала снимите заземление с аппарата "
                    + "«{device}», затем выполните включение. Норматив: {normativeRef}.";

    static final String ORDER_GROUND_ALREADY_APPLIED =
            "Операция {operation} на аппарате «{device}»: заземление «{grounding}» уже наложено. "
                    + "Что исправить: удалите повторную операцию наложения заземления или укажите "
                    + "другое заземление. Норматив: {normativeRef}.";

    static final String ORDER_GROUND_NOT_APPLIED =
            "Операция {operation} на аппарате «{device}»: заземление «{grounding}» ещё не наложено. "
                    + "Что исправить: удалите операцию снятия заземления или сначала наложите "
                    + "заземление на аппарат «{device}». Норматив: {normativeRef}.";

    static final String ORDER_UNGROUND_ENERGIZED =
            "Операция {operation} на аппарате «{device}»: снятие заземления «{grounding}» "
                    + "с аппарата под напряжением запрещено. Что исправить: сначала снимите напряжение "
                    + "с аппарата «{device}», затем снимите заземление. Норматив: {normativeRef}.";

    static final String BLOCKING_RULE_VIOLATION =
            "Операция {operation} на аппарате «{device}» нарушает правило блокировки "
                    + "{ruleId}: {ruleDescription}. Что исправить: измените или удалите операцию так, "
                    + "чтобы условие правила {ruleId} не нарушалось. Норматив: {normativeRef}.";

    static final String MISSED_PREREQUISITE =
            "Операция {operation} на аппарате «{device}» не содержит обязательной предпосылки "
                    + "{ruleId}: {ruleDescription}. Что исправить: добавьте перед этой операцией "
                    + "требуемое действие для аппарата «{device}» или измените порядок операций. "
                    + "Норматив: {normativeRef}.";

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-zA-Z][a-zA-Z0-9]*)}");

    private IssueMessageTemplates() {
    }

    static String render(String template, Map<String, String> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder result = new StringBuilder(template.length() + 64);
        while (matcher.find()) {
            String key = matcher.group(1);
            String value = values.get(key);
            if (value == null || value.isBlank()) {
                throw new IllegalArgumentException(
                        "Не задано значение параметра шаблона сообщения: " + key);
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
