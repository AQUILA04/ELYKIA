package com.optimize.elykia.sale.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.optimize.elykia.client.entity.Client;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OrderSerializationTest {

    @Test
    void doesNotEmbedTheClientImages() throws Exception {
        Client client = new Client();
        client.setFirstname("Ama");
        client.setProfilPhoto(new byte[] {1, 2, 3});
        client.setIDDoc(new byte[] {4, 5, 6});
        client.setProfilPhotoUrl("/photos/ama.jpg");
        Order order = new Order();
        order.setClient(client);

        String json = new ObjectMapper().registerModule(new JavaTimeModule()).writeValueAsString(order);

        assertThat(json).contains("/photos/ama.jpg").doesNotContain("\"profilPhoto\":", "\"iddoc\":");
    }
}
