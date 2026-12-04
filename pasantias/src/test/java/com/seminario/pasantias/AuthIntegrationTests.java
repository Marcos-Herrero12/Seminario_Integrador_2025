package com.seminario.pasantias;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.pasantias.dto.EstudianteRegisterRequest;
import com.seminario.pasantias.dto.LoginRequest;
import com.seminario.pasantias.entity.Usuario;
import com.seminario.pasantias.persistence.EmailVerificationTokenMapper;
import com.seminario.pasantias.persistence.UsuarioMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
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
class AuthIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UsuarioMapper usuarioMapper;

    @Autowired
    private EmailVerificationTokenMapper tokenMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private JavaMailSender javaMailSender;

    @Test
    void login_validCredentials_shouldReturnJwtAndRole() throws Exception {
        LoginRequest req = new LoginRequest("estudiante1@estudiantes.com", "estudiante123");

        MvcResult result = mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value("estudiante1"))
                .andExpect(jsonPath("$.email").value("estudiante1@estudiantes.com"))
                .andExpect(jsonPath("$.rol").value("ESTUDIANTE"))
                .andReturn();

        String token = objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(get("/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("estudiante1"))
                .andExpect(jsonPath("$.rol").value("ESTUDIANTE"));
    }

    @Test
    void login_wrongPasswordOrUnknownEmail_shouldReturnBadRequest() throws Exception {
        LoginRequest wrongPass = new LoginRequest("estudiante1@estudiantes.com", "wrongpass");
        mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(wrongPass)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));

        LoginRequest unknownEmail = new LoginRequest("noexiste@test.com", "12345678");
        mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(unknownEmail)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas"));
    }

    @Test
    void login_emptyFields_shouldReturnBadRequest() throws Exception {
        LoginRequest empty = new LoginRequest("", "");
        mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empty)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void me_unauthenticated_shouldReturnBadRequest() throws Exception {
        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Usuario no encontrado"));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void logout_authenticated_shouldReturnCodeZero() throws Exception {
        mockMvc.perform(post("/auth/cerrarSesion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    void registerStudent_verifyEmail_andLogin_fullFlow() throws Exception {
        doNothing().when(javaMailSender).send(any(SimpleMailMessage.class));

        EstudianteRegisterRequest req = new EstudianteRegisterRequest();
        req.setNombre("Lucía");
        req.setApellido("Gómez");
        req.setDni("40111222");
        req.setTelCelular("351-5551234");
        req.setEmail("lucia.gomez@utn.edu.ar");
        req.setPassword("Password123");

        mockMvc.perform(post("/auth/registrarEstudiante")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("lucia.gomez@utn.edu.ar"))
                .andExpect(jsonPath("$.rol").value("ESTUDIANTE"));

        Usuario created = usuarioMapper.findByEmail("lucia.gomez@utn.edu.ar").orElseThrow();
        assertThat(created.getActivo()).isFalse();

        // Inactive user cannot login before confirming email
        LoginRequest loginBeforeConfirm = new LoginRequest("lucia.gomez@utn.edu.ar", "Password123");
        mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginBeforeConfirm)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("El usuario aun no confirmo su email"));

        String token = jdbcTemplate.queryForObject(
                "SELECT token FROM EmailVerificationToken WHERE id_usuario = ?",
                String.class,
                created.getIdUsuario()
        );
        assertThat(token).isNotBlank();

        // Confirm account
        mockMvc.perform(get("/auth/confirmar").param("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Usuario confirmed = usuarioMapper.findByEmail("lucia.gomez@utn.edu.ar").orElseThrow();
        assertThat(confirmed.getActivo()).isTrue();

        // Now login succeeds
        mockMvc.perform(post("/auth/iniciarSesion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(loginBeforeConfirm)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void confirmar_invalidToken_shouldReturnBadRequest() throws Exception {
        mockMvc.perform(get("/auth/confirmar").param("token", "token-invalido-xyz"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(-1));
    }
}
