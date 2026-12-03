package com.heldd88.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.client.registry.ClientRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * heldD88 Client - lightweight Lunar-style client for Forge 1.8.9.
 * Press Right Shift in game to open the menu.
 */
@Mod(modid = HeldD88.MODID, name = "heldD88 Client", version = "3.0.0", clientSideOnly = true)
public class HeldD88 {
    public static final String MODID = "heldd88";

    static final List<Feature> FEATURES = new ArrayList<Feature>();
    static final ClickCounter LEFT = new ClickCounter();
    static final ClickCounter RIGHT = new ClickCounter();
    static final int[] COLORS = {0xFFFFFF, 0x55FFFF, 0x55FF55, 0xFF5555, 0xFFFF55, 0xFF55FF, 0xFFAA00};
    static final String[] COLOR_NAMES = {"White", "Cyan", "Green", "Red", "Yellow", "Pink", "Orange", "Rainbow"};
    static KeyBinding keyMenu;
    static KeyBinding keyZoom;
    static boolean started = false;

    // ------------------------------------------------------------------ init

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        keyMenu = new KeyBinding("Open Menu", Keyboard.KEY_RSHIFT, "heldD88 Client");
        keyZoom = new KeyBinding("Zoom", Keyboard.KEY_C, "heldD88 Client");
        ClientRegistry.registerKeyBinding(keyMenu);
        ClientRegistry.registerKeyBinding(keyZoom);

        FEATURES.add(new Keystrokes());
        FEATURES.add(new CpsDisplay());
        FEATURES.add(new FpsDisplay());
        FEATURES.add(new PingDisplay());
        FEATURES.add(new Coordinates());
        FEATURES.add(new ArmorStatus());
        FEATURES.add(new ClockDisplay());
        FEATURES.add(new Fullbright());
        FEATURES.add(new TimeChanger());
        FEATURES.add(new Hitboxes());
        FEATURES.add(new Zoom());
        FEATURES.add(new ToggleSprint());

        loadConfig();
        MinecraftForge.EVENT_BUS.register(this);
    }

    // ---------------------------------------------------------------- events

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getMinecraft();

        while (keyMenu.isPressed()) {
            if (mc.currentScreen == null && mc.thePlayer != null) {
                mc.displayGuiScreen(new MenuScreen());
            }
        }

        if (mc.thePlayer == null || mc.theWorld == null) return;

        if (!started) {
            started = true;
            for (Feature f : FEATURES) {
                if (f.enabled) f.onEnable();
            }
        }
        for (Feature f : FEATURES) {
            if (f.enabled) f.onTick();
        }
    }

    @SubscribeEvent
    public void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        boolean active = mc.currentScreen == null && mc.thePlayer != null;
        boolean l = active && (Mouse.isButtonDown(0) || mc.gameSettings.keyBindAttack.isKeyDown());
        boolean r = active && (Mouse.isButtonDown(1) || mc.gameSettings.keyBindUseItem.isKeyDown());
        LEFT.update(l, now);
        RIGHT.update(r, now);
    }

    @SubscribeEvent
    public void onRenderWorld(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.theWorld == null) return;
        for (Feature f : FEATURES) {
            if (f.enabled) f.renderWorld(event.partialTicks);
        }
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
        GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
        for (Feature f : FEATURES) {
            if (f.hud && f.enabled) {
                f.ensurePlaced(event.resolution);
                f.render(event.resolution);
            }
        }
    }

    // ---------------------------------------------------------------- config

    static File configFile() {
        return new File(Minecraft.getMinecraft().mcDataDir, "config" + File.separator + "heldd88.properties");
    }

    static String keyOf(String s) {
        return s.replace(' ', '_');
    }

    static void loadConfig() {
        try {
            File f = configFile();
            if (!f.exists()) return;
            Properties p = new Properties();
            FileInputStream in = new FileInputStream(f);
            try {
                p.load(in);
            } finally {
                in.close();
            }
            for (Feature ft : FEATURES) {
                String k = keyOf(ft.name);
                String en = p.getProperty(k + ".enabled");
                if (en != null) ft.enabled = Boolean.parseBoolean(en);
                String sx = p.getProperty(k + ".x");
                String sy = p.getProperty(k + ".y");
                if (ft.hud && sx != null && sy != null) {
                    ft.x = Integer.parseInt(sx);
                    ft.y = Integer.parseInt(sy);
                    ft.placed = true;
                }
                for (Setting s : ft.settings) {
                    String v = p.getProperty(k + "." + keyOf(s.name));
                    if (v != null) s.load(v);
                }
            }
        } catch (Exception e) {
            // ignore broken config, defaults are used
        }
    }

    static void saveConfig() {
        try {
            Properties p = new Properties();
            for (Feature ft : FEATURES) {
                String k = keyOf(ft.name);
                p.setProperty(k + ".enabled", String.valueOf(ft.enabled));
                if (ft.hud && ft.placed) {
                    p.setProperty(k + ".x", String.valueOf(ft.x));
                    p.setProperty(k + ".y", String.valueOf(ft.y));
                }
                for (Setting s : ft.settings) {
                    p.setProperty(k + "." + keyOf(s.name), s.save());
                }
            }
            File f = configFile();
            f.getParentFile().mkdirs();
            FileOutputStream out = new FileOutputStream(f);
            try {
                p.store(out, "heldD88 Client");
            } finally {
                out.close();
            }
        } catch (Exception e) {
            // ignore, settings just will not persist
        }
    }

    // ----------------------------------------------------------- color utils

    static int hsv(float h, float s, float v) {
        int i = (int) (h * 6.0F);
        float f = h * 6.0F - i;
        float p = v * (1.0F - s);
        float q = v * (1.0F - f * s);
        float t = v * (1.0F - (1.0F - f) * s);
        float r, g, b;
        switch (i % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q; break;
        }
        return ((int) (r * 255.0F) << 16) | ((int) (g * 255.0F) << 8) | (int) (b * 255.0F);
    }

    static int rainbow() {
        float h = (System.currentTimeMillis() % 4000L) / 4000.0F;
        return hsv(h, 0.65F, 1.0F);
    }

    /** Linear mix of two ARGB colors, t = 0 gives c1, t = 1 gives c2. */
    static int mix(int c1, int c2, float t) {
        int a = (int) (((c1 >>> 24) & 255) * (1.0F - t) + ((c2 >>> 24) & 255) * t);
        int r = (int) (((c1 >>> 16) & 255) * (1.0F - t) + ((c2 >>> 16) & 255) * t);
        int g = (int) (((c1 >>> 8) & 255) * (1.0F - t) + ((c2 >>> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1.0F - t) + (c2 & 255) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // -------------------------------------------------------------- settings

    static class Setting {
        static final int BOOL = 0, NUM = 1, MODE = 2;
        final String name;
        final int type;
        boolean b;
        double v, min, max, step;
        String[] opts;
        int idx;

        Setting(String name, int type) {
            this.name = name;
            this.type = type;
        }

        static Setting bool(String n, boolean d) {
            Setting s = new Setting(n, BOOL);
            s.b = d;
            return s;
        }

        static Setting num(String n, double d, double min, double max, double step) {
            Setting s = new Setting(n, NUM);
            s.v = d;
            s.min = min;
            s.max = max;
            s.step = step;
            return s;
        }

        static Setting mode(String n, int idx, String... opts) {
            Setting s = new Setting(n, MODE);
            s.idx = idx;
            s.opts = opts;
            return s;
        }

        void cycle(int dir) {
            idx = (idx + dir + opts.length) % opts.length;
        }

        void setFraction(double f) {
            f = Math.max(0.0, Math.min(1.0, f));
            double raw = min + (max - min) * f;
            double snapped = Math.round(raw / step) * step;
            double clamped = Math.max(min, Math.min(max, snapped));
            v = Math.round(clamped * 100.0) / 100.0;
        }

        double fraction() {
            return (v - min) / (max - min);
        }

        String text() {
            if (type == BOOL) return b ? "ON" : "OFF";
            if (type == NUM) return String.format(Locale.US, step >= 1.0 ? "%.0f" : "%.1f", v);
            return opts[idx];
        }

        String save() {
            if (type == BOOL) return String.valueOf(b);
            if (type == NUM) return String.valueOf(v);
            return String.valueOf(idx);
        }

        void load(String s) {
            try {
                if (type == BOOL) b = Boolean.parseBoolean(s);
                else if (type == NUM) v = Math.max(min, Math.min(max, Double.parseDouble(s)));
                else idx = Math.max(0, Math.min(opts.length - 1, Integer.parseInt(s)));
            } catch (Exception e) {
                // keep default
            }
        }
    }

    // ------------------------------------------------------------ click cps

    static class ClickCounter {
        final ArrayDeque<Long> clicks = new ArrayDeque<Long>();
        boolean down = false;

        void update(boolean isDown, long now) {
            if (isDown && !down) clicks.addLast(now);
            down = isDown;
            while (!clicks.isEmpty() && now - clicks.peekFirst() > 1000L) clicks.removeFirst();
        }

        int cps() {
            return clicks.size();
        }
    }

    // --------------------------------------------------------------- feature

    static abstract class Feature {
        final String name;
        final String category;
        final boolean hud;
        boolean enabled;
        final List<Setting> settings = new ArrayList<Setting>();

        // HUD only
        int x, y, bw = 40, bh = 12;
        int defX = 6, defY = 6;
        boolean placed = false;
        Setting scale, background, opacity, color, shadow;

        Feature(String name, String category, boolean hud, boolean enabledByDefault) {
            this.name = name;
            this.category = category;
            this.hud = hud;
            this.enabled = enabledByDefault;
            if (hud) {
                scale = add(Setting.num("Scale", 1.0, 0.5, 2.0, 0.1));
                background = add(Setting.bool("Background", true));
                opacity = add(Setting.num("Opacity", 50.0, 0.0, 100.0, 5.0));
                color = add(Setting.mode("Text Color", 0, COLOR_NAMES));
                shadow = add(Setting.bool("Text Shadow", true));
            }
        }

        Setting add(Setting s) {
            settings.add(s);
            return s;
        }

        void setEnabled(boolean v) {
            if (v == enabled) return;
            enabled = v;
            if (v) onEnable();
            else onDisable();
        }

        void ensurePlaced(ScaledResolution sr) {
            if (placed) return;
            x = defX < 0 ? sr.getScaledWidth() + defX : defX;
            y = defY < 0 ? sr.getScaledHeight() + defY : defY;
            placed = true;
        }

        int textColor() {
            if (color.idx >= COLORS.length) return rainbow();
            return COLORS[color.idx];
        }

        int bgColor() {
            if (!background.b) return 0;
            int a = (int) (opacity.v * 2.55);
            return a << 24;
        }

        void onEnable() {
        }

        void onDisable() {
        }

        void onTick() {
        }

        void render(ScaledResolution sr) {
        }

        void renderWorld(float partialTicks) {
        }

        /** Draws a simple text panel at the module position and updates its bounds. */
        void drawPanel(List<String> lines) {
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            float s = (float) scale.v;
            int w = 0;
            for (String l : lines) w = Math.max(w, fr.getStringWidth(l));
            w += 8;
            int h = lines.size() * 10 + 3;
            bw = (int) (w * s);
            bh = (int) (h * s);
            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) y, 0.0F);
            GlStateManager.scale(s, s, 1.0F);
            int bg = bgColor();
            if (bg != 0) Gui.drawRect(0, 0, w, h, bg);
            int yy = 3;
            int tc = textColor();
            for (String l : lines) {
                fr.drawString(l, 4.0F, (float) yy, tc, shadow.b);
                yy += 10;
            }
            GlStateManager.popMatrix();
        }
    }

    // ------------------------------------------------------------- HUD mods

    static class Keystrokes extends Feature {
        final Setting mouse, showCps, space, fade;
        final float[] anim = new float[7];

        Keystrokes() {
            super("Keystrokes", "HUD", true, true);
            mouse = add(Setting.bool("Mouse Buttons", true));
            showCps = add(Setting.bool("Show CPS", true));
            space = add(Setting.bool("Spacebar", true));
            fade = add(Setting.bool("Fade Animation", true));
            defX = 6;
            defY = -100;
        }

        @Override
        void render(ScaledResolution sr) {
            Minecraft mc = Minecraft.getMinecraft();
            GameSettings gs = mc.gameSettings;
            float s = (float) scale.v;

            boolean[] down = new boolean[7];
            down[0] = gs.keyBindForward.isKeyDown();
            down[1] = gs.keyBindLeft.isKeyDown();
            down[2] = gs.keyBindBack.isKeyDown();
            down[3] = gs.keyBindRight.isKeyDown();
            down[4] = LEFT.down;
            down[5] = RIGHT.down;
            down[6] = gs.keyBindJump.isKeyDown();
            for (int i = 0; i < 7; i++) {
                float target = down[i] ? 1.0F : 0.0F;
                if (fade.b) anim[i] += (target - anim[i]) * 0.35F;
                else anim[i] = target;
            }

            int h = 46;
            int cy = 48;
            if (mouse.b) {
                h = cy + 22;
                cy += 24;
            }
            if (space.b) {
                h = cy + 16;
            }
            bw = (int) (70 * s);
            bh = (int) (h * s);

            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) y, 0.0F);
            GlStateManager.scale(s, s, 1.0F);

            key(24, 0, 22, 22, "W", anim[0]);
            key(0, 24, 22, 22, "A", anim[1]);
            key(24, 24, 22, 22, "S", anim[2]);
            key(48, 24, 22, 22, "D", anim[3]);

            cy = 48;
            if (mouse.b) {
                mouseKey(0, cy, "LMB", LEFT, anim[4]);
                mouseKey(36, cy, "RMB", RIGHT, anim[5]);
                cy += 24;
            }
            if (space.b) {
                float a = anim[6];
                Gui.drawRect(0, cy, 70, cy + 16, mix(bgColor(), 0xB0FFFFFF, a));
                int lc = 0xFF000000 | mix(textColor(), 0x000000, a);
                Gui.drawRect(23, cy + 7, 47, cy + 8, lc);
            }
            GlStateManager.popMatrix();
        }

        private void key(int kx, int ky, int w, int h, String label, float a) {
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            Gui.drawRect(kx, ky, kx + w, ky + h, mix(bgColor(), 0xB0FFFFFF, a));
            int c = mix(textColor(), 0x000000, a);
            fr.drawString(label, (float) (kx + (w - fr.getStringWidth(label)) / 2), (float) (ky + (h - 8) / 2), c,
                    shadow.b && a < 0.5F);
        }

        private void mouseKey(int kx, int ky, String label, ClickCounter cc, float a) {
            FontRenderer fr = Minecraft.getMinecraft().fontRendererObj;
            int w = 34, h = 22;
            Gui.drawRect(kx, ky, kx + w, ky + h, mix(bgColor(), 0xB0FFFFFF, a));
            int c = mix(textColor(), 0x000000, a);
            boolean sh = shadow.b && a < 0.5F;
            if (showCps.b) {
                fr.drawString(label, (float) (kx + (w - fr.getStringWidth(label)) / 2), (float) (ky + 3), c, sh);
                String t = cc.cps() + " CPS";
                GlStateManager.pushMatrix();
                GlStateManager.translate((float) (kx + w / 2), (float) (ky + 12), 0.0F);
                GlStateManager.scale(0.75F, 0.75F, 1.0F);
                fr.drawString(t, -fr.getStringWidth(t) / 2.0F, 0.0F, c, sh);
                GlStateManager.popMatrix();
            } else {
                fr.drawString(label, (float) (kx + (w - fr.getStringWidth(label)) / 2), (float) (ky + 7), c, sh);
            }
        }
    }

    static class CpsDisplay extends Feature {
        final Setting showRight;

        CpsDisplay() {
            super("CPS", "HUD", true, true);
            showRight = add(Setting.bool("Show Right Click", true));
            defX = 6;
            defY = 32;
        }

        @Override
        void render(ScaledResolution sr) {
            List<String> l = new ArrayList<String>();
            l.add(showRight.b ? "CPS: " + LEFT.cps() + " | " + RIGHT.cps() : "CPS: " + LEFT.cps());
            drawPanel(l);
        }
    }

    static class FpsDisplay extends Feature {
      
