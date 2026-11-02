package com.assurflow.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.junit.jupiter.api.Test;

class BaseServletSegmentsTest {

    private final BaseServlet servlet = new BaseServlet() {
    };

    private List<String> segments(String pathInfo) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getPathInfo()).thenReturn(pathInfo);
        return servlet.segments(req);
    }

    @Test
    void pathInfoAbsent() {
        assertEquals(List.of(), segments(null));
    }

    @Test
    void racineSeule() {
        assertEquals(List.of(), segments("/"));
    }

    @Test
    void unSegment() {
        assertEquals(List.of("12"), segments("/12"));
    }

    @Test
    void deuxSegmentsAvecSlashFinal() {
        assertEquals(List.of("12", "modifier"), segments("/12/modifier/"));
    }

    @Test
    void slashsDoublesIgnores() {
        assertEquals(List.of("12", "modifier"), segments("//12//modifier"));
    }
}
