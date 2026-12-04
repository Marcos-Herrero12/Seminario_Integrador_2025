package com.seminario.pasantias;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.pasantias.dto.request.PostulacionRequestDTO;
import com.seminario.pasantias.entity.EstadoPasantia;
import com.seminario.pasantias.entity.EstadoPostulacion;
import com.seminario.pasantias.persistence.NotificacionMapper;
import com.seminario.pasantias.persistence.PasantiaMapper;
import com.seminario.pasantias.service.NotificacionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql(
        scripts = "classpath:sql/schema.sql",
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD,
        config = @SqlConfig(transactionMode = SqlConfig.TransactionMode.ISOLATED)
)
class PasantiasLifecycleAndNotificacionIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasantiaMapper pasantiaMapper;

    @Autowired
    private NotificacionService notificacionService;

    @Autowired
    private NotificacionMapper notificacionMapper;

    @Test
    void pasantias_publicListingAndDetail_shouldWorkWithoutAuth() throws Exception {
        mockMvc.perform(get("/pasantias/publicadas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/pasantias/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idPasantia").value(1));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void pasantias_adminApproveAndFinalizeLifecycle() throws Exception {
        // Seed id=3 is PENDIENTE_DE_APROBACION
        mockMvc.perform(put("/pasantias/3/aprobar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0))
                .andExpect(jsonPath("$.data.estado").value("PUBLICADA"));

        assertThat(pasantiaMapper.findById(3).orElseThrow().getEstado()).isEqualTo(EstadoPasantia.PUBLICADA);

        // Now finalize it
        mockMvc.perform(put("/pasantias/3/finalizar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0))
                .andExpect(jsonPath("$.data.estado").value("FINALIZADA"));

        assertThat(pasantiaMapper.findById(3).orElseThrow().getEstado()).isEqualTo(EstadoPasantia.FINALIZADA);
    }

    @Test
    @WithMockUser(username = "biofarma_user", roles = "EMPRESA")
    void pasantias_companyCannotApproveOrFinalize_andCanViewOwnInternships() throws Exception {
        mockMvc.perform(put("/pasantias/3/aprobar"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/pasantias/1/finalizar"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/pasantias/misPasantias"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0))
                .andExpect(jsonPath("$.data").isArray());

        // biofarma_user (empresaId=1) can see own pasantia=1 postulaciones, NOT pasantia=2 (empresaId=3)
        mockMvc.perform(get("/postulaciones/pasantia/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0));

        mockMvc.perform(get("/postulaciones/pasantia/2"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value(-1));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void postulaciones_studentQueriesAndPendingInternshipGuard() throws Exception {
        // Student can view own postulaciones
        mockMvc.perform(get("/postulaciones/misPostulaciones"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0))
                .andExpect(jsonPath("$.data").isArray());

        // Student can view postulacion detail (seed id=1 belongs to estudiante1)
        mockMvc.perform(get("/postulaciones/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value(0));

        // Cannot apply to pasantia id=3 which is PENDIENTE_DE_APROBACION
        PostulacionRequestDTO req = new PostulacionRequestDTO();
        req.setFechaPostulacion(LocalDate.now());
        req.setEstado(EstadoPostulacion.PENDIENTE_APROBACION);
        req.setIdPasantia(3);
        req.setIdEstudiante(1);

        mockMvc.perform(post("/postulaciones/registrarPostulacion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value(-1));
    }

    @Test
    void notificaciones_createCountAndMarkReadLifecycle() throws Exception {
        notificacionService.crearNotificacion(2, "Notificación de prueba 1");
        notificacionService.crearNotificacion(2, "Notificación de prueba 2");

        mockMvc.perform(get("/notificaciones/no-leidas/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(2));

        mockMvc.perform(get("/notificaciones/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        Integer firstId = notificacionMapper.findByUsuarioId(2).get(0).getIdNotificacion();
        mockMvc.perform(put("/notificaciones/marcar-leida/" + firstId))
                .andExpect(status().isOk());

        mockMvc.perform(get("/notificaciones/no-leidas/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(1));

        mockMvc.perform(put("/notificaciones/marcar-todas-leidas/2"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/notificaciones/no-leidas/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").value(0));
    }
}
