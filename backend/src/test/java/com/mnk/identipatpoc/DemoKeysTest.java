package com.mnk.identipatpoc;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demo-keys;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class DemoKeysTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    @Test
    void frontendRoutesArePublicButApiProfileRemainsProtected() throws Exception {
        for (String route : new String[]{"/", "/perfil"}) {
            mvc.perform(get(route)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
        }
        mvc.perform(get("/api/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/profile/password")).andExpect(status().isUnauthorized());
    }

    @Test
    void defaultDemoKeysSupportAdminAndStandardWithoutLocalSecrets() throws Exception {
        var login = mvc.perform(post("/api/auth/admin/login").contentType("application/json")
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk()).andReturn();
        String token = mapper.readTree(login.getResponse().getContentAsString()).get("accessToken").asText();
        mvc.perform(get("/api/profile").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"));

        var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn();
        String csrfToken = mapper.readTree(csrf.getResponse().getContentAsString()).get("token").asText();
        var standard = mvc.perform(post("/api/auth/standard/login")
                        .cookie(csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrfToken).contentType("application/json")
                        .content("{\"dni\":\"22222222\"}"))
                .andExpect(status().isCreated()).andReturn();
        mvc.perform(get("/api/profile").cookie(standard.getResponse().getCookie("POC_STANDARD_SESSION")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STANDARD"));
    }
}
