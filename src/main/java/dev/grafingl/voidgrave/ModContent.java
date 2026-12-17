package dev.grafingl.voidgrave;

import dev.grafingl.voidgrave.grave.GraveEntity;
import dev.grafingl.voidgrave.journal.DeathLogItem;
import dev.grafingl.voidgrave.menu.GraveMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Everything the mod adds to the game registries. */
public final class ModContent {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, VoidGrave.MOD_ID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, VoidGrave.MOD_ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, VoidGrave.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(VoidGrave.MOD_ID);

    public static final DeferredItem<DeathLogItem> DEATH_LOG = ITEMS.register("death_log",
            () -> new DeathLogItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<EntityType<?>, EntityType<GraveEntity>> GRAVE = ENTITIES.register("grave",
            () -> EntityType.Builder.<GraveEntity>of(GraveEntity::new, MobCategory.MISC)
                    .sized(GraveEntity.WIDTH, GraveEntity.HEIGHT)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .setShouldReceiveVelocityUpdates(false)
                    .build("grave"));

    public static final DeferredHolder<MenuType<?>, MenuType<GraveMenu>> GRAVE_MENU = MENUS.register("grave",
            () -> IMenuTypeExtension.create(GraveMenu::fromNetwork));

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_INFLATE = sound("grave.inflate");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_RISE = sound("grave.rise");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_SETTLE = sound("grave.settle");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_OPEN = sound("grave.open");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_CLOSE = sound("grave.close");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_RESTORE = sound("grave.restore");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PARTIAL = sound("grave.partial");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DISSOLVE = sound("grave.dissolve");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_CHEST_HIT = sound("grave.chest_hit");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_BALLOON_HIT = sound("grave.balloon_hit");

    private ModContent() {}

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        MENUS.register(modBus);
        SOUNDS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(ModContent::fillCreativeTabs);
    }

    private static void fillCreativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(DEATH_LOG.get());
        }
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(VoidGrave.id(name)));
    }
}
