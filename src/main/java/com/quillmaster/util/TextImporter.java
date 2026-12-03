package com.quillmaster.util;

import java.util.ArrayList;
import java.util.List;

public class TextImporter {
    // Безопасный лимит символов на одну страницу ванильной книги
    private static final int MAX_CHARS_PER_PAGE = 250;

    public static List<String> splitIntoPages(String rawText) {
        List<String> pages = new ArrayList<>();
        if (rawText == null || rawText.isEmpty()) {
            return pages;
        }

        // Нормализуем переносы строк
        String cleanText = rawText.replace("\r\n", "\n").replace("\r", "\n");
        String[] words = cleanText.split("(?<=\\s)");

        StringBuilder currentPage = new StringBuilder();
        for (String word : words) {
            if (currentPage.length() + word.length() > MAX_CHARS_PER_PAGE) {
                if (!currentPage.isEmpty()) {
                    pages.add(currentPage.toString().trim());
                    currentPage.setLength(0);
                }
                // Если одно слово длиннее страницы — режем принудительно
                while (word.length() > MAX_CHARS_PER_PAGE) {
                    pages.add(word.substring(0, MAX_CHARS_PER_PAGE));
                    word = word.substring(MAX_CHARS_PER_PAGE);
                }
            }
            currentPage.append(word);
        }

        if (!currentPage.isEmpty()) {
            pages.add(currentPage.toString().trim());
        }

        return pages;
    }
}
