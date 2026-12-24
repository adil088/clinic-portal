package com.medconnect.notification.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TemplateRenderTest {
    @Test
    void fillsParametersWithoutExpandingTheirContent() {
        assertThat(NotificationDispatcher.render("Hello {1}, see Dr. {2}.", List.of("{2} $1", "Rao")))
                .isEqualTo("Hello {2} $1, see Dr. Rao.");
    }
}
