package com.outerframe;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import net.runelite.client.plugins.PluginDescriptor;
import org.junit.Test;
import static org.junit.Assert.*;

public class PluginSearchMetadataTest
{
    @Test
    public void hubAndInstalledSearchTermsStayAligned() throws IOException
    {
        Properties hub = new Properties();
        try (Reader reader = Files.newBufferedReader(Path.of("runelite-plugin.properties")))
        {
            hub.load(reader);
        }
        PluginDescriptor installed = OuterFramePlugin.class.getAnnotation(PluginDescriptor.class);
        assertTrue("Reframe should be enabled when installed from the Hub", installed.enabledByDefault());
        assertEquals(installed.name(), hub.getProperty("displayName"));
        assertEquals("reframe", installed.internalName());
        assertEquals("outerframe", OuterFrameConfig.GROUP);
        assertEquals("Fixed mode with extra space for your overlays. Modern support is coming soon.", hub.getProperty("description"));
        assertEquals(hub.getProperty("description"), installed.description());
        Set<String> tags = Set.of(installed.tags());
        assertEquals(tags, Set.of(hub.getProperty("tags").split(",")));
        for (String tag : tags)
        {
            assertTrue(tag, tag.matches("[a-z0-9]+"));
        }
        for (String term : List.of("fixed mode", "classic", "ui", "hud", "viewport", "view center", "hybrid"))
        {
            // Client searches split multi-word queries, so the tags cover each word.
            assertTrue(term, tags.containsAll(Arrays.asList(term.split(" "))));
        }
    }
}
