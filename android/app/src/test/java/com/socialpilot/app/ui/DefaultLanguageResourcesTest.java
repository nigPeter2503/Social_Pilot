package com.socialpilot.app.ui;

import static org.junit.Assert.*;

import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import org.w3c.dom.Element;

/** A phone set to another language falls back to values/, so a screen there must not switch to English alone. */
public final class DefaultLanguageResourcesTest {
    @Test public void defaultTextIsTheVietnameseText() throws Exception {
        assertEquals(texts("values-vi"), texts("values"));
    }

    @Test public void englishHasTheSameNames() throws Exception {
        assertEquals(texts("values").keySet(), texts("values-en").keySet());
    }

    private static Map<String, String> texts(String folder) throws Exception {
        File[] files = new File("src/main/res/" + folder).listFiles((dir, name) -> name.endsWith(".xml"));
        assertNotNull(folder, files);
        Map<String, String> found = new TreeMap<>();
        for (File file : files) {
            var document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file);
            for (String tag : new String[] {"string", "plurals"}) {
                var nodes = document.getElementsByTagName(tag);
                for (int i = 0; i < nodes.getLength(); i++) {
                    Element node = (Element) nodes.item(i);
                    if ("false".equals(node.getAttribute("translatable"))) continue;
                    found.put(tag + ":" + node.getAttribute("name"), node.getTextContent().trim());
                }
            }
        }
        assertFalse(folder, found.isEmpty());
        return found;
    }
}
