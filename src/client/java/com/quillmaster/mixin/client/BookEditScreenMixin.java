package com.quillmaster.mixin.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.quillmaster.util.TextImporter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin extends Screen {

    @Shadow @Final private List<String> pages;
    @Shadow private int currentPage;

    @Shadow protected abstract void updateButtonVisibility();

    @Unique private final Deque<BookSnapshot> undoHistory = new ArrayDeque<>();
    @Unique private static final int MAX_HISTORY = 30;
    @Unique private StringWidget statsLabel;

    @Unique
    private record BookSnapshot(List<String> pages, int pageIndex) {}

    protected BookEditScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        int leftPanelX = (this.width / 2) - 168;
        int rightPanelX = (this.width / 2) + 92;
        int startY = 32;

        // --- 0. СЧЁТЧИК СИМВОЛОВ И СТРАНИЦ (Под кнопками Sign / Done над хотбаром) ---
               this.statsLabel = new StringWidget(
            (this.width - 200) / 2, 224, 200, 12,
            Component.empty(), this.font
        );

        this.addRenderableWidget(this.statsLabel);
        updateStats();


        // --- 1. ПАЛИТРА ВСЕХ 16 ЦВЕТОВ (Сетка 4x4) ---
        ChatFormatting[] colors = {
            ChatFormatting.BLACK, ChatFormatting.DARK_BLUE, ChatFormatting.DARK_GREEN, ChatFormatting.DARK_AQUA,
            ChatFormatting.DARK_RED, ChatFormatting.DARK_PURPLE, ChatFormatting.GOLD, ChatFormatting.GRAY,
            ChatFormatting.DARK_GRAY, ChatFormatting.BLUE, ChatFormatting.GREEN, ChatFormatting.AQUA,
            ChatFormatting.RED, ChatFormatting.LIGHT_PURPLE, ChatFormatting.YELLOW, ChatFormatting.WHITE
        };

        for (int i = 0; i < colors.length; i++) {
            final ChatFormatting color = colors[i];
            int col = i % 4;
            int row = i / 4;
            Component label = Component.literal("■").withStyle(color);
            this.addRenderableWidget(Button.builder(label, btn -> insertText(color.toString()))
                .bounds(leftPanelX + (col * 18), startY + (row * 18), 16, 16)
                .build());
        }

        // --- 2. СТИЛИ ТЕКСТА ---
        int styleY = startY + 78;
        String[][] styles = {
            {"§lЖ", "§l"}, {"§oК", "§o"}, {"§nП", "§n"}, {"§mЗ", "§m"}, {"§rСброс", "§r"}
        };
        for (int i = 0; i < styles.length; i++) {
            final String code = styles[i][1];
            int w = (i == 4) ? 70 : 16;
            int x = (i == 4) ? leftPanelX : leftPanelX + (i * 18);
            int y = (i == 4) ? styleY + 20 : styleY;
            this.addRenderableWidget(Button.builder(Component.literal(styles[i][0]), btn -> insertText(code))
                .bounds(x, y, w, 18)
                .build());
        }

        // --- 3. УПРАВЛЕНИЕ И ИСТОРИЯ ---
        this.addRenderableWidget(Button.builder(Component.literal("↶ Отмена"), btn -> performUndo())
            .bounds(leftPanelX, styleY + 46, 70, 20)
            .build());

        this.addRenderableWidget(Button.builder(Component.literal("🗑 Очистить"), btn -> clearCurrentPage())
            .bounds(leftPanelX, styleY + 68, 70, 20)
            .build());

        // --- 4. ПРАВАЯ ПАНЕЛЬ: Глифы ---
        String[] glyphs = {"★", "❤", "⚔", "➔", "✔", "✖", "☀", "♫", "☠", "✦", "❖", "⚡"};
        for (int i = 0; i < glyphs.length; i++) {
            final String glyph = glyphs[i];
            int col = i % 3;
            int row = i / 3;
            this.addRenderableWidget(Button.builder(Component.literal(glyph), btn -> insertText(glyph))
                .bounds(rightPanelX + (col * 24), startY + (row * 22), 22, 20)
                .build());
        }

                // --- 5. КНОПКИ ИМПОРТА И ЭКСПОРТА ---
        this.addRenderableWidget(Button.builder(Component.literal("📋 Вставить текст"), btn -> importFromClipboard())
            .bounds(rightPanelX, startY + 95, 110, 20)
            .build());

        this.addRenderableWidget(Button.builder(Component.literal("💾 Сохранить в .txt"), btn -> exportToTxt())
            .bounds(rightPanelX, startY + 118, 110, 20)
            .build());

    }
    @Inject(method = "updateButtonVisibility", at = @At("TAIL"))
    private void onUpdateButtons(CallbackInfo ci) {
        updateStats();
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void onKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        if (event.key() == InputConstants.KEY_Z && event.hasControlDown()) {
            performUndo();
            cir.setReturnValue(true);
            return;
        }
        if (event.key() == InputConstants.KEY_BACKSPACE || event.key() == InputConstants.KEY_DELETE) {
            saveSnapshot();
        }
    }

    @Inject(method = "keyPressed", at = @At("TAIL"))
    private void afterKeyPressed(KeyEvent event, CallbackInfoReturnable<Boolean> cir) {
        updateStats();
    }

        @Unique
    private void updateStats() {
        if (this.statsLabel == null || this.pages == null || this.pages.isEmpty()) return;
        if (this.currentPage >= 0 && this.currentPage < this.pages.size()) {
            String currentText = this.pages.get(this.currentPage);
            int pageChars = currentText.length();
            int totalChars = this.pages.stream().mapToInt(String::length).sum();
            int maxBookChars = 100 * 1024;

            ChatFormatting textColor = pageChars > 240 ? ChatFormatting.RED : ChatFormatting.WHITE;
            String stats = String.format("Стр: %d/%d | Симв: %d/256 | Всего: %d/%d",
                this.currentPage + 1, this.pages.size(), pageChars, totalChars, maxBookChars);
            this.statsLabel.setMessage(Component.literal(stats).withStyle(textColor));
        }
    }


    @Unique
    private void saveSnapshot() {
        if (!undoHistory.isEmpty() && undoHistory.peek().pages().equals(this.pages)) {
            return;
        }
        if (undoHistory.size() >= MAX_HISTORY) {
            undoHistory.removeLast();
        }
        undoHistory.push(new BookSnapshot(new ArrayList<>(this.pages), this.currentPage));
    }

    @Unique
    private void performUndo() {
        if (!undoHistory.isEmpty()) {
            BookSnapshot snapshot = undoHistory.pop();
            this.pages.clear();
            this.pages.addAll(snapshot.pages());
            this.currentPage = Math.min(snapshot.pageIndex(), Math.max(0, this.pages.size() - 1));
            this.updateButtonVisibility();
            updateStats();
        }
    }

    @Unique
    private void clearCurrentPage() {
        if (this.currentPage >= 0 && this.currentPage < this.pages.size() && !this.pages.get(this.currentPage).isEmpty()) {
            saveSnapshot();
            this.pages.set(this.currentPage, "");
            updateStats();
        }
    }

    @Unique
    private void insertText(String textToInsert) {
        if (this.currentPage >= 0 && this.currentPage < this.pages.size()) {
            String current = this.pages.get(this.currentPage);
            if (current.length() + textToInsert.length() <= 1024) {
                saveSnapshot();
                this.pages.set(this.currentPage, current + textToInsert);
                updateStats();
            }
        }
    }

    @Unique
    private void importFromClipboard() {
        String clipboard = Minecraft.getInstance().keyboardHandler.getClipboard();
        List<String> importedPages = TextImporter.splitIntoPages(clipboard);

        if (!importedPages.isEmpty()) {
            saveSnapshot();
            if (this.pages.size() == 1 && this.pages.get(0).isEmpty()) {
                this.pages.clear();
            }
            for (String page : importedPages) {
                if (this.pages.size() < 100) {
                    this.pages.add(page);
                }
            }
            this.currentPage = 0;
            this.updateButtonVisibility();
            updateStats();
        }
    }

           @Unique
    private void exportToTxt() {
        Minecraft mc = Minecraft.getInstance();
        try {
            Path exportDir = mc.gameDirectory.toPath().resolve("quillmaster_books");
            Files.createDirectories(exportDir);

            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"));
            String fileName = "book_" + timestamp + ".txt";
            Path outFile = exportDir.resolve(fileName);

            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < this.pages.size(); i++) {
                sb.append("=== Страница ").append(i + 1).append(" ===\n");
                sb.append(this.pages.get(i)).append("\n\n");
            }

            Files.writeString(outFile, sb.toString(), StandardCharsets.UTF_8);

            if (this.statsLabel != null) {
                this.statsLabel.setMessage(
                    Component.literal("✔ Сохранено: quillmaster_books/" + fileName).withStyle(ChatFormatting.GREEN)
                );
            }
        } catch (Exception e) {
            if (this.statsLabel != null) {
                this.statsLabel.setMessage(
                    Component.literal("✖ Ошибка при сохранении в .txt").withStyle(ChatFormatting.RED)
                );
            }
        }
    }
}
