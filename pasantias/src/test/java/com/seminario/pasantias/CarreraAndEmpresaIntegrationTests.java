package com.seminario.pasantias;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seminario.pasantias.dto.CarreraRequest;
import com.seminario.pasantias.dto.EmpresaRequest;
import com.seminario.pasantias.entity.Carrera;
import com.seminario.pasantias.entity.Contacto;
import com.seminario.pasantias.entity.Empresa;
import com.seminario.pasantias.persistence.CarreraMapper;
import com.seminario.pasantias.persistence.EmpresaMapper;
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

import java.util.List;
import java.util.Map;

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
class CarreraAndEmpresaIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CarreraMapper carreraMapper;

    @Autowired
    private EmpresaMapper empresaMapper;

    @Test
    void carreras_publicEndpoints_shouldReturnCarrerasWithoutAuth() throws Exception {
        mockMvc.perform(get("/carreras/listarCarreras"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(8));

        mockMvc.perform(get("/carreras/consultarCarrera").param("nombre", "Ingeniería en Sistemas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("Ingeniería en Sistemas"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void carreras_crudLifecycleAsAdmin() throws Exception {
        CarreraRequest createReq = new CarreraRequest();
        createReq.setNombre("Ingeniería Biomédica");

        mockMvc.perform(post("/carreras/registrarCarrera")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Carrera created = carreraMapper.findByNombre("Ingeniería Biomédica").orElseThrow();

        CarreraRequest updateReq = new CarreraRequest();
        updateReq.setId(created.getId());
        updateReq.setNombre("Bioingeniería");

        mockMvc.perform(post("/carreras/updateCarrera")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(carreraMapper.findByNombre("Bioingeniería")).isPresent();

        CarreraRequest deleteReq = new CarreraRequest();
        deleteReq.setNombre("Bioingeniería");
        mockMvc.perform(post("/carreras/deleteCarrera")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(deleteReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(carreraMapper.findByNombre("Bioingeniería")).isEmpty();
    }

    @Test
    @WithMockUser(username = "estudiante1", roles = "ESTUDIANTE")
    void carrerasAndEmpresas_mutationsAsStudent_shouldBeForbidden() throws Exception {
        CarreraRequest req = new CarreraRequest();
        req.setNombre("No Permitida");
        mockMvc.perform(post("/carreras/registrarCarrera")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/empresas/crearEmpresa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void empresas_publicQueries_shouldReturnSeededCompanies() throws Exception {
        mockMvc.perform(get("/empresas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        mockMvc.perform(get("/empresas/consultarEmpresas").param("cuit", "30-76543210-3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("BIOFARMA S.A"));
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMINISTRADOR")
    void empresas_createUpdateAndDeleteLifecycleAsAdmin() throws Exception {
        Contacto contacto = new Contacto(null, "Laura", "Méndez", "laura@acme.com", "351-555-0000", null);
        EmpresaRequest req = new EmpresaRequest(
                "ACME Tech",
                "ACME Tech S.R.L.",
                "30-99887766-5",
                "Córdoba",
                "Av. Colón",
                1234,
                "2",
                "B",
                "Centro",
                "rrhh@acme.com",
                List.of(contacto)
        );

        mockMvc.perform(post("/empresas/crearEmpresa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        Empresa created = empresaMapper.findByCuit("30-99887766-5");
        assertThat(created).isNotNull();
        assertThat(created.getNombre()).isEqualTo("ACME Tech");

        // Update via PUT /empresas/{id}
        req.setNombre("ACME Tech Updated");
        mockMvc.perform(put("/empresas/" + created.getIdEmpresa())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk());

        assertThat(empresaMapper.findById(created.getIdEmpresa()).getNombre())
                .isEqualTo("ACME Tech Updated");

        // Delete by CUIT
        mockMvc.perform(post("/empresas/deleteEmpresa")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("cuit", "30-99887766-5"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        assertThat(empresaMapper.findByCuit("30-99887766-5")).isNull();
    }
}
