package com.optimize.elykia.client.dto;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ClientDtoIdDocJsonTest {

    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void acceptsHistoricalAndClientPayloadNames() {
        assertEquals("photo-a", mapper.readValue("{\"IDDoc\":\"photo-a\"}", ClientDto.class).getIDDoc());
        assertEquals("photo-b", mapper.readValue("{\"iddoc\":\"photo-b\"}", ClientDto.class).getIDDoc());
        assertEquals("photo-c", mapper.readValue("{\"cardPhoto\":\"photo-c\"}", ClientDto.class).getIDDoc());
    }
}
