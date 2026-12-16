package com.weathermanipulator.machine;

import com.weathermanipulator.Config;
import com.weathermanipulator.block.WeatherCoreBlock;
import com.weathermanipulator.registry.ModRegistry;
import com.weathermanipulator.season.SeasonType;
import com.weathermanipulator.season.SereneSeasonsBridge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.annotation.Nullable;
import java.util.List;

/**
 * IDLE -> WAITING (принята Weather Essence) -> CHARGING (принята эссенция сезона)
 * -> ACTIVE (сезон сменён, луч) -> IDLE. Вся логика серверная; клиент получает только
 * фазу, таймер и сезон для эффектов.
 *
 * Эссенция списывается из мира в момент приёма и "лежит" в ядре. Возвращается она только
 * при отмене, таймауте или разрушении ядра, причём фаза меняется ДО выброса предмета,
 * поэтому дублирование невозможно.
 */
public class WeatherCoreBlockEntity extends BlockEntity implements MenuProvider {
    public enum Phase { IDLE, WAITING, CHARGING, ACTIVE }

    public static final int ACTIVE_TICKS = 160;
    private static final String REJECTED = "weathermanipulator.rejected";

    private Phase phase = Phase.IDLE;
    private int ticks;
    private int chargeTicks = 120;
    @Nullable private SeasonType season;

    public static final int SLOT_WEATHER = 0;
    public static final int SLOT_SEASON = 1;
    public static final int DATA_COUNT = 7;

    /** Слоты экрана. Содержимое хранится в блоке, поэтому закрытие экрана ничего не выбрасывает. */
    private final SimpleContainer items = new SimpleContainer(2);
    private int statusProblems;
    private boolean statusSky = true;
    private boolean statusDim = true;
    private int statusCooldown;

    /** Данные для экрана. Значения уходят клиенту как short, поэтому все меньше 32768. */
    public final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> phase.ordinal();
                case 1 -> season == null ? -1 : season.ordinal();
                case 2 -> progressPermille();
                case 3 -> secondsLeft();
                case 4 -> statusCooldown;
                case 5 -> statusProblems;
                case 6 -> (statusSky ? 1 : 0) | (statusDim ? 2 : 0);
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) { }

        @Override
        public int getCount() { return DATA_COUNT; }
    };

    public WeatherCoreBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistry.CORE_ENTITY.get(), pos, state);
        items.addListener(container -> setChanged());
    }

    public Phase phase() { return phase; }
    public int ticks() { return ticks; }
    public int chargeTicks() { return chargeTicks; }
    @Nullable public SeasonType season() { return season; }

    // ---------------------------------------------------------------- сервер

    public static void serverTick(Level level, BlockPos pos, BlockState state, WeatherCoreBlockEntity core) {
        if (!(level instanceof ServerLevel server)) return;
        switch (core.phase) {
            case IDLE -> core.scanItems(server);
            case WAITING -> {
                core.ticks++;
                core.setChanged();
                if (core.ticks >= Config.WAIT_SECONDS.get() * 20) {
                    core.abort(server, "message.weathermanipulator.timeout");
                } else {
                    core.scanItems(server);
                }
            }
            case CHARGING -> core.tickCharging(server);
            case ACTIVE -> {
                core.ticks++;
                core.setChanged();
                if (core.ticks >= ACTIVE_TICKS) core.finish(server);
            }
        }
    }

    private void scanItems(ServerLevel level) {
        if (level.getGameTime() % 4 != 0) return;
        BlockPos p = worldPosition;
        AABB intake = new AABB(p.getX(), p.getY() + 0.5, p.getZ(), p.getX() + 1, p.getY() + 1.75, p.getZ() + 1);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, intake,
                e -> e.isAlive() && !e.getTags().contains(REJECTED));

        // Сначала Weather Essence: обе эссенции могли прилететь в один тик.
        if (phase == Phase.IDLE) {
            for (ItemEntity item : items) {
                if (item.getItem().is(ModRegistry.WEATHER_ESSENCE.get())) {
                    acceptWeather(level, item);
                    break;
                }
            }
        }
        for (ItemEntity item : items) {
            if (!item.isAlive() || item.getTags().contains(REJECTED)) continue;
            if (phase != Phase.IDLE && phase != Phase.WAITING) return;
            SeasonType type = ModRegistry.seasonOf(item.getItem());
            if (type != null) {
                if (phase == Phase.WAITING) acceptSeason(level, item, type);
                else reject(level, item, "message.weathermanipulator.need_weather");
            } else if (item.getItem().is(ModRegistry.WEATHER_ESSENCE.get())) {
                if (phase == Phase.WAITING) reject(level, item, "message.weathermanipulator.need_season");
            } else {
                reject(level, item, "message.weathermanipulator.wrong_item");
            }
        }
    }

    /** Общие проверки перед приёмом любой эссенции. Возвращает null, если всё в порядке. */
    @Nullable
    private Component findError(ServerLevel level) {
        if (!SereneSeasonsBridge.isSupportedDimension(level)) {
            return Component.translatable("message.weathermanipulator.dimension");
        }
        List<MachineStructure.Problem> problems = MachineStructure.check(level, worldPosition);
        if (!problems.isEmpty()) return describe(problems);
        if (Config.REQUIRE_OPEN_SKY.get() && !level.canSeeSky(worldPosition.above())) {
            return Component.translatable("message.weathermanipulator.no_sky");
        }
        long wait = CooldownData.get(level).remaining(level.getGameTime());
        if (wait > 0) return Component.translatable("message.weathermanipulator.cooldown", (wait + 19) / 20);
        return null;
    }

    private static Component describe(List<MachineStructure.Problem> problems) {
        MachineStructure.Problem first = problems.get(0);
        Component what = first.expected() == null
                ? Component.translatable("message.weathermanipulator.air")
                : first.expected().getName();
        BlockPos pos = first.pos();
        return Component.translatable("message.weathermanipulator.broken",
                what, pos.getX(), pos.getY(), pos.getZ(), problems.size());
    }

    private void acceptWeather(ServerLevel level, ItemEntity item) {
        Component error = findError(level);
        if (error != null) {
            reject(level, item, error);
            return;
        }
        consumeOne(item);
        setPhase(Phase.WAITING);
        play(level, ModRegistry.SOUND_ACCEPT.get(), 1f, 1f);
        tell(level, item.getOwner(), Component.translatable("message.weathermanipulator.waiting").withStyle(ChatFormatting.AQUA));
    }

    private void acceptSeason(ServerLevel level, ItemEntity item, SeasonType type) {
        Component error = findError(level);
        if (error == null && SereneSeasonsBridge.isCurrentSeason(level, type)) {
            error = Component.translatable("message.weathermanipulator.same_season", Component.translatable(type.key()));
        }
        if (error != null) {
            reject(level, item, error);
            return;
        }
        consumeOne(item);
        startCharging(level, type, item.getOwner());
    }

    private void tickCharging(ServerLevel level) {
        ticks++;
        setChanged();
        if (ticks % 5 == 0 && !MachineStructure.check(level, worldPosition).isEmpty()) {
            abort(level, "message.weathermanipulator.interrupted");
            return;
        }
        if (ticks % 40 == 0) play(level, ModRegistry.SOUND_CHARGE.get(), 2f, 1f + ticks / (float) chargeTicks * 0.6f);
        if (ticks >= chargeTicks) activate(level);
    }

    private void activate(ServerLevel level) {
        if (season == null || !SereneSeasonsBridge.setSeason(level, season, Config.SEASON_STAGE.get())) {
            abort(level, "message.weathermanipulator.api_error");
            return;
        }
        setPhase(Phase.ACTIVE);
        play(level, ModRegistry.SOUND_ACTIVATE.get(), 6f, 1f);

        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 1.5, z = worldPosition.getZ() + 0.5;
        level.sendParticles(ParticleTypes.FLASH, x, y, z, 6, 0.5, 0.5, 0.5, 0);
        level.sendParticles(new DustParticleOptions(SeasonType.rgb(season.primary), 2f), x, y, z, 250, 3, 2, 3, 0.1);
        level.sendParticles(ParticleTypes.END_ROD, x, y, z, 120, 0.3, 0.3, 0.3, 0.35);
        if (Config.VISUAL_LIGHTNING.get()) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(new Vec3(x, y + 1, z));
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }
        Component name = Component.translatable(season.key()).withStyle(s -> s.withColor(season == null ? 0xFFFFFF : season.primary));
        Component subtitle = Component.translatable("title.weathermanipulator.changed");
        for (ServerPlayer player : level.players()) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
            player.connection.send(new ClientboundSetTitleTextPacket(name));
        }
    }

    private void finish(ServerLevel level) {
        season = null;
        setPhase(Phase.IDLE);
        setLit(level, false);
    }

    /** Отмена до смены сезона: эссенции возвращаются, задержка снимается. */
    private void abort(ServerLevel level, String reason) {
        dropStored(level);
        CooldownData.get(level).release(worldPosition);
        play(level, ModRegistry.SOUND_ERROR.get(), 1f, 1f);
        tell(level, null, Component.translatable(reason).withStyle(ChatFormatting.RED));
        finish(level);
    }

    private void dropStored(ServerLevel level) {
        Phase was = phase;
        SeasonType stored = season;
        phase = Phase.IDLE;
        season = null;
        setChanged();
        if (was == Phase.WAITING || was == Phase.CHARGING) spawnRejected(level, ModRegistry.WEATHER_ESSENCE.get());
        if (was == Phase.CHARGING && stored != null) spawnRejected(level, ModRegistry.essenceOf(stored));
    }

    private void spawnRejected(ServerLevel level, Item item) {
        ItemEntity entity = new ItemEntity(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                worldPosition.getZ() + 0.5, new ItemStack(item));
        entity.addTag(REJECTED);
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    public void onCoreRemoved() {
        if (!(level instanceof ServerLevel server)) return;
        if (phase == Phase.CHARGING) CooldownData.get(server).release(worldPosition);
        Containers.dropContents(server, worldPosition, items);
        items.clearContent();
        dropStored(server);
        MachineStructure.setLit(server, worldPosition, false);
    }

    private static void consumeOne(ItemEntity item) {
        ItemStack rest = item.getItem().copy();
        rest.shrink(1);
        if (rest.isEmpty()) {
            item.discard();
        } else {
            // Остаток стака выталкиваем наружу, чтобы он не попал в ядро повторно.
            item.setItem(rest);
            item.addTag(REJECTED);
            eject(item);
        }
    }

    private void reject(ServerLevel level, ItemEntity item, String key) {
        reject(level, item, Component.translatable(key));
    }

    private void reject(ServerLevel level, ItemEntity item, Component reason) {
        item.addTag(REJECTED);
        eject(item);
        play(level, ModRegistry.SOUND_ERROR.get(), 1f, 1f);
        tell(level, item.getOwner(), reason.copy().withStyle(ChatFormatting.RED));
    }

    private static void eject(ItemEntity item) {
        RandomSource random = item.level().getRandom();
        double angle = random.nextDouble() * Math.PI * 2;
        item.setDeltaMovement(Math.cos(angle) * 0.22, 0.35, Math.sin(angle) * 0.22);
        item.setDefaultPickUpDelay();
        item.hasImpulse = true;
    }

    private void tell(ServerLevel level, @Nullable Entity thrower, Component message) {
        if (thrower instanceof ServerPlayer player) {
            player.displayClientMessage(message, true);
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(worldPosition, 16)) player.displayClientMessage(message, true);
        }
    }

    private void play(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, volume, pitch);
    }

    private void setLit(ServerLevel level, boolean lit) {
        BlockState state = level.getBlockState(worldPosition);
        if (state.hasProperty(WeatherCoreBlock.LIT)) {
            level.setBlock(worldPosition, state.setValue(WeatherCoreBlock.LIT, lit), Block.UPDATE_CLIENTS);
        }
        MachineStructure.setLit(level, worldPosition, lit);
    }

    public void report(ServerPlayer player) {
        ServerLevel server = player.serverLevel();
        if (phase == Phase.CHARGING || phase == Phase.ACTIVE) {
            player.displayClientMessage(Component.translatable("message.weathermanipulator.busy"), true);
            return;
        }
        Component error = findError(server);
        if (error != null) {
            player.displayClientMessage(error.copy().withStyle(ChatFormatting.RED), false);
            // Подсвечиваем ошибочные позиции только этому игроку.
            ParticleOptions marker = new DustParticleOptions(SeasonType.rgb(0xFF2020), 1.5f);
            for (MachineStructure.Problem problem : MachineStructure.check(server, worldPosition)) {
                BlockPos p = problem.pos();
                server.sendParticles(player, marker, true, p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 20, 0.25, 0.25, 0.25, 0);
            }
            return;
        }
        String key = phase == Phase.WAITING ? "message.weathermanipulator.waiting" : "message.weathermanipulator.ready";
        player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GREEN), true);
    }

    // ---------------------------------------------------------------- интерфейс (сервер)

    public SimpleContainer items() { return items; }

    private int phaseTotalTicks() {
        return switch (phase) {
            case WAITING -> Config.WAIT_SECONDS.get() * 20;
            case CHARGING -> chargeTicks;
            case ACTIVE -> ACTIVE_TICKS;
            default -> 0;
        };
    }

    public int progressPermille() {
        int total = phaseTotalTicks();
        return total <= 0 ? 0 : Math.min(1000, (int) (ticks * 1000L / total));
    }

    public int secondsLeft() {
        return Math.min(32767, Math.max(0, (phaseTotalTicks() - ticks + 19) / 20));
    }

    /** Обновляет кэш для экрана. Вызывается меню раз в несколько тиков, пока оно открыто. */
    public void refreshStatus() {
        if (!(level instanceof ServerLevel server)) return;
        statusProblems = MachineStructure.check(server, worldPosition).size();
        statusSky = !Config.REQUIRE_OPEN_SKY.get() || server.canSeeSky(worldPosition.above());
        statusDim = SereneSeasonsBridge.isSupportedDimension(server);
        statusCooldown = (int) Math.min(32767, (CooldownData.get(server).remaining(server.getGameTime()) + 19) / 20);
    }

    /** Кнопки экрана: 0 - запуск, 1 - проверка структуры, 2 - отмена ожидания. */
    public void handleButton(ServerPlayer player, int id) {
        ServerLevel server = player.serverLevel();
        switch (id) {
            case 0 -> startFromGui(player, server);
            case 1 -> report(player);
            case 2 -> {
                if (phase == Phase.WAITING) abort(server, "message.weathermanipulator.cancelled");
            }
            default -> { }
        }
    }

    private void failGui(ServerPlayer player, ServerLevel level, Component reason) {
        player.displayClientMessage(reason.copy().withStyle(ChatFormatting.RED), false);
        play(level, ModRegistry.SOUND_ERROR.get(), 1f, 1f);
    }

    /** Запуск из слотов. Всё проверяется заново на сервере, содержимое слотов списывается только после успеха. */
    private void startFromGui(ServerPlayer player, ServerLevel level) {
        if (phase == Phase.CHARGING || phase == Phase.ACTIVE) {
            player.displayClientMessage(Component.translatable("message.weathermanipulator.busy"), false);
            return;
        }
        SeasonType type = ModRegistry.seasonOf(items.getItem(SLOT_SEASON));
        if (type == null) {
            failGui(player, level, Component.translatable("message.weathermanipulator.need_season_slot"));
            return;
        }
        if (phase == Phase.IDLE && !items.getItem(SLOT_WEATHER).is(ModRegistry.WEATHER_ESSENCE.get())) {
            failGui(player, level, Component.translatable("message.weathermanipulator.need_weather_slot"));
            return;
        }
        Component error = findError(level);
        if (error == null && SereneSeasonsBridge.isCurrentSeason(level, type)) {
            error = Component.translatable("message.weathermanipulator.same_season", Component.translatable(type.key()));
        }
        if (error != null) {
            failGui(player, level, error);
            return;
        }
        if (phase == Phase.IDLE) items.removeItem(SLOT_WEATHER, 1);
        items.removeItem(SLOT_SEASON, 1);
        startCharging(level, type, player);
    }

    private void startCharging(ServerLevel level, SeasonType type, @Nullable Entity thrower) {
        season = type;
        chargeTicks = Config.CHARGE_SECONDS.get() * 20;
        CooldownData.get(level).lock(worldPosition,
                level.getGameTime() + chargeTicks + Config.COOLDOWN_SECONDS.get() * 20L);
        setPhase(Phase.CHARGING);
        setLit(level, true);
        play(level, ModRegistry.SOUND_CHARGE.get(), 2f, 1f);
        tell(level, thrower, Component.translatable("message.weathermanipulator.charging",
                Component.translatable(type.key())).withStyle(ChatFormatting.GOLD));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.weathermanipulator.weather_core");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new WeatherCoreMenu(id, inventory, this);
    }

    // ---------------------------------------------------------------- клиент

    public static void clientTick(Level level, BlockPos pos, BlockState state, WeatherCoreBlockEntity core) {
        if (core.phase == Phase.IDLE) return;
        core.ticks++;
        RandomSource random = level.getRandom();
        double x = pos.getX() + 0.5, y = pos.getY() + 0.8, z = pos.getZ() + 0.5;

        if (core.phase == Phase.WAITING) {
            if (core.ticks % 4 == 0) {
                level.addParticle(ParticleTypes.ENCHANT, x, y + 1, z,
                        random.nextGaussian() * 0.5, 0, random.nextGaussian() * 0.5);
            }
            return;
        }
        if (core.season == null) return;

        float progress = core.phase == Phase.CHARGING ? Math.min(1f, core.ticks / (float) core.chargeTicks) : 1f;
        DustParticleOptions first = new DustParticleOptions(SeasonType.rgb(core.season.primary), 1.2f);
        DustParticleOptions second = new DustParticleOptions(SeasonType.rgb(core.season.secondary), 1.2f);

        // Две спирали, ускоряющиеся по мере накопления энергии.
        double angle = core.ticks * (0.1 + progress * 0.35);
        double radius = 2.3 - progress * 0.8;
        for (int i = 0; i < 2; i++) {
            double a = angle + i * Math.PI;
            double h = (core.ticks % 30) / 15.0 - 0.5;
            level.addParticle(i == 0 ? first : second, x + Math.cos(a) * radius, y + h, z + Math.sin(a) * radius, 0, 0, 0);
        }
        // Энергия стекается от кристаллов к ядру.
        for (int i = 0; i < 1 + (int) (progress * 4); i++) {
            int cx = random.nextBoolean() ? 1 : -1, cz = random.nextBoolean() ? 1 : -1;
            double t = random.nextDouble();
            level.addParticle(random.nextBoolean() ? first : second,
                    x + cx * (1 - t), pos.getY() + 1.6 - t * 0.7, z + cz * (1 - t), 0, 0, 0);
        }
        // Кольца-ударные волны: расходятся по земле и огибают рельеф.
        if (core.phase == Phase.ACTIVE) {
            for (int wave = 0; wave < 4; wave++) {
                int age = core.ticks - wave * 14;
                if (age < 0 || age > 36) continue;
                double ringRadius = 1.5 + age * 0.6;
                int count = 16 + (int) (ringRadius * 2.5);
                for (int i = 0; i < count; i++) {
                    double a = (i + (wave % 2) * 0.5) * (Math.PI * 2 / count);
                    double px = x + Math.cos(a) * ringRadius, pz = z + Math.sin(a) * ringRadius;
                    BlockPos column = BlockPos.containing(px, pos.getY(), pz);
                    if (!level.hasChunkAt(column)) continue;
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
                    if (Math.abs(ground - pos.getY()) > 12) continue;
                    level.addParticle(i % 2 == 0 ? first : second, px, ground + 0.15, pz, 0, 0.02, 0);
                }
            }
        }
        // Сезонные "осадки" вокруг машины.
        ParticleOptions ambient = switch (core.season) {
            case WINTER -> ParticleTypes.SNOWFLAKE;
            case SUMMER -> ParticleTypes.FLAME;
            case SPRING -> ParticleTypes.CHERRY_LEAVES;
            case AUTUMN -> ParticleTypes.LAVA;
        };
        if (core.season != SeasonType.AUTUMN || random.nextInt(5) == 0) {
            double height = core.season == SeasonType.SUMMER ? 0.2 : 3;
            level.addParticle(ambient, x + (random.nextDouble() - 0.5) * 6, pos.getY() + height,
                    z + (random.nextDouble() - 0.5) * 6, 0, 0.01, 0);
        }
    }

    // ---------------------------------------------------------------- сохранение и синхронизация

    private void setPhase(Phase next) {
        phase = next;
        ticks = 0;
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString("Phase", phase.name());
        tag.putInt("Ticks", ticks);
        tag.putInt("ChargeTicks", chargeTicks);
        tag.putInt("Season", season == null ? -1 : season.ordinal());
        tag.put("Items", items.createTag());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        try {
            phase = Phase.valueOf(tag.getString("Phase"));
        } catch (IllegalArgumentException e) {
            phase = Phase.IDLE;
        }
        ticks = tag.getInt("Ticks");
        chargeTicks = Math.max(1, tag.getInt("ChargeTicks"));
        season = SeasonType.byId(tag.getInt("Season"));
        items.fromTag(tag.getList("Items", 10));
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public AABB getRenderBoundingBox() {
        return INFINITE_EXTENT_AABB; // луч виден, даже когда ядро за краем экрана
    }
}
