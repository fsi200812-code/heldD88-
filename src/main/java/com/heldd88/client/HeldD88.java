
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
        FpsDisplay() {
            super("FPS", "HUD", true, true);
            defX = 6;
            defY = 6;
        }

        @Override
        void render(ScaledResolution sr) {
            List<String> l = new ArrayList<String>();
            l.add("FPS: " + Minecraft.getDebugFPS());
            drawPanel(l);
        }
    }

    static class PingDisplay extends Feature {
        PingDisplay() {
            super("Ping", "HUD", true, true);
            defX = 6;
            defY = 19;
        }

        @Override
        void render(ScaledResolution sr) {
            Minecraft mc = Minecraft.getMinecraft();
            int ping = -1;
            if (mc.getNetHandler() != null) {
                NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
                if (info != null) ping = info.getResponseTime();
            }
            List<String> l = new ArrayList<String>();
            l.add("Ping: " + (ping < 0 ? "--" : ping + " ms"));
            drawPanel(l);
        }
    }

    static class Coordinates extends Feature {
        final Setting direction;

        Coordinates() {
            super("Coordinates", "HUD", true, false);
            direction = add(Setting.bool("Show Direction", true));
            defX = 6;
            defY = 45;
        }

        @Override
        void render(ScaledResolution sr) {
            EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
            List<String> l = new ArrayList<String>();
            l.add(String.format(Locale.US, "XYZ: %.1f / %.1f / %.1f", p.posX, p.posY, p.posZ));
            if (direction.b) {
                l.add("Facing: " + EnumFacing.fromAngle(p.rotationYaw).getName().toUpperCase(Locale.US));
            }
            drawPanel(l);
        }
    }

    static class ClockDisplay extends Feature {
        final Setting h24;
        final SimpleDateFormat fmt24 = new SimpleDateFormat("HH:mm:ss", Locale.US);
        final SimpleDateFormat fmt12 = new SimpleDateFormat("hh:mm:ss a", Locale.US);

        ClockDisplay() {
            super("Clock", "HUD", true, false);
            h24 = add(Setting.bool("24 Hour", true));
            defX = 6;
            defY = 71;
        }

        @Override
        void render(ScaledResolution sr) {
            List<String> l = new ArrayList<String>();
            l.add((h24.b ? fmt24 : fmt12).format(new Date()));
            drawPanel(l);
        }
    }

    static class ArmorStatus extends Feature {
        final Setting held, durability;

        ArmorStatus() {
            super("Armor Status", "HUD", true, false);
            held = add(Setting.bool("Show Held Item", true));
            durability = add(Setting.bool("Durability", true));
            defX = -80;
            defY = 6;
        }

        @Override
        void render(ScaledResolution sr) {
            Minecraft mc = Minecraft.getMinecraft();
            EntityPlayerSP p = mc.thePlayer;
            FontRenderer fr = mc.fontRendererObj;
            List<ItemStack> items = new ArrayList<ItemStack>();
            if (held.b && p.getHeldItem() != null) items.add(p.getHeldItem());
            for (int i = 3; i >= 0; i--) {
                ItemStack st = p.inventory.armorInventory[i];
                if (st != null) items.add(st);
            }
            float s = (float) scale.v;

            if (items.isEmpty()) {
                // keep it draggable while the menu is open
                bw = (int) (46 * s);
                bh = (int) (18 * s);
                if (mc.currentScreen instanceof MenuScreen) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate((float) x, (float) y, 0.0F);
                    GlStateManager.scale(s, s, 1.0F);
                    Gui.drawRect(0, 0, 46, 18, 0x40FFFFFF);
                    fr.drawString("Armor", 8, 5, 0xFFFFFF);
                    GlStateManager.popMatrix();
                }
                return;
            }

            int w = 22 + (durability.b ? 34 : 0);
            int h = items.size() * 18 + 2;
            bw = (int) (w * s);
            bh = (int) (h * s);

            GlStateManager.pushMatrix();
            GlStateManager.translate((float) x, (float) y, 0.0F);
            GlStateManager.scale(s, s, 1.0F);
            int bg = bgColor();
            if (bg != 0) Gui.drawRect(0, 0, w, h, bg);

            RenderHelper.enableGUIStandardItemLighting();
            for (int i = 0; i < items.size(); i++) {
                ItemStack st = items.get(i);
                int iy = 1 + i * 18;
                mc.getRenderItem().renderItemAndEffectIntoGUI(st, 2, iy);
                mc.getRenderItem().renderItemOverlays(fr, st, 2, iy);
            }
            RenderHelper.disableStandardItemLighting();

            if (durability.b) {
                int tc = textColor();
                for (int i = 0; i < items.size(); i++) {
                    ItemStack st = items.get(i);
                    if (st.isItemStackDamageable()) {
                        int left = st.getMaxDamage() - st.getItemDamage();
                        fr.drawString(String.valueOf(left), 22.0F, (float) (1 + i * 18 + 5), tc, shadow.b);
                    }
                }
            }
            GlStateManager.popMatrix();
        }
    }

    // ------------------------------------------------------- visual / utility

    static class Fullbright extends Feature {
        final Setting brightness;
        float saved = 1.0F;

        Fullbright() {
            super("Fullbright", "Visual", false, false);
            brightness = add(Setting.num("Brightness", 100.0, 10.0, 100.0, 10.0));
        }

        @Override
        void onEnable() {
            saved = Math.min(Minecraft.getMinecraft().gameSettings.gammaSetting, 1.0F);
        }

        @Override
        void onTick() {
            Minecraft.getMinecraft().gameSettings.gammaSetting = (float) brightness.v;
        }

        @Override
        void onDisable() {
            Minecraft.getMinecraft().gameSettings.gammaSetting = saved;
        }
    }

    static class TimeChanger extends Feature {
        static final long[] PRESETS = {0L, 23000L, 1000L, 6000L, 12000L, 13000L, 18000L};
        final Setting mode, time;

        TimeChanger() {
            super("Time Changer", "Visual", false, false);
            mode = add(Setting.mode("Preset", 0, "Custom", "Sunrise", "Day", "Noon", "Sunset", "Night", "Midnight"));
            time = add(Setting.num("Custom Time", 6000.0, 0.0, 24000.0, 500.0));
        }

        @Override
        void onTick() {
            long t = mode.idx == 0 ? (long) time.v : PRESETS[mode.idx];
            Minecraft.getMinecraft().theWorld.setWorldTime(t);
        }
    }

    static class Hitboxes extends Feature {
        final Setting color, lineWidth, playersOnly, showSelf, eyeHeight, lookDir, walls;

        Hitboxes() {
            super("Hitboxes", "Visual", false, false);
            color = add(Setting.mode("Color", 0, COLOR_NAMES));
            lineWidth = add(Setting.num("Line Width", 2.0, 1.0, 5.0, 0.5));
            playersOnly = add(Setting.bool("Players Only", true));
            showSelf = add(Setting.bool("Show Self (3rd person)", true));
            eyeHeight = add(Setting.bool("Eye Height Line", true));
            lookDir = add(Setting.bool("Look Direction", true));
            walls = add(Setting.bool("Through Walls", false));
        }

        @Override
        void renderWorld(float pt) {
            Minecraft mc = Minecraft.getMinecraft();
            double vx = mc.getRenderManager().viewerPosX;
            double vy = mc.getRenderManager().viewerPosY;
            double vz = mc.getRenderManager().viewerPosZ;
            int rgb = color.idx >= COLORS.length ? rainbow() : COLORS[color.idx];
            float cr = ((rgb >> 16) & 255) / 255.0F;
            float cg = ((rgb >> 8) & 255) / 255.0F;
            float cb = (rgb & 255) / 255.0F;

            GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_LINE_BIT | GL11.GL_COLOR_BUFFER_BIT);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            if (walls.b) GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glLineWidth((float) lineWidth.v);

            for (Object obj : mc.theWorld.loadedEntityList) {
                Entity e = (Entity) obj;
                if (e.isDead) continue;
                if (e == mc.thePlayer && (!showSelf.b || mc.gameSettings.thirdPersonView == 0)) continue;
                if (playersOnly.b && !(e instanceof net.minecraft.entity.player.EntityPlayer)) continue;

                double ix = e.lastTickPosX + (e.posX - e.lastTickPosX) * pt;
                double iy = e.lastTickPosY + (e.posY - e.lastTickPosY) * pt;
                double iz = e.lastTickPosZ + (e.posZ - e.lastTickPosZ) * pt;
                double bs = e.getCollisionBorderSize();
                AxisAlignedBB bb = e.getEntityBoundingBox().expand(bs, bs, bs)
                        .offset(ix - e.posX - vx, iy - e.posY - vy, iz - e.posZ - vz);

                GL11.glColor4f(cr, cg, cb, 1.0F);
                drawBox(bb);

                if (e instanceof EntityLivingBase) {
                    double eyeY = iy + e.getEyeHeight() - vy;
                    if (eyeHeight.b) {
                        GL11.glColor4f(1.0F, 0.2F, 0.2F, 1.0F);
                        GL11.glBegin(GL11.GL_LINES);
                        line(bb.minX, eyeY, bb.minZ, bb.maxX, eyeY, bb.minZ);
                        line(bb.maxX, eyeY, bb.minZ, bb.maxX, eyeY, bb.maxZ);
                        line(bb.maxX, eyeY, bb.maxZ, bb.minX, eyeY, bb.maxZ);
                        line(bb.minX, eyeY, bb.maxZ, bb.minX, eyeY, bb.minZ);
                        GL11.glEnd();
                    }
                    if (lookDir.b) {
                        Vec3 look = e.getLook(pt);
                        double cx = (bb.minX + bb.maxX) / 2.0;
                        double cz = (bb.minZ + bb.maxZ) / 2.0;
                        GL11.glColor4f(0.3F, 0.5F, 1.0F, 1.0F);
                        GL11.glBegin(GL11.GL_LINES);
                        line(cx, eyeY, cz, cx + look.xCoord * 2.0, eyeY + look.yCoord * 2.0, cz + look.zCoord * 2.0);
                        GL11.glEnd();
                    }
                }
            }
            GL11.glPopAttrib();
        }

        private void drawBox(AxisAlignedBB b) {
            GL11.glBegin(GL11.GL_LINES);
            line(b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ);
            line(b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ);
            line(b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ);
            line(b.minX, b.minY, b.maxZ, b.minX, b.minY, b.minZ);
            line(b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ);
            line(b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ);
            line(b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ);
            line(b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ);
            line(b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ);
            line(b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ);
            line(b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ);
            line(b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ);
            GL11.glEnd();
        }

        private void line(double x1, double y1, double z1, double x2, double y2, double z2) {
            GL11.glVertex3d(x1, y1, z1);
            GL11.glVertex3d(x2, y2, z2);
        }
    }

    static class Zoom extends Feature {
        final Setting factor, smooth;
        boolean zooming = false;
        float savedFov = 70.0F;
        boolean savedSmooth = false;

        Zoom() {
            super("Zoom", "Visual", false, false);
            factor = add(Setting.num("Zoom Factor", 4.0, 1.5, 10.0, 0.5));
            smooth = add(Setting.bool("Smooth Camera", true));
        }

        @Override
        void onTick() {
            Minecraft mc = Minecraft.getMinecraft();
            boolean down = keyZoom.isKeyDown() && mc.currentScreen == null;
            if (down && !zooming) {
                zooming = true;
                savedFov = mc.gameSettings.fovSetting;
                savedSmooth = mc.gameSettings.smoothCamera;
                mc.gameSettings.fovSetting = savedFov / (float) factor.v;
                if (smooth.b) mc.gameSettings.smoothCamera = true;
            } else if (!down && zooming) {
                restore(mc);
            }
        }

        void restore(Minecraft mc) {
            zooming = false;
            mc.gameSettings.fovSetting = savedFov;
            mc.gameSettings.smoothCamera = savedSmooth;
        }

        @Override
        void onDisable() {
            if (zooming) restore(Minecraft.getMinecraft());
        }
    }

    static class ToggleSprint extends Feature {
        ToggleSprint() {
            super("Toggle Sprint", "Utility", false, false);
        }

        @Override
        void onTick() {
            EntityPlayerSP p = Minecraft.getMinecraft().thePlayer;
            if (p.movementInput.moveForward > 0.0F && !p.isSneaking() && !p.isCollidedHorizontally
                    && !p.isUsingItem() && p.getFoodStats().getFoodLevel() > 6) {
                p.setSprinting(true);
            }
        }
    }

    // ------------------------------------------------------------------ menu

    public static class MenuScreen extends GuiScreen {
        static final int CARD_W = 122, CARD_H = 38, GAP = 6;
        static final String[] TABS = {"HUD", "Visual", "Utility"};

        String tab = "HUD";
        Feature selected = null;
        Feature dragging = null;
        int dragDX, dragDY;
        Setting slider = null;
        int barX, barW;
        int px, py, pw, ph;
        int scroll = 0;

        @Override
        public boolean doesGuiPauseGame() {
            return false;
        }

        @Override
        public void onGuiClosed() {
            saveConfig();
        }

        static boolean in(int mx, int my, int x1, int y1, int x2, int y2) {
            return mx >= x1 && mx < x2 && my >= y1 && my < y2;
        }

        void layout() {
            pw = Math.min(340, width - 8);
            ph = Math.min(240, height - 8);
            px = (width - pw) / 2;
            py = (height - ph) / 2;
        }

        List<Feature> inTab() {
            List<Feature> l = new ArrayList<Feature>();
            for (Feature f : FEATURES) {
                if (f.category.equals(tab)) l.add(f);
            }
            return l;
        }

        int contentX() {
            return px + 82;
        }

        int contentY() {
            return py + 32;
        }

        int contentW() {
            return pw - 90;
        }

        int cardX(int i) {
            return contentX() + (i % 2) * (CARD_W + GAP);
        }

        int cardY(int i) {
            return contentY() + (i / 2) * (CARD_H + GAP);
        }

        int visRows() {
            return Math.max(3, (ph - 32 - 24 - 8) / 20);
        }

        int rowY(int r) {
            return contentY() + 24 + (r - scroll) * 20;
        }

        int totalRows() {
            return selected == null ? 0 : selected.settings.size() + 1;
        }

        void clampScroll() {
            int maxScroll = Math.max(0, totalRows() - visRows());
            scroll = Math.max(0, Math.min(maxScroll, scroll));
        }

        // ---------------------------------------------------------- drawing

        @Override
        public void drawScreen(int mx, int my, float pt) {
            layout();
            FontRenderer fr = mc.fontRendererObj;

            Gui.drawRect(0, 0, width, height, 0x50000000);

            // outlines around draggable HUD elements
            for (Feature f : FEATURES) {
                if (f.hud && f.enabled) {
                    int c = f == dragging ? 0xFFFFFF55 : 0x9055FFFF;
                    Gui.drawRect(f.x - 1, f.y - 1, f.x + f.bw + 1, f.y, c);
                    Gui.drawRect(f.x - 1, f.y + f.bh, f.x + f.bw + 1, f.y + f.bh + 1, c);
                    Gui.drawRect(f.x - 1, f.y, f.x, f.y + f.bh, c);
                    Gui.drawRect(f.x + f.bw, f.y, f.x + f.bw + 1, f.y + f.bh, c);
                }
            }

            Gui.drawRect(px, py, px + pw, py + ph, 0xF0141821);
            Gui.drawRect(px, py, px + pw, py + 24, 0xFF1C2230);
            Gui.drawRect(px, py + 24, px + pw, py + 25, 0xFF55FFFF);
            fr.drawStringWithShadow("heldD88 Client", px + 8, py + 8, 0x55FFFF);
            String hint = "RShift: close  |  drag HUD to move";
            if (pw >= 320) fr.drawString(hint, px + pw - fr.getStringWidth(hint) - 8, py + 8, 0x8892A6);

            for (int i = 0; i < TABS.length; i++) {
                int ty = py + 32 + i * 24;
                boolean act = TABS[i].equals(tab);
                boolean hov = in(mx, my, px + 6, ty, px + 74, ty + 20);
                Gui.drawRect(px + 6, ty, px + 74, ty + 20, act ? 0xFF2D3A57 : (hov ? 0xFF222B40 : 0xFF1C2230));
                if (act) Gui.drawRect(px + 6, ty, px + 8, ty + 20, 0xFF55FFFF);
                fr.drawString(TABS[i], px + 14, ty + 6, act ? 0xFFFFFF : 0xAAB4C8);
            }

            int ry = py + ph - 26;
            boolean rh = in(mx, my, px + 6, ry, px + 74, ry + 18);
            Gui.drawRect(px + 6, ry, px + 74, ry + 18, rh ? 0xFF4A2F2F : 0xFF2A2024);
            fr.drawString("Reset HUD", px + 14, ry + 5, 0xFF8888);

            if (selected == null) drawGrid(mx, my);
            else drawSettings(mx, my);

            super.drawScreen(mx, my, pt);
        }

        void drawGrid(int mx, int my) {
            FontRenderer fr = mc.fontRendererObj;
            List<Feature> l = inTab();
            for (int i = 0; i < l.size(); i++) {
                Feature f = l.get(i);
                int x = cardX(i), y = cardY(i);
                boolean hov = in(mx, my, x, y, x + CARD_W, y + CARD_H);
                Gui.drawRect(x, y, x + CARD_W, y + CARD_H, hov ? 0xFF283249 : 0xFF1E2535);
                Gui.drawRect(x, y, x + 2, y + CARD_H, f.enabled ? 0xFF55FF55 : 0xFF444C5E);
                fr.drawStringWithShadow(f.name, x + 8, y + 7, 0xFFFFFF);
                fr.drawString(f.enabled ? "Enabled" : "Disabled", x + 8, y + 22, f.enabled ? 0x55FF55 : 0x8892A6);
                if (!f.settings.isEmpty()) {
                    int bx = x + CARD_W - 40, by = y + CARD_H - 17;
                    boolean bh = in(mx, my, bx, by, bx + 34, by + 13);
                    Gui.drawRect(bx, by, bx + 34, by + 13, bh ? 0xFF3A4A6B : 0xFF2B3550);
                    fr.drawString("Edit", bx + 9, by + 3, 0xFFFFFF);
                }
            }
        }

        void drawSettings(int mx, int my) {
            FontRenderer fr = mc.fontRendererObj;
            int cx = contentX(), cy = contentY(), cw = contentW();
            clampScroll();

            boolean bh = in(mx, my, cx, cy, cx + 50, cy + 16);
            Gui.drawRect(cx, cy, cx + 50, cy + 16, bh ? 0xFF3A4A6B : 0xFF2B3550);
            fr.drawString("< Back", cx + 8, cy + 4, 0xFFFFFF);
            fr.drawStringWithShadow(selected.name, cx + 60, cy + 4, 0x55FFFF);

            int rows = totalRows();
            int vis = visRows();
            if (rows > vis) {
                boolean uh = in(mx, my, cx + cw - 52, cy, cx + cw - 28, cy + 16);
                boolean dh = in(mx, my, cx + cw - 26, cy, cx + cw - 2, cy + 16);
                Gui.drawRect(cx + cw - 52, cy, cx + cw - 28, cy + 16, uh ? 0xFF3A4A6B : 0xFF2B3550);
                Gui.drawRect(cx + cw - 26, cy, cx + cw - 2, cy + 16, dh ? 0xFF3A4A6B : 0xFF2B3550);
                fr.drawString("Up", cx + cw - 46, cy + 4, 0xFFFFFF);
                fr.drawString("Dn", cx + cw - 20, cy + 4, 0xFFFFFF);
            }

            for (int r = scroll; r < Math.min(rows, scroll + vis); r++) {
                int y = rowY(r);
                Gui.drawRect(cx, y, cx + cw, y + 18, 0xFF1E2535);
                if (r == 0) {
                    fr.drawString("Enabled", cx + 6, y + 5, 0xFFFFFF);
                    drawPill(cx + cw - 34, y + 3, selected.enabled);
                    continue;
                }
                Setting s = selected.settings.get(r - 1);
                fr.drawString(s.name, cx + 6, y + 5, 0xFFFFFF);
                if (s.type == Setting.BOOL) {
                    drawPill(cx + cw - 34, y + 3, s.b);
                } else if (s.type == Setting.MODE) {
                    int bx = cx + cw - 90;
                    boolean hov = in(mx, my, bx, y + 2, bx + 84, y + 16);
                    Gui.drawRect(bx, y + 2, bx + 84, y + 16, hov ? 0xFF3A4A6B : 0xFF2B3550);
                    String t = s.text();
                    fr.drawString(t, bx + (84 - fr.getStringWidth(t)) / 2, y + 5, 0xFFFFFF);
                } else {
                    int bx = cx + cw - 124;
                    int bw = 76;
                    Gui.drawRect(bx, y + 7, bx + bw, y + 11, 0xFF2B3550);
                    int filled = (int) (bw * s.fraction());
                    Gui.drawRect(bx, y + 7, bx + filled, y + 11, 0xFF55FFFF);
                    Gui.drawRect(bx + filled - 2, y + 4, bx + filled + 2, y + 14, 0xFFFFFFFF);
                    String t = s.text();
                    fr.drawString(t, cx + cw - 40, y + 5, 0xCFD6E4);
                }
            }
        }

        void drawPill(int x, int y, boolean on) {
            FontRenderer fr = mc.fontRendererObj;
            Gui.drawRect(x, y, x + 28, y + 12, on ? 0xFF2E7D32 : 0xFF444C5E);
            String t = on ? "ON" : "OFF";
            fr.drawString(t, x + (28 - fr.getStringWidth(t)) / 2, y + 2, 0xFFFFFF);
        }

        // ----------------------------------------------------------- input

        @Override
        public void handleMouseInput() throws IOException {
            super.handleMouseInput();
            int dw = Mouse.getEventDWheel();
            if (dw != 0 && selected != null) {
                scroll += dw > 0 ? -1 : 1;
                clampScroll();
            }
        }

        @Override
        protected void keyTyped(char c, int code) throws IOException {
            if (code == keyMenu.getKeyCode() || code == Keyboard.KEY_RSHIFT) {
                mc.displayGuiScreen(null);
                return;
            }
            super.keyTyped(c, code);
        }

        @Override
        protected void mouseClicked(int mx, int my, int btn) throws IOException {
            super.mouseClicked(mx, my, btn);
            if (btn != 0 && btn != 1) return;
            layout();

            // click outside the panel: drag a HUD element
            if (!in(mx, my, px, py, px + pw, py + ph)) {
                if (btn == 0) {
                    for (int i = FEATURES.size() - 1; i >= 0; i--) {
                        Feature f = FEATURES.get(i);
                        if (f.hud && f.enabled && in(mx, my, f.x, f.y, f.x + f.bw, f.y + f.bh)) {
                            dragging = f;
                            dragDX = mx - f.x;
                            dragDY = my - f.y;
                            break;
                        }
                    }
                }
                return;
            }

            // tabs
            for (int i = 0; i < TABS.length; i++) {
                int ty = py + 32 + i * 24;
                if (in(mx, my, px + 6, ty, px + 74, ty + 20)) {
                    tab = TABS[i];
                    selected = null;
                    scroll = 0;
                    return;
                }
            }

            // reset HUD positions
            int ry = py + ph - 26;
            if (in(mx, my, px + 6, ry, px + 74, ry + 18)) {
                for (Feature f : FEATURES) {
                    if (f.hud) f.placed = false;
                }
                return;
            }

            if (selected == null) clickGrid(mx, my, btn);
            else clickSettings(mx, my, btn);
        }

        void clickGrid(int mx, int my, int btn) {
            List<Feature> l = inTab();
            for (int i = 0; i < l.size(); i++) {
                Feature f = l.get(i);
                int x = cardX(i), y = cardY(i);
                if (!in(mx, my, x, y, x + CARD_W, y + CARD_H)) continue;
                int bx = x + CARD_W - 40, by = y + CARD_H - 17;
                boolean gear = !f.settings.isEmpty() && in(mx, my, bx, by, bx + 34, by + 13);
                if (gear || (btn == 1 && !f.settings.isEmpty())) {
                    selected = f;
                    scroll = 0;
                } else if (btn == 0) {
                    f.setEnabled(!f.enabled);
                }
                return;
            }
        }

        void clickSettings(int mx, int my, int btn) {
            int cx = contentX(), cy = contentY(), cw = contentW();
            if (in(mx, my, cx, cy, cx + 50, cy + 16)) {
                selected = null;
                scroll = 0;
                return;
            }
            int rows = totalRows();
            int vis = visRows();
            if (rows > vis) {
                if (in(mx, my, cx + cw - 52, cy, cx + cw - 28, cy + 16)) {
                    scroll--;
                    clampScroll();
                    return;
                }
                if (in(mx, my, cx + cw - 26, cy, cx + cw - 2, cy + 16)) {
                    scroll++;
                    clampScroll();
                    return;
                }
            }
            for (int r = scroll; r < Math.min(rows, scroll + vis); r++) {
                int y = rowY(r);
                if (!in(mx, my, cx, y, cx + cw, y + 18)) continue;
                if (r == 0) {
                    selected.setEnabled(!selected.enabled);
                    return;
                }
                Setting s = selected.settings.get(r - 1);
                if (s.type == Setting.BOOL) {
                    s.b = !s.b;
                } else if (s.type == Setting.MODE) {
                    s.cycle(btn == 1 ? -1 : 1);
                } else {
                    barX = cx + cw - 124;
                    barW = 76;
                    slider = s;
                    s.setFraction((mx - barX) / (double) barW);
                }
                return;
            }
        }

        @Override
        protected void mouseClickMove(int mx, int my, int btn, long time) {
            if (dragging != null) {
                dragging.x = Math.max(0, Math.min(width - dragging.bw, mx - dragDX));
                dragging.y = Math.max(0, Math.min(height - dragging.bh, my - dragDY));
                dragging.placed = true;
            }
            if (slider != null) {
                slider.setFraction((mx - barX) / (double) barW);
            }
        }

        @Override
        protected void mouseReleased(int mx, int my, int state) {
            super.mouseReleased(mx, my, state);
            dragging = null;
            slider = null;
        }
    }
}
