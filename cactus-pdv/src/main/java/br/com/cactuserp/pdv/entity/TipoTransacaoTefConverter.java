package br.com.cactuserp.pdv.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter
public class TipoTransacaoTefConverter implements AttributeConverter<TipoTransacaoTef, String> {
    @Override
    public String convertToDatabaseColumn(TipoTransacaoTef attribute) {
        return attribute == null ? null : attribute.codigo();
    }

    @Override
    public TipoTransacaoTef convertToEntityAttribute(String dbData) {
        return dbData == null ? null : TipoTransacaoTef.deCodigo(dbData);
    }
}
