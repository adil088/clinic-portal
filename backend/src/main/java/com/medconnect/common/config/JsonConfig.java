package com.medconnect.common.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

@Configuration
public class JsonConfig {
    /** PostgreSQL cannot store the character with code zero, and nobody types it. */
    @Bean
    SimpleModule noZeroCharacters() {
        return new SimpleModule("noZeroCharacters").addDeserializer(String.class, new StringDeserializer() {
            @Override
            public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
                String text = super.deserialize(p, ctxt);
                if (text != null && text.indexOf('\0') >= 0) ctxt.reportInputMismatch(String.class, "Zero character in text");
                return text;
            }
        });
    }
}
