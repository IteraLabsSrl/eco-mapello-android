package io.iteralabs.ecocalendario;

import org.junit.Test;
import static org.junit.Assert.*;

public final class PrivacyPolicyTest {
    @Test public void keepsTheWholeArticleAndItsLinksWithoutPageChrome() {
        String page = """
            <head><link rel="stylesheet" href="style.css"></head>
            <header><img src="/img/eco-192.png">Eco Mapello</header>
            <main><h1>Informativa sulla privacy</h1>
            <small>19 dicembre 2026</small><aside><strong>Testo introduttivo.</strong></aside>
            <h2>Contatti e richieste</h2><p><a href="mailto:info@iteralabs.io">info@iteralabs.io</a></p>
            <p>Ultimo paragrafo.</p></main>
            <footer>Assistenza e fonti</footer>
            """;
        assertEquals("""
            <h1>Informativa sulla privacy</h1>
            <p><small>19 dicembre 2026</small></p><p><strong>Testo introduttivo.</strong></p>
            <h2>Contatti e richieste</h2><p><a href="mailto:info@iteralabs.io">info@iteralabs.io</a></p>
            <p>Ultimo paragrafo.</p>""", PrivacyPolicy.articleFrom(page));
    }

    @Test public void rejectsPagesWithMissingOrUnclosedArticle() {
        assertThrows(IllegalArgumentException.class, () -> PrivacyPolicy.articleFrom("<p>Testo</p>"));
        assertThrows(IllegalArgumentException.class, () -> PrivacyPolicy.articleFrom("<main><p>Testo</p>"));
    }
}
