package com.seminario.pasantias;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.pasantias.dto.EstudianteUpdateProfileRequest;
import com.seminario.pasantias.dto.EstudianteUpdateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class EstudianteAndCvIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void estudiante_getPerfilAndCompletarPerfil_shouldPersistChanges() throws Exception {
        mockMvc.perform(get("/estudiantes/perfil").param("email", "estudiante1@estudiantes.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").isNotEmpty());

        EstudianteUpdateRequest update = new EstudianteUpdateRequest();
        update.setDni("12345678");
        update.setNombre("Juan");
        update.setApellido("García");
        update.setEspecialidad("Ingeniería en Sistemas");
        update.setNroLegajo("L001");
        update.setCalle("Av. Vélez Sarsfield");
        update.setNroCalle(500);
        update.setBarrio("Nueva Córdoba");
        update.setLocalidad("Córdoba");
        update.setProvincia("Córdoba");
        update.setTelCelular("351-1112223");
        update.setTelFijo("4223344");

        mockMvc.perform(post("/estudiantes/completarPerfil")
                        .param("email", "estudiante1@estudiantes.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(update)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.message").value("Perfil completado exitosamente"));

        mockMvc.perform(get("/estudiantes/perfil").param("email", "estudiante1@estudiantes.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.calle").value("Av. Vélez Sarsfield"))
                .andExpect(jsonPath("$.barrio").value("Nueva Córdoba"));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void estudiante_updateCredentials_andGetEstudiantes() throws Exception {
        mockMvc.perform(get("/estudiantes/getEstudiantes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        EstudianteUpdateProfileRequest req = new EstudianteUpdateProfileRequest("nuevo.est@utn.edu.ar", "NewPass123");
        mockMvc.perform(put("/estudiantes/updateEstudiante")
                        .param("currentEmail", "estudiante1@estudiantes.com")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void cv_uploadListDownloadAndDeleteLifecycle() throws Exception {
        byte[] pdfBytes = "%PDF-1.4\n1 0 obj\n<<>>\nendobj\ntrailer\n<<>>\n%%EOF".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile validPdf = new MockMultipartFile(
                "file",
                "mi_cv_nuevo.pdf",
                "application/pdf",
                pdfBytes
        );

        // 1. Upload valid PDF for student 1
        mockMvc.perform(multipart("/cvs/subirCV")
                        .file(validPdf)
                        .param("idEstudiante", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        // 2. List CVs for student 1 (seed has 1 + newly uploaded = 2)
        MvcResult listResult = mockMvc.perform(get("/cvs/getCV").param("idEstudiante", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn();

        var listNode = objectMapper.readTree(listResult.getResponse().getContentAsString());
        int uploadedId = listNode.get(1).get("idCv").asInt();

        // 3. Download uploaded CV
        MvcResult downloadResult = mockMvc.perform(get("/cvs/descargarCV/" + uploadedId))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("mi_cv_nuevo.pdf")))
                .andReturn();

        assertThat(downloadResult.getResponse().getContentAsByteArray()).isEqualTo(pdfBytes);

        // 4. Delete uploaded CV
        mockMvc.perform(delete("/cvs/eliminarCV/" + uploadedId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/cvs/getCV").param("idEstudiante", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void cv_uploadNonPdf_shouldRejectWithErrorCode() throws Exception {
        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "notas.txt",
                "text/plain",
                "contenido".getBytes(StandardCharsets.UTF_8)
        );

        mockMvc.perform(multipart("/cvs/subirCV")
                        .file(txtFile)
                        .param("idEstudiante", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(-1))
                .andExpect(jsonPath("$.message").value("Solo se permiten archivos PDF."));
    }

    @Test
    @WithMockUser(username = "biofarma_user", roles = "EMPRESA")
    void cvAndEstudiante_companyRole_shouldBeForbidden() throws Exception {
        mockMvc.perform(get("/cvs/getCV").param("idEstudiante", "1"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/estudiantes/getEstudiantes"))
                .andExpect(status().isForbidden());
    }
}
