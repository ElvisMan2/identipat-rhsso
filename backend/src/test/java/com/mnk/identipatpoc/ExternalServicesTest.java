package com.mnk.identipatpoc;

import com.mnk.identipatpoc.auth.RecaptchaService;
import com.mnk.identipatpoc.auth.RhssoTokenService;
import com.mnk.identipatpoc.web.ApiException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExternalServicesTest {
    @Test
    void recaptchaRequiresSuccessScoreAndExpectedAction() {
        RestTemplate restTemplate = strictJsonRestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        RecaptchaService service = new RecaptchaService(restTemplate, "https://google.test/siteverify",
                "test-secret", 0.5, "iniciar_sesion_identipat");

        expectCaptcha(server, "{\"success\":true,\"score\":0.9,\"action\":\"iniciar_sesion_identipat\","
                        + "\"challenge_ts\":\"2026-12-18T17:00:00Z\",\"hostname\":\"localhost\"}",
                "fresh-token", "127.0.0.1");
        expectCaptcha(server, "{\"success\":true,\"score\":0.9,\"action\":\"wrong_action\"}",
                "fresh-token", null);
        expectCaptcha(server, "{\"success\":true,\"score\":0.49,\"action\":\"iniciar_sesion_identipat\"}",
                "fresh-token", null);
        expectCaptcha(server, "{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}",
                "invalid-token", null);

        assertThat(service.isValid("fresh-token", "127.0.0.1")).isTrue();
        assertThat(service.isValid("fresh-token", null)).isFalse();
        assertThat(service.isValid("fresh-token", null)).isFalse();
        assertThat(service.isValid("invalid-token", null)).isFalse();
        assertThat(service.isValid(" ", null)).isFalse();
        server.verify();
    }

    @Test
    void rhssoTokenRequestUsesClientCredentialsFormAndValidatesResponse() {
        RestTemplate restTemplate = strictJsonRestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        RhssoTokenService service = new RhssoTokenService(restTemplate,
                "https://rhsso.test/token", "CLI_appIdentipat", "test-client-secret");

        server.expect(requestTo("https://rhsso.test/token"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formData(form("grant_type", "client_credentials",
                        "client_id", "CLI_appIdentipat", "client_secret", "test-client-secret")))
                .andRespond(withSuccess(
                        "{\"access_token\":\"signed.jwt.value\",\"token_type\":\"Bearer\",\"expires_in\":300,"
                                + "\"refresh_expires_in\":0,\"refresh_token\":\"refresh.jwt.value\","
                                + "\"not-before-policy\":0,\"session_state\":\"session-id\",\"scope\":\"profile\"}",
                        MediaType.APPLICATION_JSON));

        var token = service.requestToken();
        assertThat(token.accessToken()).isEqualTo("signed.jwt.value");
        assertThat(token.expiresIn()).isEqualTo(300);
        server.verify();
    }

    @Test
    void rhssoFailureIsReportedWithoutReturningAnEmptyToken() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        RhssoTokenService service = new RhssoTokenService(restTemplate,
                "https://rhsso.test/token", "CLI_appIdentipat", "test-client-secret");
        server.expect(requestTo("https://rhsso.test/token"))
                .andRespond(withSuccess("{\"access_token\":\"\",\"token_type\":\"Bearer\",\"expires_in\":0}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(service::requestToken)
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("respuesta de token invalida");
        server.verify();
    }

    private void expectCaptcha(MockRestServiceServer server, String response, String token, String clientIp) {
        var form = form("secret", "test-secret", "response", token);
        if (clientIp != null) {
            form.add("remoteip", clientIp);
        }
        server.expect(requestTo("https://google.test/siteverify"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(content().formData(form))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));
    }

    private MultiValueMap<String, String> form(String... pairs) {
        var form = new LinkedMultiValueMap<String, String>();
        for (int i = 0; i < pairs.length; i += 2) {
            form.add(pairs[i], pairs[i + 1]);
        }
        return form;
    }

    private RestTemplate strictJsonRestTemplate() {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper mapper = new ObjectMapper()
                .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        restTemplate.getMessageConverters().stream()
                .filter(MappingJackson2HttpMessageConverter.class::isInstance)
                .map(MappingJackson2HttpMessageConverter.class::cast)
                .forEach(converter -> converter.setObjectMapper(mapper));
        return restTemplate;
    }
}
