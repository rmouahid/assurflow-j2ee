package com.assurflow.filter;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class EncodingFilterTest {

    @Test
    void fixeLUtf8AvantLaChaine() throws Exception {
        ServletRequest req = mock(ServletRequest.class);
        ServletResponse resp = mock(ServletResponse.class);
        FilterChain chain = mock(FilterChain.class);

        new EncodingFilter().doFilter(req, resp, chain);

        InOrder ordre = inOrder(req, resp, chain);
        ordre.verify(req).setCharacterEncoding("UTF-8");
        ordre.verify(resp).setCharacterEncoding("UTF-8");
        ordre.verify(chain).doFilter(req, resp);
    }
}
