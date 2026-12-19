package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mnk.identipatpoc.web.ApiException;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class RhssoTokenService {
    private static final Logger logger = LoggerFactory.getLogger(RhssoTokenService.class);
    private final RestTemplate restTemplate;
    private final String tokenUri;
    private final String clientId;
    private final String clientSecret;

    public RhssoTokenService(RestTemplate restTemplate,
                             @Value("${seguridad.rhsso.token-uri}") String tokenUri,
                             @Value("${seguridad.rhsso.client-id}") String clientId,
                             @Value("${seguridad.rhsso.client-secret}") String clientSecret) {
        this.restTemplate = restTemplate;
        this.tokenUri = tokenUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public IssuedToken requestToken() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);

        try {
            TokenResponse response = restTemplate.postForObject(
                    tokenUri, new HttpEntity<>(form, headers), TokenResponse.class);
            if (response == null || response.accessToken() == null || response.accessToken().isBlank()
                    || response.expiresIn() == null || response.expiresIn() <= 0
                    || response.tokenType() == null
                    || !"bearer".equals(response.tokenType().toLowerCase(Locale.ROOT))) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "RH-SSO devolvio una respuesta de token invalida.");
            }
            return new IssuedToken(response.accessToken(), response.expiresIn());
        } catch (RestClientException exception) {
            logger.warn("RH-SSO token request failed: {}", exception.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "No se pudo obtener una sesion de RH-SSO.");
        }
    }

    public record IssuedToken(String accessToken, long expiresIn) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(@JsonProperty("access_token") String accessToken,
                                 @JsonProperty("token_type") String tokenType,
                                 @JsonProperty("expires_in") Long expiresIn) {}
}
