package ru.opdraft.api.audit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import ru.opdraft.api.entity.AuditEvent;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class LoggingSiemExporterTest {

    @Test
    void loggingExporterWritesAuditFieldsToLog() {
        ObjectMapper objectMapper = new ObjectMapper();
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingSiemExporter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            AuditEvent event = new AuditEvent(
                    "BLANK_APPROVED",
                    "BLANK",
                    42L,
                    "dispatcher",
                    objectMapper.createObjectNode().put("status", "ON_APPROVAL"),
                    objectMapper.createObjectNode().put("status", "APPROVED"),
                    Instant.parse("2026-12-28T12:00:00Z"));

            new LoggingSiemExporter().export(event);

            assertThat(appender.list).hasSize(1);
            assertThat(appender.list.get(0).getFormattedMessage())
                    .contains("action=BLANK_APPROVED")
                    .contains("entityType=BLANK")
                    .contains("entityId=42")
                    .contains("actor=dispatcher")
                    .contains("timestamp=2026-12-28T12:00:00Z")
                    .contains("before={\"status\":\"ON_APPROVAL\"}")
                    .contains("after={\"status\":\"APPROVED\"}");
        } finally {
            logger.detachAppender(appender);
        }
    }
}
