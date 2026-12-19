package com.mnk.identipatpoc.auth;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class RecaptchaService {
    private static final Logger logger = LoggerFactory.getLogger(RecaptchaService.class);
    private final RestTemplate restTemplate;
    private final String verifyUrl;
    private final String secretKey;
    private final double minScore;
    private final String requiredAction;

    public RecaptchaService(RestTemplate restTemplate,
                            @Value("${seguridad.recaptcha.verify-url}") String verifyUrl,
                            @Value("${seguridad.recaptcha.secret-key}") String secretKey,
                            @Value("${seguridad.recaptcha.min-score:0.5}") double minScore,
                            @Value("${seguridad.recaptcha.action}") String requiredAction) {
        this.restTemplate = restTemplate;
        this.verifyUrl = verifyUrl;
        this.secretKey = secretKey;
        this.minScore = minScore;
        this.requiredAction = requiredAction;
    }

    public boolean isValid(String captchaToken, String clientIp) {
        if (captchaToken == null || captchaToken.isBlank()) {
            return false;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", secretKey);
        form.add("response", captchaToken);
        if (clientIp != null && !clientIp.isBlank()) {
            form.add("remoteip", clientIp);
        }

        try {
            Verification result = restTemplate.postForObject(
                    verifyUrl, new HttpEntity<>(form, headers), Verification.class);
            return result != null && result.success()
                    && requiredAction.equals(result.action())
                    && result.score() != null && result.score() >= minScore;
        } catch (RestClientException exception) {
            logger.warn("Google reCAPTCHA verification request failed: {}", exception.getMessage());
            return false;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Verification(boolean success, Double score, String action,
                                String hostname, @JsonProperty("error-codes") List<String> errorCodes) {}
}
