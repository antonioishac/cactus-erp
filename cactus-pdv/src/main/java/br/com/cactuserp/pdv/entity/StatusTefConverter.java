package br.com.cactuserp.pdv.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class StatusTefConverter implements AttributeConverter<StatusTef, String> {
    @Override
    public String convertToDatabaseColumn(StatusTef attribute) {
        return attribute == null ? null : attribute.codigo();
    }

    @Override
    public StatusTef convertToEntityAttribute(String dbData) {
        return dbData == null ? null : StatusTef.deCodigo(dbData);
    }
}
