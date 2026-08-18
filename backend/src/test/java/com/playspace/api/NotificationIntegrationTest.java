package com.playspace.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.playspace.api.notification.NotificationRepository;
import com.playspace.api.notification.NotificationService;
import com.playspace.api.user.UserRepository;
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
class NotificationIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired NotificationService notificationService;
    @Autowired NotificationRepository notificationRepository;
    @Autowired UserRepository userRepository;

    @Test
    @WithUserDetails("cliente@playspace.com")
    void listAndSingleUpdateUseSafeResponseWithoutUserEntity() throws Exception {
        var client = userRepository.findByEmail("cliente@playspace.com").orElseThrow();
        var notification = notificationService.create(
                client,
                "Lembrete da reserva",
                "Sua reserva começa em duas horas.",
                "RESERVA"
        );

        mvc.perform(get("/api/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists())
                .andExpect(jsonPath("$[0].title").exists())
                .andExpect(jsonPath("$[0].message").exists())
                .andExpect(jsonPath("$[0].type").exists())
                .andExpect(jsonPath("$[0].read").exists())
                .andExpect(jsonPath("$[0].createdAt").exists())
                .andExpect(jsonPath("$[0].user").doesNotExist());

        mvc.perform(put("/api/notifications/{id}/read", notification.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(notification.getId()))
                .andExpect(jsonPath("$.read").value(true))
                .andExpect(jsonPath("$.user").doesNotExist());
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void markAllReadUsesBulkUpdateOnlyForAuthenticatedUser() throws Exception {
        var clientId = userRepository.findByEmail("cliente@playspace.com").orElseThrow().getId();
        var otherId = userRepository.findByEmail("lucas@playspace.com").orElseThrow().getId();

        notificationService.markAllRead(clientId);
        notificationService.markAllRead(otherId);

        var client = userRepository.findById(clientId).orElseThrow();
        var other = userRepository.findById(otherId).orElseThrow();
        notificationService.create(client, "Aviso 1", "Primeiro aviso.", "INFO");
        notificationService.create(client, "Aviso 2", "Segundo aviso.", "INFO");
        notificationService.create(other, "Aviso de outro usuário", "Não deve ser alterado.", "INFO");

        mvc.perform(put("/api/notifications/read-all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedCount").value(2));

        org.assertj.core.api.Assertions.assertThat(
                notificationRepository.countByUserIdAndReadFalse(clientId)
        ).isZero();
        org.assertj.core.api.Assertions.assertThat(
                notificationRepository.countByUserIdAndReadFalse(otherId)
        ).isEqualTo(1);
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void clearRemovesOnlyAuthenticatedUsersNotifications() throws Exception {
        var clientId = userRepository.findByEmail("cliente@playspace.com").orElseThrow().getId();
        var otherId = userRepository.findByEmail("lucas@playspace.com").orElseThrow().getId();
        var otherBefore = notificationRepository.findByUserIdOrderByCreatedAtDesc(otherId).size();

        mvc.perform(delete("/api/notifications"))
                .andExpect(status().isOk());

        org.assertj.core.api.Assertions.assertThat(
                notificationRepository.findByUserIdOrderByCreatedAtDesc(clientId)
        ).isEmpty();
        org.assertj.core.api.Assertions.assertThat(
                notificationRepository.findByUserIdOrderByCreatedAtDesc(otherId)
        ).hasSize(otherBefore);
    }
}
