package com.seminario.pasantias;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.pasantias.dto.EliminarUsuarioRequest;
import com.seminario.pasantias.dto.RegisterRequest;
import com.seminario.pasantias.dto.RolRequest;
import com.seminario.pasantias.dto.UpdateUsuarioRequest;
import com.seminario.pasantias.entity.Rol;
import com.seminario.pasantias.persistence.RolMapper;
import com.seminario.pasantias.persistence.UsuarioMapper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
class UsuarioAndRolIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioMapper usuarioMapper;

    @Autowired
    private RolMapper rolMapper;

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void usuarios_fullCrudLifecycleAsAdmin() throws Exception {
        // 1. Register user
        RegisterRequest createReq = new RegisterRequest("nuevo_user", "nuevo@test.com", "Pass1234", "ESTUDIANTE");
        mockMvc.perform(post("/usuarios/registrarUsuario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(usuarioMapper.findByUsername("nuevo_user")).isPresent();

        // 2. Query all & specific user
        mockMvc.perform(get("/usuarios/consultarUsuario"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/usuarios/consultarUsuario").param("nombre", "nuevo_user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("nuevo_user"));

        // 3. Update user
        UpdateUsuarioRequest updateReq = new UpdateUsuarioRequest();
        updateReq.setIdUsuario("nuevo_user");
        updateReq.setEmail("nuevo_actualizado@test.com");
        updateReq.setPassword("NewPass123");
        mockMvc.perform(post("/usuarios/actualizarUsuario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(usuarioMapper.findByUsername("nuevo_user").orElseThrow().getEmail())
                .isEqualTo("nuevo_actualizado@test.com");

        // 4. Deactivate user
        UpdateUsuarioRequest deactivateReq = new UpdateUsuarioRequest();
        deactivateReq.setIdUsuario("nuevo_user");
        mockMvc.perform(post("/usuarios/desactivarUsuario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deactivateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(usuarioMapper.findByUsername("nuevo_user").orElseThrow().getActivo()).isFalse();

        // 5. Delete user
        EliminarUsuarioRequest deleteReq = new EliminarUsuarioRequest("nuevo_user");
        mockMvc.perform(post("/usuarios/eliminarUsuario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deleteReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(usuarioMapper.findByUsername("nuevo_user")).isEmpty();
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void usuarios_weakPassword_shouldReturnErrorCode() throws Exception {
        RegisterRequest weak = new RegisterRequest("weak_user", "weak@test.com", "abc", "ESTUDIANTE");
        mockMvc.perform(post("/usuarios/registrarUsuario")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(weak)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(-1));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void usuariosAndRoles_nonAdmin_shouldBeForbidden() throws Exception {
        mockMvc.perform(get("/usuarios/consultarUsuario"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/roles"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void roles_fullCrudLifecycleAsAdmin() throws Exception {
        // 1. Create role
        RolRequest createReq = new RolRequest();
        createReq.setNombre("AUDITOR");
        createReq.setDescripcion("Rol auditor");

        mockMvc.perform(post("/roles/registrarRol")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Rol created = rolMapper.findByNombre("AUDITOR").orElseThrow();

        // 2. Query roles
        mockMvc.perform(get("/roles/consultarRol").param("nombre", "AUDITOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("AUDITOR"));

        mockMvc.perform(get("/roles/" + created.getIdRol()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("AUDITOR"));

        // 3. Update role
        RolRequest updateReq = new RolRequest();
        updateReq.setId(created.getIdRol());
        updateReq.setNombre("AUDITOR_SENIOR");
        updateReq.setDescripcion("Actualizado");

        mockMvc.perform(post("/roles/modificarRol")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(rolMapper.findById(created.getIdRol()).orElseThrow().getNombre())
                .isEqualTo("AUDITOR_SENIOR");

        // 4. Delete role
        RolRequest deleteReq = new RolRequest();
        deleteReq.setNombre("AUDITOR_SENIOR");
        mockMvc.perform(post("/roles/eliminarRol")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deleteReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(rolMapper.findByNombre("AUDITOR_SENIOR").orElseThrow().getActivo()).isFalse();
    }
}
