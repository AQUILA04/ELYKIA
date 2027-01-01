package com.optimize.elykia.customer.web;

import com.optimize.common.entities.util.Response;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Espace client : un refus doit partir avec un code HTTP d'erreur.
 *
 * <p>La gestion commune des exceptions répond en HTTP 200 à certains refus (règle métier, par exemple) et
 * porte l'erreur dans le corps. L'application cliente lisait ces réponses comme un succès : une commande
 * refusée s'affichait « soumise » alors que rien n'était enregistré. Les autres API gardent leur contrat,
 * que le web et le mobile commercial lisent dans le corps.</p>
 */
@ControllerAdvice
public class CustomerErrorStatusAdvice implements ResponseBodyAdvice<Object> {

    private static final String CUSTOMER_API = "/api/customer/";

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                  Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                  ServerHttpRequest request, ServerHttpResponse response) {
        if (body instanceof Response error && error.getStatusCode() >= HttpStatus.BAD_REQUEST.value()
                && request.getURI().getPath().contains(CUSTOMER_API)) {
            response.setStatusCode(org.springframework.http.HttpStatusCode.valueOf(error.getStatusCode()));
        }
        return body;
    }
}
