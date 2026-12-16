package com.weathermanipulator.registry;

import com.weathermanipulator.WeatherManipulatorMod;
import com.weathermanipulator.block.MachinePartBlock;
import com.weathermanipulator.block.WeatherCoreBlock;
import com.weathermanipulator.machine.WeatherCoreBlockEntity;
import com.weathermanipulator.machine.WeatherCoreMenu;
import com.weathermanipulator.season.SeasonType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.List;

public final class ModRegistry {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, WeatherManipulatorMod.MODID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, WeatherManipulatorMod.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, WeatherManipulatorMod.MODID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, WeatherManipulatorMod.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, WeatherManipulatorMod.MODID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, WeatherManipulatorMod.MODID);

    public static final RegistryObject<Block> MACHINE_CASING = BLOCKS.register("machine_casing", () -> new Block(metal()));
    public static final RegistryObject<Block> ENERGY_COIL = BLOCKS.register("energy_coil",
            () -> new MachinePartBlock(metal().lightLevel(s -> s.getValue(MachinePartBlock.LIT) ? 12 : 0)));
    public static final RegistryObject<Block> RESONANCE_CRYSTAL = BLOCKS.register("resonance_crystal",
            () -> new MachinePartBlock(metal().sound(SoundType.AMETHYST).lightLevel(s -> s.getValue(MachinePartBlock.LIT) ? 15 : 5)));
    public static final RegistryObject<Block> WEATHER_CORE = BLOCKS.register("weather_core",
            () -> new WeatherCoreBlock(metal().noOcclusion().lightLevel(s -> s.getValue(WeatherCoreBlock.LIT) ? 15 : 7)));

    static {
        blockItem("machine_casing", MACHINE_CASING);
        blockItem("energy_coil", ENERGY_COIL);
        blockItem("resonance_crystal", RESONANCE_CRYSTAL);
        blockItem("weather_core", WEATHER_CORE);
    }

    public static final RegistryObject<Item> WEATHER_ESSENCE = essence("weather_essence");
    public static final RegistryObject<Item> SPRING_ESSENCE = essence("spring_essence");
    public static final RegistryObject<Item> SUMMER_ESSENCE = essence("summer_essence");
    public static final RegistryObject<Item> AUTUMN_ESSENCE = essence("autumn_essence");
    public static final RegistryObject<Item> WINTER_ESSENCE = essence("winter_essence");

    public static final RegistryObject<BlockEntityType<WeatherCoreBlockEntity>> CORE_ENTITY = BLOCK_ENTITIES.register("weather_core",
            () -> BlockEntityType.Builder.of(WeatherCoreBlockEntity::new, WEATHER_CORE.get()).build(null));

    public static final RegistryObject<MenuType<WeatherCoreMenu>> CORE_MENU = MENUS.register("weather_core",
            () -> IForgeMenuType.create(WeatherCoreMenu::new));

    public static final RegistryObject<SoundEvent> SOUND_ACCEPT = sound("accept");
    public static final RegistryObject<SoundEvent> SOUND_CHARGE = sound("charge");
    public static final RegistryObject<SoundEvent> SOUND_ACTIVATE = sound("activate");
    public static final RegistryObject<SoundEvent> SOUND_ERROR = sound("error");

    static {
        TABS.register("main", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.weathermanipulator"))
                .icon(() -> new ItemStack(WEATHER_ESSENCE.get()))
                .displayItems((params, output) -> ITEMS.getEntries().forEach(item -> output.accept(item.get())))
                .build());
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        SOUNDS.register(bus);
        MENUS.register(bus);
        TABS.register(bus);
    }

    @Nullable
    public static SeasonType seasonOf(ItemStack stack) {
        for (SeasonType type : SeasonType.values()) {
            if (stack.is(essenceOf(type))) return type;
        }
        return null;
    }

    public static Item essenceOf(SeasonType type) {
        return switch (type) {
            case SPRING -> SPRING_ESSENCE.get();
            case SUMMER -> SUMMER_ESSENCE.get();
            case AUTUMN -> AUTUMN_ESSENCE.get();
            case WINTER -> WINTER_ESSENCE.get();
        };
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5f, 6f)
                .requiresCorrectToolForDrops().sound(SoundType.METAL);
    }

    private static void blockItem(String name, RegistryObject<Block> block) {
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static RegistryObject<Item> essence(String name) {
        return ITEMS.register(name, () -> new Item(new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)) {
            @Override
            public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
                tooltip.add(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
            }

            @Override
            public boolean isFoil(ItemStack stack) {
                return name.equals("weather_essence");
            }
        });
    }

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(
                new ResourceLocation(WeatherManipulatorMod.MODID, name)));
    }

    private ModRegistry() {}
}
