package com.auralife.api.config;

import com.auralife.api.time.IndiaTime;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

@Configuration
public class IndiaTimeJacksonConfiguration {
    @Bean
    JacksonModule indiaTimeJacksonModule() {
        return new SimpleModule("india-time")
            .addSerializer(Instant.class, new ValueSerializer<>() {
                @Override
                public void serialize(Instant value, JsonGenerator generator, SerializationContext context)
                    throws JacksonException {
                    generator.writeString(IndiaTime.atOffset(value).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
                }
            })
            .addSerializer(OffsetDateTime.class, new ValueSerializer<>() {
                @Override
                public void serialize(OffsetDateTime value, JsonGenerator generator, SerializationContext context)
                    throws JacksonException {
                    generator.writeString(
                        IndiaTime.normalize(value).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    );
                }
            });
    }
}
