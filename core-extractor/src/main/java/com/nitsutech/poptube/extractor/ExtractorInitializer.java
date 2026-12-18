package com.nitsutech.poptube.extractor;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.localization.ContentCountry;
import org.schabi.newpipe.extractor.localization.Localization;

/**
 * Thread-safe singleton initializer for NewPipeExtractor.
 */
public final class ExtractorInitializer {

    private static volatile boolean initialized = false;

    private ExtractorInitializer() {
    }

    public static void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (ExtractorInitializer.class) {
            if (!initialized) {
                NewPipe.init(
                        PopTubeDownloader.getInstance(),
                        Localization.DEFAULT,
                        ContentCountry.DEFAULT
                );
                initialized = true;
            }
        }
    }

    public static void ensureInitialized(String languageCode, String countryCode) {
        synchronized (ExtractorInitializer.class) {
            Localization loc = (languageCode != null && !languageCode.isEmpty())
                    ? new Localization(languageCode)
                    : Localization.DEFAULT;
            ContentCountry country = (countryCode != null && !countryCode.isEmpty())
                    ? new ContentCountry(countryCode)
                    : ContentCountry.DEFAULT;
            NewPipe.init(PopTubeDownloader.getInstance(), loc, country);
            initialized = true;
        }
    }
}
