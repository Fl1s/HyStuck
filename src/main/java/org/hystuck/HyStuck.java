package org.hystuck;

import com.hypixel.hytale.server.core.modules.interaction.interaction.config.Interaction;
import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import org.hystuck.interactions.TimetableInteraction;

import javax.annotation.Nonnull;

public class HystuckPlugin extends JavaPlugin {

    public HystuckPlugin(@Nonnull JavaPluginInit init) {
        super(init);
    }

    @Override
    protected void setup() {
        this.getCodecRegistry(Interaction.CODEC).register("timetables_interaction", TimetableInteraction.class, TimetableInteraction.CODEC);
    }
}