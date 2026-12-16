package com.weathermanipulator.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.weathermanipulator.machine.WeatherCoreBlockEntity;
import com.weathermanipulator.registry.ModRegistry;
import com.weathermanipulator.season.SeasonType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;

public class WeatherCoreRenderer implements BlockEntityRenderer<WeatherCoreBlockEntity> {
    public WeatherCoreRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(WeatherCoreBlockEntity core, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = core.getLevel();
        WeatherCoreBlockEntity.Phase phase = core.phase();
        if (level == null || phase == WeatherCoreBlockEntity.Phase.IDLE) return;

        SeasonType season = core.season();
        float time = core.ticks() + partialTick;
        float progress = phase == WeatherCoreBlockEntity.Phase.CHARGING ? Math.min(1f, time / core.chargeTicks()) : 1f;

        // Парящая эссенция над ядром: крутится и поднимается по мере зарядки.
        if (phase != WeatherCoreBlockEntity.Phase.ACTIVE) {
            ItemStack stack = new ItemStack(season == null ? ModRegistry.WEATHER_ESSENCE.get() : ModRegistry.essenceOf(season));
            float lift = season == null ? 0f : progress * 0.6f;
            pose.pushPose();
            pose.translate(0.5, 1.0 + lift + Math.sin(time * 0.1) * 0.08, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(time * (3f + progress * 9f)));
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.GROUND,
                    LightTexture.FULL_BRIGHT, overlay, pose, buffers, level, 0);
            pose.popPose();
        }
        if (season == null) return;

        float[] primary = rgb(season.primary);
        float[] secondary = rgb(season.secondary);
        long gameTime = level.getGameTime();
        boolean charging = phase == WeatherCoreBlockEntity.Phase.CHARGING;

        float fade = charging ? 1f
                : Math.min(1f, Math.max(0f, (WeatherCoreBlockEntity.ACTIVE_TICKS - time) / 40f));
        float radius = charging ? 0.03f + progress * 0.09f : 0.35f * fade;
        int height = charging ? 1 + (int) (progress * progress * 48) : 512;

        if (radius > 0.001f) {
            // Основной луч вращается в одну сторону, тонкий внутренний цветом сезона - в другую.
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1f,
                    gameTime, 1, height, primary, radius, radius * 1.8f);
            BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, -1f,
                    gameTime, 1, height, secondary, radius * 0.5f, radius * 3.2f);
        }

        VertexConsumer rings = buffers.getBuffer(RenderType.lightning());
        if (charging) {
            // Кольца сжимаются к ядру и поднимаются: энергия собирается в точку.
            for (int i = 0; i < 3; i++) {
                float t = (time * 0.04f + i / 3f) % 1f;
                ring(pose, rings, 1.0f + t * 2.5f, 3.0f * (1 - t) + 0.4f, 0.10f,
                        i % 2 == 0 ? primary : secondary, t * (0.3f + progress * 0.6f));
            }
        } else {
            // Кольца поднимаются по лучу и расширяются, затухая.
            for (int i = 0; i < 5; i++) {
                float t = (time * 0.012f + i / 5f) % 1f;
                ring(pose, rings, 1.2f + t * 70f, 0.7f + t * 2.2f, 0.12f + 0.2f * t,
                        i % 2 == 0 ? primary : secondary, (1 - t) * 0.8f * fade);
            }
        }
    }

    /** Плоское кольцо вокруг центра блока. Рисуется с обеих сторон, потому что отсечение граней включено. */
    private static void ring(PoseStack pose, VertexConsumer vc, float y, float radius, float width, float[] color, float alpha) {
        if (alpha <= 0.01f) return;
        Matrix4f m = pose.last().pose();
        float inner = Math.max(0.01f, radius - width / 2), outer = radius + width / 2;
        int segments = 40;
        for (int i = 0; i < segments; i++) {
            double a0 = i * Math.PI * 2 / segments, a1 = (i + 1) * Math.PI * 2 / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float[][] p = {
                    {0.5f + c0 * inner, 0.5f + s0 * inner}, {0.5f + c0 * outer, 0.5f + s0 * outer},
                    {0.5f + c1 * outer, 0.5f + s1 * outer}, {0.5f + c1 * inner, 0.5f + s1 * inner}};
            for (int k = 0; k < 4; k++) vertex(vc, m, p[k], y, color, alpha);
            for (int k = 3; k >= 0; k--) vertex(vc, m, p[k], y, color, alpha);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float[] xz, float y, float[] color, float alpha) {
        vc.vertex(m, xz[0], y, xz[1]).color(color[0], color[1], color[2], alpha).endVertex();
    }

    private static float[] rgb(int color) {
        return new float[]{(color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f};
    }

    @Override
    public boolean shouldRenderOffScreen(WeatherCoreBlockEntity core) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }
}
