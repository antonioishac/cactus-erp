package br.com.cactusdigital.erp.loja.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Converter
public class BairrosConverter implements AttributeConverter<List<BairroEntrega>, String> {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public String convertToDatabaseColumn(List<BairroEntrega> lista) {
        return lista == null || lista.isEmpty() ? null : JSON.writeValueAsString(lista);
    }

    @Override
    public List<BairroEntrega> convertToEntityAttribute(String json) {
        return json == null ? new ArrayList<>() : JSON.readValue(json, new TypeReference<List<BairroEntrega>>() {});
    }
}
