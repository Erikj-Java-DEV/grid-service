package com.erikj.grid.infrastructure.adapter.in.web;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FrontendIntegrationTest {

    private final MockMvc mvc;

    @Autowired
    FrontendIntegrationTest(MockMvc mvc) {
        this.mvc = mvc;
    }

    @ParameterizedTest
    @CsvSource({
            "/, /index.html",
            "/admin, /admin.html",
            "/grid/mujer-novedades, /grid.html"
    })
    void forwardsFrontendRoutesToStaticPages(String route, String page) throws Exception {
        mvc.perform(get(route).accept(MediaType.TEXT_HTML))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl(page));
    }

    @ParameterizedTest
    @CsvSource({
            "/index.html, search-form",
            "/admin.html, grid-form",
            "/grid.html, products"
    })
    void servesHtmlWithExpectedInterface(String path, String elementId) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
                .andExpect(content().string(containsString("id=\"" + elementId + "\"")))
                .andExpect(content().string(containsString("/assets/styles.css")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"api.js", "home.js", "admin.js", "grid.js", "styles.css"})
    void servesFrontendAssets(String file) throws Exception {
        mvc.perform(get("/assets/" + file))
                .andExpect(status().isOk());
    }
}
