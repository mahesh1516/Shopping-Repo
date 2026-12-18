package com.example.shopcart;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class ShopcartTests {
    @Autowired MockMvc mvc;

    @Test
    void healthy() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void catalog() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value("desk"));
    }

    @Test
    void calculatesTotal() throws Exception {
        mvc.perform(post("/api/cart/quote").contentType("application/json")
                .content("{\"desk\":2,\"mouse\":1}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.quantity").value(3))
            .andExpect(jsonPath("$.totalInr").value(2597));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"unknown\":1}", "{\"desk\":0}", "{\"desk\":100}",
                            "{\"desk\":null}", "{\"desk\":1.5}"})
    void rejectsInvalidCart(String body) throws Exception {
        mvc.perform(post("/api/cart/quote").contentType("application/json").content(body))
            .andExpect(status().isBadRequest());
    }
}
