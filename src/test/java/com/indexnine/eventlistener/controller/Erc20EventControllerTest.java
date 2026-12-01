package com.indexnine.eventlistener.controller;

import com.indexnine.eventlistener.model.Erc20Event;
import com.indexnine.eventlistener.service.Erc20EventBackfillService;
import com.indexnine.eventlistener.service.Erc20EventQueryService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class Erc20EventControllerTest {

    @ParameterizedTest
    @ValueSource(strings = {"TRANSFER", "APPROVAL"})
    void preservesStringEventTypeInQueryAndResponse(String eventType) throws Exception {
        Erc20EventQueryService queryService = mock(Erc20EventQueryService.class);
        Erc20Event event = Erc20Event.builder().eventType(eventType).build();
        when(queryService.search(eq(eventType), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(event)));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new Erc20EventController(
                queryService, mock(Erc20EventBackfillService.class))).build();

        mvc.perform(get("/api/v1/events").param("eventType", eventType))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].eventType").value(eventType));

        verify(queryService).search(eq(eventType), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), any(Pageable.class));
    }
}
