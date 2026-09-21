package com.vesta.rest_api.routes;

import com.vesta.rest_api.spotify.SpotifyIntegration;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LogoutControllerTest {
    @Test void logoutRedirectsEvenWhenRestoreFails() throws Exception {
        SpotifyIntegration spotify = mock(SpotifyIntegration.class);
        var mvc = MockMvcBuilders.standaloneSetup(new VestaboardController(spotify, mock(StateBroadcastService.class))).build();
        when(spotify.logout()).thenReturn(true, false);
        mvc.perform(get("/logout")).andExpect(status().isFound()).andExpect(redirectedUrl("/"));
        mvc.perform(get("/logout")).andExpect(status().isFound()).andExpect(redirectedUrl("/"))
                .andExpect(flash().attributeExists("errorMessage"));
        verify(spotify, times(2)).logout();
    }
    @Test void connectedPageRendersLogoutForm() throws Exception {
        var resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        var engine = new org.thymeleaf.spring6.SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        engine.addDialect(new nz.net.ultraq.thymeleaf.layoutdialect.LayoutDialect());
        var views = new org.thymeleaf.spring6.view.ThymeleafViewResolver();
        views.setTemplateEngine(engine);
        SpotifyIntegration spotify = mock(SpotifyIntegration.class);
        when(spotify.isAuthenticated()).thenReturn(true);
        when(spotify.getCurrentSong()).thenReturn(new com.vesta.rest_api.spotify.Song("Title", "Artist", ""));
        when(spotify.getNextUp()).thenReturn(new com.vesta.rest_api.spotify.Song("Next", "Artist", ""));
        var frontend = new FrontendController();
        frontend.spotify = spotify;
        var mvc = MockMvcBuilders.standaloneSetup(frontend).setViewResolvers(views).build();
        String html = mvc.perform(get("/")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertTrue(java.util.regex.Pattern.compile(
                "<form action=\"/logout\" method=\"get\">\\s*<button[^>]*>.*?Logout.*?</button>\\s*</form>",
                java.util.regex.Pattern.DOTALL).matcher(html).find());
    }
}
