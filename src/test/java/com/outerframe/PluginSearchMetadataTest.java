package com.outerframe;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
        assertTrue(hub.getProperty("description").startsWith(
            "Drag RuneLite overlays outside the game screen."));
        Set<String> tags = Set.of(installed.tags());
        assertEquals(tags, Set.of(hub.getProperty("tags").split(",")));
        for (String tag : tags)
        {
            assertTrue(tag, tag.matches("[a-z0-9]+"));
        }
        String description = hub.getProperty("description").toLowerCase(Locale.ROOT);
        for (String term : List.of("fixed mode", "classic", "ui", "hud", "viewport", "view center", "hybrid"))
        {
            // Client searches split multi-word queries. The website also needs a
            // contiguous match within an individual field.
            assertTrue(term, tags.containsAll(Arrays.asList(term.split(" "))));
            assertTrue(term, description.contains(term) || tags.stream().anyMatch(tag -> tag.contains(term)));
        }
    }
}
