package com.quillmaster;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class QuillMasterClient implements ClientModInitializer {
    public static final Logger LOGGER = LoggerFactory.getLogger("quillmaster");

    @Override
    public void onInitializeClient() {
        LOGGER.info("QuillMaster loaded for Minecraft 26.3!");
    }
}
