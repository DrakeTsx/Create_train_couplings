package de.draketsx.traincouplings.debug;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageBogey;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import de.draketsx.traincouplings.TrainCouplings;
import net.createmod.catnip.animation.LerpedFloat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;

/** Client-Seite des Selbsttests: protokolliert Raeder/Initialisierung und macht Screenshots. */
@Mod.EventBusSubscriber(modid = TrainCouplings.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ClientTestHarness {
    private static final boolean ENABLED = Boolean.getBoolean("train_couplings.selftest");
    private static int t;
    private static String lastPhase = "";
    private static int phaseTick;
    private static Field wheelField;

    private static void log(String s) { TrainCouplings.LOGGER.info("[CLIENTTEST] " + s); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (!ENABLED || e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        t++;
        String ph = CouplingTestHarness.phase;

        if (!ph.equals(lastPhase)) { lastPhase = ph; phaseTick = t; log("Phase " + ph); }
        if (t - phaseTick == 15 && !ph.equals("start") && !ph.equals("ende")) shot(ph);
        if (t % 10 == 0 && !ph.equals("start")) sample();
        if (ph.equals("ende") && t - phaseTick == 40) mc.stop();
    }

    private static void shot(String name) {
        Minecraft mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "selftest_" + name + ".png", mc.getMainRenderTarget(), c -> log("Screenshot " + name));
    }

    private static void sample() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof CarriageContraptionEntity cce)) continue;
            Carriage c = cce.getCarriage();
            sb.append(String.format(" [id=%d x=%.2f", cce.getId(), cce.getX()));
            if (c == null) { sb.append(" carriage=null]"); continue; }
            var dce = c.getDimensional(mc.level);
            sb.append(" init=").append(dce.pointsInitialised)
              .append(" graph=").append(c.train.graph != null)
              .append(" idx=").append(cce.carriageIndex)
              .append(" ent=").append(dce.entity.get() == cce)
              .append(" carr=").append(Integer.toHexString(System.identityHashCode(c)))
              .append(" bog=").append(Integer.toHexString(System.identityHashCode(c.bogeys.getFirst())))
              .append(" rider=").append(!cce.getPassengers().isEmpty());
            sb.append(String.format(" wheel=%.1f", wheel(c.bogeys.getFirst())));
            sb.append("]");
        }
        log("t=" + t + sb);
    }

    private static float wheel(CarriageBogey b) {
        try {
            if (wheelField == null) {
                wheelField = CarriageBogey.class.getDeclaredField("wheelAngle");
                wheelField.setAccessible(true);
            }
            return ((LerpedFloat) wheelField.get(b)).getValue();
        } catch (ReflectiveOperationException ex) {
            return Float.NaN;
        }
    }
}
