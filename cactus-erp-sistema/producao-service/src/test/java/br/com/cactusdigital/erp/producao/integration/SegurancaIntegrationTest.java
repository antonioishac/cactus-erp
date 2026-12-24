package br.com.cactusdigital.erp.producao.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

class SegurancaIntegrationTest extends BaseIntegrationTest {

    @Test
    void apiExigeToken() throws Exception {
        mvc.perform(get("/api/v1/fichas")).andExpect(status().isUnauthorized());
    }
}
