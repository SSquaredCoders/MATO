package com.lshzzz.mato.controller.v2;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lshzzz.mato.exception.GlobalExceptionHandler;
import com.lshzzz.mato.service.v2.V2MapCatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class V2MapsControllerTest {
    @Test
    void anonymousCannotDeleteUsingViewerQuery() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new V2MapsController(mock(V2MapCatalogService.class)))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(delete("/api/v2/maps/1").param("viewer", "victim"))
            .andExpect(status().isUnauthorized());
    }
}
