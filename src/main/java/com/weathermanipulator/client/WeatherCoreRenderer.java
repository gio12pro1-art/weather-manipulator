package com.weathermanipulator.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.weathermanipulator.machine.WeatherCoreBlockEntity;
import com.weathermanipulator.registry.ModRegistry;
import com.weathermanipulator.season.SeasonType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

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

        // Вертикальный луч: тонкий при зарядке, мощный после смены сезона с плавным угасанием.
        float radius;
        int height;
        if (phase == WeatherCoreBlockEntity.Phase.CHARGING) {
            radius = 0.03f + progress * 0.09f;
            height = 1 + (int) (progress * progress * 48);
        } else {
            float fade = Math.min(1f, Math.max(0f, (WeatherCoreBlockEntity.ACTIVE_TICKS - time) / 40f));
            radius = 0.35f * fade;
            height = 512;
        }
        if (radius <= 0.001f) return;
        int color = (core.ticks() / 10) % 2 == 0 ? season.primary : season.secondary;
        var rgb = SeasonType.rgb(color);
        BeaconRenderer.renderBeaconBeam(pose, buffers, BeaconRenderer.BEAM_LOCATION, partialTick, 1f,
                level.getGameTime(), 1, height, new float[]{rgb.x(), rgb.y(), rgb.z()}, radius, radius * 1.8f);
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
