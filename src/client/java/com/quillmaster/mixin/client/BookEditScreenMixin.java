package com.quillmaster.mixin.client;

import com.quillmaster.util.TextImporter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin extends Screen {

    @Shadow @Final private List<String> pages;
    @Shadow private int currentPage;
    @Shadow private boolean isModified;

    @Shadow protected abstract void updateButtonVisibility();

    protected BookEditScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        int leftPanelX = (this.width / 2) - 135;
        int rightPanelX = (this.width / 2) + 80;
        int startY = 30;

        // --- ЛЕВАЯ ПАНЕЛЬ: Стили и Цвета (Scribble) ---
        String[][] styles = {
            {"§lЖ", "§l"}, {"§oК", "§o"}, {"§nП", "§n"},
            {"§cКрасный", "§c"}, {"§9Синий", "§9"}, {"§2Зелёный", "§2"},
            {"§6Золотой", "§6"}, {"§rСброс", "§r"}
        };

        for (int i = 0; i < styles.length; i++) {
            final String code = styles[i][1];
            this.addRenderableWidget(Button.builder(Component.literal(styles[i][0]), btn -> insertText(code))
                .bounds(leftPanelX, startY + (i * 22), 55, 20)
                .build());
        }

        // --- ПРАВАЯ ПАНЕЛЬ: Глифы (Stendhal) ---
        String[] glyphs = {"★", "❤", "⚔", "➔", "✔", "✖", "☀", "♫"};
        for (int i = 0; i < glyphs.length; i++) {
            final String glyph = glyphs[i];
            int col = i % 2;
            int row = i / 2;
            this.addRenderableWidget(Button.builder(Component.literal(glyph), btn -> insertText(glyph))
                .bounds(rightPanelX + (col * 26), startY + (row * 22), 24, 20)
                .build());
        }

        // --- КНОПКА ИМПОРТА (TextImport) ---
        this.addRenderableWidget(Button.builder(Component.literal("Вставить текст"), btn -> importFromClipboard())
            .bounds(rightPanelX, startY + 100, 85, 20)
            .build());
    }

    @Unique
    private void insertText(String textToInsert) {
        if (this.currentPage >= 0 && this.currentPage < this.pages.size()) {
            String current = this.pages.get(this.currentPage);
            if (current.length() + textToInsert.length() <= 1024) {
                this.pages.set(this.currentPage, current + textToInsert);
                this.isModified = true;
            }
        }
    }

    @Unique
    private void importFromClipboard() {
        String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
        List<String> importedPages = TextImporter.splitIntoPages(clipboard);

        if (!importedPages.isEmpty()) {
            // Удаляем текущую пустую страницу, если книга была новой
            if (this.pages.size() == 1 && this.pages.get(0).isEmpty()) {
                this.pages.clear();
            }
            // Добавляем страницы с учётом лимита в 100 страниц
            for (String page : importedPages) {
                if (this.pages.size() < 100) {
                    this.pages.add(page);
                }
            }
            this.currentPage = 0;
            this.isModified = true;
            this.updateButtonVisibility();
        }
    }
}
