package com.playspace.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ChampionshipFilteringIntegrationTest {
    @Autowired MockMvc mvc;

    @Test
    @WithUserDetails("cliente@playspace.com")
    void combinesTypedOptionalFiltersWithoutNullParametersInTheGeneratedQuery() throws Exception {
        mvc.perform(get("/api/championships")
                        .param("modality", "BEACH_TENNIS")
                        .param("status", "INSCRICOES_ABERTAS")
                        .param("city", "Paulo")
                        .param("fromDate", LocalDate.now().toString())
                        .param("page", "0")
                        .param("size", "12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", Matchers.hasSize(Matchers.greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.content[0].name").value("Open PlaySpace Beach 2026"))
                .andExpect(jsonPath("$.content[0].modality").value("BEACH_TENNIS"))
                .andExpect(jsonPath("$.content[0].status").value("INSCRICOES_ABERTAS"))
                .andExpect(jsonPath("$.content[0].city").value("São Paulo"));
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void alsoSupportsAnEntirelyUnfilteredPage() throws Exception {
        mvc.perform(get("/api/championships").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", Matchers.hasSize(Matchers.greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.page.size").value(2));
    }
}
