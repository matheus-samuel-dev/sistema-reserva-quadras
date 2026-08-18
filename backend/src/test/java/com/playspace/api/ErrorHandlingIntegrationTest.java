package com.playspace.api;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.playspace.api.common.CorrelationIdFilter;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ErrorHandlingIntegrationTest {
    @Autowired MockMvc mvc;

    @Test
    void validationErrorsAreLocalizedAndHaveCorrelationId() throws Exception {
        var correlationId = "portfolio-validation-001";

        mvc.perform(post("/api/auth/login")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"   ","password":"Cliente@123"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.error").value("Validação"))
                .andExpect(jsonPath("$.details", hasItem("email: é obrigatório.")));
    }

    @Test
    void securityErrorsReuseTheRequestCorrelationId() throws Exception {
        var correlationId = "portfolio-security-001";

        mvc.perform(get("/api/reservations/availability")
                        .header(CorrelationIdFilter.HEADER_NAME, correlationId)
                        .param("start", LocalDate.now().toString())
                        .param("end", LocalDate.now().plusDays(1).toString()))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(CorrelationIdFilter.HEADER_NAME, correlationId))
                .andExpect(jsonPath("$.correlationId").value(correlationId))
                .andExpect(jsonPath("$.error").value("Não autenticado"));
    }

    @Test
    void malformedPayloadAndUnsupportedMediaTypeHaveSafePortugueseMessages() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists(CorrelationIdFilter.HEADER_NAME))
                .andExpect(jsonPath("$.correlationId").isNotEmpty())
                .andExpect(jsonPath("$.error").value("Requisição inválida"))
                .andExpect(jsonPath("$.details[0]")
                        .value("O corpo da requisição está ausente ou malformado."));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("email=cliente@playspace.com"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error").value("Formato não suportado"))
                .andExpect(jsonPath("$.details[0]")
                        .value("Envie os dados em um formato aceito por este recurso."));
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void missingAndInvalidParametersReturnBadRequestInsteadOfInternalError() throws Exception {
        mvc.perform(get("/api/reservations/availability"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Parâmetro obrigatório"))
                .andExpect(jsonPath("$.details[0]")
                        .value("O parâmetro 'start' não foi informado."));

        mvc.perform(get("/api/reservations/availability")
                        .param("start", "data-invalida")
                        .param("end", LocalDate.now().plusDays(1).toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Parâmetro inválido"))
                .andExpect(jsonPath("$.details[0]")
                        .value("O parâmetro 'start' possui um valor inválido."));
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void unknownRoutesAndMethodsHaveAccurateHttpStatuses() throws Exception {
        mvc.perform(get("/api/rota-que-nao-existe"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Rota não encontrada"))
                .andExpect(jsonPath("$.details[0]")
                        .value("O endereço solicitado não existe."));

        mvc.perform(post("/api/status"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error").value("Método não permitido"))
                .andExpect(jsonPath("$.details[0]")
                        .value("O método POST não é permitido para este recurso."));
    }

    @Test
    @WithUserDetails("admin@playspace.com")
    void springPagesUseStableDtoSerialization() throws Exception {
        mvc.perform(get("/api/users/search").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page.size").value(2))
                .andExpect(jsonPath("$.page.totalElements").isNumber())
                .andExpect(jsonPath("$.totalElements").doesNotExist());
    }
}
